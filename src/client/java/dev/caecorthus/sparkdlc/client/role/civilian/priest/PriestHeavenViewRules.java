/*
 * Derived from StarRailExpress PriestHeavenClient, PriestHeavenManager, ImmersiveFilterShader and BroadcasterHud at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.priest;

import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenPhase;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenService;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenStateS2CPacket;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestRules;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

/**
 * Every pure decision and number of the Priest's client half (StarRailExpress {@code PriestHeavenClient}): the
 * overhead camera's blend, the day-time fast-forward, the clock face's speed, the flash, the big time of the last
 * 15 s, the screen filter's strength, the cue sounds, the broadcast banner, who may open the chant screen. No client
 * class is touched, so the game tests read it on the test server ({@code PriestClientGameTest}).
 * 神父客户端部分的全部纯判定与数值（StarRailExpress {@code PriestHeavenClient}）：俯视镜头的过渡、昼夜快进、钟面转速、闪光、最后 15 秒
 * 的大号时间、画面滤镜强度、提示音、播报横幅，以及谁可以打开咏诵界面。不触及任何客户端类，因此游戏测试可在测试服务端读取它
 * （{@code PriestClientGameTest}）。
 */
public final class PriestHeavenViewRules {
    /** The camera reaches the overhead point this many ticks into the acceleration. / 加速开始后镜头经过这么多 tick 到达俯视点。 */
    public static final float OVERHEAD_BLEND_TICKS = 40.0F;
    /** The overhead point, in blocks above the focused entity's feet. / 俯视点：焦点实体脚底上方的格数。 */
    public static final float OVERHEAD_HEIGHT = 16.0F;
    /**
     * From this blend on the camera is clear of the focused entity's head (0.6 blocks above the eyes of a standing
     * player), so that entity is drawn like in third person. / 过渡达到此值后镜头已离开焦点实体的头部（站立玩家眼睛上方 0.6 格），
     * 此后像第三人称一样绘制该实体。
     */
    public static final float FOCUS_MODEL_BLEND = 0.04F;
    /** The chant screen opens this many ticks after the transform cue (StarRailExpress). / 转变提示后经过这么多 tick 打开咏诵界面。 */
    public static final int CHANT_SCREEN_OPEN_DELAY_TICKS = 10;
    /** A local acceleration clock this far ahead of the server's is pulled back. / 本地加速时钟领先服务端这么多时被拉回。 */
    public static final float ACCEL_RESYNC_TICKS = 5.0F;
    /** A shown round clock this far from the packet's snaps to it. / 显示的对局时钟与数据包相差这么多时直接对齐。 */
    public static final int VISUAL_TIME_SNAP_TICKS = 40;
    public static final int CLOCK_COLOR = 0xFFF4E4A6;
    private static final int FLASH_RGB = 0xF4E4A6;

    /** {@code SKY_OFFSETS[n]}: day-time ticks added after {@code n} ticks of acceleration. / 加速 n tick 后累计增加的昼夜 tick。 */
    private static final long[] SKY_OFFSETS = new long[PriestRules.ACCEL_TICKS + 1];

    static {
        for (int tick = 1; tick <= PriestRules.ACCEL_TICKS; tick++) {
            SKY_OFFSETS[tick] = SKY_OFFSETS[tick - 1] + dayExtra(tick);
        }
    }

    private PriestHeavenViewRules() {
    }

    // ---- Progress / 进度 ----

    /** 0..1 through the acceleration. / 加速进度 0..1。 */
    public static float accelProgress(float accelElapsed) {
        return Math.clamp(accelElapsed / PriestRules.ACCEL_TICKS, 0.0F, 1.0F);
    }

    /** ACCELERATING in its last 15 s. / 处于加速阶段的最后 15 秒。 */
    public static boolean inLastSeconds(PriestHeavenPhase phase, float accelElapsed) {
        return phase == PriestHeavenPhase.ACCELERATING
                && accelElapsed >= PriestRules.ACCEL_TICKS - PriestRules.LAST_DRAMATIC_TICKS;
    }

    /**
     * The client's own acceleration clock after a state packet: it counts by itself between packets (they come every
     * second tick at first), takes the packet's value when that is ahead, and is pulled back only when it ran more
     * than {@link #ACCEL_RESYNC_TICKS} ahead. So the camera, the sky and the clock face never step backwards on a
     * late packet.
     * 收到状态包后客户端自己的加速时钟：数据包之间自行计数（起初每 2 tick 才有一个包），数据包的值更靠前时采用它，只有领先超过
     * {@link #ACCEL_RESYNC_TICKS} 时才被拉回。因此数据包迟到时镜头、天空与钟面都不会倒退。
     */
    public static float accelAfterPacket(float local, int packet) {
        float bounded = Math.clamp(packet, 0, PriestRules.ACCEL_TICKS);
        return bounded >= local || local - bounded > ACCEL_RESYNC_TICKS ? bounded : local;
    }

    // ---- Camera / 镜头 ----

    /**
     * The overhead blend 0..1: smoothstep over the first {@link #OVERHEAD_BLEND_TICKS} of the acceleration, 1 in the
     * finale, 0 outside the two phases. / 俯视过渡 0..1：加速最初 {@link #OVERHEAD_BLEND_TICKS} 内的 smoothstep，终章为 1，其他
     * 阶段为 0。
     */
    public static float overheadBlend(PriestHeavenPhase phase, float accelElapsed) {
        if (!phase.cinematic()) {
            return 0.0F;
        }
        float elapsed = phase == PriestHeavenPhase.FINALE ? OVERHEAD_BLEND_TICKS : accelElapsed;
        float t = Math.clamp(elapsed / OVERHEAD_BLEND_TICKS, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** One camera coordinate between the locked eye and the overhead point. / 锁定的眼睛与俯视点之间的一个镜头坐标。 */
    public static double overheadCoordinate(double eye, double above, float blend) {
        return eye + (above - eye) * blend;
    }

    /** The pitch between the locked look and straight down. / 锁定视线与垂直向下之间的俯仰。 */
    public static float overheadPitch(float lockedPitch, float blend) {
        return lockedPitch + (90.0F - lockedPitch) * blend;
    }

    /** Whether the focused entity is drawn (the camera has left its head). / 是否绘制焦点实体（镜头已离开其头部）。 */
    public static boolean drawsFocusedEntity(float blend) {
        return blend >= FOCUS_MODEL_BLEND;
    }

    // ---- Sky / 天空 ----

    /**
     * Day-time ticks StarRailExpress's server adds on the acceleration tick {@code accelElapsed}:
     * {@code 80 + eased · 2800}, eased = 1 − (1 − p)³. / StarRailExpress 服务端在加速的第 accelElapsed tick 增加的昼夜 tick。
     */
    public static long dayExtra(int accelElapsed) {
        float progress = Math.min(1.0F, accelElapsed / (float) PriestRules.ACCEL_TICKS);
        float eased = 1.0F - (1.0F - progress) * (1.0F - progress) * (1.0F - progress);
        return 80L + (long) (eased * 2800L);
    }

    /**
     * The day-time offset this client draws {@code accelElapsed} ticks into the acceleration: the sum of
     * {@link #dayExtra} so far, linear between two ticks; it stays at its last value from the end of the acceleration
     * on (the finale holds that sky). Never negative, never decreasing.
     * 加速进行了 accelElapsed tick 时本客户端绘制的昼夜偏移：到目前为止 {@link #dayExtra} 之和，两 tick 之间线性插值；加速结束后保持
     * 最后的值（终章保持那片天空）。从不为负，从不减小。
     */
    public static long skyOffset(float accelElapsed) {
        float bounded = Math.clamp(accelElapsed, 0.0F, (float) PriestRules.ACCEL_TICKS);
        int whole = (int) bounded;
        if (whole >= PriestRules.ACCEL_TICKS) {
            return SKY_OFFSETS[PriestRules.ACCEL_TICKS];
        }
        long from = SKY_OFFSETS[whole];
        long to = SKY_OFFSETS[whole + 1];
        return from + (long) ((to - from) * (double) (bounded - whole));
    }

    /** The sky offset of a phase: 0 before the acceleration. / 某阶段的天空偏移：加速之前为 0。 */
    public static long skyOffset(PriestHeavenPhase phase, float accelElapsed) {
        return switch (phase) {
            case ACCELERATING -> skyOffset(accelElapsed);
            case FINALE -> skyOffset(PriestRules.ACCEL_TICKS);
            default -> 0L;
        };
    }

    // ---- HUD ----

    /** {@code mm:ss} of a round clock in ticks. / 以 tick 计的对局时钟的 mm:ss。 */
    public static String formatTime(int ticks) {
        int seconds = Math.max(0, ticks / 20);
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    /** Whole seconds of chanting left. / 咏诵剩余的整秒数。 */
    public static int chantSeconds(int chantRemain) {
        return Math.max(0, chantRemain / 20);
    }

    /** Degrees the clock face turns per tick; it stands still in the finale. / 钟面每 tick 转过的角度；终章时静止。 */
    public static float clockDegreesPerTick(PriestHeavenPhase phase, float accelElapsed) {
        if (phase != PriestHeavenPhase.ACCELERATING) {
            return 0.0F;
        }
        return 3.2F + accelProgress(accelElapsed) * 9.5F + (inLastSeconds(phase, accelElapsed) ? 6.0F : 0.0F);
    }

    /** ARGB of the golden flash over the screen; 0 outside the two phases. / 全屏金色闪光的 ARGB；两个阶段之外为 0。 */
    public static int flashColor(PriestHeavenPhase phase, float accelElapsed) {
        int alpha;
        if (phase == PriestHeavenPhase.FINALE) {
            alpha = 0x55;
        } else if (phase != PriestHeavenPhase.ACCELERATING) {
            return 0;
        } else if (inLastSeconds(phase, accelElapsed)) {
            alpha = 0x30 + (int) (accelProgress(accelElapsed) * 0x20);
        } else {
            alpha = 0x10 + (int) (accelProgress(accelElapsed) * 0x18);
        }
        return alpha << 24 | FLASH_RGB;
    }

    /** 0..1 through the last 15 s of the acceleration. / 加速最后 15 秒内的进度 0..1。 */
    public static float dramaticIntensity(float accelElapsed) {
        float remain = (PriestRules.ACCEL_TICKS - accelElapsed) / PriestRules.LAST_DRAMATIC_TICKS;
        return 1.0F - Math.clamp(remain, 0.0F, 1.0F);
    }

    /** Scale of the big time: 2.6 growing to 8.8. / 大号时间的缩放：从 2.6 增长到 8.8。 */
    public static float dramaticScale(float intensity) {
        return 2.6F + intensity * 6.2F;
    }

    /** Horizontal jitter of the big time, in GUI pixels. / 大号时间的水平抖动（GUI 像素）。 */
    public static int dramaticJitterX(float clockAngle, float intensity) {
        return (int) ((Math.sin(clockAngle * 0.08) + Math.sin(clockAngle * 0.03)) * (2.0 + intensity * 6.0));
    }

    /** Vertical jitter of the big time, in GUI pixels. / 大号时间的垂直抖动（GUI 像素）。 */
    public static int dramaticJitterY(float clockAngle, float intensity) {
        return (int) (Math.cos(clockAngle * 0.05) * (1.5 + intensity * 4.0));
    }

    // ---- Screen filter / 画面滤镜 ----

    /** The strength the screen filter eases towards. / 画面滤镜缓动的目标强度。 */
    public static float filterTarget(PriestHeavenPhase phase, float accelElapsed) {
        return switch (phase) {
            case TRANSFORMED -> 0.16F;
            case CHANTING -> 0.28F;
            case ACCELERATING -> 0.72F + 0.18F * accelProgress(accelElapsed);
            case FINALE -> 0.88F;
            default -> 0.0F;
        };
    }

    /**
     * The filter's strength after one more tick. StarRailExpress eased per frame (0.14 of the distance while a
     * sequence runs, 0.12 after it); here it is per tick, with the share three such frames cover (60 frames a second).
     * 再过一 tick 后的滤镜强度。StarRailExpress 按帧缓动（流程进行时每帧靠近 0.14，结束后 0.12）；这里按 tick 缓动，取三帧所覆盖的比例
     * （每秒 60 帧）。
     */
    public static float nextFilterStrength(float strength, float target, boolean running) {
        float perFrame = running ? 0.14F : 0.12F;
        float perTick = 1.0F - (1.0F - perFrame) * (1.0F - perFrame) * (1.0F - perFrame);
        float next = strength + (target - strength) * perTick;
        return target == 0.0F && next < 0.01F ? 0.0F : Math.clamp(next, 0.0F, 1.0F);
    }

    /** What the filter's clock gains per tick (StarRailExpress: 0.03 + 0.05·strength per frame). / 滤镜时钟每 tick 的增量。 */
    public static float filterTimeStep(float strength) {
        return 3.0F * (0.03F + strength * 0.05F);
    }

    // ---- Sounds / 声音 ----

    /**
     * The vanilla sound of a cue; null for none and for unknown cues. Played without a position ({@code
     * PriestHeavenClient#playCue}): the overhead camera hangs {@link #OVERHEAD_HEIGHT} blocks above the player, the
     * whole range of a sound at the player's feet.
     * 某个提示对应的原版声音；无提示或未知提示为 null。播放时不带位置（{@code PriestHeavenClient#playCue}）：俯视镜头悬在玩家上方
     * {@link #OVERHEAD_HEIGHT} 格处，正好是玩家脚下一个声音的全部可听范围。
     */
    public static @Nullable SoundEvent cueSound(int cue) {
        if (cue >= 0 && cue <= PriestHeavenStateS2CPacket.CUE_LAST_LINE) {
            return SoundEvents.BLOCK_END_PORTAL_FRAME_FILL;
        }
        return switch (cue) {
            case PriestHeavenStateS2CPacket.CUE_CHANTING -> SoundEvents.BLOCK_BEACON_ACTIVATE;
            case PriestHeavenStateS2CPacket.CUE_TRANSFORM, PriestHeavenStateS2CPacket.CUE_ENDING ->
                    SoundEvents.BLOCK_END_PORTAL_SPAWN;
            case PriestHeavenStateS2CPacket.CUE_ACCEL -> SoundEvents.ENTITY_ENDER_DRAGON_GROWL;
            case PriestHeavenStateS2CPacket.CUE_FINALE -> SoundEvents.ENTITY_WITHER_SPAWN;
            default -> null;
        };
    }

    /** The pitch of a cue's sound: each typed line a little higher. / 提示音的音高：每打出一句略高一点。 */
    public static float cuePitch(int cue) {
        if (cue >= 0 && cue <= PriestHeavenStateS2CPacket.CUE_LAST_LINE) {
            return 0.82F + cue * 0.03F;
        }
        return switch (cue) {
            case PriestHeavenStateS2CPacket.CUE_ACCEL -> 0.7F;
            case PriestHeavenStateS2CPacket.CUE_FINALE -> 0.8F;
            case PriestHeavenStateS2CPacket.CUE_ENDING -> 0.55F;
            default -> 1.0F;
        };
    }

    // ---- Broadcast banner / 播报横幅 ----

    /**
     * How long a broadcast stays, in ticks: StarRailExpress's default ({@code broadcasterMessageDuration}, 10 s).
     * 播报停留的 tick 数：StarRailExpress 的默认值（{@code broadcasterMessageDuration}，10 秒）。
     */
    public static final int BROADCAST_TICKS = 200;
    /** The banner's first text line, in GUI pixels from the top (StarRailExpress). / 横幅首行文字距屏幕顶部的 GUI 像素。 */
    public static final int BROADCAST_TOP = 20;
    /**
     * The same, while the sequence's own top line is drawn (the chanting countdown at 18, the round clock at 16): the
     * banner's box starts below that line instead of covering it.
     * 流程自己的顶部文字（18 处的咏诵倒计时、16 处的对局时钟）显示期间的取值：横幅的底框从那行文字下方开始，而不是盖住它。
     */
    public static final int BROADCAST_TOP_BELOW_LINE = 34;
    /** The banner wraps at this share of the screen's width. / 横幅在屏幕宽度的这一比例处换行。 */
    public static final float BROADCAST_WIDTH_SHARE = 0.6F;
    public static final int BROADCAST_PADDING = 4;
    public static final int BROADCAST_LINE_GAP = 2;
    public static final int BROADCAST_BACKGROUND = 0x80000000;

    /**
     * The broadcast line a cue brings, or null: the conversion and the start of the acceleration, the two moments
     * StarRailExpress broadcasts. / 某个提示带来的播报文字键；没有则为 null：转变与加速开始，即 StarRailExpress 播报的两个时刻。
     */
    public static @Nullable String broadcastKey(int cue) {
        return switch (cue) {
            case PriestHeavenStateS2CPacket.CUE_TRANSFORM -> PriestHeavenService.TRANSFORM_BROADCAST_KEY;
            case PriestHeavenStateS2CPacket.CUE_ACCEL -> PriestHeavenService.ACCEL_BROADCAST_KEY;
            default -> null;
        };
    }

    /** The colour of a cue's broadcast line (StarRailExpress); it is bold as well. / 某个提示的播报文字颜色；同时加粗。 */
    public static Formatting broadcastColor(int cue) {
        return cue == PriestHeavenStateS2CPacket.CUE_ACCEL ? Formatting.LIGHT_PURPLE : Formatting.GOLD;
    }

    /** Where the banner's first text line is drawn in this phase. / 该阶段横幅首行文字的绘制位置。 */
    public static int broadcastTop(PriestHeavenPhase phase, boolean lastSeconds) {
        boolean topLine = phase == PriestHeavenPhase.CHANTING
                || phase == PriestHeavenPhase.ACCELERATING && !lastSeconds;
        return topLine ? BROADCAST_TOP_BELOW_LINE : BROADCAST_TOP;
    }

    // ---- Chant screen / 咏诵界面 ----

    /**
     * Who may have the chant screen open: the living Priest itself ({@code PriestMobility.isMobile} of the local
     * player) while the lines are being typed. The server checks every line again.
     * 谁可以打开咏诵界面：正在逐句打台词期间的存活神父本人（本地玩家的 {@code PriestMobility.isMobile}）。每一句都由服务端重新校验。
     */
    public static boolean opensChantScreen(boolean localMobilePriest, PriestHeavenPhase phase) {
        return localMobilePriest && phase == PriestHeavenPhase.TRANSFORMED;
    }

    /** The line shown for a typed-line count. / 已打出的句数对应显示的那一句。 */
    public static int shownLine(int lyricIndex, int count) {
        return Math.clamp(lyricIndex, 0, count - 1);
    }
}
