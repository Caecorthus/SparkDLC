package dev.caecorthus.sparkdlc.client.item.noose;

import dev.caecorthus.sparkdlc.item.noose.NooseRules;

/**
 * Pure client numbers and decisions of the Noose's presentation: who sees nooses with instinct, how the strangle
 * progress maps to the victim's screen effect and its HUD fallback, how the client fills the gaps between synced
 * clock values, and the rescue bar. No Minecraft state is read here. Gameplay numbers stay in {@link NooseRules}.
 * 套绳表现层的纯客户端数值与判定：谁能用本能看到套绳、勒杀进度如何映射到受害者的画面效果及其 HUD 回退、客户端如何补齐
 * 同步计时之间的空档，以及解救进度条。这里不读取任何 Minecraft 状态。玩法数值仍在 {@link NooseRules}。
 */
public final class NooseClientRules {
    /** Unsharp-mask strength at the end of the strangle. / 勒杀结束时的反锐化强度。 */
    public static final float MAX_SHARPEN = 2.5F;
    /** Saturation left at the end of the strangle (near-full grey). / 勒杀结束时剩余的饱和度（接近全灰）。 */
    public static final float END_SATURATION = 0.04F;
    /** Below this progress the effect is off and its processor released. / 低于此进度时效果关闭并释放处理器。 */
    public static final float MIN_VISIBLE_PROGRESS = 0.005F;
    /**
     * Largest change of the drawn progress per client tick while hanging. The synced clock moves 1/300 per tick, so
     * this only matters when the client joins mid-hang or a late sync jumps.
     * 吊着期间绘制进度每个客户端 tick 的最大变化。同步计时每 tick 只走 1/300，因此只有中途加入或同步滞后跳变时才起作用。
     */
    public static final float MAX_RISE_PER_TICK = 0.05F;
    /** Fade-out per client tick after the victim is let down. / 受害者被放下后每个客户端 tick 的淡出量。 */
    public static final float FALL_PER_TICK = 0.08F;
    /** Grey tint alpha of the HUD fallback at full progress. / 满进度时 HUD 回退灰色叠层的不透明度。 */
    public static final float FALLBACK_MAX_TINT_ALPHA = 0.55F;
    /** Vignette strength of the HUD fallback at full progress. / 满进度时 HUD 回退暗角的强度。 */
    public static final float FALLBACK_MAX_VIGNETTE = 0.9F;
    /** RGB of the HUD fallback tint. / HUD 回退叠层的 RGB。 */
    public static final int FALLBACK_TINT_RGB = 0x7A7A7A;
    /**
     * The hanged head is drawn drooping this far forward (degrees), facing the way the body faces, whatever the victim
     * looks at: the loop is drawn in the head's frame, so it must know where the head is.
     * 被吊者的头部绘制为前倾这么多度（角度），朝向与身体一致，与受害者实际看向何处无关：绳圈按头部坐标系绘制，因此必须知道头在哪里。
     */
    public static final float HANGED_HEAD_PITCH = 20.0F;
    /**
     * A strangled corpse left hanging (owner 2026-12-05: "看得出来已经死了") lolls further forward than a living
     * victim, and the loop follows it the same way.
     * 被勒死后仍挂着的尸体（所有者 2026-12-05：「看得出来已经死了」）头部比活着的受害者垂得更低，绳圈同样随之倾斜。
     */
    public static final float CORPSE_HEAD_PITCH = 38.0F;
    /** Largest slow twist of a hanging corpse around the rope (degrees). / 吊着的尸体绕绳缓慢转动的最大角度（度）。 */
    public static final float CORPSE_TWIST_DEGREES = 12.0F;
    /** Phase speed of that twist, radians per tick (about 9 s a swing). / 该转动的相位速度，弧度每 tick（一个来回约 9 秒）。 */
    public static final float CORPSE_TWIST_RATE = 0.035F;
    public static final int RESCUE_SEGMENTS = 10;

    private NooseClientRules() {
    }

    /**
     * Whether the local viewer sees nooses through walls with the instinct key: spectators with spectator
     * information, and living players of the effective killer faction (Impostor counts, Conscience does not).
     * 本地观察者能否按本能键透视套绳：可见旁观信息的旁观者，以及存活的有效杀手阵营玩家（内鬼算，善良不算）。
     */
    public static boolean instinctSeesNoose(boolean spectatorInformation, boolean playingAndAlive,
                                            boolean effectiveKiller) {
        return spectatorInformation || (playingAndAlive && effectiveKiller);
    }

    /** Head droop of whoever hangs: a corpse lolls further. / 被吊者的头部前倾角：尸体垂得更低。 */
    public static float headPitch(boolean corpse) {
        return corpse ? CORPSE_HEAD_PITCH : HANGED_HEAD_PITCH;
    }

    /**
     * Yaw added to a hanging corpse's body at {@code ticks} (the noose's age plus the partial tick): a slow twist on the
     * rope, phased by {@code seed} (the noose's id) so neighbouring corpses do not turn in step. The corpse's renderer
     * and the noose's loop both add it, so the loop stays on the neck.
     * 在 {@code ticks}（套绳年龄加上不足一刻的部分）时给吊着的尸体身体增加的偏航：在绳上缓慢扭转，相位由 {@code seed}（套绳 id）
     * 错开，使相邻的尸体不会同步转动。尸体的渲染器与套绳的绳圈都加上它，因此绳圈始终套在脖子上。
     */
    public static float corpseTwist(double ticks, int seed) {
        return CORPSE_TWIST_DEGREES * (float) Math.sin(ticks * CORPSE_TWIST_RATE + seed);
    }

    /** Unsharp amount for a progress in [0, 1]. / 进度 [0, 1] 对应的反锐化强度。 */
    public static float sharpenAmount(float progress) {
        return MAX_SHARPEN * clamp01(progress);
    }

    /** Saturation for a progress in [0, 1]: 1 = colour, 0 = grey. / 进度对应的饱和度：1 为全彩，0 为全灰。 */
    public static float saturation(float progress) {
        return 1.0F - (1.0F - END_SATURATION) * clamp01(progress);
    }

    /** ARGB of the HUD fallback tint for a progress. / 进度对应的 HUD 回退叠层 ARGB。 */
    public static int fallbackTint(float progress) {
        int alpha = Math.round(FALLBACK_MAX_TINT_ALPHA * clamp01(progress) * 255.0F);
        return (alpha << 24) | FALLBACK_TINT_RGB;
    }

    /** Vignette strength of the HUD fallback for a progress. / 进度对应的 HUD 回退暗角强度。 */
    public static float fallbackVignette(float progress) {
        return FALLBACK_MAX_VIGNETTE * clamp01(progress);
    }

    /**
     * One tick of the drawn progress toward {@code target}: rises by at most {@link #MAX_RISE_PER_TICK}, falls by at
     * most {@code maxFall}.
     * 绘制进度向 {@code target} 推进一个 tick：最多上升 {@link #MAX_RISE_PER_TICK}，最多下降 {@code maxFall}。
     */
    public static float step(float current, float target, float maxFall) {
        if (target > current) {
            return Math.min(target, current + MAX_RISE_PER_TICK);
        }
        return Math.max(target, current - maxFall);
    }

    /**
     * The client's running copy of a server clock that advances one per tick while {@code running}: a newly synced
     * value is taken as is, otherwise the copy advances by one up to {@code max}. This keeps the effect and the
     * seconds smooth whatever the entity's tracking interval is.
     * 客户端对服务端计时的运行副本，该计时在 {@code running} 时每 tick 加一：收到新的同步值就直接采用，否则副本加一，最多到
     * {@code max}。这样无论实体的追踪间隔是多少，效果与秒数都保持平滑。
     */
    public static int predictTicks(int previousPrediction, int synced, boolean syncChanged, boolean running, int max) {
        if (syncChanged) {
            return synced;
        }
        return running ? Math.min(max, previousPrediction + 1) : previousPrediction;
    }

    /** Filled boxes of the rescue bar, rounded up like the Hunter trap dismantle bar. / 解救进度条的实心格数（向上取整）。 */
    public static int rescueSegments(int rescueTicks) {
        int ticks = Math.max(0, Math.min(NooseRules.RESCUE_TICKS, rescueTicks));
        return Math.min(RESCUE_SEGMENTS, (ticks * RESCUE_SEGMENTS + NooseRules.RESCUE_TICKS - 1) / NooseRules.RESCUE_TICKS);
    }


    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
