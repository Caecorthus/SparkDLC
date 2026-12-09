/*
 * Derived from StarRailExpress SackGhostEffects (limits, budgets, cull distances, durations, parameter layout, fades),
 * SackGhostEffigyRenderer (the split distance) and DreamClientHandler (the tremble wave) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffect;

/**
 * Every decision of the Sack Ghost's world effects that is not drawing, as pure functions (no Minecraft class, so the
 * game test {@code SackGhostFxRulesGameTest} reads them on a server): how many effects live and are drawn, how far
 * they are seen, how long each lasts, which parameter is whose entity id, what a new effect replaces and what a
 * cancel removes, the fades, and the numbers of the private screen feedback. "Detail" is the particle setting:
 * 2 = all, 1 = decreased, 0 = minimal; the setting only removes detail, never an effect's main shape.
 * 布袋鬼世界特效中所有与绘制无关的判定，均为纯函数（不含 Minecraft 类，因此游戏测试 {@code SackGhostFxRulesGameTest} 可在服务端
 * 读取）：同时存在与绘制的特效数量、可见距离、各自的持续时间、哪个参数是谁的实体 id、新特效替换什么、取消包移除什么、淡入淡出，
 * 以及私有屏幕反馈的数值。“细节”即粒子设置：2 = 全部，1 = 减少，0 = 最少；该设置只削减细节，绝不取消特效主体。
 */
public final class SackGhostFxRules {
    /** At most this many effects live at once; a new one evicts the oldest. / 同时存在的特效上限；新特效挤掉最旧的。 */
    public static final int MAX_EFFECTS = 48;
    /** An effect further than this from the camera when it arrives is dropped. / 到达时距镜头超过此距离的特效被丢弃。 */
    public static final double RECEIVE_RANGE = 64.0D;
    /** Beyond this distance an effect is drawn at minimal detail. / 超过此距离的特效按最少细节绘制。 */
    public static final double FULL_DETAIL_RANGE = 24.0D;
    /** An effect whose entity is unknown to this client for longer than this is dropped. / 实体在本客户端缺失超过此刻数则丢弃。 */
    public static final int ORPHAN_GRACE_TICKS = 10;
    /** The private claw marks and edge bands last this long. / 私有爪痕与边缘色带的持续刻数。 */
    public static final float FEEDBACK_TICKS = 12.0F;
    /** A hit that marks its victim is this much stronger on screen. / 造成标记的命中在屏幕上的强度倍率。 */
    public static final float MARKED_FEEDBACK = 1.15F;

    /** The effigy starts to split when a player is this close, / 有玩家进入此距离时草人开始裂开， */
    public static final float EFFIGY_SPLIT_START = 3.2F;
    /** and is fully open this much closer (at 1.4 blocks). / 再靠近这么多（1.4 格处）时完全裂开。 */
    public static final float EFFIGY_SPLIT_SPAN = 1.8F;
    /** The effigy and its lunge are not drawn beyond this. / 超过此距离不绘制草人及其扑击。 */
    public static final double EFFIGY_RENDER_RANGE = 48.0D;
    /** Below this the plain skin is drawn; above it the split one. / 低于此值绘制普通皮肤；高于此值绘制裂开的皮肤。 */
    public static final float EFFIGY_SPLIT_VISIBLE = 0.01F;
    /** The ghost shows in the gap from this split on. / 裂开达到此值后缝隙中出现厉鬼。 */
    public static final float EFFIGY_GHOST_VISIBLE = 0.05F;

    /**
     * The pressured view's sway, as a share of StarRailExpress's tremble: there the same two-frequency wave turns the
     * player's aim by up to about 4.1 and 2.4 degrees; here it only tilts the picture, so it is kept small.
     * 压迫状态下画面晃动相对 StarRailExpress“颤抖”的比例：那边同样的双频波形会把玩家的准星转动最多约 4.1° 与 2.4°；这里只倾斜画面，
     * 因此保持较小。
     */
    public static final float SHAKE_SCALE = 0.25F;
    /** The sway fades in and out by this much per tick. / 晃动每刻淡入淡出的幅度。 */
    public static final float SHAKE_RAMP = 0.1F;

    private SackGhostFxRules() {
    }

    // ---- Budget and distance / 预算与距离 ----

    /** How many effects one frame draws, newest first. / 每帧绘制的特效数量，最新的优先。 */
    public static int renderBudget(int detail) {
        return detail >= 2 ? MAX_EFFECTS : detail == 1 ? 24 : 12;
    }

    /**
     * How far from the camera an effect is still drawn. A realm hit and a Push are always seen from 48 blocks.
     * 特效在距镜头多远内仍会绘制。里世界命中与推走始终在 48 格内可见。
     */
    public static int cullRange(SackGhostEffect effect, int detail) {
        if (effect == SackGhostEffect.REALM_HIT || effect == SackGhostEffect.PUSH) {
            return 48;
        }
        return detail >= 2 ? 48 : detail == 1 ? 32 : 20;
    }

    /** The detail one effect is drawn with at a squared camera distance. / 给定与镜头距离平方时单个特效的绘制细节。 */
    public static int detailAt(int detail, double distanceSquared) {
        return distanceSquared > FULL_DETAIL_RANGE * FULL_DETAIL_RANGE ? 0 : Math.clamp(detail, 0, 2);
    }

    /** Segments of a ring. / 环的分段数。 */
    public static int ringSegments(int detail) {
        return detail >= 2 ? 48 : detail == 1 ? 32 : 20;
    }

    /** Whether an arriving effect is close enough to be kept. / 到达的特效是否足够近而被保留。 */
    public static boolean withinReceiveRange(double distanceSquared) {
        return distanceSquared <= RECEIVE_RANGE * RECEIVE_RANGE;
    }

    // ---- Lifetime / 寿命 ----

    /** The longest an effect of this kind lives, whatever the packet asks. / 该类特效的最长寿命，不论数据包要求多久。 */
    public static int maxDuration(SackGhostEffect effect) {
        return switch (effect) {
            case PARASITE -> 300;
            case ESCAPE -> 240;
            case ECHO_DEPART -> 160;
            case WAIL -> 100;
            case VEIL -> 60;
            case SEIZE -> 10;
            case REALM_HIT -> 20;
            default -> 25;
        };
    }

    /** The lifetime given to an effect that asked for {@code requested} ticks. / 请求 {@code requested} 刻的特效实际获得的寿命。 */
    public static int duration(SackGhostEffect effect, int requested) {
        return Math.min(requested, maxDuration(effect));
    }

    /** Whether an effect of this age is over. / 该年龄的特效是否已结束。 */
    public static boolean expired(int age, int duration) {
        return age >= duration;
    }

    /** Whether an effect whose entity this client does not know is dropped. / 实体在本客户端缺失的特效是否丢弃。 */
    public static boolean orphaned(int age, boolean entityMissing) {
        return entityMissing && age > ORPHAN_GRACE_TICKS;
    }

    /** 0..1 over the effect's life. / 特效寿命内的 0..1 进度。 */
    public static float progress(float age, int duration) {
        return duration <= 0 ? 1.0F : Math.clamp(age / duration, 0.0F, 1.0F);
    }

    /** Three ticks in, five ticks out. / 三刻淡入，五刻淡出。 */
    public static float fade(float age, int duration) {
        return Math.clamp(Math.min(1.0F, age / 3.0F) * Math.min(1.0F, (duration - age) / 5.0F), 0.0F, 1.0F);
    }

    // ---- Parameters / 参数 ----

    /** Index of the parameter that is the caster's entity id, or -1 (the Veil has none). / 施放者实体 id 的参数下标，没有则为 -1。 */
    public static int ownerIndex(SackGhostEffect effect) {
        return switch (effect) {
            case PUSH, PARASITE, SEIZE, REALM_HIT -> 1;
            case VEIL -> -1;
            default -> 0;
        };
    }

    /** Index of the parameter that is the victim's entity id, or -1. / 受害者实体 id 的参数下标，没有则为 -1。 */
    public static int targetIndex(SackGhostEffect effect) {
        return switch (effect) {
            case PARASITE, SEIZE, REALM_HIT -> 0;
            case EFFIGY -> 1;
            default -> -1;
        };
    }

    /** Parameter {@code index} as an entity id; -1 when absent or not a finite number. / 把参数读作实体 id；缺失或非有限数时为 -1。 */
    public static int entityId(float[] params, int index) {
        return index >= 0 && index < params.length && Float.isFinite(params[index]) ? (int) params[index] : -1;
    }

    /** The effect's radius (0.5..16), from its parameter or its default. / 特效半径（0.5..16），取自参数或默认值。 */
    public static float radius(SackGhostEffect effect, float[] params) {
        return switch (effect) {
            case VEIL -> radius(params, 0, 5.0F);
            case PUSH -> radius(params, 0, 7.0F);
            case WAIL -> radius(params, 1, 10.0F);
            case ECHO_RETURN -> radius(params, 1, 4.0F);
            default -> 2.0F;
        };
    }

    private static float radius(float[] params, int index, float fallback) {
        return index < params.length && Float.isFinite(params[index]) ? Math.clamp(params[index], 0.5F, 16.0F)
                : fallback;
    }

    /** Whether a realm hit marked its victim (third parameter is 1). / 里世界命中是否造成标记（第三个参数为 1）。 */
    public static boolean marked(SackGhostEffect effect, float[] params) {
        return effect == SackGhostEffect.REALM_HIT && entityId(params, 2) == 1;
    }

    /** Drawn at its caster, wherever the caster goes. / 绘制在施放者处并随其移动。 */
    public static boolean followsOwner(SackGhostEffect effect) {
        return effect == SackGhostEffect.WAIL || effect == SackGhostEffect.ESCAPE;
    }

    /** Drawn at its victim, wherever the victim goes. / 绘制在受害者处并随其移动。 */
    public static boolean followsTarget(SackGhostEffect effect) {
        return effect == SackGhostEffect.PARASITE || effect == SackGhostEffect.SEIZE
                || effect == SackGhostEffect.REALM_HIT;
    }

    // ---- Replace and cancel / 替换与取消 ----

    /**
     * Whether a new effect {@code incoming} of {@code owner} (and {@code target}) takes the place of a living one:
     * one Wail, afterimage and shade per caster, one Parasite per caster and victim; a returning Echo ends its
     * caster's afterimage.
     * 新特效 {@code incoming}（施放者 {@code owner}、目标 {@code target}）是否顶替一个存活的特效：每名施放者只有一个怨声、残影与
     * 鬼影，每对施放者与受害者只有一个寄生；回响返回会结束其施放者的残影。
     */
    public static boolean replaces(SackGhostEffect incoming, int owner, int target,
                                   SackGhostEffect living, int livingOwner, int livingTarget) {
        if (incoming == SackGhostEffect.ECHO_RETURN) {
            return living == SackGhostEffect.ECHO_DEPART && livingOwner == owner;
        }
        if (incoming != living || livingOwner != owner) {
            return false;
        }
        return switch (incoming) {
            case WAIL, ECHO_DEPART, ESCAPE -> true;
            case PARASITE -> livingTarget == target;
            default -> false;
        };
    }

    /**
     * Whether a cancel (duration 0) of {@code cancelled} removes a living effect: same kind and caster, and the same
     * victim when the cancel names one.
     * 对 {@code cancelled} 的取消包（持续时间 0）是否移除一个存活的特效：同类且同施放者；取消包指明受害者时还需同受害者。
     */
    public static boolean cancels(SackGhostEffect cancelled, int owner, int target,
                                  SackGhostEffect living, int livingOwner, int livingTarget) {
        return living == cancelled && livingOwner == owner && (target < 0 || livingTarget == target);
    }

    // ---- Parasite / 寄生 ----

    /** How far the parasite has grown (0..1) on a victim of this mood (0..1). / 给定心情值（0..1）时寄生体的成长度。 */
    public static float parasitePressure(float mood) {
        return Float.isFinite(mood) ? Math.clamp(1.0F - mood, 0.0F, 1.0F) : 0.5F;
    }

    /**
     * The growth when this client does not know the victim's mood: the share of the Parasite's time that has passed
     * (it takes sanity at an even pace).
     * 本客户端不知道受害者心情值时的成长度：寄生已经过的时间比例（寄生匀速削减心情值）。
     */
    public static float parasitePressureByTime(float age, int duration) {
        return progress(age, duration);
    }

    // ---- Effigy / 草人 ----

    /** How far the effigy's skin is split open (0..1) with the nearest player at {@code distance}. / 最近玩家在该距离时草人的裂开程度。 */
    public static float effigySplit(float distance) {
        return Float.isFinite(distance) ? Math.clamp((EFFIGY_SPLIT_START - distance) / EFFIGY_SPLIT_SPAN, 0.0F, 1.0F)
                : 0.0F;
    }

    /**
     * Whether an effigy this far (squared) from the camera is drawn at all, plain or split: the one range of the
     * effigy's renderer and of its lunge. / 距镜头这么远（平方）的草人是否绘制（无论完整还是裂开）：草人渲染器与其扑击共用的唯一距离。
     */
    public static boolean effigyInRange(double distanceSquared) {
        return distanceSquared <= EFFIGY_RENDER_RANGE * EFFIGY_RENDER_RANGE;
    }

    // ---- Screen feedback / 屏幕反馈 ----

    /** Strength of a claw mark or edge band this many ticks after its cause. / 起因发生后经过该刻数时爪痕或边缘色带的强度。 */
    public static float feedbackPulse(float age) {
        if (age < 0.0F) {
            return 0.0F;
        }
        return Math.min(1.0F, (age + 1.0F) / 2.0F) * Math.clamp(1.0F - age / FEEDBACK_TICKS, 0.0F, 1.0F);
    }

    /**
     * Whether a change of the victim component's hit counter is a new hit: any change to a value other than 0 (0 is
     * the cleared state; the counter wraps there once in 128 hits).
     * 受害者组件命中计数的变化是否代表一次新命中：变为任何非 0 值（0 是清空状态；计数每 128 次命中回绕到 0 一次）。
     */
    public static boolean flashTriggers(int previous, int current) {
        return current != previous && current != 0;
    }

    /** View yaw offset in degrees at {@code ticks}, before the ramp. / {@code ticks} 时刻的视角偏航偏移（度），未乘淡入系数。 */
    public static float shakeYaw(float ticks) {
        // The integral of StarRailExpress's per-tick turn (sin(0.11t) + 0.6 sin(0.23t + 1.7)) * 0.35.
        // StarRailExpress 每刻转动量 (sin(0.11t) + 0.6 sin(0.23t + 1.7)) * 0.35 的积分。
        return (float) (-(Math.cos(ticks * 0.11D) / 0.11D + 0.6D * Math.cos(ticks * 0.23D + 1.7D) / 0.23D) * 0.35D)
                * SHAKE_SCALE;
    }

    /** View pitch offset in degrees at {@code ticks}, before the ramp. / {@code ticks} 时刻的视角俯仰偏移（度），未乘淡入系数。 */
    public static float shakePitch(float ticks) {
        // The integral of (cos(0.13t + 0.5) + 0.6 sin(0.19t)) * 0.22. / (cos(0.13t + 0.5) + 0.6 sin(0.19t)) * 0.22 的积分。
        return (float) ((Math.sin(ticks * 0.13D + 0.5D) / 0.13D - 0.6D * Math.cos(ticks * 0.19D) / 0.19D) * 0.22D)
                * SHAKE_SCALE;
    }

    /** The sway's strength one tick later. / 一刻之后的晃动强度。 */
    public static float shakeRamp(float current, boolean pressured) {
        return Math.clamp(current + (pressured ? SHAKE_RAMP : -SHAKE_RAMP), 0.0F, 1.0F);
    }
}
