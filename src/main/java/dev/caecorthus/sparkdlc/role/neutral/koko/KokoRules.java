package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveOutcome;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Pure rules of 泽渡可可 Sawatari Koko ({@code sparkdlc:koko}, contributed in PR #223, rebuilt in review and reworked
 * on the owner spec of 2026-12-04), a neutral streamer in colour {@code A296CC}.
 * <ul>
 *   <li>Live stream (the tablet's LIVE button or the shared ability key, {@code sparkdlc:use_koko_stream}): 60 mana,
 *   then one random minigame (snake, pong, crossing) played on her screen against the server's simulation. Success
 *   pays 50 traffic per split-screen holder (100 when cheered) and lets her held instinct key show every living
 *   player for 15 s; failure pays 25 per holder (both halved, owner 2026-12-05); closing it or an abort pays nothing. Every end starts the 30 s
 *   stream cooldown; 60 s at the deal.</li>
 *   <li>Corpse stream (right-click a corpse): the clicked body glows for everyone for 50 s, +20 mana (never past her
 *   natural cap) and +100 traffic, once per dead player, its own 30 s cooldown, refused while live.</li>
 *   <li>Win threshold: round players / 4 * 100 + 500 traffic. Since the owner spec of 2026-12-13 she no longer wins
 *   alone: once she has reached it this round (latched, spending traffic afterwards does not undo it) she wins with
 *   whichever of the civilians, the killers, the witch faction or Team Jiahao wins the round, if she is alive at its
 *   end. Half of it unlocks a Speed III she toggles with her Role Skill 2 key, kept for the round.</li>
 *   <li>Shop: the Split Screen for 25 coins and the lightstick for 200 traffic (single use: the next stream is hard).
 *   +50 coins and +20 mana per task; she sees her coins. She starts with one neutral master key. Every living Split
 *   Screen holder earns 25 coins when one of her streams succeeds, and a holder's Split Screen passes to the player
 *   who kills them, like the Grand Witch's witch factor (2026-12-13).</li>
 *   <li>Mana follows the Murderous Witch's natural regeneration ({@code WitchManaRules}): 1 per 2 s up to 150,
 *   nothing at the deal.</li>
 * </ul>
 * She is a mana role, never a Witch-skill role: nothing of hers is drawn in the {@code gui.sparkdlc.skills} panel.
 * 泽渡可可（{@code sparkdlc:koko}，由 PR #223 贡献、审核时重建，并按所有者 2026-12-04 的规格重做）的纯规则：中立直播主，
 * 身份色 {@code A296CC}。
 * <ul>
 *   <li>直播（平板 LIVE 按钮或共享技能键，{@code sparkdlc:use_koko_stream}）：60 魔力，随后在她的屏幕上进行一局随机小游戏
 *   （贪吃蛇、弹球板、过马路），由服务端模拟判定。成功时每名小分屏持有者 +100 流量（应援后 200），并在 15 秒内按住本能键可
 *   看到所有存活玩家；失败时每名持有者 +50；主动关闭或被中断没有流量。每次结束都开始 30 秒直播冷却；发牌后为 60 秒。</li>
 *   <li>尸体直播（右键尸体）：被点中的尸体对所有人发光 50 秒，+20 魔力（不超过自然上限）与 +100 流量，每名死者一次，独立的
 *   30 秒冷却，直播中不可用。</li>
 *   <li>获胜阈值：本局人数 / 4 × 100 + 500 流量。按所有者 2026-12-13 的规格，她不再独自获胜：本局流量一旦达到过该值（锁存，
 *   之后花掉流量也不会撤销），只要对局结束时她仍存活，就跟随好人、杀手、魔女阵营或嘉豪阵营中获胜的一方一同获胜。达到一半时
 *   解锁速度 III，用职业技能 2 键开关，本局保留。</li>
 *   <li>商店：小分屏 25 金币，应援棒 200 流量（一次性：下一场直播为困难）。每个任务 +50 金币、+20 魔力；她能看到金币。开局
 *   持有一把中立万能钥匙。她的直播每成功一次，每名存活的小分屏持有者获得 25 金币；持有者被击杀时，小分屏像大魔女的魔女因子
 *   一样转给击杀者（2026-12-13）。</li>
 *   <li>魔力恢复与杀意魔女相同（见 {@code WitchManaRules}）：每 2 秒 1 点、上限 150，开局为 0。</li>
 * </ul>
 * 她是魔力职业，但从来不是魔女技能职业：她的任何内容都不会出现在 {@code gui.sparkdlc.skills} 面板里。
 */
public final class KokoRules {
    public static final Identifier ROLE_ID = SparkDLC.id("koko");
    public static final Identifier LIGHTSTICK_ID = SparkDLC.id("koko_lightstick");
    public static final Identifier SPLIT_SCREEN_ID = SparkDLC.id("koko_split_screen");
    /** Forced-cooldown store id for the stream cooldown. / 直播冷却的强制冷却存储 id。 */
    public static final Identifier STREAM_SKILL_ID = SparkDLC.id("koko_stream");
    /** Shop entry id of the lightstick; unique to her shop. / 应援棒的商店条目 id，只出现在她的商店。 */
    public static final String LIGHTSTICK_SHOP_ENTRY_ID = "sparkdlc:koko_lightstick";
    /** Shop entry id of the Split Screen; unique to her shop. / 小分屏的商店条目 id，只出现在她的商店。 */
    public static final String SPLIT_SCREEN_SHOP_ENTRY_ID = "sparkdlc:koko_split_screen";

    public static final int COLOR = 0xA296CC;
    /** Opaque outline colour of the players her instinct key shows. / 她的本能键显示的玩家描边颜色（不透明）。 */
    public static final int OUTLINE_COLOR = 0xFF000000 | COLOR;
    /**
     * Below Wathe's {@code skip()} (100), like the witch instinct: Last Stand, a hidden Survival Master, a floating
     * Hanna and every other hard skip still win.
     * 低于 Wathe 的 {@code skip()}（100），与魔女本能相同：背水一战、被遮挡的生存大师、浮游中的汉娜等硬跳过仍然优先。
     */
    public static final int OUTLINE_PRIORITY = 90;

    /** Sprint cap: Wathe's passenger 10 s. / 体力上限：Wathe 乘客的 10 秒。 */
    public static final int MAX_SPRINT_TICKS = 10 * 20;

    public static final int STREAM_MANA = 60;
    public static final int INITIAL_COOLDOWN_TICKS = 60 * 20;
    /** After every end of a stream (success, failure, closed, aborted). / 每场直播结束之后（成功、失败、关闭、中断）。 */
    public static final int COOLDOWN_TICKS = 30 * 20;
    /** How long a successful stream lets her instinct key show everyone. / 直播成功后本能键可看到所有人的时长。 */
    public static final int INSTINCT_ALL_TICKS = 15 * 20;
    /**
     * Longest stream, in server ticks: past it the game counts as a FAILURE (coordinator 2026-12-04, not in the owner
     * spec). Snake and Pong end on their own, but she could wait on the Crossing sidewalk forever, keeping the stream
     * (and the viewers' windows) open and picking when the holders are counted. Every tuned game ends well inside it.
     * 直播最长时长（服务端刻）：超过即按失败结算（协调者 2026-12-04，不在所有者规格中）。贪吃蛇与弹球板会自行结束，但过马路
     * 她可以一直站在人行道上，让直播（以及观众的小窗）一直开着，并自选清点持有者的时机。调好的每个游戏都远在此之前结束。
     */
    public static final int STREAM_MAX_TICKS = 120 * 20;
    /**
     * Halved from 100 (and failure from 50) by the owner on 2026-12-05: a stream paid too much traffic.
     * 所有者于 2026-12-05 从 100 减半（失败从 50 减半）：直播给的流量太多。
     */
    public static final int SUCCESS_TRAFFIC_PER_HOLDER = 50;
    /** A cheered (hard) stream doubles the success payout only. / 应援（困难）直播只让成功奖励翻倍。 */
    public static final int HARD_SUCCESS_MULTIPLIER = 2;
    public static final int FAILURE_TRAFFIC_PER_HOLDER = 25;

    public static final int CORPSE_GLOW_TICKS = 50 * 20;
    public static final int CORPSE_TRAFFIC = 100;
    public static final int CORPSE_MANA = 20;
    /** The corpse stream's own cooldown, independent of the stream's. / 尸体直播自己的冷却，与直播冷却互不相干。 */
    public static final int CORPSE_COOLDOWN_TICKS = 30 * 20;

    /** Mana per completed task ({@code WitchManaRules.taskReward}). / 每完成一个任务获得的魔力。 */
    public static final int TASK_MANA = 20;
    /** Coins per completed task ({@code KokoEconomyService}). / 每完成一个任务获得的金币。 */
    public static final int TASK_COINS = 50;

    /**
     * Her two thresholds are derived from the round's player count, Wathe's synced round roster
     * ({@code GameWorldComponent.getAllPlayers}, so server and her HUD agree; PR #9, 2026-11-23): the win threshold is
     * {@code roundPlayers / WIN_TRAFFIC_PER_PLAYER * WIN_TRAFFIC_PER_GROUP + WIN_TRAFFIC_BASE} traffic (integer
     * division: 600 with 4 players, 700 with 8, 1000 with 20; reaching it lets her join the winning side since
     * 2026-12-13, {@link #joinsWinningSide}), the Speed III unlock at half of that.
     * 她的两个阈值由本局人数决定，取 Wathe 已同步的本局名单（{@code GameWorldComponent.getAllPlayers}，服务端与她的 HUD
     * 因此一致；PR #9，2026-11-23）：获胜阈值为「本局人数 / {@link #WIN_TRAFFIC_PER_PLAYER} ×
     * {@link #WIN_TRAFFIC_PER_GROUP} + {@link #WIN_TRAFFIC_BASE}」流量（整数除法：4 人 600，8 人 700，20 人 1000；自
     * 2026-12-13 起达到它后可跟随获胜方一同获胜，{@link #joinsWinningSide}），达到该值的一半解锁速度 III。
     */
    public static final int WIN_TRAFFIC_BASE = 500;
    /** Players per group: every full group of this many raises the win threshold. / 每组人数：每满这么多人，获胜阈值升一档。 */
    public static final int WIN_TRAFFIC_PER_PLAYER = 4;
    /**
     * Traffic each full group adds (PR #10, 2026-11-24): PR #9 added a single point per four players, which was
     * invisible in a 6–20 player lobby.
     * 每满一组增加的流量（PR #10，2026-11-24）：PR #9 每四人只加一点，在 6–20 人的房间里几乎看不出来。
     */
    public static final int WIN_TRAFFIC_PER_GROUP = 100;
    /** Speed III. / 速度 III。 */
    public static final int SPEED_AMPLIFIER = 2;

    /** Split Screen: 25 coins, a normal Wathe coin entry. / 小分屏：25 金币，Wathe 普通金币条目。 */
    public static final int SPLIT_SCREEN_PRICE = 25;
    /** Lightstick: 200 traffic (owner 2026-12-04). / 应援棒：200 流量（所有者 2026-12-04）。 */
    public static final int LIGHTSTICK_PRICE = 200;
    /** How often the server recomputes her split-screen holders. / 服务端重新统计小分屏持有者的间隔。 */
    public static final int SPLIT_SCREEN_REFRESH_TICKS = 10;
    /**
     * Coins each living Split Screen holder earns when one of her streams succeeds (owner 2026-12-13); a failure pays
     * nothing.
     * 她的直播每成功一次，每名存活的小分屏持有者获得的金币（所有者 2026-12-13）；失败没有。
     */
    public static final int HOLDER_SUCCESS_COINS = 25;

    private KokoRules() {
    }

    public static boolean isKoko(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /** What the server does with a go-live request. / 服务端如何处理一次开播请求。 */
    public enum StreamVerdict {
        /** Go live. / 开播。 */
        USE,
        /** Refuse and tell her she lacks mana. / 拒绝并提示魔力不足。 */
        NO_MANA,
        /** Refuse with the Fear feedback. / 拒绝并给出恐惧反馈。 */
        FEARED,
        /** Refuse silently. / 静默拒绝。 */
        REFUSE
    }

    /**
     * Pure gate for {@code sparkdlc:use_koko_stream}. Role, round and control gates refuse silently; then readiness
     * (also refused while live), then Fear, then mana, so a blocked or cooling request never reports a mana problem.
     * {@code sparkdlc:use_koko_stream} 的纯判定。职业、回合与受控门槛静默拒绝；其后依次是就绪（直播中同样拒绝）、恐惧、魔力，
     * 因此被拦截或冷却中的请求不会提示魔力问题。
     */
    public static StreamVerdict streamVerdict(boolean koko, boolean roundActive, boolean aliveParticipant,
                                              boolean controlled, boolean live, boolean ready, boolean feared,
                                              boolean hasMana) {
        if (!koko || !roundActive || !aliveParticipant || controlled || live || !ready) {
            return StreamVerdict.REFUSE;
        }
        if (feared) {
            return StreamVerdict.FEARED;
        }
        return hasMana ? StreamVerdict.USE : StreamVerdict.NO_MANA;
    }

    /** What the server does with a right-click on a corpse. / 服务端如何处理一次对尸体的右键。 */
    public enum CorpseVerdict {
        /** Stream the corpse. / 直播这具尸体。 */
        USE,
        /** Not hers to answer: the click goes on to whatever else handles it. / 不由她处理：点击交给其他处理者。 */
        PASS,
        /** Refuse with the Fear feedback. / 拒绝并给出恐惧反馈。 */
        FEARED,
        /** Refuse: she is live. / 拒绝：正在直播。 */
        LIVE,
        /** Refuse: the corpse-stream cooldown is running. / 拒绝：尸体直播冷却中。 */
        COOLING,
        /** Refuse: she already streamed this player's corpse. / 拒绝：这名死者的尸体已经直播过。 */
        ALREADY_STREAMED
    }

    /**
     * Pure gate for the corpse stream. Role, round, control and aim gates pass the click on untouched; then Fear, the
     * running stream, the corpse stream's own cooldown ({@link #CORPSE_COOLDOWN_TICKS}) and the once-per-body rule
     * each refuse with their own line. It costs no mana; it pays some ({@link #CORPSE_MANA}).
     * 尸体直播的纯判定。职业、回合、受控与瞄准门槛把点击原样放行；其后恐惧、直播中、尸体直播自己的冷却
     * （{@link #CORPSE_COOLDOWN_TICKS}）与“每具尸体一次”各自给出拒绝提示。不消耗魔力，反而给予魔力（{@link #CORPSE_MANA}）。
     */
    public static CorpseVerdict corpseVerdict(boolean koko, boolean roundActive, boolean aliveParticipant,
                                              boolean controlled, boolean bodyInReach, boolean feared, boolean live,
                                              boolean ready, boolean alreadyStreamed) {
        if (!koko || !roundActive || !aliveParticipant || controlled || !bodyInReach) {
            return CorpseVerdict.PASS;
        }
        if (feared) {
            return CorpseVerdict.FEARED;
        }
        if (live) {
            return CorpseVerdict.LIVE;
        }
        if (!ready) {
            return CorpseVerdict.COOLING;
        }
        return alreadyStreamed ? CorpseVerdict.ALREADY_STREAMED : CorpseVerdict.USE;
    }

    /**
     * Mana a corpse stream adds: {@link #CORPSE_MANA}, but never past her natural cap ({@code cap}); 0 at or above it.
     * 一次尸体直播增加的魔力：{@link #CORPSE_MANA}，但不超过她的自然上限（{@code cap}）；已达到或超过上限时为 0。
     */
    public static int corpseManaGain(int mana, int cap) {
        return Math.clamp((long) cap - Math.max(0, mana), 0, CORPSE_MANA);
    }

    /**
     * Traffic a finished stream pays with {@code holders} split-screen holders alive at settlement: success 50 each
     * (100 when hard), failure 25 each (hard does not change it), anything else (still running) nothing. CLOSED and
     * ABORTED never reach this: they pay nothing.
     * 结算时有 {@code holders} 名存活的小分屏持有者时，一场结束的直播给予的流量：成功每人 50（困难 100），失败每人 25（困难
     * 不影响），其他情况（仍在进行）为 0。CLOSED 与 ABORTED 不会走到这里：它们没有流量。
     */
    public static int trafficFor(KokoLiveOutcome outcome, int holders, boolean hard) {
        int count = Math.max(0, holders);
        return switch (outcome) {
            case SUCCESS -> count * SUCCESS_TRAFFIC_PER_HOLDER * (hard ? HARD_SUCCESS_MULTIPLIER : 1);
            case FAILURE -> count * FAILURE_TRAFFIC_PER_HOLDER;
            case RUNNING -> 0;
        };
    }

    /** Traffic needed to win this round. / 本局获胜所需的流量。 */
    public static int winTraffic(int roundPlayers) {
        return Math.max(1, roundPlayers) / WIN_TRAFFIC_PER_PLAYER * WIN_TRAFFIC_PER_GROUP + WIN_TRAFFIC_BASE;
    }

    /** Traffic that unlocks Speed III, half of the win threshold. / 解锁速度 III 所需的流量，为获胜阈值的一半。 */
    public static int speedTraffic(int roundPlayers) {
        return winTraffic(roundPlayers) / 2;
    }

    /**
     * Whether Speed III unlocks now: not yet unlocked and holding {@link #speedTraffic}. Once unlocked it stays for
     * the round, whatever she spends.
     * 速度 III 是否在此刻解锁：尚未解锁且流量达到 {@link #speedTraffic}。解锁后本局保留，花掉流量也不会失去。
     */
    public static boolean unlocksSpeed(boolean unlocked, int traffic, int roundPlayers) {
        return !unlocked && traffic >= speedTraffic(roundPlayers);
    }

    /** What the server does with a Speed toggle request. / 服务端如何处理一次速度开关请求。 */
    public enum SpeedToggleVerdict {
        /** Flip it. / 切换。 */
        TOGGLE,
        /** Refuse and tell her it is still locked. / 拒绝并提示尚未解锁。 */
        LOCKED,
        /** Refuse with the Fear feedback. / 拒绝并给出恐惧反馈。 */
        FEARED,
        /** Refuse silently. / 静默拒绝。 */
        REFUSE
    }

    /**
     * Pure gate for {@code sparkdlc:koko_speed_toggle}: a living, uncontrolled real Koko in an ACTIVE round, then
     * Fear, then the unlock.
     * {@code sparkdlc:koko_speed_toggle} 的纯判定：ACTIVE 回合中存活、未受控的真实可可，其后依次是恐惧与解锁。
     */
    public static SpeedToggleVerdict speedToggleVerdict(boolean koko, boolean roundActive, boolean aliveParticipant,
                                                        boolean controlled, boolean feared, boolean unlocked) {
        if (!koko || !roundActive || !aliveParticipant || controlled) {
            return SpeedToggleVerdict.REFUSE;
        }
        if (feared) {
            return SpeedToggleVerdict.FEARED;
        }
        return unlocked ? SpeedToggleVerdict.TOGGLE : SpeedToggleVerdict.LOCKED;
    }

    /**
     * Whether her win threshold latches now: not yet reached this round and holding {@link #winTraffic}. Like the
     * Speed III unlock it stays for the round, whatever she spends afterwards (owner 2026-12-13).
     * 她的获胜阈值是否在此刻锁存：本局尚未达到过，且流量达到 {@link #winTraffic}。与速度 III 解锁一样本局保留，之后花掉多少
     * 流量都不会撤销（所有者 2026-12-13）。
     */
    public static boolean reachesWinTraffic(boolean reached, int traffic, int roundPlayers) {
        return !reached && traffic >= winTraffic(roundPlayers);
    }

    /**
     * The side that won the round, as far as she is concerned (owner 2026-12-13): the four sides she can win with, and
     * {@link #OTHER} for every other win (a neutral's solo win, the Loose End, the Murderous Witch's faction …).
     * 就她而言本局获胜的一方（所有者 2026-12-13）：她可以跟随获胜的四方，以及其他所有胜利（中立的独自胜利、孤注一掷者、
     * 杀意魔女阵营……）的 {@link #OTHER}。
     */
    public enum WinningSide {
        /** 好人: Wathe's PASSENGERS, or TIME (the train arrived). / 好人：Wathe 的 PASSENGERS，或 TIME（列车到站）。 */
        CIVILIANS,
        /** 杀手: Wathe's KILLERS. / 杀手：Wathe 的 KILLERS。 */
        KILLERS,
        /** 魔女: the {@code sparkdlc:witch} custom faction win. / 魔女：{@code sparkdlc:witch} 自定义阵营胜利。 */
        WITCHES,
        /** 嘉豪: Team Jiahao's neutral win. / 嘉豪：嘉豪阵营的中立胜利。 */
        TEAM_JIAHAO,
        /** Any other win. / 其他任何胜利。 */
        OTHER
    }

    /**
     * The side of a round-end status: PASSENGERS and TIME are the civilians', KILLERS the killers'; a NEUTRAL win is
     * Team Jiahao's when a Team Jiahao row won it ({@code teamJiahaoWon}); every other status is {@link WinningSide#OTHER}.
     * A custom faction win is also written as NEUTRAL, so the witch faction is answered by {@link #factionSide} instead.
     * 回合结束状态对应的一方：PASSENGERS 与 TIME 属于好人，KILLERS 属于杀手；NEUTRAL 胜利在嘉豪阵营的行获胜时
     * （{@code teamJiahaoWon}）属于嘉豪阵营；其他状态均为 {@link WinningSide#OTHER}。自定义阵营胜利也写作 NEUTRAL，因此魔女
     * 阵营由 {@link #factionSide} 判断。
     */
    public static WinningSide statusSide(@Nullable GameFunctions.WinStatus status, boolean teamJiahaoWon) {
        if (status == null) {
            return WinningSide.OTHER;
        }
        return switch (status) {
            case PASSENGERS, TIME -> WinningSide.CIVILIANS;
            case KILLERS -> WinningSide.KILLERS;
            case NEUTRAL -> teamJiahaoWon ? WinningSide.TEAM_JIAHAO : WinningSide.OTHER;
            default -> WinningSide.OTHER;
        };
    }

    /**
     * The side of a custom faction win: the witch faction ({@code sparkdlc:witch}) is {@link WinningSide#WITCHES};
     * every other faction (the Murderous Witch's included) is {@link WinningSide#OTHER}.
     * 自定义阵营胜利对应的一方：魔女阵营（{@code sparkdlc:witch}）为 {@link WinningSide#WITCHES}；其他阵营（包括杀意魔女的）
     * 均为 {@link WinningSide#OTHER}。
     */
    public static WinningSide factionSide(@Nullable Identifier faction) {
        return SparkDlcFactions.WITCH.equals(faction) ? WinningSide.WITCHES : WinningSide.OTHER;
    }

    /**
     * Her only win since 2026-12-13: alive at the round's end, her threshold reached this round, and the round won by
     * one of the four sides she follows. She never wins alone and never blocks anybody.
     * 自 2026-12-13 起她唯一的胜利：对局结束时存活、本局达到过阈值，且本局由她跟随的四方之一获胜。她从不独自获胜，也不阻止任何人。
     */
    public static boolean joinsWinningSide(WinningSide side, boolean aliveAtEnd, boolean reachedWinTraffic) {
        return side != WinningSide.OTHER && aliveAtEnd && reachedWinTraffic;
    }

    /**
     * Coins each living Split Screen holder earns from a settled stream: {@link #HOLDER_SUCCESS_COINS} on SUCCESS,
     * nothing otherwise (hard does not change it).
     * 一场已结算的直播给每名存活的小分屏持有者的金币：SUCCESS 为 {@link #HOLDER_SUCCESS_COINS}，其他为 0（困难不影响）。
     */
    public static int holderCoinsFor(KokoLiveOutcome outcome) {
        return outcome == KokoLiveOutcome.SUCCESS ? HOLDER_SUCCESS_COINS : 0;
    }

    /** What happens to a dead player's Split Screens. / 死者的小分屏如何处理。 */
    public enum KillTransfer {
        /** Nothing: not a real death, or no Split Screen. / 什么也不做：不是真正的死亡，或没有小分屏。 */
        KEEP,
        /** Taken from the victim; one copy goes to the killer. / 从死者身上取走；一份交给击杀者。 */
        TRANSFER,
        /** Taken from the victim and lost: the killer may not receive it. / 从死者身上取走并作废：击杀者不能接收。 */
        LOSE
    }

    /**
     * Split Screen on a kill, mirroring the witch factor (owner 2026-12-13, "小分屏现在会跟魔女因子一样击杀传递"): a confirmed
     * death (not one the Last Stand trait intercepted) of a player who holds any copy takes every copy from them. The
     * killer receives one when it is another living, unswallowed participant of an ACTIVE round ({@code killerEligible},
     * which a missing, self, dead, offline or other-world killer fails), is not a Koko (she cannot hold one as a viewer,
     * as for a hand-over), holds none yet (one per holder, as one factor per carrier) and has a free hotbar slot; else
     * the copies are lost, as a factor with no eligible killer is.
     * 击杀时的小分屏，对齐魔女因子（所有者 2026-12-13，“小分屏现在会跟魔女因子一样击杀传递”）：持有任意一份小分屏的玩家确认死亡
     * （不是被背水一战词条拦截的死亡）时，其所有小分屏都被取走。击杀者是 ACTIVE 回合中另一名存活、未被吞下的参与者
     * （{@code killerEligible}；没有击杀者、自杀、击杀者已死亡、离线或在其他世界都不满足）、不是可可（她不能作为观众持有，与转交
     * 相同）、尚未持有（每人一份，如同每名携带者一个因子）且快捷栏有空位时，获得一份；否则这些小分屏作废，正如没有合格击杀者时的因子。
     */
    public static KillTransfer killTransfer(boolean confirmedDeath, boolean victimHolds, boolean killerEligible,
                                            boolean killerKoko, boolean killerHolds, boolean killerHasRoom) {
        if (!confirmedDeath || !victimHolds) {
            return KillTransfer.KEEP;
        }
        return killerEligible && !killerKoko && !killerHolds && killerHasRoom
                ? KillTransfer.TRANSFER : KillTransfer.LOSE;
    }

    /** One key per living final Koko. / 每名存活的最终可可只发一把钥匙。 */
    public static boolean receivesMasterKey(boolean hasRole, boolean dead, @Nullable Role finalRole,
                                            boolean alreadyHoldsKey) {
        return hasRole && !dead && isKoko(finalRole) && !alreadyHoldsKey;
    }

    /** What the server does when a Split Screen holder right-clicks a player. / 小分屏持有者右键玩家时服务端的处理。 */
    public enum GiveVerdict {
        /** Move the stack to the target. / 把物品转给对方。 */
        GIVE,
        /** The giver may not give now: refuse silently. / 赠送者此刻不能赠送：静默拒绝。 */
        REFUSE,
        /** The target is not a living participant. / 对方不是存活的参与者。 */
        INVALID_TARGET,
        /** The target is a Koko. / 对方是可可。 */
        KOKO,
        /** The target already holds one. / 对方已经持有一个。 */
        ALREADY_HOLDS,
        /** The target's hotbar is full. / 对方快捷栏已满。 */
        NO_ROOM
    }

    /**
     * Pure gate for giving a Split Screen: the giver is a living participant of an ACTIVE round (any holder, Koko or
     * not), the target a different living participant, not a Koko, not already holding one, with a free hotbar slot.
     * Every target refusal shows the same line to the giver, so a refusal never says which of them it was.
     * 赠送小分屏的纯判定：赠送者是 ACTIVE 回合中存活的参与者（任何持有者，无论是否为可可），对方是另一名存活的参与者、不是
     * 可可、尚未持有、快捷栏有空位。所有针对对方的拒绝都向赠送者显示同一句话，因此拒绝不会透露具体是哪一种。
     */
    public static GiveVerdict giveVerdict(boolean giverLiving, boolean targetLiving, boolean targetKoko,
                                          boolean targetHolds, boolean targetHasRoom) {
        if (!giverLiving) {
            return GiveVerdict.REFUSE;
        }
        if (!targetLiving) {
            return GiveVerdict.INVALID_TARGET;
        }
        if (targetKoko) {
            return GiveVerdict.KOKO;
        }
        if (targetHolds) {
            return GiveVerdict.ALREADY_HOLDS;
        }
        return targetHasRoom ? GiveVerdict.GIVE : GiveVerdict.NO_ROOM;
    }

    /**
     * Refusal of a lightstick use, in order: not a living Koko in an ACTIVE round, live, already cheered; null = use.
     * 使用应援棒的拒绝原因，按顺序：不是 ACTIVE 回合中存活的可可、正在直播、已经应援过；null 表示可以使用。
     */
    public static @Nullable String lightstickUseDenial(boolean livingKoko, boolean live, boolean cheered) {
        if (!livingKoko) {
            return "message.sparkdlc.koko.lightstick.unavailable";
        }
        if (live) {
            return "message.sparkdlc.koko.lightstick.live";
        }
        return cheered ? "message.sparkdlc.koko.lightstick.already_cheered" : null;
    }

    /**
     * Refusal of a lightstick purchase, in order: not a living participant, already cheered, already holding a
     * lightstick, no free shown slot (the hotbar, or the limited inventory's second row), not enough traffic; null = no
     * refusal. Every key takes no argument (Wathe shows deny reasons as plain translations).
     * 购买应援棒的拒绝原因，按顺序：不是存活的参与者、已经应援过、已持有应援棒、显示栏位（快捷栏，或受限物品栏的第二行）
     * 没有空位、流量不足；null 表示不拒绝。所有键都不带参数（Wathe 以纯翻译显示拒绝原因）。
     */
    public static @Nullable String lightstickDenial(boolean mayBuy, boolean cheered, boolean holdsLightstick,
                                                    boolean hasRoom, int traffic) {
        if (!mayBuy) {
            return "shop.error.sparkdlc.koko.unavailable";
        }
        if (cheered) {
            return "shop.error.sparkdlc.koko.already_cheered";
        }
        if (holdsLightstick) {
            return "shop.error.sparkdlc.koko.already_holds_lightstick";
        }
        if (!hasRoom) {
            return "shop.error.sparkdlc.koko.hotbar_full";
        }
        return traffic >= LIGHTSTICK_PRICE ? null : "shop.error.sparkdlc.koko.not_enough_traffic";
    }
}
