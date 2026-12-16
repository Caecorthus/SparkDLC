package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import org.jetbrains.annotations.Nullable;

/**
 * Every number of the Rain-Prayer Village mode and its pure arithmetic (owner 2026-12-13, the two worlds 2026-12-15).
 * No Minecraft state is read here.
 * 祈雨村模式的全部数值与纯算术（所有者 2026-12-13，两个世界 2026-12-15）。这里不读取任何 Minecraft 状态。
 */
public final class RainVillageRules {
    /** How long the underworld lasts when the start command names no time, in minutes. / 开局命令未指定时里世界的时长（分钟）。 */
    public static final int DEFAULT_MINUTES = 10;
    public static final int MIN_PLAYERS = 2;
    /** Without a configured count the Sack Ghost is the only soul. / 未设定数量时，布袋鬼是唯一的怨魂。 */
    public static final int DEFAULT_SOULS = 1;
    /** A map's soul count that means "not set": the default applies. / 表示“未设定”的地图怨魂数：采用默认值。 */
    public static final int AUTO_SOULS = 0;
    /** The spawn points a map keeps for one side. / 一张地图为一个阵营保存的出生点上限。 */
    public static final int MAX_SPAWN_POINTS = 64;
    /**
     * Above the team fight's 100 ({@code TeamFightRules.INSTINCT_PRIORITY}), whose policy answers "skip" for every
     * Operator viewer in any mode, so that an Operator of this mode sees the own side.
     * 高于团队战的 100（{@code TeamFightRules.INSTINCT_PRIORITY}）：团队战的策略在任何模式下都会对干员观察者回答“跳过”，因此
     * 本模式的干员要看到己方阵营，就必须以更高的优先级作答。
     */
    public static final int INSTINCT_PRIORITY = 150;

    /** The surface world, unless a vote ends it earlier. / 表世界的时长，投票可提前结束。 */
    public static final int SURFACE_TICKS = 3 * 60 * 20;
    /** How long the surface's action bar first says what to do. / 表世界的动作栏先用多久说明要做什么。 */
    public static final int SURFACE_TASK_TICKS = 15 * 20;
    /** Wathe's fade at the switch: black above 40, one less each tick. / 切换时 Wathe 的黑幕：高于 40 为全黑，每 tick 减一。 */
    public static final int SWITCH_FADE = 60;

    /** Up to this many players a soul has the smallest life. / 不超过这么多玩家时，怨魂的生命最少。 */
    public static final int SMALL_ROUND = 8;
    /** From this many players on a soul has the largest life. / 达到这么多玩家后，怨魂的生命最多。 */
    public static final int LARGE_ROUND = 24;
    /** The Sack Ghost's HP in Operators' HP, smallest and largest. / 布袋鬼的血量（以干员血量为单位）的最小与最大倍数。 */
    public static final int GHOST_MIN_LIVES = 3;
    public static final int GHOST_MAX_LIVES = 5;
    /** The same for a Vengeful Spirit. / 怨灵的相应倍数。 */
    public static final int SPIRIT_MIN_LIVES = 1;
    public static final int SPIRIT_MAX_LIVES = 3;

    public static final int GHOST_RETURN_TICKS = 30 * 20;
    /** A Vengeful Spirit, and an Operator who comes back as one. / 怨灵，以及变成怨灵归来的干员。 */
    public static final int SPIRIT_RETURN_TICKS = 15 * 20;
    /** A player who joins, or joins again, in the middle of a round. / 在对局中途加入或重新加入的玩家。 */
    public static final int JOIN_RETURN_TICKS = 5 * 20;
    /** How long a soul who left still counts as there, so that a lost connection does not end the round. / 离开的怨魂仍被视为在场的时长，以免一次掉线就结束对局。 */
    public static final int AWAY_GRACE_TICKS = 60 * 20;

    /** How close to a dead one's place or to the altar an Operator kneels, in blocks. / 干员须在亡魂所在地或祭坛多近处蹲下（格）。 */
    public static final double RITE_RADIUS = 3.0D;
    /** How close an Operator comes to pick a fallen keepsake up, in blocks. / 干员走到多近会捡起掉落的信物（格）。 */
    public static final double PICK_UP_RADIUS = 1.5D;
    public static final int RELEASE_TICKS = 10 * 20;
    public static final int OFFER_TICKS = 3 * 20;
    public static final int FINALE_TICKS = 20 * 20;
    /** How often the action bar of a kneeling Operator is written anew. / 蹲下的干员，其动作栏多久重写一次。 */
    public static final int RITE_NOTE_TICKS = 10;

    /** The Sack Ghost keeps its role's own start balance instead. / 布袋鬼则保留其身份自身的开局余额。 */
    public static final int OPERATOR_COINS = 200;
    public static final int SPIRIT_COINS = 100;
    public static final int START_MANA = 100;

    private RainVillageRules() {
    }

    /**
     * How a round stands: undecided or won by a side; there is no draw.
     * 一局的局面：未分胜负，或某一阵营获胜；没有平局。
     */
    public enum Result {
        UNDECIDED(null),
        OPERATORS_WIN(RainVillageSide.OPERATORS),
        VENGEFUL_SOULS_WIN(RainVillageSide.VENGEFUL_SOULS);

        private final @Nullable RainVillageSide winner;

        Result(@Nullable RainVillageSide winner) {
            this.winner = winner;
        }

        /** The winning side, null while undecided. / 获胜的阵营；未分胜负时为 null。 */
        public @Nullable RainVillageSide winner() {
            return winner;
        }
    }

    /**
     * How many of {@code players} are Vengeful Souls: the map's {@code configured} count when an administrator set
     * one (above {@link #AUTO_SOULS}), else {@link #DEFAULT_SOULS}; never fewer than one and never so many that no
     * Operator is left ({@code players - 1}). A round of a single player, which Wathe does not start, has that
     * player as its one soul; no players, no souls.
     * {@code players} 名玩家中有多少名怨魂：管理员设定过（大于 {@link #AUTO_SOULS}）时取地图的 {@code configured}，否则取
     * {@link #DEFAULT_SOULS}；至少一名，且不会多到没有干员（{@code players - 1}）。只有一名玩家的对局（Wathe 不会开始这样的
     * 对局）中，该玩家就是唯一的怨魂；没有玩家则没有怨魂。
     */
    public static int soulCount(int players, int configured) {
        if (players <= 0) {
            return 0;
        }
        int wanted = configured > AUTO_SOULS ? configured : DEFAULT_SOULS;
        return Math.max(1, Math.min(wanted, players - 1));
    }

    /**
     * The HP of a soul, in body points: {@code operatorTotal} (the sum of an Operator's part maxima) times a factor
     * that grows evenly with the number of players the round started with. The shield's maximum is the same number.
     * 怨魂的血量（部位伤害点）：{@code operatorTotal}（干员各部位上限之和）乘以随开局人数均匀增长的倍数。护盾上限与之相同。
     */
    public static int soulHp(int operatorTotal, boolean sackGhost, int startPlayers) {
        int min = sackGhost ? GHOST_MIN_LIVES : SPIRIT_MIN_LIVES;
        int max = sackGhost ? GHOST_MAX_LIVES : SPIRIT_MAX_LIVES;
        double grown = (Math.clamp(startPlayers, SMALL_ROUND, LARGE_ROUND) - SMALL_ROUND)
                / (double) (LARGE_ROUND - SMALL_ROUND);
        return (int) Math.round(operatorTotal * (min + (max - min) * grown));
    }

    /** The votes that end the surface world early: more than half of {@code voters}. / 提前结束表世界所需的票数：超过 {@code voters} 的一半。 */
    public static int votesNeeded(int voters) {
        return voters / 2 + 1;
    }

    /**
     * The Sack Ghost's stage by the share of the underworld's time that is gone: 2 from the start, 3 from one third,
     * 4 from two thirds (its own growth feeds on sanity, which an Operator does not have).
     * 布袋鬼按里世界已过时间的比例所处的阶段：开始即为 2，过三分之一为 3，过三分之二为 4（它自身的成长以理智为食，而干员没有理智）。
     */
    public static int ghostStage(int ticksLeft, int ticksTotal) {
        long gone = Math.max(0, ticksTotal - ticksLeft);
        return 2 + (3 * gone >= ticksTotal ? 1 : 0) + (3 * gone >= 2L * ticksTotal ? 1 : 0);
    }

    /**
     * The result of a round: no Operator alive, or the underworld's time up, and the souls win; no soul left at all,
     * neither alive, nor waiting to come back, nor gone for less than {@link #AWAY_GRACE_TICKS}, and the Operators win.
     * Their finished rite ends the round on its own ({@link RainVillageService#escape}).
     * 一局的结果：没有存活的干员，或里世界的时间耗尽，怨魂获胜；一名怨魂也不剩（既无存活、也无等待归来者，也没有离开未满
     * {@link #AWAY_GRACE_TICKS} 者），干员获胜。干员完成仪式则会自行结束对局（{@link RainVillageService#escape}）。
     */
    public static Result result(int operatorsAlive, int soulsLeft, boolean timeUp) {
        if (operatorsAlive <= 0) {
            return Result.VENGEFUL_SOULS_WIN;
        }
        if (soulsLeft <= 0) {
            return Result.OPERATORS_WIN;
        }
        return timeUp ? Result.VENGEFUL_SOULS_WIN : Result.UNDECIDED;
    }
}
