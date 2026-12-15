package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Stable Ferryman contract: identifiers, tuning values and pure gates (identifiers and numbers in, values out, no
 * world access). The passive, the pardon, the ferry and the shop all read these values and never redefine them.
 * 摆渡人的稳定契约：标识符、调优数值与纯规则判断（输入标识符与数值、输出结果，不访问世界）。
 * 被动、宽恕、摆渡与商店都只读取这些数值，不另行定义。
 */
public final class FerrymanRules {
    public static final Identifier ROLE_ID = SparkDLC.id("charon");
    public static final int COLOR = 0x547284;

    /**
     * The Lost Souls' own role id and cyan, shared by the sight marks and the name-tag cohort label.
     * 迷失的灵魂自身的职业 id 与青色，供视野描边与名牌同伙标签共用。
     */
    public static final Identifier LOST_SOUL_ID = SparkDLC.id("lost_soul");
    public static final int SOUL_TEAM_COLOR = 0x39E6D0;
    public static final String LOST_SOUL_COHORT_KEY = "game.tip.sparkdlc.lost_soul_cohort";

    /**
     * The Ferryman is never drawn below this population; it carries its own win condition, so small rounds keep it out.
     * Owner rule 2026-12-13: sixteen players from now on (it was eight), because below that the ferry economy and the
     * one-soul-per-six-players quota leave the role too thin to play.
     * 低于该人数时不抽取摆渡人：它自带胜利条件，小对局不放入。所有者规则 2026-12-13：即日起为 16 人（原为 8），
     * 因为再少的话摆渡经济与「每 6 名玩家一具」的名额都让这个身份薄到无法成局。
     */
    public static final int MIN_PLAYERS = 16;

    /** The ability key is armed 60 s after the round starts and 5 s after a successful block. / 技能键开局 60 秒冷却，成功格挡后 5 秒。 */
    public static final int INITIAL_COOLDOWN_TICKS = 60 * 20;
    public static final int PARDON_COOLDOWN_TICKS = 5 * 20;

    /**
     * Pressing the key with no lethal hit to refuse is a whiff: the longer cooldown teaches the Charon to hold it, and
     * stops the key from being a free "is anything about to kill me" probe.
     * 没有致命伤可拒绝时按键就算空放：更长的冷却让摆渡人学会留住技能，也让它不再是"是不是有人要杀我"的免费探针。
     */
    public static final int PARDON_WHIFF_COOLDOWN_TICKS = 15 * 20;

    /** Press window after a lethal hit (1.5 s). / 致命一击后的按键窗口（1.5 秒）。 */
    public static final int PARDON_WINDOW_TICKS = 30;

    /**
     * The mark lands 1.5 s after a successful block, not at the moment of the block: the attacker keeps a short window
     * to answer the Charon before the glance settles on them. Kept shorter than {@link #PARDON_COOLDOWN_TICKS}, so the
     * one pending mark has always landed before the next block can schedule another.
     * 标记在成功格挡后 1.5 秒才落下，而不是格挡的瞬间：攻击者因此还有一小段时间回应摆渡人，之后「瞥视」才落到他身上。必须短于
     * {@link #PARDON_COOLDOWN_TICKS}，这样唯一的待落标记总会在下一次格挡排定新标记之前落下。
     */
    public static final int GAZE_MARK_DELAY_TICKS = 30;

    /** A body stays "fresh" (highlighted, ferriable) for 60 s after death. / 尸体在死亡后 60 秒内保持新鲜（高亮、可摆渡）。 */
    public static final int FRESH_BODY_TICKS = 60 * 20;

    /** Ferry reach and pay. / 摆渡距离与报酬。 */
    public static final double FERRY_RANGE = 4.0;
    public static final double FERRY_RANGE_SQUARED = FERRY_RANGE * FERRY_RANGE;
    public static final int FERRY_GOLD = 50;
    public static final int MERCY_BREAK_GOLD = 50;
    /** Every successful ferry starts a 5 s cooldown on the secondary key. / 每次成功摆渡都会让第二技能键进入 5 秒冷却。 */
    public static final int FERRY_COOLDOWN_TICKS = 5 * 20;

    /** A feigning player hears a heartbeat every this many ticks until the feign ends (owner 2026-12-06). */
    /** 假死中的玩家每隔这么多刻听到一次心跳，直到假死结束（所有者 2026-12-06）。 */
    public static final int FEIGN_HEARTBEAT_INTERVAL_TICKS = 30;

    /**
     * Whether a feign that ends at {@code untilTick} beats on {@code now}: every full interval after its start, never on
     * the start tick itself (the start plays that beat).
     * 在 {@code untilTick} 结束的假死是否在 {@code now} 这一刻跳动：从开始起每满一个间隔跳一次，开始那一刻本身除外（由开始时播放）。
     */
    public static boolean isFeignHeartbeatTick(long now, long untilTick) {
        long elapsed = now - (untilTick - FEIGN_TICKS);
        return elapsed > 0 && elapsed % FEIGN_HEARTBEAT_INTERVAL_TICKS == 0;
    }

    /** Second hit on a marked attacker: 10 s of feign death, invisible to instinct for 5 s after it ends. */
    /** 被标记者再次攻击摆渡人：10 秒假死，结束后 5 秒内本能透视不到。 */
    public static final int FEIGN_TICKS = 10 * 20;
    public static final int FEIGN_INSTINCT_BLOCK_TICKS = 5 * 20;

    /**
     * Wathe deaths the Charon never holds, neither with a pardon window nor with a gaze feign: the train fall (Wathe
     * re-kills every tick below the play area, crediting the last attacker), a disconnect, the vanilla-death safety net
     * and drowning. None is an attack the Charon could answer, and a held one would only replay or repeat.
     * 摆渡人从不扣住的 Wathe 死亡，宽恕窗口与「瞥视」假死都不适用：坠车（玩家低于游戏区时 Wathe 每刻重新击杀并记给最后的
     * 攻击者）、断线、原版死亡兜底与溺水。它们都不是摆渡人能回应的攻击，扣住只会被重放或重复触发。
     */
    public static final Set<Identifier> UNHELD_DEATH_REASONS = Set.of(
            GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
            GameConstants.DeathReasons.ESCAPED,
            GameConstants.DeathReasons.VANILLA_DEATH,
            GameConstants.DeathReasons.DROWNED
    );

    /**
     * Reasons the marked attacker's fake corpse may show: common Wathe-core murder reasons only, mirroring the Fiend's
     * periodic pool (owner decision: the Charon's feign stays standalone, so the pool is copied, not shared). A
     * Charon-specific reason would tell every body reader (Coroner, dead spectators) that the body is a feign.
     * 被标记者假尸体可显示的死因：只取 Wathe 本体的常见谋杀死因，与魔人的定时死因池一致（所有者决定摆渡人的假死独立实现，
     * 因此复制而非共用）。摆渡人专属的死因会让所有能读取尸体的人（验尸官、已死亡的旁观者）看出这是假死。
     */
    public static final List<Identifier> FEIGN_CORPSE_REASONS = List.of(
            GameConstants.DeathReasons.KNIFE,
            GameConstants.DeathReasons.GUN,
            GameConstants.DeathReasons.POISON,
            GameConstants.DeathReasons.BAT
    );

    /** Shop. / 商店。 */
    public static final int MOMENT_PRICE = 250;
    public static final int CROWBAR_PRICE = 25;
    public static final String MOMENT_SHOP_ENTRY_ID = "sparkdlc_ferryman_moment";
    public static final String CROWBAR_SHOP_ENTRY_ID = "sparkdlc_ferryman_crowbar";

    /** Lost Soul revival: one body per 6 players in the round, at least one. / 亡魂时刻复活数量：每 6 名玩家 1 具，至少 1 具。 */
    public static final int SOUL_PLAYERS_PER_BODY = 6;

    private FerrymanRules() {
    }

    /** Exact-role gate; never inferred from faction or namespace. / 仅按精确职业判断，不从阵营或命名空间推断。 */
    public static boolean isFerryman(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * Exact-role gate for the Lost Soul, the role the Soul Moment writes on the players it raises. A player re-roled
     * by another system is not a Lost Soul any more, so the moment does not credit it by name.
     * 迷失的灵魂的精确职业判定，即亡魂时刻为它复活的玩家写入的职业。被其他系统改写职业的玩家不再是迷失的灵魂，时刻不会按
     * 名字把它计为胜者。
     */
    public static boolean isLostSoul(@Nullable Role role) {
        return role != null && LOST_SOUL_ID.equals(role.identifier());
    }

    public static boolean canPardon(int cooldownTicks) {
        return cooldownTicks <= 0;
    }

    /** False for the {@link #UNHELD_DEATH_REASONS}; a missing reason may be held. / 不扣住的死因返回 false；缺失死因可扣住。 */
    public static boolean isHeldReason(@Nullable Identifier deathReason) {
        return deathReason == null || !UNHELD_DEATH_REASONS.contains(deathReason);
    }

    /**
     * Whether the Charon may hold this kill at all (pardon window or gaze feign). A forced kill ignores a cancel, so it
     * is never held (no window, no feign, no gaze spent); neither is a trait-terminal reason, a kill with no
     * attacker or by the Charon itself, an unheld Wathe reason, or the window's own replay.
     * 摆渡人能否扣住这次击杀（宽恕窗口或「瞥视」假死）。强制击杀无视取消，因此从不扣住（不开窗口、不假死、不消耗瞥视）；
     * 词条终结死因、没有攻击者或由摆渡人自己造成的击杀、不扣住的 Wathe 死因以及窗口自身的重放同样不扣住。
     */
    public static boolean mayHoldKill(boolean replaying, boolean force, boolean terminal, boolean hasKiller,
                                      boolean selfKill, @Nullable Identifier deathReason) {
        return !replaying && !force && !terminal && hasKiller && !selfKill && isHeldReason(deathReason);
    }

    /**
     * Whether a marked attacker can fall into the feign now (the Fiend's start gate, mirrored): an ACTIVE round, the
     * attacker playing and alive and standing in the world (not a spectator, not creative), not already feigning, not
     * swallowed by a Taotie, and not held by another session that owns its camera, body or game mode (Rift Gate,
     * Kidnapper control, Raven Form, Seeker remote session). When it cannot, the hit falls back to the plain pardon.
     * 被标记者此刻能否陷入假死（照搬魔人的开始条件）：ACTIVE 回合，攻击者在局内存活且站在世界中（非旁观、非创造），尚未假死，
     * 未被饕餮吞下，也未被其他占用其视角、身体或游戏模式的状态控制（裂隙门、绑匪控制、化鸦、搜寻者远程会话）。不能时，
     * 这一击回到普通宽恕逻辑。
     */
    public static boolean canFeign(boolean gameActive, boolean playingAndAlive, boolean inWorld, boolean feigning,
                                   boolean swallowed, boolean otherSession) {
        return gameActive && playingAndAlive && inWorld && !feigning && !swallowed && !otherSession;
    }

    /**
     * Whether a round reset changes anything the owner's client holds (both mark sets, the pardon cooldown that becomes
     * {@link #INITIAL_COOLDOWN_TICKS}, the ferry cooldown that becomes 0), compared with the values before the reset.
     * The pardon window is server-only and never synced, so it is not part of the answer.
     * 换局重置是否改变了拥有者客户端持有的任何值（两组标记、变为 {@link #INITIAL_COOLDOWN_TICKS} 的宽恕冷却、变为 0 的
     * 摆渡冷却），与重置前的值比较。宽恕窗口只在服务端、从不同步，因此不计入。
     */
    public static boolean roundResetChanges(int gazeCount, int ferriedCount, int cooldownTicks,
                                            int ferryCooldownTicks) {
        return gazeCount != 0 || ferriedCount != 0 || cooldownTicks != INITIAL_COOLDOWN_TICKS
                || ferryCooldownTicks != 0;
    }

    /** One believable reason for the fake corpse. / 为假尸体抽取一个可信的死因。 */
    public static Identifier feignCorpseReason(RandomGenerator random) {
        return FEIGN_CORPSE_REASONS.get(random.nextInt(FEIGN_CORPSE_REASONS.size()));
    }

    public static boolean isFreshBody(long now, long deathGameTime) {
        return now - deathGameTime <= FRESH_BODY_TICKS;
    }

    public static boolean inFerryRange(double squaredDistance) {
        return squaredDistance <= FERRY_RANGE_SQUARED;
    }

    /** Number of Lost Souls one purchase may revive. / 一次购买可复活的迷失灵魂数量。 */
    public static int soulCount(int totalPlayers) {
        return Math.max(1, totalPlayers / SOUL_PLAYERS_PER_BODY);
    }
}
