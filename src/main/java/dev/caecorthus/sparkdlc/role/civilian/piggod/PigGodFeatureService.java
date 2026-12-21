package dev.caecorthus.sparkdlc.role.civilian.piggod;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.item.rope.RopeShieldPolicy;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.DoorInteraction;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheSounds;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Wires Pig God's temporary chase powers through public Wathe/Fabric hooks and the faction contract
 * ({@code SparkFactionApi}).
 * 通过公开的 Wathe、Fabric 挂钩与阵营契约（{@code SparkFactionApi}）接入皮革噶的的临时追杀能力。
 */
public final class PigGodFeatureService {
    /**
     * The chase freeze as a protection (an immunity of {@code attack.api.Protections}). Not saved, not on the wire.
     * 追杀定身作为一项保护（{@code attack.api.Protections} 的免疫）。不保存，也不上线路。
     */
    public static final Identifier CHASE_FREEZE_PROTECTION = SparkDLC.id("pig_god_chase_freeze");
    private static final Identifier SURVIVAL_MASTER_ID = Identifier.of("noellesroles", "survival_master");
    private static boolean registered;

    private PigGodFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        SparkFactionApi.registerInstinctPolicy(PigGodFeatureService::instinctHighlight);
        DoorInteraction.EVENT.register(PigGodFeatureService::doorInteraction);
        // The freeze's classic kill hook, in its old place among the BEFORE listeners: the rule below, asked through
        // the classic adapter. / 定身在原模式下的击杀钩子，位于 BEFORE 监听中原来的位置：经原模式适配器询问下方的规则。
        KillPlayer.BEFORE.register(ClassicProtection.before(CHASE_FREEZE_PROTECTION));
        KillPlayer.AFTER.register(PigGodFeatureService::afterKill);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(PigGodFeatureService::allowDamage);
        ServerLivingEntityEvents.ALLOW_DEATH.register(PigGodFeatureService::allowDeath);
    }

    /** Final roles are known, but Wathe is still STARTING. / 最终身份已确定，此时 Wathe 仍在开局阶段。 */
    public static void grantStarterRevolvers(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (PigGodRules.isPigGod(game.getRole(player)) && !game.isPlayerDead(player.getUuid())) {
                grantRevolver(player);
            }
        }
    }

    /** Includes a Cat drawing a police slot mid-round. / 包括中途抽到警位的薛定谔之猫。 */
    public static void grantLateRevolver(ServerPlayerEntity player, @Nullable Role role) {
        if (PigGodRules.isPigGod(role)
                && GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)) {
            grantRevolver(player);
        }
    }

    private static void grantRevolver(ServerPlayerEntity player) {
        if (!player.getInventory().contains(stack -> stack.isOf(WatheItems.REVOLVER))) {
            player.giveItemStack(WatheItems.REVOLVER.getDefaultStack());
        }
    }

    private static FactionInstinctPolicy.InstinctResult instinctHighlight(
            PlayerEntity viewer,
            Entity target,
            GameWorldComponent gameComponent
    ) {
        if (!(target instanceof PlayerEntity targetPlayer)) {
            return null;
        }
        // This policy runs on every client several times per visible player per frame, and only a Pig God whose chase
        // is active can ever get a highlight from it. Those two cheap reads go first, so every other viewer skips the
        // liveness lookups and the Survival Master raycast, which is now asked last and only when everything else
        // already allows the highlight. PigGodRules.shouldHighlight is a plain AND of these same inputs, so the result
        // is unchanged.
        // 该策略在每个客户端上对每名可见玩家每帧运行数次，而只有追杀进行中的皮革噶的才可能从中得到高亮。先做这两项廉价读取，
        // 其他观察者因此跳过存活查询与生存大师射线检测；射线检测现在放在最后，且仅在其余条件都已允许高亮时才执行。
        // PigGodRules.shouldHighlight 只是对同一组输入做与运算，因此结果不变。
        Role viewerRole = gameComponent.getRole(viewer);
        if (!PigGodRules.isPigGod(viewerRole)) {
            return null;
        }
        boolean chaseActive = WitchPlayerComponent.KEY.get(viewer).isPigChaseActive();
        if (!chaseActive) {
            return null;
        }
        boolean highlightUnlessHidden = PigGodRules.shouldHighlight(
                viewerRole,
                GameFunctions.isPlayerPlayingAndAlive(viewer),
                GameFunctions.isPlayerSpectatingOrCreative(viewer),
                chaseActive,
                GameFunctions.isPlayerPlayingAndAlive(targetPlayer),
                GameFunctions.isPlayerSpectatingOrCreative(targetPlayer),
                false
        );
        if (!highlightUnlessHidden) {
            return null;
        }
        Role targetRole = gameComponent.getRole(targetPlayer);
        boolean hiddenSurvivalMaster = targetRole != null
                && SURVIVAL_MASTER_ID.equals(targetRole.identifier())
                && !viewer.canSee(targetPlayer);
        if (hiddenSurvivalMaster) {
            return null;
        }
        return FactionInstinctPolicy.InstinctResult.show(
                PigGodRules.COLOR,
                false,
                PigGodRules.INSTINCT_PRIORITY
        );
    }

    private static DoorInteraction.DoorInteractionResult doorInteraction(DoorInteraction.DoorInteractionContext context) {
        PlayerEntity player = context.getPlayer();
        Role role = GameWorldComponent.KEY.get(context.getWorld()).getRole(player);
        boolean shouldBlast = PigGodRules.shouldUseDoorBlast(
                role,
                WitchPlayerComponent.KEY.get(player).isPigChaseActive(),
                context.isServerSide(),
                context.isBlasted(),
                context.getDoorType()
        );
        if (!shouldBlast) {
            return DoorInteraction.DoorInteractionResult.PASS;
        }
        context.getWorld().playSound(
                null,
                context.getPos(),
                WatheSounds.ITEM_CROWBAR_PRY,
                SoundCategory.BLOCKS,
                PigGodRules.DOOR_BLAST_SOUND_VOLUME,
                PigGodRules.DOOR_BLAST_SOUND_PITCH
        );
        context.getEntity().blast();
        return DoorInteraction.DoorInteractionResult.HANDLED;
    }

    /**
     * Whether the chase freeze answers an attempt on {@code victim} at all: the freeze is on, the victim is not in a
     * Last Escape window, and the reason is not the rope's, which passes it. The Ceremonial Sword then passes it too
     * ({@link #answer}).
     * 追杀定身是否对针对 {@code victim} 的尝试作答：定身生效、受害者不在脱险窗口内、死因不是能穿过它的绳索。之后仪礼剑同样会
     * 穿过它（{@link #answer}）。
     */
    private static boolean freezeHolds(ServerPlayerEntity victim, Identifier deathReason) {
        if (SparkTraitsApi.isLastEscapeActive(victim)) {
            return false;
        }
        // Rope seam ("不破盾"): the strangle passes the chase freeze. / 绳索接缝（「不破盾」）：勒杀穿过追杀定身的免伤。
        return !RopeShieldPolicy.passesShields(deathReason) && shouldBlockDamage(victim);
    }

    /**
     * The chase freeze as an immunity, the same in both damage modes ({@code SparkDLC#registerProtections}): an attack
     * on a frozen player does nothing, except the rope and the Ceremonial Sword, which pass it. Nothing is spent: the
     * freeze is a timer. On the pool the landing asks it before the hit lands; in classic mode its
     * {@code KillPlayer.BEFORE} hook asks it through {@link ClassicProtection} (voided cancels the kill).
     * 追杀定身作为一项免疫，两种伤害模式相同（{@code SparkDLC#registerProtections}）：落在被定身者身上的攻击不产生效果，能穿过
     * 定身的绳索与仪礼剑除外。不消耗任何东西：定身只是计时。血量池在受击落下前询问它；原模式下其 {@code KillPlayer.BEFORE} 钩子经
     * {@link ClassicProtection} 询问它（判为无效即取消击杀）。
     */
    public static ProtectionAnswer answer(Attack attack) {
        return freezeHolds(attack.victim(), attack.deathReason())
                && !CeremonialSwordProtectionPolicy.pierces(attack.deathReason())
                ? ProtectionAnswer.voided()
                : ProtectionAnswer.pass();
    }

    private static void afterKill(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        if (killer == null || killer.getUuid().equals(victim.getUuid())) {
            return;
        }
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(victim.getServerWorld());
        boolean victimCivilian = FactionIds.CIVILIAN.equals(SparkFactionApi.resolveEffectiveFaction(
                victim,
                gameComponent
        ));
        boolean shouldPunish = PigGodRules.shouldPunishPigChaseCivilianKill(
                gameComponent.getRole(killer),
                WitchPlayerComponent.KEY.get(killer).isPigChaseActive(),
                GameFunctions.isPlayerPlayingAndAlive(killer),
                victimCivilian
        );
        if (!shouldPunish) {
            return;
        }

        // Mirrors Wathe's innocent-shot penalty for Pig God's chase-mode civilian kills.
        // 追杀期杀死好人时，沿用 Wathe 的误杀好人惩罚让皮革噶的立刻暴毙。
        GameFunctions.killPlayer(killer, true, null, GameConstants.DeathReasons.SHOT_INNOCENT, true);
    }

    private static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
        return !(entity instanceof ServerPlayerEntity player) || !shouldBlockDamage(player);
    }

    private static boolean allowDeath(LivingEntity entity, DamageSource source, float amount) {
        return !(entity instanceof ServerPlayerEntity player) || !shouldBlockDamage(player);
    }

    private static boolean shouldBlockDamage(ServerPlayerEntity player) {
        Role role = GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player);
        return PigGodRules.shouldBlockDamage(role, WitchPlayerComponent.KEY.get(player).isPigChaseFreezeActive());
    }
}
