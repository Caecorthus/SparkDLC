package dev.caecorthus.sparkdlc.role.killer.timestealer;

import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Stable gameplay values and pure gates owned by the Time Stealer. Every value here is a stable contract shared by the
 * role's services, replay and client; nothing reads Minecraft registries, so the class stays safe to load in unit tests.
 * 窃时者拥有的稳定玩法数值与纯规则判断。这里的每个值都是该职业服务、回放与客户端共享的稳定契约；不读取任何 Minecraft
 * 注册表，因此可以安全地在单元测试中加载。
 */
public final class TimeStealerRules {
    public static final Identifier ROLE_ID = SparkDLC.id("time_stealer");
    public static final Identifier CLOCK_ID = SparkDLC.id("time_stealer_pocket_watch");
    public static final Identifier STAMP_ID = SparkDLC.id("time_stamp");
    /** Item-use replay record id for a stamp purchase. / 邮票购买的物品使用回放记录 id。 */
    public static final Identifier STAMP_PURCHASE_RECORD_ID = SparkDLC.id("time_stamp_purchase");
    /**
     * Frozen payload of a {@link #STAMP_PURCHASE_RECORD_ID} item-use record (the stamp purchase writes it, the replay
     * formatter reads it): the Wathe {@code ShopEntry.id()} String under this key. The formatter maps it to a display
     * name through the Time Stealer shop entry ids; unknown ids fall back to the raw String, never to an
     * {@code Identifier} parse.
     * 冻结的邮票购买回放载荷（邮票购买写入，回放格式化器读取）：该键下是 Wathe {@code ShopEntry.id()} 字符串。
     * 格式化器按窃时者商店商品 id 映射显示名；未知 id 直接显示原字符串，绝不按 {@code Identifier} 解析。
     */
    public static final String REPLAY_ENTRY_KEY = "entry";
    /** Frozen payload key: stamps spent, an int. / 冻结的载荷键：花费的邮票数（int）。 */
    public static final String REPLAY_COST_KEY = "cost";
    public static final int COLOR = 0x2E8B7A;

    /** Clock cooldown after a committed theft (45 s). / 成功窃取后的时钟冷却（45 秒）。 */
    public static final int CLOCK_COOLDOWN_TICKS = 45 * 20;
    /** Round-start Clock cooldown (45 s). / 开局时钟冷却（45 秒）。 */
    public static final int CLOCK_INITIAL_COOLDOWN_TICKS = 45 * 20;
    /**
     * Phase slack between {@code ClockReadyAt} (world time) and the display (item-cooldown tick); a matching display is
     * never rewritten, since every rewrite restarts the slot's cooldown bar.
     * {@code ClockReadyAt}（世界时间）与显示冷却（物品冷却 tick）之间的相位余量；一致的显示绝不重写，因为每次重写都会让
     * 栏位冷却条从头开始。
     */
    static final int CLOCK_DISPLAY_SLACK_TICKS = 1;
    /** Silent period before the first chime (15 s). / 第一声钟响前的静默期（15 秒）。 */
    public static final int GRACE_TICKS = 15 * 20;
    /** Gap between chimes (5 s). / 相邻钟声的间隔（5 秒）。 */
    public static final int STEP_TICKS = 5 * 20;
    /** Owner decision Q1: the fifth chime (35 s) is lethal. / 所有者决定 Q1：第 5 声钟响（35 秒）致死。 */
    public static final int LETHAL_STAGE = 5;
    /** Stage n applies Slowness amplifier n - 1 for this long; reapplied every stage. / 第 n 阶施加放大器 n-1 的缓慢，持续该时长，每阶重新施加。 */
    public static final int SLOWNESS_DURATION_TICKS = 120;
    /** Round time removed after a confirmed Clock kill (30 s). / 确认时钟击杀后扣除的对局时间（30 秒）。 */
    public static final int CLOCK_KILL_TIME_PENALTY_TICKS = 30 * 20;
    /** Owner decision Q8: the penalty may drain the round to exactly 0. / 所有者决定 Q8：扣时可以扣到恰好为 0。 */
    public static final int CLOCK_KILL_TIME_FLOOR_TICKS = 0;
    /** Round time added by the "+1 minute" stamp purchase. / “+1 分钟”邮票商品增加的对局时间。 */
    public static final int STAMP_ADD_TIME_TICKS = 60 * 20;
    public static final int STAMP_MAX_STACK = 64;
    public static final int STAMP_COST_ADD_TIME = 1;
    public static final int STAMP_COST_GRENADE = 3;
    public static final int STAMP_COST_PSYCHO = 3;
    /** Stamps a Conscience Time Stealer earns per completed task (owner, 2026-10-05). / 善良窃时者每完成一个任务获得的邮票数（所有者，2026-10-05）。 */
    public static final int TASK_STAMP_REWARD = 1;

    /**
     * Gift Watch (owner decision 2026-10-05): the Time Stealer's second bound watch (every Time Stealer's since
     * 2026-12-14), the curse in reverse. It keeps the curse's timeline ({@link #dueStage}): Speed I-IV at
     * 15/20/25/30 s, then at 35 s Speed V for {@link #GIFT_FINAL_SPEED_TICKS} and full sanity. Aimed at a player whose
     * time is being stolen it cancels that theft instead (owner 2026-12-14). Its own 45 s cooldown (also at round
     * start) is independent of the Clock's.
     * 赠时怀表（所有者决定 2026-10-05）：窃时者的第二块绑定怀表（2026-12-14 起每名窃时者都有），即反向的诅咒。沿用诅咒
     * 时间轴（{@link #dueStage}）：15/20/25/30 秒速度 I-IV，35 秒速度 V 持续 {@link #GIFT_FINAL_SPEED_TICKS} 并恢复全部
     * 理智。对准时间正被窃取的玩家时改为取消这次窃时（所有者 2026-12-14）。其 45 秒冷却（开局亦然）与时钟的冷却相互独立。
     */
    public static final Identifier GIFT_WATCH_ID = SparkDLC.id("time_stealer_gift_watch");
    /** Action id the Gift Watch asks {@code canAffectPlayer} about. / 赠时怀表向 {@code canAffectPlayer} 询问的动作 id。 */
    public static final Identifier GIFT_ACTION_ID = SparkDLC.id("time_gift");
    public static final int GIFT_COOLDOWN_TICKS = 45 * 20;
    public static final int GIFT_INITIAL_COOLDOWN_TICKS = 45 * 20;
    /** Speed I-IV per stage; one second of overlap like the curse's Slowness. / 每阶速度 I-IV；与诅咒缓慢一样重叠一秒。 */
    public static final int GIFT_SPEED_DURATION_TICKS = SLOWNESS_DURATION_TICKS;
    /** Speed V lasts about 5 s after the final chime, then simply runs out. / 终钟后速度 V 约持续 5 秒，随后自然结束。 */
    public static final int GIFT_FINAL_SPEED_TICKS = 5 * 20;
    /** Speed V. / 速度 V。 */
    public static final int GIFT_FINAL_AMPLIFIER = 4;
    /** Wathe's maximum sanity ({@code PlayerMoodComponent} clamps to [-1, 1]). / Wathe 的最高理智（{@code PlayerMoodComponent} 限制在 [-1, 1]）。 */
    public static final float GIFT_RESTORED_MOOD = 1.0F;

    /** Hard Clock reach: ray length and the real eye-to-hitbox distance cap. / 时钟硬射程：射线长度与眼睛到真实命中盒的距离上限。 */
    public static final double CLOCK_RANGE = 7.0D;
    /** Aim tolerance only; never extends the range or the line-of-sight box. / 仅用于瞄准容差，从不延长射程或视线判定盒。 */
    public static final double CLOCK_BOX_EXPANSION = 0.2D;

    private TimeStealerRules() {
    }

    /**
     * Whether the display cooldown shows less than the authoritative remaining ticks by more than the phase slack
     * (for example after Last Escape halving).
     * 显示冷却是否比权威剩余刻数少出相位余量以上（例如最后逃脱减半之后）。
     */
    static boolean clockDisplayLags(long authoritativeTicks, int displayedTicks) {
        return authoritativeTicks > (long) Math.max(0, displayedTicks) + CLOCK_DISPLAY_SLACK_TICKS;
    }

    /** Exact-role gate; never inferred from faction or namespace. / 仅按精确职业判断，不从阵营或命名空间推断。 */
    public static boolean isTimeStealer(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * Curse stage reached after {@code elapsedTicks} since the theft: 0 during the silent period, then 1..4 at
     * 15/20/25/30 s, and {@link #LETHAL_STAGE} from 35 s on (owner decision Q1).
     * 被窃后经过 {@code elapsedTicks} 时所处的诅咒阶段：静默期为 0，15/20/25/30 秒依次为 1..4，
     * 35 秒起为 {@link #LETHAL_STAGE}（所有者决定 Q1）。
     */
    public static int dueStage(long elapsedTicks) {
        if (elapsedTicks < GRACE_TICKS) {
            return 0;
        }
        long stage = 1L + (elapsedTicks - GRACE_TICKS) / STEP_TICKS;
        return (int) Math.min(LETHAL_STAGE, stage);
    }

    public static boolean isLethal(int stage) {
        return stage >= LETHAL_STAGE;
    }

    /**
     * Round time after a confirmed Clock kill: {@code max(0, c - 600)} (owner decision Q8). It never increases the
     * time, even for an out-of-range negative input, and never overflows.
     * 确认时钟击杀后的对局时间：{@code max(0, c - 600)}（所有者决定 Q8）。即使输入为越界的负数也绝不增加时间，且不会溢出。
     */
    public static int timeAfterClockKill(int currentTicks) {
        long reduced = Math.max(CLOCK_KILL_TIME_FLOOR_TICKS, (long) currentTicks - CLOCK_KILL_TIME_PENALTY_TICKS);
        return (int) Math.min(currentTicks, reduced);
    }

    /**
     * Only the Clock curse death skips Wathe's +30 s civilian-kill time bonus.
     * 只有时钟诅咒死亡会跳过 Wathe 平民死亡时的 +30 秒时间奖励。
     */
    public static boolean suppressesCivilianKillTime(@Nullable Identifier deathReason) {
        return SparkDlcDeathReasons.TIME_STOLEN.equals(deathReason);
    }

    /**
     * Second owner-approved exception after the bell toll: only the forced Clock curse kill passes guards that
     * ignore Wathe's {@code force} flag (e.g. Saint's HEAD guard); every other kill keeps its protection path.
     * 继丧钟之后的第二个所有者批准例外：仅强制的时钟诅咒击杀可穿过忽略 Wathe {@code force} 标记的拦截
     * （如圣徒的 HEAD 拦截）；其他击杀的保护流程保持不变。
     */
    public static boolean piercesProtection(@Nullable Identifier deathReason, boolean force) {
        return force && SparkDlcDeathReasons.TIME_STOLEN.equals(deathReason);
    }

    /**
     * Who a settling curse is attributed to. A caster who can still answer for it ({@code casterPresent}: online and
     * not an active Wraith) is the killer unless the faction core's structural veto refuses him, in which case the
     * curse is spent (toll parity). A caster who went offline or died into a Wraith leaves the kill unattributed
     * (owner decision Q7: the curse still kills). The caster's role is otherwise not read (owner 2026-12-01: whoever
     * holds the Clock uses it with its full effect, so the kill is the user's whatever living role he has now); this
     * replaces the "changed role" half of Q7 for every case but the Wraith.
     * 结算中的诅咒归属于谁。仍能为之负责的施放者（{@code casterPresent}：在线且不是激活冤魂）记为击杀者，除非阵营核心的
     * 结构性否决拒绝他，此时诅咒作废（与丧钟一致）。施放者离线或死后成为冤魂时击杀无归属（所有者决定 Q7：诅咒照样致死）。
     * 除此之外不读取施放者的职业（所有者 2026-12-01：谁持有时钟谁就能以完整效果使用，因此无论他现在是哪个存活职业，
     * 击杀都算他的）；这取代了 Q7 中“已换职业”的那一半，冤魂除外。
     */
    public static SettleActor settleActor(boolean casterPresent, boolean affectAllowed) {
        if (!casterPresent) {
            return SettleActor.UNATTRIBUTED;
        }
        return affectAllowed ? SettleActor.ATTRIBUTED : SettleActor.VETOED;
    }

    /**
     * Owner decision Q5: only the real NoellesRoles Timekeeper lifts curses. The purchase must be the time-reduction
     * item, the buyer's current role must be exactly {@code noellesroles:time_keeper}, alive in an ACTIVE round, and
     * their effective faction known and not {@code wathe:killer} (an Impostor Timekeeper is killer faction; a Coroner
     * disguise keeps the Coroner role). The check is literally "not KILLER", not "is CIVILIAN".
     * 所有者决定 Q5：只有真正的 NoellesRoles 计时员能解除诅咒。购买的必须是减少时间的物品，买家当前职业必须精确为
     * {@code noellesroles:time_keeper}，在 ACTIVE 对局中存活，且有效阵营已知并且不是 {@code wathe:killer}
     * （内鬼计时员属于杀手阵营；验尸官伪装仍保留验尸官职业）。判定字面为“不是杀手”，而非“是平民”。
     */
    public static boolean countsAsTimekeeperRescue(
            boolean reduceTimeItem,
            boolean exactTimekeeper,
            @Nullable Identifier effectiveFaction,
            boolean buyerAlive,
            boolean gameActive
    ) {
        return reduceTimeItem && exactTimekeeper && buyerAlive && gameActive
                && effectiveFaction != null && !FactionIds.KILLER.equals(effectiveFaction);
    }

    /**
     * Owner decision 2026-10-05: a Conscience Time Stealer earns {@link #TASK_STAMP_REWARD} per completed task. Wathe
     * also fires {@code TaskComplete} for a killer's fake tasks, so the holder's effective faction must be known and
     * not {@code wathe:killer} (the Conscience trait resolves to civilian); a plain Time Stealer earns nothing.
     * 所有者决定 2026-10-05：善良窃时者每完成一个任务获得 {@link #TASK_STAMP_REWARD} 枚邮票。Wathe 对杀手的假任务也会
     * 触发 {@code TaskComplete}，因此持有者的有效阵营必须已知且不是 {@code wathe:killer}（善良词条解析为平民）；
     * 普通窃时者不获得邮票。
     */
    public static boolean earnsTaskStamp(@Nullable Identifier effectiveFaction) {
        return isConscienceFaction(effectiveFaction);
    }

    /**
     * Every Time Stealer is granted the Gift Watch (owner 2026-12-14, "现在正常窃时也会拥有赠时怀表"; from 2026-10-05
     * until then only a Conscience Time Stealer was). This decides the grant and the reconcile of the role's own copy
     * only; using or keeping a watch never asks it (owner 2026-12-01).
     * 每名窃时者都会得到赠时怀表（所有者 2026-12-14，“现在正常窃时也会拥有赠时怀表”；2026-10-05 起到此前只发给善良窃时者）。
     * 它只决定发放与职业自身副本的校正；使用或保留怀表从不询问它（所有者 2026-12-01）。
     */
    public static boolean holdsGiftWatch(boolean exactTimeStealer) {
        return exactTimeStealer;
    }

    /** The Conscience trait resolves a killer role to a non-killer faction. / 善良词条把杀手职业解析为非杀手阵营。 */
    static boolean isConscienceFaction(@Nullable Identifier effectiveFaction) {
        return effectiveFaction != null && !FactionIds.KILLER.equals(effectiveFaction);
    }

    /** Settle attribution outcome. / 结算归属结果。 */
    public enum SettleActor {
        /** The stealer is recorded as the killer. / 窃时者被记为击杀者。 */
        ATTRIBUTED,
        /** The kill proceeds with no killer. / 无击杀者照常击杀。 */
        UNATTRIBUTED,
        /** Structural veto: the curse is spent without a kill. / 结构性否决：诅咒作废、不击杀。 */
        VETOED
    }
}
