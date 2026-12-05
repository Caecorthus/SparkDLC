package dev.caecorthus.sparkdlc.item.rope;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;

/**
 * Every number and every pure decision of the Rope ({@code sparkdlc:rope}, 二阶堂希罗's shop item; anyone holding it
 * may use it). Owner spec (2026-11-11): use it while aiming at a player within {@link #RANGE} blocks whose back is
 * toward the user (the user stands inside the {@link #BACK_HALF_ARC_DEGREES} half-arc behind the target); both are
 * held for {@link #CHANNEL_TICKS}, the target takes a cosmetic hit every {@link #HIT_INTERVAL_TICKS}, then dies of
 * {@code sparkdlc:strangled}, passing shields without consuming them. An attacked, controlled or displaced user
 * aborts and the rope cools down for {@link #INTERRUPT_COOLDOWN_TICKS}; the victim can never move out of the grip
 * (it is always returned to its anchor). The rope is consumed only by a successful kill. No Minecraft state is read
 * here, so every rule is unit-testable.
 * 绳索（{@code sparkdlc:rope}，二阶堂希罗的商店道具；任何持有者都可使用）的全部数值与纯判定。所有者规格（2026-11-11）：瞄准
 * {@link #RANGE} 格内背对使用者的玩家使用（使用者位于目标身后 {@link #BACK_HALF_ARC_DEGREES} 的半弧内）；双方定身
 * {@link #CHANNEL_TICKS}，目标每 {@link #HIT_INTERVAL_TICKS} 受到一次仅表现的受击，随后以 {@code sparkdlc:strangled} 死亡，
 * 无视护盾且不消耗护盾。使用者被攻击、被控制或被移位时中断，绳索进入 {@link #INTERRUPT_COOLDOWN_TICKS} 冷却；目标永远无法靠移动
 * 脱身（始终被送回锚点）。只有击杀成功才消耗绳索。本类不读取任何 Minecraft 状态，因此每条规则都可单元测试。
 */
public final class RopeRules {
    public static final Identifier ITEM_ID = SparkDLC.id("rope");
    public static final double RANGE = 2.0D;
    // Half-width of the arc behind the target, measured from straight behind. / 目标身后弧的半角，从正后方算起。
    public static final double BACK_HALF_ARC_DEGREES = 60.0D;
    public static final int CHANNEL_TICKS = 60;
    public static final int HIT_INTERVAL_TICKS = 20;
    public static final int INTERRUPT_COOLDOWN_TICKS = 200;
    /**
     * One choke on the body-health pool, vanilla points (owner's damage sheet, 2026-11-30: {@code rope.hit = 1.5},
     * head; owner 2026-11-30: at each of the three hit ticks, 45 body points in all, unarmoured and past every shield),
     * so a whole head (35) dies on the third. / 部位血量池上的一次勒颈，原版点数（所有者伤害表，2026-11-30：
     * {@code rope.hit = 1.5}，头部；所有者 2026-11-30：三个受击刻各一次，共 45 部位点，不经护甲、越过所有护盾），因此完好的头部
     * （35）在第三次时归零。
     */
    public static final float CHOKE_HEAD_DAMAGE = 1.5F;
    /**
     * Item cooldown after a successful grab: {@link #INITIAL_COOLDOWN_TICKS} on the first grab of the round and
     * {@link #USE_COOLDOWN_TICKS} on every later one, so a Hiro cannot chain two stranglings back to back.
     * 抓取成功后的物品冷却：本局第一次 {@link #INITIAL_COOLDOWN_TICKS}，之后每次 {@link #USE_COOLDOWN_TICKS}，避免连续两次勒杀。
     */
    public static final int INITIAL_COOLDOWN_TICKS = 45 * 20;
    public static final int USE_COOLDOWN_TICKS = 30 * 20;
    public static final int PRICE = 50;

    /** Hit-volume margin of the aim ray, the Taser's. / 瞄准射线的命中体积余量，与电击枪相同。 */
    public static final double TARGET_BOX_EXPANSION = 0.2D;
    /** The choke is sent to, and fades out at, this many blocks. / 窒息声只发送到这么多格内，并在该距离衰减为零。 */
    public static final float CHOKE_SOUND_RANGE = 8.0F;
    /** A held player further than this from the anchor is pulled back. / 被定身者偏离锚点超过该距离即被拉回。 */
    public static final double DRIFT_THRESHOLD = 0.25D;
    /**
     * A strangler further than this from the anchor was moved by something else (a push, a teleport): the strangle
     * breaks. Our own pull-backs land on the anchor, so they never count. A victim beyond it is returned instead
     * ({@link HoldStep#RETURN}): its own movement must never free it.
     * 勒杀者偏离锚点超过该距离，说明被其他机制移动（推搡、传送）：勒杀中断。我们自己的拉回落在锚点上，因此从不计入。目标超过该距离时
     * 改为送回锚点（{@link HoldStep#RETURN}）：目标自身的移动绝不能让它脱身。
     */
    public static final double DISPLACEMENT_TOLERANCE = 1.0D;
    /**
     * Slack over {@link #RANGE} for the grab's check on CURRENT positions (user's eye to the target's body). The aim
     * ray runs against lag-compensated volumes, which may still stand where the target was before a sprint or a
     * teleport; the margin covers the hit-volume expansion and ordinary movement inside the compensation window.
     * 抓取时按当前位置复核（使用者眼睛到目标身体）在 {@link #RANGE} 之上的余量。瞄准射线对的是延迟补偿后的体积，它可能仍停在目标冲刺或
     * 传送之前的位置；该余量覆盖命中体积的扩张与补偿窗口内的正常移动。
     */
    public static final double REACH_MARGIN = 0.5D;
    /**
     * A running strangle breaks once the two are further apart than {@link #RANGE} plus this (a fall, a moving seat),
     * measured like the grab's reach after both were put back on their anchors.
     * 进行中的勒杀在双方距离超过 {@link #RANGE} 加该值时中断（坠落、移动的座位）；度量方式与抓取距离相同，并在双方被放回锚点之后测量。
     */
    public static final double PAIR_BREAK_MARGIN = 1.5D;
    /** Floating-point slack of the arc boundary, in degrees. / 弧边界的浮点容差（度）。 */
    private static final double ARC_EPSILON_DEGREES = 1.0E-6D;
    private static final double SAME_SPOT_SQUARED = 1.0E-8D;

    private RopeRules() {
    }

    /**
     * Angle in degrees (0..180) between the horizontal direction target → user and the direction straight behind the
     * target's look ({@code targetYaw} is Minecraft yaw: 0 looks toward +Z, 90 toward -X; any real value, wrapped
     * here). 0 means exactly behind, 180 exactly in front. 180 when the two stand on the same vertical line or an
     * input is not finite, so that case never counts as behind.
     * 目标→使用者的水平方向与目标视线正后方之间的夹角（度，0..180）；{@code targetYaw} 为 Minecraft 偏航角（0 朝 +Z，90 朝 -X；
     * 任意实数，在此归一化）。0 表示正后方，180 表示正前方。两人处于同一竖直线或输入非有限值时返回 180，因此这种情况永不算作背后。
     */
    public static double rearOffsetDegrees(double targetX, double targetZ, float targetYaw, double userX,
                                           double userZ) {
        double dx = userX - targetX;
        double dz = userZ - targetZ;
        if (!Double.isFinite(dx) || !Double.isFinite(dz) || !Float.isFinite(targetYaw)
                || dx * dx + dz * dz < SAME_SPOT_SQUARED) {
            return 180.0D;
        }
        // Minecraft yaw of the direction target → user. / 目标→使用者方向的 Minecraft 偏航角。
        double towardUser = Math.toDegrees(Math.atan2(-dx, dz));
        double offset = (towardUser - (targetYaw + 180.0D)) % 360.0D;
        if (offset > 180.0D) {
            offset -= 360.0D;
        } else if (offset < -180.0D) {
            offset += 360.0D;
        }
        return Math.abs(offset);
    }

    /**
     * The back check: the user stands in the target's rear arc, the ±{@link #BACK_HALF_ARC_DEGREES} boundary included.
     * 背后判定：使用者位于目标身后弧内，包含 ±{@link #BACK_HALF_ARC_DEGREES} 的边界。
     */
    public static boolean isBehind(double targetX, double targetZ, float targetYaw, double userX, double userZ) {
        return rearOffsetDegrees(targetX, targetZ, targetYaw, userX, userZ)
                <= BACK_HALF_ARC_DEGREES + ARC_EPSILON_DEGREES;
    }

    /**
     * Squared distance from a point to the nearest point of an axis-aligned box (0 inside it): the reach metric, the
     * user's eye against the target's body box.
     * 点到轴对齐箱体最近点的距离平方（在箱体内为 0）：距离的度量方式，即使用者眼睛对目标身体箱体。
     */
    public static double distanceSquaredToBox(double x, double y, double z, double minX, double minY, double minZ,
                                              double maxX, double maxY, double maxZ) {
        double dx = Math.max(Math.max(minX - x, 0.0D), x - maxX);
        double dy = Math.max(Math.max(minY - y, 0.0D), y - maxY);
        double dz = Math.max(Math.max(minZ - z, 0.0D), z - maxZ);
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * The grab's check on current positions: the aimed player really is within {@link #RANGE} +
     * {@link #REACH_MARGIN} right now and in the user's line of sight. A stale lag-compensated volume alone never
     * starts a strangle.
     * 抓取时按当前位置复核：被瞄准的玩家此刻确实在 {@link #RANGE} + {@link #REACH_MARGIN} 之内，且在使用者视线内。仅凭过期的延迟补偿
     * 体积绝不会开始勒杀。
     */
    public static boolean confirmsGrab(double eyeToBodySquared, boolean lineOfSight) {
        double reach = RANGE + REACH_MARGIN;
        return lineOfSight && eyeToBodySquared <= reach * reach;
    }

    /**
     * Whether a running strangle's pair came apart: different worlds, or further than {@link #RANGE} +
     * {@link #PAIR_BREAK_MARGIN} (a non-finite distance counts as apart).
     * 进行中的勒杀双方是否已分开：不在同一世界，或距离超过 {@link #RANGE} + {@link #PAIR_BREAK_MARGIN}（非有限距离视为已分开）。
     */
    public static boolean pairSeparated(boolean sameWorld, double eyeToBodySquared) {
        double limit = RANGE + PAIR_BREAK_MARGIN;
        return !sameWorld || !(eyeToBodySquared <= limit * limit);
    }

    /** Why a use starts nothing; every refusal is free. / 使用未能开始的原因；任何拒绝都没有代价。 */
    public enum Refusal {
        /** The strangle starts. / 开始勒杀。 */
        NONE,
        /** The user may not act now (not a living participant, held, feared, ...). / 使用者此刻无法行动。 */
        USER_BLOCKED,
        /** No eligible player on the aim ray who is within reach and in sight right now. / 瞄准线上没有此刻在距离与视线内的合格玩家。 */
        NO_TARGET,
        /** The aimed player does not have their back toward the user. / 被瞄准的玩家没有背对使用者。 */
        NOT_BEHIND
    }

    /** Gate order of a use: user, then target, then the back check. / 使用的判定顺序：使用者、目标、背后判定。 */
    public static Refusal refusal(boolean userMayAct, boolean hasTarget, boolean behind) {
        if (!userMayAct) {
            return Refusal.USER_BLOCKED;
        }
        if (!hasTarget) {
            return Refusal.NO_TARGET;
        }
        return behind ? Refusal.NONE : Refusal.NOT_BEHIND;
    }

    /** A cosmetic hit lands at ticks 20, 40 and 60 after the start. / 开始后的第 20、40、60 刻各有一次表现用受击。 */
    public static boolean isHitTick(int elapsedTicks) {
        return elapsedTicks > 0 && elapsedTicks <= CHANNEL_TICKS && elapsedTicks % HIT_INTERVAL_TICKS == 0;
    }

    /** The victim dies once the channel is complete. / 引导完成时目标死亡。 */
    public static boolean isComplete(int elapsedTicks) {
        return elapsedTicks >= CHANNEL_TICKS;
    }

    /** Whole seconds left, for the progress line (3, 2, 1, 0). / 进度提示用的剩余整秒数（3、2、1、0）。 */
    public static int secondsLeft(int elapsedTicks) {
        int left = CHANNEL_TICKS - Math.max(0, elapsedTicks);
        return left <= 0 ? 0 : (left + HIT_INTERVAL_TICKS - 1) / HIT_INTERVAL_TICKS;
    }

    /** One server tick of a held player's anchor. / 被定身者锚点的单刻处理结果。 */
    public enum HoldStep {
        /** Nothing to correct. / 无需纠正。 */
        KEEP,
        /** Gravity moved the player down: the anchor follows. / 重力使玩家下落：锚点随之下移。 */
        FOLLOW_FALL,
        /** A small drift: pull the player back to the anchor. / 小幅漂移：把玩家拉回锚点。 */
        PULL_BACK,
        /** The strangler was moved by something else beyond the tolerance: the strangle breaks. / 勒杀者被其他机制移动且超出容差：勒杀中断。 */
        DISPLACED,
        /**
         * The victim is beyond the tolerance: put it back on the exact anchor (a spot it really stood on). Never an
         * interrupt, so a modified client cannot walk out of the grip and hand the strangler the cooldown.
         * 目标超出容差：送回锚点原位（它确实站过的位置）。绝不构成打断，因此修改过的客户端无法走出控制并让勒杀者吃到冷却。
         */
        RETURN
    }

    /**
     * {@code dx}/{@code dy}/{@code dz} are the player's offset from the anchor. Falling never counts as displacement
     * (a player caught mid-jump lands); a sideways or upward offset beyond {@link #DISPLACEMENT_TOLERANCE} does. Only
     * the strangler ({@code breaksWhenDisplaced}) answers {@link HoldStep#DISPLACED}; the victim answers
     * {@link HoldStep#RETURN} there.
     * {@code dx}/{@code dy}/{@code dz} 为玩家相对锚点的偏移。下落永不算作移位（跳跃中被定身的玩家会落地）；水平或向上的偏移超过
     * {@link #DISPLACEMENT_TOLERANCE} 才算。只有勒杀者（{@code breaksWhenDisplaced}）返回 {@link HoldStep#DISPLACED}；目标在同样
     * 情况下返回 {@link HoldStep#RETURN}。
     */
    public static HoldStep holdStep(double dx, double dy, double dz, boolean breaksWhenDisplaced) {
        double horizontal = dx * dx + dz * dz;
        double rise = Math.max(0.0D, dy);
        if (!Double.isFinite(horizontal) || !Double.isFinite(dy)
                || horizontal + rise * rise > DISPLACEMENT_TOLERANCE * DISPLACEMENT_TOLERANCE) {
            return breaksWhenDisplaced ? HoldStep.DISPLACED : HoldStep.RETURN;
        }
        if (horizontal > DRIFT_THRESHOLD * DRIFT_THRESHOLD || dy > DRIFT_THRESHOLD) {
            return HoldStep.PULL_BACK;
        }
        return dy < 0.0D ? HoldStep.FOLLOW_FALL : HoldStep.KEEP;
    }

    /** Why a running strangle stops before its kill. / 进行中的勒杀在击杀前停止的原因。 */
    public enum Interrupt {
        /** Keep strangling. / 继续勒杀。 */
        NONE,
        /** The user died, left or stopped being a living participant. / 使用者死亡、离开或不再是存活参与者。 */
        USER_GONE,
        /** The victim died (someone else's kill), left or stopped being a living participant. / 目标死亡、离开或不再是存活参与者。 */
        VICTIM_GONE,
        /** Another player attempted to kill the user, or {@code interruptUser} was called. / 他人试图击杀使用者，或调用了中止接缝。 */
        USER_ATTACKED,
        /** The user was stunned, feared, hypnotised, grabbed or otherwise controlled. / 使用者被眩晕、恐惧、催眠、抓取或以其他方式被控制。 */
        USER_CONTROLLED,
        /** The rope left the user's hands. / 绳索离开了使用者的手。 */
        ROPE_LOST,
        /** A push or teleport moved the user off the anchor. / 推搡或传送使使用者离开锚点。 */
        USER_DISPLACED,
        /** The two came apart ({@link #pairSeparated}); never caused by the victim walking. / 双方已分开（{@link #pairSeparated}）；目标自行走动不会导致。 */
        PAIR_SEPARATED
    }

    /**
     * Per-tick classification, most decisive first: a missing player ends everything, then the user's own state. The
     * victim's position is no reason: it is returned to its anchor ({@link HoldStep#RETURN}); {@link #pairSeparated}
     * is asked separately once both are back on their anchors.
     * 每刻的分类，按决定性从高到低：有人不在则直接结束，其次是使用者自身状态。目标的位置不是打断理由：它会被送回锚点
     * （{@link HoldStep#RETURN}）；{@link #pairSeparated} 在双方回到锚点之后另行判定。
     */
    public static Interrupt interrupt(boolean userPresent, boolean victimPresent, boolean userControlled,
                                      boolean userHoldsRope, boolean userDisplaced) {
        if (!userPresent) {
            return Interrupt.USER_GONE;
        }
        if (!victimPresent) {
            return Interrupt.VICTIM_GONE;
        }
        if (userControlled) {
            return Interrupt.USER_CONTROLLED;
        }
        if (!userHoldsRope) {
            return Interrupt.ROPE_LOST;
        }
        return userDisplaced ? Interrupt.USER_DISPLACED : Interrupt.NONE;
    }

    /**
     * Whether the user still pays the interrupt cooldown: always, except when the user is the one who is gone (the
     * rope of a dead player is deleted anyway). / 使用者是否仍进入打断冷却：除使用者本人已不在（死亡玩家的绳索本就会被删除）外一律进入。
     */
    public static boolean interruptCoolsDown(Interrupt interrupt) {
        return interrupt != Interrupt.NONE && interrupt != Interrupt.USER_GONE;
    }

    /** What the finished channel did to the rope. / 引导完成后绳索的结果。 */
    public enum Outcome {
        /** The kill succeeded: the rope is consumed, no cooldown. / 击杀成功：消耗绳索，无冷却。 */
        CONSUMED,
        /** A protection saved the victim: the rope is kept and cools down. / 目标被保护救下：保留绳索并进入冷却。 */
        KEPT_ON_COOLDOWN
    }

    /**
     * The kill succeeded when the victim is dead in Wathe and no Last Stand trait is about to revive them, or
     * when 死亡回归 turned the kill into one of Hiro's fake deaths. Every other survival (a trait, a role immunity, a
     * veto) keeps the rope and starts the interrupt cooldown.
     * 击杀成功的条件：目标在 Wathe 中已死亡且没有背水一战词条即将复活，或「死亡回归」把这次击杀变成了希罗的假死。其余任何
     * 幸存（词条、职业免疫、否决）都保留绳索并进入打断冷却。
     */
    public static Outcome outcome(boolean victimDeadInWathe, boolean lastStandPending, boolean feignedByHiro) {
        return feignedByHiro || victimDeadInWathe && !lastStandPending ? Outcome.CONSUMED : Outcome.KEPT_ON_COOLDOWN;
    }
}
