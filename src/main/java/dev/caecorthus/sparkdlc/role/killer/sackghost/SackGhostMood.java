package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssSuppression;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The one way the Sack Ghost and the ghost arts lower a player's mood. A drain never takes a mood below 0 (the ghost
 * causes no breakdown, which Wathe-Spark commits at -1), and answers with the SAN it really removed, which is what
 * the source's fear counts ({@link SackGhostComponent#addFear}).
 * 布袋鬼与诡物降低玩家心情值的唯一途径。削减从不让心情值低于 0（布袋鬼不造成精神崩溃，Wathe-Spark 在 -1 时触发崩溃），并返回实际削掉的
 * SAN：来源的恐惧只计这个数（{@link SackGhostComponent#addFear}）。
 */
public final class SackGhostMood {
    private SackGhostMood() {
    }

    /**
     * Whether {@code target} has a mood a drain can lower: its effective mood is REAL (traits included, never an
     * active Wraith; {@code AbyssSuppression.hasRealSanity}) and it is no Savior, whose mood is reset every tick.
     * Everyone else is hit through the realm's virtual health instead.
     * {@code target} 是否有可被削减的心情值：其有效情绪为真实（计入词条，激活冤魂永远不是；见 {@code AbyssSuppression.hasRealSanity}），
     * 且不是救世主（其心情值每刻重置）。其他人改由里世界的虚拟血量承受。
     */
    public static boolean hasRealMood(@Nullable ServerPlayerEntity target) {
        if (target == null || !AbyssSuppression.hasRealSanity(target)) {
            return false;
        }
        return !SaviorRules.isSavior(GameWorldComponent.KEY.get(target.getWorld()).getRole(target));
    }

    /** The target's raw Wathe mood (1 = 100 SAN). / 目标的原始 Wathe 心情值（1 = 100 SAN）。 */
    public static float mood(ServerPlayerEntity target) {
        return PlayerMoodComponent.KEY.get(target).getMood();
    }

    /**
     * Lowers {@code target}'s mood by {@code sanPoints x 1.3 (x 1.25 when inRealm) / 100}, floored at 0, and returns
     * the SAN really removed (0 or more). Removes nothing, and returns 0, from a target without real mood
     * ({@link #hasRealMood}), one whose mood is already 0 or less, or for a request that is not positive. It does not
     * ask who may be targeted ({@link SackGhostTargets}) and does not touch the source: the caller adds the answer to
     * the source's fear. {@code source} is who drains (kept for attribution by the streams; may be the target's own
     * holder of an art).
     * 把 {@code target} 的心情值降低 {@code sanPoints x 1.3（inRealm 时再 x 1.25）/ 100}，下限 0，并返回实际削掉的 SAN（不小于 0）。
     * 对没有真实心情值的目标（{@link #hasRealMood}）、心情值已不高于 0 的目标或非正的请求，不削减并返回 0。本方法不判断谁可以被作用
     * （见 {@link SackGhostTargets}），也不改动来源：由调用方把返回值计入来源的恐惧。{@code source} 是削减的发起者（留给各部分做归属）。
     */
    public static float drain(ServerPlayerEntity source, ServerPlayerEntity target, float sanPoints, boolean inRealm) {
        if (!(sanPoints > 0.0F) || !Float.isFinite(sanPoints) || !hasRealMood(target)) {
            return 0.0F;
        }
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(target);
        float before = mood.getMood();
        if (!Float.isFinite(before) || before <= 0.0F) {
            return 0.0F;
        }
        mood.setMood(SackGhostRules.moodAfterDrain(before, sanPoints, inRealm));
        return SackGhostRules.actualSanLoss(before, mood.getMood());
    }
}
