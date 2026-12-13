package dev.caecorthus.sparkdlc.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightDuelSkillLock;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaGrappleService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.ShopEntry;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Server rules of the Stowaway's camouflage (G), whistle (N) and heartbeat. A manual use ({@link #use}, from
 * {@code sparkdlc:use_stowaway_skill}) honours every skill lock; the automatic whistle ({@link #tick}, at ten or more
 * heartbeat) runs on the server tick and deliberately ignores them. Camouflage only keeps the Stowaway out of
 * single-target picks (the {@code DirectSkillTargeting} veto and the policy for classified direct skills).
 * 偷渡客变色（G）、吹哨（N）与心跳的服务端规则。手动使用（{@link #use}，来自 {@code sparkdlc:use_stowaway_skill}）遵守所有技能锁；
 * 自动吹哨（{@link #tick}，心跳不低于 10 时）在服务端 tick 中执行，有意忽略这些锁。变色只让偷渡客无法被单体选取
 * （{@code DirectSkillTargeting} 否决与针对已归类单体技能的策略）。
 */
public final class StowawaySkills {
    private StowawaySkills() {}

    public static void register() {
        SparkTraitsApi.registerRoleExcludedTraits(StowawayRules::isStowaway, Set.of(TraitIds.PIG));
        // Health mode's part boxes follow the thin body as drawn (StowawayBody): half as deep front to back, both
        // sides. / 血量模式的部位箱体按绘制效果跟随窄身体（StowawayBody）：前后厚度减半，两端生效。
        BodyHitboxes.registerDepthScale(StowawayRules.ROLE_ID,
                player -> StowawayBody.isThin(player) ? StowawayRules.CAMOUFLAGE_WIDTH_SCALE : 1.0);
        // Camouflage keeps the Stowaway out of individual skill selection: the selection veto answers the callers of
        // DirectSkillTargeting, the policy answers actions classified as direct skills (SparkFactionApi.directPlayerSkill).
        // 变色使偷渡客无法被单体技能选中：选择否决回答 DirectSkillTargeting 的调用方，策略回答被归类为单体技能的行为
        // （SparkFactionApi.directPlayerSkill）。
        DirectSkillTargeting.registerSelectionVeto((caster, target) -> isCamouflaged(target));
        SparkFactionApi.registerPlayerAffectPolicy((actor, target, action, game) ->
                actor == target || !SparkFactionApi.isDirectPlayerSkill(action) || !isCamouflaged(target));
        BuildShopEntries.EVENT.register((player, context) -> {
            if (StowawayRules.isStowaway(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
                context.addEntry(new ShopEntry.Builder("lockpick", WatheItems.LOCKPICK.getDefaultStack(),
                        StowawayRules.LOCKPICK_PRICE, ShopEntry.Type.TOOL).build());
            }
        });
        CanSeeMoney.EVENT.register(player -> active(player) ? CanSeeMoney.Result.ALLOW : null);
        ResetPlayer.EVENT.register(player -> StowawayPlayerComponent.KEY.get(player).clear());
        GameEvents.ON_FINISH_FINALIZE.register((world, game) ->
                world.getPlayers().forEach(player -> StowawayPlayerComponent.KEY.get(player).clear()));
    }

    public static boolean active(@Nullable PlayerEntity player) {
        if (player == null) return false;
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && StowawayRules.isStowaway(game.getRole(player)) && livingParticipant(player);
    }

    public static boolean livingParticipant(PlayerEntity player) {
        return !GameFunctions.isPlayerSpectatingOrCreative(player) && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    public static boolean isCamouflaged(@Nullable PlayerEntity player) {
        return active(player) && StowawayPlayerComponent.KEY.get(player).camouflage() != null;
    }

    static void tick(ServerPlayerEntity player, StowawayPlayerComponent state) {
        if (!active(player)) return;
        long now = player.getWorld().getTime();
        if (state.camouflageReadyAt() == 0) state.open(now);
        boolean nearby = player.getServerWorld().getPlayers().stream().anyMatch(other -> other != player
                && other.squaredDistanceTo(player) <= StowawayRules.HEARTBEAT_RANGE * StowawayRules.HEARTBEAT_RANGE
                && livingParticipant(other));
        state.tickHeartbeat(nearby);
        if (state.heartbeat() >= StowawayRules.AUTO_WHISTLE_HEARTBEAT && now >= state.whistleReadyAt()) {
            whistle(player, state, now);
        }
    }

    static boolean use(ServerPlayerEntity player, boolean whistle) {
        if (!active(player) || KnightDuelSkillLock.isLocked(player)
                || ControlExpertStun.isStunned(player) || EngineerStunnedPlayerComponent.KEY.get(player).isStunned()
                || NinjaGrappleService.isHeld(player) || NoellesTaotieSeekerBridge.isSwallowed(player)
                || NoellesSilenceBridge.isSilenced(player) || SparkTraitsApi.isRoleSkillBlocked(player)
                || GrandWitchFearService.denyRoleSkillIfFeared(player)) return false;

        var state = StowawayPlayerComponent.KEY.get(player);
        long now = player.getWorld().getTime();
        if (state.camouflageReadyAt() == 0) state.open(now);
        if (now < (whistle ? state.whistleReadyAt() : state.camouflageReadyAt())) return false;
        if (whistle) {
            whistle(player, state, now);
            return true;
        }

        if (!(player.raycast(player.getBlockInteractionRange(), 1.0F, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) {
            player.sendMessage(Text.translatable("message.sparkdlc.stowaway.no_wall"), true);
            return false;
        }
        var block = player.getWorld().getBlockState(hit.getBlockPos());
        if (!Block.isShapeFullCube(block.getCollisionShape(player.getWorld(), hit.getBlockPos()))) {
            player.sendMessage(Text.translatable("message.sparkdlc.stowaway.no_wall"), true);
            return false;
        }
        state.applyCamouflage(new StowawayPlayerComponent.Camouflage(block, hit.getSide()), now);
        player.sendMessage(Text.translatable("message.sparkdlc.stowaway.camouflaged"), true);
        GameRecordManager.recordSkillUse(player, StowawayRules.CAMOUFLAGE_SKILL, null, null);
        return true;
    }

    private static void whistle(ServerPlayerEntity player, StowawayPlayerComponent state, long now) {
        state.startWhistleCooldown(now);
        player.getServerWorld().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                SparkDlcSounds.STOWAWAY_WHISTLE, SoundCategory.PLAYERS, 1.0F, 1.0F);
        PlayerShopComponent.KEY.get(player).addToBalance(StowawayRules.WHISTLE_GOLD);
        player.sendMessage(Text.translatable("message.sparkdlc.stowaway.whistle", StowawayRules.WHISTLE_GOLD), true);
        GameRecordManager.recordSkillUse(player, StowawayRules.WHISTLE_SKILL, null, null);
    }
}
