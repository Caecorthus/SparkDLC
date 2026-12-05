package dev.caecorthus.sparkdlc.client.item.m1903a4;

import dev.caecorthus.sparkdlc.client.scope.ScopeVariableZoom;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Rules;
import net.minecraft.util.Util;

/**
 * The local M1903A4 scope magnification (owner 2026-12-05): continuous 1x-4x on the shared {@link ScopeVariableZoom}.
 * While scoped the wheel moves the target ({@link M1903A4Rules#ZOOM_NOTCHES_END_TO_END} notches end to end) and the
 * shown value eases toward it. The scope reopens at the last magnification used: the value outlives scope releases,
 * death and respawn, and is reset to {@link M1903A4Rules#ZOOM_ROUND_START_MAGNIFICATION} (2.5x, the power of the real
 * rifle's fixed M73B1 telescope) only when a Wathe round begins ({@link M1903A4InputRules#beginsRound}) and when the
 * connection changes, so the first raise of every round opens at 2.5x. There is no Shift jump (that is the AXMC's).
 * Client-only and never sent: the server does not care how far the player zooms. Client thread only.
 * 本地 M1903A4 瞄准镜倍率（所有者 2026-12-05）：基于共享 {@link ScopeVariableZoom} 的 1-4 倍连续倍率。开镜时滚轮移动目标
 * （从一端到另一端 {@link M1903A4Rules#ZOOM_NOTCHES_END_TO_END} 格），显示值向其缓动。瞄准镜以上次使用的倍率重新打开：该值
 * 跨越松开举镜、死亡与重生保留，只在 Wathe 对局开始时（{@link M1903A4InputRules#beginsRound}）与连接变化时重置为
 * {@link M1903A4Rules#ZOOM_ROUND_START_MAGNIFICATION}（2.5 倍，即现实中该步枪固定倍率 M73B1 瞄准镜的倍率），因此每局第一次
 * 举镜为 2.5 倍。没有 Shift 跳转（那是 AXMC 的）。仅客户端，从不发送：服务端不关心玩家放大多少。仅客户端线程。
 */
public final class M1903A4ZoomState {
    private static final ScopeVariableZoom ZOOM = new ScopeVariableZoom(M1903A4Rules.ZOOM_MIN_MAGNIFICATION,
            M1903A4Rules.ZOOM_MAX_MAGNIFICATION, M1903A4Rules.ZOOM_NOTCHES_END_TO_END,
            M1903A4Rules.ZOOM_ROUND_START_MAGNIFICATION);
    /** Last observed: no Wathe round in progress (or no world yet). / 上次观察到：没有进行中的对局（或尚无世界）。 */
    private static boolean roundIdle = true;

    private M1903A4ZoomState() {
    }

    /** The shown (eased) magnification now. / 当前显示（缓动后）的倍率。 */
    public static double magnification() {
        return ZOOM.shown(Util.getMeasuringTimeNano());
    }

    /** The magnification the player chose; the shown one eases toward it. / 玩家选定的倍率，显示值向其缓动。 */
    public static double targetMagnification() {
        return ZOOM.target();
    }

    /** FOV multiplier of the shown magnification: 1 at 1x, 0.25 at 4x. / 显示倍率的视野倍率：1 倍为 1，4 倍为 0.25。 */
    public static float fovMultiplier() {
        return ScopeVariableZoom.fovMultiplier(magnification());
    }

    /** A wheel delta while scoped (positive = zoom in). / 开镜时的滚轮增量（正数为放大）。 */
    public static void scroll(double notches) {
        ZOOM.scroll(notches, Util.getMeasuringTimeNano());
    }

    /** Scoped out: an unfinished ease lands on the target. / 退出开镜：未完成的缓动直接落到目标。 */
    public static void settle() {
        ZOOM.settle();
    }

    /**
     * End of every client tick: a Wathe round that has just begun (or a first sight of one) resets the magnification
     * to 2.5x. / 每个客户端刻末尾：刚开始的 Wathe 对局（或第一次看到进行中的对局）把倍率重置为 2.5 倍。
     *
     * @param idle no Wathe round in progress (INACTIVE) or no world / 没有进行中的对局（INACTIVE）或没有世界
     */
    public static void observeRound(boolean idle) {
        if (M1903A4InputRules.beginsRound(roundIdle, idle)) {
            ZOOM.reset();
        }
        roundIdle = idle;
    }

    /** Disconnect, join or a non-SparkDLC server: the next raise starts at 2.5x. / 断线、加入或非 SparkDLC 服务器：下次举镜从 2.5 倍开始。 */
    public static void reset() {
        ZOOM.reset();
        roundIdle = true;
    }
}
