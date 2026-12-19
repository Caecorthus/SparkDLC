package dev.caecorthus.sparkdlc.role.civilian.noisemaker;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.replay.role.RoleKitReplayFormatters;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * 大嗓门点亮能力的候选名单与服务端逻辑。
 *
 * <p>所有关键判定都集中在这里，网络包、击杀事件和组件 tick 不各写一套规则，
 * 后续调数值或调整判定时更不容易漏改。</p>
 */
public final class NoisemakerGlowService {
    /** Player-affect action id of the backpack glow. / 背包点亮的玩家影响行为 id。 */
    private static final Identifier GLOW_ACTION = Identifier.of("sparkdlc", "noisemaker_glow");

    private NoisemakerGlowService() {
    }

    /**
     * Keep Tab order and include the caster and distant players. Wathe tracks deaths even outside entity range.
     * 保留 Tab 顺序，包括自己和远处玩家。实体超出追踪距离时仍可从 Wathe 获取死亡状态。
     */
    public static List<UUID> backpackTargets(GameWorldComponent game, Collection<UUID> online) {
        List<UUID> targets = new ArrayList<>();
        for (UUID uuid : online) {
            if (game.hasAnyRole(uuid) && !game.isPlayerDead(uuid)) {
                targets.add(uuid);
            }
        }
        return targets;
    }

    /**
     * 背包头像按钮点亮目标。
     *
     * <p>先确认使用者本人合法且冷却可用，再消耗 80 秒冷却，最后检查目标。
     * 目标在点击与收包之间死亡、转为旁观或离线仍会进入冷却。
     * 回放只会在目标确实存活并被点亮时记录。</p>
     */
    public static void tryUseBackpackGlow(ServerPlayerEntity user, UUID targetUuid) {
        // Guards Noisemaker's selected target before its cooldown is consumed: a target the player-affect policies
        // protect ends the request here, before any other check, so it costs nothing.
        // 在消耗冷却前拦截噪音制造者选中的目标：受玩家影响策略保护的目标让请求在其他检查之前就此结束，不产生任何代价。
        ServerPlayerEntity guardedTarget =
                targetUuid == null ? null : user.getServer().getPlayerManager().getPlayer(targetUuid);
        if (guardedTarget != null && (!DirectSkillTargeting.allows(user, guardedTarget)
                || !SparkFactionApi.allowsPlayerAction(user, guardedTarget, GLOW_ACTION))) {
            return;
        }
        if (targetUuid == null) {
            return;
        }

        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(user.getWorld());
        if (!gameWorld.isRole(user, Noellesroles.NOISEMAKER)) {
            return;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(user) || SwallowedPlayerComponent.isPlayerSwallowed(user)) {
            return;
        }

        NoisemakerGlowUserComponent userComponent = NoisemakerGlowUserComponent.KEY.get(user);
        if (userComponent.isOnCooldown()) {
            return;
        }

        // 关键惩罚点：只要请求来自合法且可用的大嗓门，就先消耗冷却。
        userComponent.setCooldownTicks(NoisemakerGlowConstants.COOLDOWN_TICKS);

        ServerPlayerEntity target = user.getServer().getPlayerManager().getPlayer(targetUuid);
        if (!isValidGlowTarget(target)) {
            return;
        }

        target.addStatusEffect(new StatusEffectInstance(
                StatusEffects.GLOWING,
                NoisemakerGlowConstants.GLOW_DURATION_TICKS,
                0,
                false,
                false,
                true
        ));
        NoisemakerGlowTargetComponent.KEY.get(target).startGlow();

        if (user.getWorld() instanceof ServerWorld serverWorld) {
            NbtCompound extra = new NbtCompound();
            extra.putUuid("target", target.getUuid());
            GameRecordManager.recordGlobalEvent(
                    serverWorld,
                    RoleKitReplayFormatters.NOISEMAKER_GLOW_STARTED,
                    user,
                    extra
            );
        }
    }

    /**
     * Timed bombs and Assassin guesses skip only the killer's glow. NoellesRoles handles the body and scream separately.
     * 定时炸弹与刺客猜测只免除凶手的 15 秒发光。尸体发光和惨叫由 NoellesRoles 单独处理。
     *
     * <p>这是单纯的被动反制效果，按照你的确认不写入回放，也不进入目标组件，
     * 避免后续出现“没有开始事件却有结束事件”的回放词条。</p>
     */
    public static void glowKillerWhenNoisemakerDies(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                                    Identifier deathReason) {
        if (killer == null || killer == victim) {
            return;
        }

        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(victim.getWorld());
        if (!gameWorld.isRole(victim, Noellesroles.NOISEMAKER) && !CoronerService.hasNoisemakerDisguise(victim)) {
            return;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(killer)) {
            return;
        }
        Identifier weapon = DeathCause.of(victim, deathReason).weapon();
        if (Noellesroles.DEATH_REASON_BOMB.equals(weapon) || Noellesroles.DEATH_REASON_ASSASSINATED.equals(weapon)) {
            return;
        }

        killer.addStatusEffect(new StatusEffectInstance(
                StatusEffects.GLOWING,
                NoisemakerGlowConstants.KILLER_GLOW_TICKS,
                0,
                false,
                false,
                true
        ));
    }

    private static boolean isValidGlowTarget(@Nullable ServerPlayerEntity target) {
        return target != null
                && GameFunctions.isPlayerPlayingAndAlive(target)
                && GameFunctions.isPlayerAliveAndSurvival(target)
                && !SwallowedPlayerComponent.isPlayerSwallowed(target);
    }
}
