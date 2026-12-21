/*
 * Derived from StarRailExpress ModRoles (noellesroles:dio), DIORoleData and RoleShopHandler at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Dio rules (迪奥, owner 2026-12-09), a crossover role adapted from StarRailExpress's DIO: a special killer who takes
 * one killer slot and is only ever dealt together with a Jotaro ({@code role.DioJotaroPairingService}). Every number
 * of the role and the pure decisions of its services live here, so they can be tested without a round. Safe on both
 * sides.
 * 迪奥规则（所有者 2026-12-09），改编自 StarRailExpress DIO 的联动职业：只占一个杀手位、且只会与承太郎一同发放的特殊杀手
 * （{@code role.DioJotaroPairingService}）。职业的全部数值及其服务的纯判定都在这里，因此无需对局即可测试。两端可用。
 */
public final class DioRules {
    public static final Identifier ROLE_ID = SparkDLC.id("dio");
    /**
     * StarRailExpress's own gold (255, 215, 0) = #FFD700. A crossover role keeps its StarRailExpress identity colour
     * (owner 2026-12-08), so the 2026-12-07 ΔE00 ≥ 10 rule does not apply to it.
     * StarRailExpress 原版金色 (255, 215, 0) = #FFD700。联动职业保留其残月身份色（所有者 2026-12-08），因此不适用
     * 2026-12-07 的 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0xFFD700;
    /**
     * The entrance clip plays this long after the deal (StarRailExpress: 20 * 8) at this volume (0.5 there too).
     * 出场语音在发牌后经过这么久播放（StarRailExpress：20 * 8），音量也与其相同（0.5）。
     */
    public static final int ENTRANCE_DELAY_TICKS = 160;
    public static final float ENTRANCE_VOLUME = 0.5F;

    private DioRules() {
    }

    public static boolean isDioId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    /** The exact role, never a disguise. / 只认真实职业，不认伪装。 */
    public static boolean isDio(@Nullable Role role) {
        return role != null && isDioId(role.identifier());
    }

    // ---- shop (owner 2026-12-09: "商店可购买飞刀、停电、撬锁器"). No blackout row since 2026-12-11 (owner): the lights
    // sabotage lives on the killer tablet and no shop sells the old blackout. ----
    // ---- 商店（所有者 2026-12-09：“商店可购买飞刀、停电、撬锁器”）。自 2026-12-11 起没有停电一行（所有者）：灯光破坏在
    // 杀手平板上，任何商店都不再出售旧停电。----
    public static final String THROWING_KNIFE_ENTRY_ID = "sparkdlc_dio_throwing_knife";
    /**
     * Dio's first Throwing Knife of a round keeps its StarRailExpress price of 120 coins (owner 2026-12-11); every
     * later one costs 150 (owner 2026-12-16: "迪奥第一把飞刀依旧120块 从第二把开始150块"). Two shop rows say it: the 120
     * row sells {@link #THROWING_KNIFE_FIRST_STOCK} knife per round, the row with the later id sells without limit.
     * 迪奥每局的第一把飞刀沿用 StarRailExpress 原价 120 金币（所有者 2026-12-11）；之后每把 150（所有者 2026-12-16：
     * “迪奥第一把飞刀依旧120块 从第二把开始150块”）。由两行商店条目表达：120 的一行每局只卖
     * {@link #THROWING_KNIFE_FIRST_STOCK} 把，使用“之后”id 的一行不限量。
     */
    public static final int THROWING_KNIFE_PRICE = 120;
    public static final int THROWING_KNIFE_FIRST_STOCK = 1;
    public static final String THROWING_KNIFE_LATER_ENTRY_ID = "sparkdlc_dio_throwing_knife_later";
    public static final int THROWING_KNIFE_LATER_PRICE = 150;
    /**
     * Opening cooldown of both Throwing Knife rows (owner 2026-12-12: "迪奥的飞刀右键蓄力刀杀和Q建投掷都应该有开局45s cd"): Dio
     * cannot buy the knife in the first 45 s of a round, so neither its charged stab nor its drop-key throw can happen
     * before then. Wathe starts it when the round's shops are built, as for 二阶堂希罗's Rope; the knife itself stays an
     * any-holder item with no cooldown of its own (the Maid Sakuya's are untouched).
     * 两行飞刀条目的开局冷却（所有者 2026-12-12：“迪奥的飞刀右键蓄力刀杀和Q建投掷都应该有开局45s cd”）：每局开始后 45 秒内迪奥无法购买
     * 飞刀，因此在此之前既不能蓄力刺击也不能用丢弃键投掷。与二阶堂希罗的绳索相同，由 Wathe 在开局构建商店时开始计时；飞刀本身仍是
     * “谁拿谁能用”的物品，没有自己的冷却（女仆长咲夜的飞刀不受影响）。
     */
    public static final int THROWING_KNIFE_OPENING_COOLDOWN_TICKS = 45 * 20;
    public static final String LOCKPICK_ENTRY_ID = "sparkdlc_dio_lockpick";
    /**
     * Wathe's lockpick price ({@code KillerShopBuilder}), as every killer pays (owner 2026-12-11: an item the mod already
     * had keeps its price in a crossover shop; StarRailExpress sold it for 95).
     * Wathe 的开锁器价格（{@code KillerShopBuilder}），与每名杀手相同（所有者 2026-12-11：本模组原本就有的物品在联动商店中沿用其价格；
     * StarRailExpress 卖 95）。
     */
    public static final int LOCKPICK_PRICE = 50;

    // ---- feeding (吸食尸体) ----
    public static final double FEED_RANGE = 3.0D;
    public static final int FEED_TICKS = 60;
    public static final int FEED_COINS = 30;
    /** Speed II for 5 s after a feed. / 吸食后 5 秒速度 II。 */
    public static final int FEED_SPEED_TICKS = 100;
    public static final int FEED_SPEED_AMPLIFIER = 1;
    /** While feeding Dio cannot walk: movement speed x0 (the jump is refused by the pose mixin). / 吸食时迪奥不能行走：移动速度 x0（跳跃由姿势 mixin 拒绝）。 */
    public static final Identifier FEED_ROOT_MODIFIER_ID = SparkDLC.id("dio_feed_root");
    public static final double FEED_ROOT_SPEED = -1.0D;

    // ---- the time stop (时间停止) ----
    public static final Identifier TIME_STOP_SKILL_ID = SparkDLC.id("dio_time_stop");
    public static final int MAX_TIME_STOP_CHARGES = 5;
    /** A charge at feeds 1, 4, 7, ...: every third feed, starting with the first. / 第 1、4、7…次吸食获得一次充能：从第一次起每三次。 */
    public static final int FEEDS_PER_CHARGE = 3;
    public static final int TIME_STOP_BASE_TICKS = 200;
    public static final int TIME_STOP_TICKS_PER_USE = 10;
    public static final int TIME_STOP_COOLDOWN_TICKS = 300;
    public static final String TIME_STOP_TITLE_KEY = "title.sparkdlc.dio.the_world";

    // ---- the Final Carnival (最后的狂欢) ----
    public static final int CARNIVAL_FEEDS = 8;
    public static final int CARNIVAL_TICKS = 600;
    public static final int CARNIVAL_FEED_BONUS_TICKS = 600;
    public static final Identifier CARNIVAL_SPEED_MODIFIER_ID = SparkDLC.id("dio_final_carnival_speed");
    public static final double CARNIVAL_SPEED_BONUS = 0.30D;

    // ---- daylight (白天自燃) ----
    /** Seconds of sun that kill: the classic strike, and what empties a fresh pool. / 致死所需的日晒秒数：原模式的一击，也是耗尽一个完整血量池所需的时间。 */
    public static final int SUN_LETHAL_SECONDS = 20;
    /** Harmless visible fire, renewed every exposed second. / 无害的可见火焰，暴露的每一秒续上。 */
    public static final int SUN_IGNITE_TICKS = 30;
    public static final int SUN_CHECK_INTERVAL_TICKS = 20;

    /** Whether the {@code feeds}-th feed gives a time-stop charge (1, 4, 7, ...). / 第 {@code feeds} 次吸食是否给予一次时停充能（1、4、7…）。 */
    public static boolean feedGivesCharge(int feeds) {
        return feeds >= 1 && (feeds - 1) % FEEDS_PER_CHARGE == 0;
    }

    /** Charges after the {@code feeds}-th feed: a charge reached at the cap is lost. / 第 {@code feeds} 次吸食后的充能数：满额时到达的充能作废。 */
    public static int chargesAfterFeed(int charges, int feeds) {
        return feedGivesCharge(feeds) ? Math.min(MAX_TIME_STOP_CHARGES, charges + 1) : charges;
    }

    /** The feed that unlocks the Final Carnival: exactly the eighth. / 解锁最后的狂欢的那次吸食：恰好第八次。 */
    public static boolean feedUnlocksCarnival(int feeds) {
        return feeds == CARNIVAL_FEEDS;
    }

    /** 10 s, plus 0.5 s for every time stop this Dio has started before. / 10 秒，此前每成功发动一次再加 0.5 秒。 */
    public static int timeStopTicks(int uses) {
        return TIME_STOP_BASE_TICKS + TIME_STOP_TICKS_PER_USE * Math.max(0, uses);
    }

    /**
     * The mover rule of Dio's time stops (owner 2026-12-12: "计时员应该能在迪奥时停中移动（神父不行）"): a NoellesRoles Time
     * Keeper (real role) moves in a time stop whose owner is a real Dio. Only the Time Keeper: the Priest it may become
     * is another role and freezes like everyone else, and a Time Keeper stays frozen in anyone else's stop.
     * 迪奥时停的可行动规则（所有者 2026-12-12：“计时员应该能在迪奥时停中移动（神父不行）”）：真实职业为 NoellesRoles 计时员的玩家在
     * 发起者为真实迪奥的时停中能行动。只有计时员：它可能化为的神父是另一个职业，与其他人一样被冻结；在别人发起的时停中计时员仍被冻结。
     */
    public static boolean movesInDiosTimeStop(@Nullable Role player, @Nullable Role owner) {
        return isDio(owner) && NoellesRoleIds.isTimekeeper(player);
    }

    /** What a time-stop request meets, in this order. / 时停请求依次遇到的结果。 */
    public enum TimeStopVerdict { REFUSE, BUSY, COOLING_DOWN, NO_CHARGE, FEARED, TRY_START }

    /**
     * The gates of the time stop: the real role, an ACTIVE round, alive, not swallowed, not stunned, role skills not
     * blocked; then another time stop that runs (a short line, nothing spent), the cooldown, the charges, and Fear last.
     * 时停的各道门槛：真实职业、ACTIVE 回合、存活、未被吞下、未被眩晕、职业技能未被封锁；然后是正在进行的另一次时停（一行提示，
     * 不消耗任何东西）、冷却、充能，最后是恐惧。
     */
    public static TimeStopVerdict timeStopVerdict(boolean dio, boolean roundActive, boolean alive, boolean swallowed,
                                                  boolean stunned, boolean skillBlocked, boolean stopRunning,
                                                  boolean cooldownReady, int charges, boolean feared) {
        if (!dio || !roundActive || !alive || swallowed || stunned || skillBlocked) {
            return TimeStopVerdict.REFUSE;
        }
        if (stopRunning) {
            return TimeStopVerdict.BUSY;
        }
        if (!cooldownReady) {
            return TimeStopVerdict.COOLING_DOWN;
        }
        if (charges <= 0) {
            return TimeStopVerdict.NO_CHARGE;
        }
        return feared ? TimeStopVerdict.FEARED : TimeStopVerdict.TRY_START;
    }

    /** What a right-click on a body meets. / 右键尸体遇到的结果。 */
    public enum FeedVerdict { REFUSE, TOO_FAR, EATEN, START }

    /**
     * The gates of a feed: a living Dio of an ACTIVE round who is not feeding already, a real body (no fake body, no
     * body another feature hides, its owner really dead), within reach, not eaten before.
     * 吸食的各道门槛：ACTIVE 回合中存活且未在吸食的迪奥、真实的尸体（不是假尸体，不是被其他功能隐藏的尸体，其主人确已死亡）、
     * 距离之内、此前未被吸食。
     */
    public static FeedVerdict feedVerdict(boolean dio, boolean roundActive, boolean alive, boolean swallowed,
                                          boolean feeding, boolean realBody, boolean inRange, boolean eaten) {
        if (!dio || !roundActive || !alive || swallowed || feeding || !realBody) {
            return FeedVerdict.REFUSE;
        }
        if (!inRange) {
            return FeedVerdict.TOO_FAR;
        }
        return eaten ? FeedVerdict.EATEN : FeedVerdict.START;
    }

    /**
     * Whether a second in the open burns: day, nothing but air and barriers above the head, and no time stop running.
     * 这一秒在露天是否灼烧：白天、头顶之上只有空气与屏障、且没有时停在进行。
     */
    public static boolean sunBurns(boolean day, boolean covered, boolean timeStopped) {
        return day && !covered && !timeStopped;
    }

    /**
     * Health mode: what the {@code exposure}-th second of sun lands on each part, unarmoured, indexed by
     * {@link BodyPart#ordinal()}. Every part loses its base maximum over {@link #SUN_LETHAL_SECONDS} seconds, spread as
     * evenly as whole points allow, so a fresh pool dies on the 20th second, the second classic mode kills on; a longer
     * stay starts the same schedule again (the Incendiary Grenade's arithmetic).
     * 血量模式：第 {@code exposure} 秒日晒落在各部位上的无护甲伤害，按 {@link BodyPart#ordinal()} 索引。每个部位在
     * {@link #SUN_LETHAL_SECONDS} 秒内失去其基础上限，按整数尽量均摊，因此完整血量池在第 20 秒死亡，与原模式致死的那一秒相同；
     * 停留更久则重新开始同一节奏（燃烧手雷的算法）。
     */
    public static int[] sunPoints(int exposure) {
        int n = Math.floorMod(exposure - 1, SUN_LETHAL_SECONDS) + 1;
        BodyPart[] parts = BodyPart.values();
        int[] points = new int[parts.length];
        for (BodyPart part : parts) {
            int max = part.maxHealth();
            points[part.ordinal()] = max * n / SUN_LETHAL_SECONDS - max * (n - 1) / SUN_LETHAL_SECONDS;
        }
        return points;
    }

    /**
     * Whether a death starts the Final Carnival (see {@code DioCarnival}): unlocked, not yet used this round, a living
     * Dio of an ACTIVE round, and a death that is not forced, not trait-terminal, not one of position (a fall from the
     * train, an escape, drowning: it would kill again at once) and not that of a swallowed player.
     * 一次死亡是否开启最后的狂欢（见 {@code DioCarnival}）：已解锁、本局尚未用过、ACTIVE 回合中存活的迪奥，且这次死亡不是强制的、
     * 不是词条终结死因、不是位置性死亡（坠车、逃离、溺水：会立刻再次致死），也不是被吞下的玩家的死亡。
     */
    public static boolean carnivalAnswers(boolean roundActive, boolean alive, boolean unlocked, boolean spent,
                                          boolean active, boolean forced, boolean terminalReason,
                                          boolean positionalReason, boolean swallowed) {
        return roundActive && alive && unlocked && !spent && !active && !forced && !terminalReason
                && !positionalReason && !swallowed;
    }
}
