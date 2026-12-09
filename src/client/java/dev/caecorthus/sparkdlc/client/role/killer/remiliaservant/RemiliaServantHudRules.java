/*
 * Derived from StarRailExpress CommonClientHudRenderer (the servant line) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.util.TickTime;

/**
 * Pure presentation rules of the two owner-only lines of Remilia's Servant, both counted from a world tick synced only
 * to their owner ({@code RemiliaServantComponent}):
 * <ul>
 *   <li>the living servant's "N s left to live", bottom right in the Fiend Dash line's layout (the Cat Necromancer
 *   precedent; StarRailExpress drew it there too);</li>
 *   <li>the killed player's "in N s you can become a servant", centred above the action bar where the dead Refugee's
 *   countdown is (that precedent; the two never meet, a queued Refugee is not converted). It says "can": at the end
 *   of the wait the dead player is asked, and may refuse.</li>
 * </ul>
 * Text only and only the local player's own state. Role-owned presentation; never the witch skill panel.
 * 大小姐的仆从两条仅本人可见的行的纯展示规则，都从只同步给本人的世界刻（{@code RemiliaServantComponent}）倒数：
 * <ul>
 *   <li>存活仆从的“还能活 N 秒”，在右下角，沿用魔人疾驰行的布局（猫娘召唤师先例；StarRailExpress 也画在那里）；</li>
 *   <li>被杀玩家的“N 秒后可以变成仆从”，居中显示在动作栏上方、死去难民倒计时所在的位置（以它为先例；两者不会同时出现，排队中的难民
 *   不会被转换）。写的是“可以”：等待结束时死者会被询问，可以拒绝。</li>
 * </ul>
 * 只有文字，且只读本地玩家自己的状态。属于职业自有展示，从不使用魔女技能面板。
 */
public final class RemiliaServantHudRules {
    public static final String LIFETIME_KEY = "hud.sparkdlc.remilia_blood_servant.lifetime";
    public static final String RISE_KEY = "hud.sparkdlc.remilia_blood_servant.rise";
    /** The dead Refugee countdown's red: both lines count down to something final. / 死去难民倒计时的红色：两行都在倒数一件无法回头的事。 */
    public static final int COLOR = 0xFFFF5555;
    /**
     * The rise line's baseline from the bottom, the dead Refugee countdown's: above Wathe's action bar and its second
     * line. / 站起行距底部的位置，与死去难民倒计时相同：位于 Wathe 动作栏及其第二行之上。
     */
    public static final int RISE_Y_FROM_BOTTOM = 98;

    private RemiliaServantHudRules() {
    }

    /**
     * The lifetime line: only on the servant's own client while it is playing and alive with a running timer, in an
     * ACTIVE round once Wathe's round-start fade is over, with Wathe's train HUD shown and F1 off, and never while a
     * Taotie has swallowed it.
     * 存活行：仅在仆从自己的客户端上、其参与且存活并且计时在走、回合为 ACTIVE 且 Wathe 开局淡入结束、Wathe 列车 HUD 显示且未按
     * F1 时绘制；被饕餮吞下时从不绘制。
     */
    public static boolean showsLifetime(boolean hudHidden, boolean gameActive, int fade, boolean trainHudActive,
                                        boolean servant, boolean playingAndAlive, boolean swallowed,
                                        int lifetimeTicks) {
        return !hudHidden && gameActive && fade <= 0 && trainHudActive && servant && playingAndAlive && !swallowed
                && lifetimeTicks > 0;
    }

    /**
     * The rise line: only for a player who is waiting to rise and is not alive in the round, in an ACTIVE round with
     * F1 off, while the wait still runs. Once it is over the server asks, and the line is gone.
     * 站起行：仅对正在等待站起、且在对局中并非存活的玩家，在 ACTIVE 回合且未按 F1、等待仍在进行时绘制。等待结束后由服务端询问，
     * 该行随即消失。
     */
    public static boolean showsRise(boolean hudHidden, boolean gameActive, boolean awaitingRise,
                                    boolean playingAndAlive, long ticksUntilRise) {
        return !hudHidden && gameActive && awaitingRise && !playingAndAlive && ticksUntilRise > 0L;
    }

    /** Whole seconds, rounded up. / 向上取整的整秒数。 */
    public static int seconds(long ticks) {
        return (int) Math.min(Integer.MAX_VALUE, TickTime.ceilSeconds(ticks));
    }

    /** Left x of the right-aligned lifetime line. / 右对齐的存活行的左侧 x。 */
    public static int lifetimeX(int scaledWidth, int textWidth) {
        return FiendDashHudRules.rowX(scaledWidth, textWidth);
    }

    /**
     * Top y of the lifetime line, with the shared corner layout (see {@link FiendDashHudRules#rowY}).
     * 存活行的顶部 y，使用共享的角落布局（见 {@link FiendDashHudRules#rowY}）。
     */
    public static int lifetimeY(int scaledWidth, int scaledHeight, int measuredWidth, int fontHeight,
                                boolean sharedLineOccupied) {
        return FiendDashHudRules.rowY(scaledWidth, scaledHeight, measuredWidth, fontHeight, sharedLineOccupied);
    }

    /**
     * The seconds the lifetime line is measured with, so it does not jitter as digits change (180 s has three).
     * 测量存活行宽度所用的秒数，避免数字变化时抖动（180 秒有三位）。
     */
    public static int measuredSeconds(int seconds) {
        return Math.max(seconds, 199);
    }

    /** Left x of the centred rise line. / 居中的站起行的左侧 x。 */
    public static int riseX(int scaledWidth, int textWidth) {
        return scaledWidth / 2 - textWidth / 2;
    }

    /** Top y of the rise line. / 站起行的顶部 y。 */
    public static int riseY(int scaledHeight) {
        return scaledHeight - RISE_Y_FROM_BOTTOM;
    }
}
