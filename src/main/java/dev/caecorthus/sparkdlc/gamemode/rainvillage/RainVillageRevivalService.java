package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent.SpawnPoint;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightSettingsComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.vitality.VitalityService;
import dev.caecorthus.sparkdlc.role.BodyRevival;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.special.vengefulspirit.VengefulSpiritRole;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.voice.WatheVoiceGroups;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.index.WatheEntities;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;

/**
 * Nobody stays dead in a Rain-Prayer Village round (owner 2026-12-15): a soul comes back as what it was, a killed
 * Operator and whoever joins in the middle of the round come back as Vengeful Spirits.
 * <ul>
 *     <li>A death, or a join, only queues ({@link RainVillageRoundComponent#waiting}); the player stands up in a later
 *     tick of the mode, never inside the kill, whose outcome still has to find the victim dead. Until then the action
 *     bar counts down.</li>
 *     <li>Every death of a member is sealed ({@link FinalDeaths}): no other revival, and no turning into a Wraith,
 *     competes with this one, which ignores the seal.</li>
 *     <li>A soul keeps role, items, coins and mana; only its life is new. The Sack Ghost's component was reset by its
 *     death, so its stage is given back with it.</li>
 *     <li>A joiner belongs to the souls at once but gets the role only when standing up: Wathe takes a role without a
 *     death for a living player. Wathe's own kill of a player who leaves ({@code ESCAPED}) queues nothing; joining
 *     again does.</li>
 * </ul>
 * Server only.
 * 祈雨村的对局里没有人会一直死去（所有者 2026-12-15）：怨魂以原本的身份归来，被杀的干员与对局中途加入的人以怨灵归来。
 * <ul>
 *     <li>死亡或加入只会排队（{@link RainVillageRoundComponent#waiting}）；玩家在模式之后的某个 tick 站起，绝不在击杀过程之中——
 *     击杀的结果仍需看到死者已死。此前动作栏会倒计时。</li>
 *     <li>成员的每次死亡都会被封存（{@link FinalDeaths}）：没有别的复活、也没有冤魂转化与它竞争，而它自己无视封存。</li>
 *     <li>怨魂保留身份、物品、金币与魔力，只有生命是新的。布袋鬼的组件已随死亡重置，因此其阶段会一并归还。</li>
 *     <li>中途加入者立即属于怨魂，但站起时才获得身份：Wathe 会把有身份而没有死亡的人当作存活。玩家离开时 Wathe 自己的击杀
 *     （{@code ESCAPED}）不排队；重新加入才排队。</li>
 * </ul>
 * 仅服务端。
 */
public final class RainVillageRevivalService {
    /** The replay's reason of the new role: {@code replay.sparkdlc.role_changed.cause.sparkdlc.rain_village_spirit}. / 回放中新身份的原因。 */
    private static final Identifier SPIRIT_CAUSE = SparkDLC.id("rain_village_spirit");
    private static final String LABEL = "Rain-Prayer Village revival";

    private RainVillageRevivalService() {
    }

    static void register() {
        // Before WraithConversion's listener, which reads the seal in the same death (RainVillageService is registered
        // before RoleEvents). / 先于 WraithConversion 的监听器，后者在同一次死亡中读取封存（RainVillageService 先于 RoleEvents 注册）。
        KillPlayer.AFTER.register(RainVillageRevivalService::afterKill);
        SlimeRuntimeAccess.onJoinInventoryWipe(player -> afterJoin(player,
                SlimeMaps.joinDestination(player.getServer())));
    }

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                  Identifier deathReason) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(victim.getWorld());
        if (!round.isMember(victim) || round.decided()) {
            return;
        }
        FinalDeaths.seal(victim);
        if (!GameConstants.DeathReasons.ESCAPED.equals(deathReason)) {
            GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
            queue(round, victim, SackGhostRules.isSackGhost(game.getRole(victim))
                    ? RainVillageRules.GHOST_RETURN_TICKS : RainVillageRules.SPIRIT_RETURN_TICKS);
        }
    }

    /** {@code world} is where the joining player was sent to watch, the running match copy. / {@code world} 是加入者被送去观战的地方，即进行中的对局副本。 */
    static void afterJoin(ServerPlayerEntity player, ServerWorld world) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        if (!round.active() || round.decided()) {
            return;
        }
        if (!round.isMember(player)) {
            round.setSide(player.getUuid(), RainVillageSide.VENGEFUL_SOULS);
        }
        queue(round, player, RainVillageRules.JOIN_RETURN_TICKS);
    }

    // Leaving and joining again never shortens a wait. / 退出再加入不会缩短等待。
    private static void queue(RainVillageRoundComponent round, ServerPlayerEntity player, int ticks) {
        round.waiting().merge(player.getUuid(), ticks, Math::max);
    }

    static void tick(ServerWorld world, RainVillageRoundComponent round) {
        for (Map.Entry<UUID, Integer> entry : Map.copyOf(round.waiting()).entrySet()) {
            UUID id = entry.getKey();
            int left = entry.getValue() - 1;
            // Whoever is offline by now is queued again when joining. / 此刻已离线的人会在加入时重新排队。
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(id);
            if (player == null) {
                round.waiting().remove(id);
            } else if (left <= 0) {
                round.waiting().remove(id);
                standUp(world, round, player);
            } else {
                round.waiting().put(id, left);
                if (left % 20 == 0) {
                    player.sendMessage(Text.translatable("message.sparkdlc.rain_village.returning", left / 20)
                            .formatted(Formatting.YELLOW), true);
                }
            }
        }
    }

    private static void standUp(ServerWorld world, RainVillageRoundComponent round, ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Role role = game.getRole(player);
        boolean sameSoul = role != null && round.sideOf(player) == RainVillageSide.VENGEFUL_SOULS;

        world.getEntitiesByType(WatheEntities.PLAYER_BODY, body -> player.getUuid().equals(body.getPlayerUuid()))
                .forEach(Entity::discard);
        player.stopRiding();
        player.extinguish();
        SpawnPoint spawn = RainVillagePhaseService.randomSpawn(world, round.phase(), RainVillageSide.VENGEFUL_SOULS);
        BodyRevival.backToLife(world, player, new Vec3d(spawn.x(), spawn.y(), spawn.z()), spawn.yaw(), spawn.pitch());
        PlayerMoodComponent.KEY.get(player).reset();
        PlayerStaminaComponent.KEY.get(player).reset();
        if (!sameSoul) {
            becomeSpirit(world, round, player);
        } else if (SackGhostRules.isSackGhost(role)) {
            restoreGhost(world, round, player);
        }
        startSoulLife(world, round, player);
        WatheVoiceGroups.resetPlayer(player.getUuid(), "Unable to reset the voice chat group after a " + LABEL);
    }

    private static void becomeSpirit(ServerWorld world, RainVillageRoundComponent round, ServerPlayerEntity player) {
        player.getInventory().clear();
        // What the Operator's life left, its part maxima among it; before the role event, which fills some of it anew.
        // 干员的生命留下的一切，包括其部位上限；须在身份事件之前，后者会重新填入其中一部分。
        ResetPlayer.EVENT.invoker().onReset(player);
        round.setSide(player.getUuid(), RainVillageSide.VENGEFUL_SOULS);
        BodyRevival.takeRole(world, player, VengefulSpiritRole.ROLE, SPIRIT_CAUSE, RainVillageRules.SPIRIT_COINS,
                LABEL);
        WitchPlayerComponent.KEY.get(player).setMana(RainVillageRules.START_MANA);
        RainVillageService.announce(player, RainVillageSide.VENGEFUL_SOULS, VengefulSpiritRole.ROLE);
    }

    // Begun here rather than by the role's own next tick, so that the stage it had is not announced as a new one.
    // 在此处启动而不等职业自己的下一个 tick，以免把原有的阶段当作新阶段播报。
    private static void restoreGhost(ServerWorld world, RainVillageRoundComponent round, ServerPlayerEntity player) {
        SackGhostComponent ghost = SackGhostComponent.KEY.get(player);
        ghost.begin(round.startPlayers());
        if (round.inUnderworld()) {
            int stage = RainVillagePhaseService.ghostStage(world);
            ghost.setStage(stage);
            ghost.setAnnouncedStage(stage);
        }
    }

    /** A full life for a soul, sized by its role and by the round's start. / 给怨魂一条满的生命，大小取决于身份与开局人数。 */
    static void startSoulLife(ServerWorld world, RainVillageRoundComponent round, ServerPlayerEntity player) {
        int operatorTotal = BodyHealthRules.total(TeamFightSettingsComponent.get(world.getServer()).partMax());
        boolean ghost = SackGhostRules.isSackGhost(GameWorldComponent.KEY.get(world).getRole(player));
        int hp = RainVillageRules.soulHp(operatorTotal, ghost, round.startPlayers());
        VitalityService.start(player, hp, hp);
    }
}
