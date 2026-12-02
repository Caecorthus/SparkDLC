package dev.caecorthus.sparkdlc.role.civilian.controlexpert;

import dev.caecorthus.sparkdlc.item.rope.RopeStrangleHold;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowLandingHold;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Stun state reads (both sides) and the server-only application and release.
 * 眩晕状态读取（两端通用）以及仅服务端执行的施加与解除。
 */
public final class ControlExpertStun {
    private static final ControlExpertOwnedEffects<RegistryEntry<StatusEffect>, StatusEffectInstance> OWNED =
            new ControlExpertOwnedEffects<>();

    private ControlExpertStun() {
    }

    /**
     * Side-agnostic: the server reads the authoritative counter, the owner's client the synced copy. A stunned
     * player who stops participating (death, spectator, Wraith, round end) is released at once.
     * 两端通用：服务端读取权威计时，拥有者客户端读取同步副本。被眩晕者一旦不再参与
     * （死亡、旁观、冤魂、对局结束）立即解除。
     *
     * <p>Seam: the Black Raven's 3 s Homing Feather landing hold reuses this input lock (plan §3.6), so a landing Raven
     * also reads as stunned here (interaction guards, blocked payloads, role refusals, client key lock with free mouse
     * look). Readers of {@link ControlExpertStatusComponent} itself never see the hold.
     * 接缝：黑羽鸦 3 秒归羽落地定身复用此输入锁（计划 §3.6），因此落地中的黑羽鸦在此同样视为被眩晕（交互拦截、受限数据包、职业拒绝、
     * 鼠标视角自由的客户端按键锁）。直接读取 {@link ControlExpertStatusComponent} 的地方永远看不到定身。</p>
     *
     * <p>Seam: the Rope strangle ({@code item/rope}, 2026-11-11) holds both its strangler and its victim the same way
     * for 3 s ({@link RopeStrangleHold}), without the Taser's Blindness or Slowness.
     * 接缝：绳索勒杀（{@code item/rope}，2026-11-11）以同样的方式定身勒杀者与被勒者 3 秒（{@link RopeStrangleHold}），不附带电击枪的
     * 失明与缓慢。</p>
     */
    public static boolean isStunned(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        if (BlackRavenCrowLandingHold.isHeld(player)) {
            return true;
        }
        if (RopeStrangleHold.isHeld(player)) {
            return true;
        }
        ControlExpertStatusComponent status = ControlExpertStatusComponent.KEY.get(player);
        return status.isStunned() && ControlExpertTargeting.isParticipant(player);
    }

    /**
     * Server only. Non-lethal and attributed to {@code ce}; callers have already passed targeting. The long Slowness I
     * tail goes in first so vanilla hides it under Slowness III and restores it when the stun ends. {@code ce} is null
     * only for a Shock Device whose thrower left mid-flight; the effects then carry no source.
     * 仅服务端。非致命且来源记为 {@code ce}；调用方已通过目标判定。先施加较长的缓慢 I 尾段，
     * 原版会将其隐藏在缓慢 III 之下，并在眩晕结束时恢复。仅当电击装置的投掷者在飞行途中离开时 {@code ce} 为 null，
     * 此时效果不带来源。
     */
    public static void apply(@Nullable ServerPlayerEntity ce, ServerPlayerEntity target, int tailTicks) {
        boolean slownessAbsent = target.getStatusEffect(StatusEffects.SLOWNESS) == null;
        boolean blindnessAbsent = target.getStatusEffect(StatusEffects.BLINDNESS) == null;
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ControlExpertRules.STUN_TICKS + tailTicks,
                ControlExpertRules.TAIL_SLOWNESS_AMPLIFIER, false, false, true), ce);
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ControlExpertRules.STUN_TICKS,
                ControlExpertRules.STUN_SLOWNESS_AMPLIFIER, false, false, true), ce);
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, ControlExpertRules.STUN_TICKS,
                0, false, false, true), ce);
        // Record the live map objects after merging, and only for types this stun introduced.
        // 在合并后登记实时对象，且只登记本次眩晕新引入的效果类型。
        OWNED.record(target.getUuid(), StatusEffects.SLOWNESS, slownessAbsent,
                target.getStatusEffect(StatusEffects.SLOWNESS));
        OWNED.record(target.getUuid(), StatusEffects.BLINDNESS, blindnessAbsent,
                target.getStatusEffect(StatusEffects.BLINDNESS));
        ControlExpertStatusComponent.KEY.get(target).stun(ControlExpertRules.STUN_TICKS);
        // Cancel a raised knife, bow or grenade charge without a release: a release would fire the knife stab.
        // 取消举起的刀、弓或手雷蓄力而不触发松手：松手会触发刀击。
        target.clearActiveItem();
    }

    /**
     * Server only: clears both counters and removes only the effects this role still owns.
     * 仅服务端：清除两个计时，并只移除本职业仍拥有的效果。
     */
    public static void release(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ControlExpertStatusComponent.KEY.get(player).clear();
        for (RegistryEntry<StatusEffect> type : OWNED.release(player.getUuid(), player::getStatusEffect)) {
            player.removeStatusEffect(type);
        }
    }

    /** Server stop: forget every owned record. / 服务器停止：遗忘全部归属记录。 */
    public static void forgetAll() {
        OWNED.clear();
    }
}
