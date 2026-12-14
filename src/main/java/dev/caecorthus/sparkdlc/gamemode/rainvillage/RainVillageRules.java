package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import org.jetbrains.annotations.Nullable;

/**
 * Every number of the Rain-Prayer Village mode and its pure arithmetic (owner 2026-12-13). No Minecraft state is read
 * here.
 * 祈雨村模式的全部数值与纯算术（所有者 2026-12-13）。这里不读取任何 Minecraft 状态。
 */
public final class RainVillageRules {
    /** The round length Wathe starts the mode with when the start command names none, in minutes. / 开局命令未指定时的对局时长（分钟）。 */
    public static final int DEFAULT_MINUTES = 10;
    public static final int MIN_PLAYERS = 2;
    /** Without a configured count one player in this many is a Vengeful Soul. / 未设定数量时，每这么多名玩家中有一名怨魂。 */
    public static final int SOUL_DIVISOR = 4;
    /** A map's soul count that means "not set": the default applies. / 表示“未设定”的地图怨魂数：采用默认值。 */
    public static final int AUTO_SOULS = 0;
    /**
     * Above the team fight's 100 ({@code TeamFightRules.INSTINCT_PRIORITY}), whose policy answers "skip" for every
     * Operator viewer in any mode, so that an Operator of this mode sees the own side.
     * 高于团队战的 100（{@code TeamFightRules.INSTINCT_PRIORITY}）：团队战的策略在任何模式下都会对干员观察者回答“跳过”，因此
     * 本模式的干员要看到己方阵营，就必须以更高的优先级作答。
     */
    public static final int INSTINCT_PRIORITY = 150;

    private RainVillageRules() {
    }

    /**
     * How a round stands: undecided, won by a side, or a draw.
     * 一局的局面：未分胜负、某一阵营获胜，或平局。
     */
    public enum Result {
        UNDECIDED(null),
        OPERATORS_WIN(RainVillageSide.OPERATORS),
        VENGEFUL_SOULS_WIN(RainVillageSide.VENGEFUL_SOULS),
        DRAW(null);

        private final @Nullable RainVillageSide winner;

        Result(@Nullable RainVillageSide winner) {
            this.winner = winner;
        }

        /** The winning side, null while undecided and for a draw. / 获胜的阵营；未分胜负或平局时为 null。 */
        public @Nullable RainVillageSide winner() {
            return winner;
        }

        public boolean decided() {
            return this != UNDECIDED;
        }
    }

    /** The soul count of a map that set none: one in {@link #SOUL_DIVISOR}, at least one. / 未设定数量的地图的怨魂数：每 {@link #SOUL_DIVISOR} 人一名，至少一名。 */
    public static int defaultSoulCount(int players) {
        return Math.max(1, players / SOUL_DIVISOR);
    }

    /**
     * How many of {@code players} are Vengeful Souls: the map's {@code configured} count when an administrator set
     * one (above {@link #AUTO_SOULS}), else {@link #defaultSoulCount}; never fewer than one and never so many that no
     * Operator is left ({@code players - 1}). A round of a single player, which Wathe does not start, has that
     * player as its one soul; no players, no souls.
     * {@code players} 名玩家中有多少名怨魂：管理员设定过（大于 {@link #AUTO_SOULS}）时取地图的 {@code configured}，否则取
     * {@link #defaultSoulCount}；至少一名，且不会多到没有干员（{@code players - 1}）。只有一名玩家的对局（Wathe 不会开始这样的
     * 对局）中，该玩家就是唯一的怨魂；没有玩家则没有怨魂。
     */
    public static int soulCount(int players, int configured) {
        if (players <= 0) {
            return 0;
        }
        int wanted = configured > AUTO_SOULS ? configured : defaultSoulCount(players);
        return Math.max(1, Math.min(wanted, players - 1));
    }

    /**
     * The result of a round by the living of each side: a side with nobody alive loses and the other wins, whatever
     * the clock says; nobody alive at all is a draw; with both sides alive the round goes on until the time is up,
     * which is a draw.
     * 按双方存活人数判定一局的结果：无人存活的阵营落败、另一方获胜，与时钟无关；双方都无人存活为平局；双方都有人存活时对局继续，
     * 直到时间耗尽，此时为平局。
     */
    public static Result result(int operatorsAlive, int soulsAlive, boolean timeUp) {
        if (operatorsAlive <= 0 && soulsAlive <= 0) {
            return Result.DRAW;
        }
        if (soulsAlive <= 0) {
            return Result.OPERATORS_WIN;
        }
        if (operatorsAlive <= 0) {
            return Result.VENGEFUL_SOULS_WIN;
        }
        return timeUp ? Result.DRAW : Result.UNDECIDED;
    }
}
