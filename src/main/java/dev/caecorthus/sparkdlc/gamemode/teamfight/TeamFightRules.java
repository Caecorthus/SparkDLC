package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.health.BodyPart;

/**
 * Every number of the team fight mode and its pure arithmetic (owner 2026-12-05). No Minecraft state is read here.
 * 团队战模式的全部数值与纯算术（所有者 2026-12-05）。这里不读取任何 Minecraft 状态。
 */
public final class TeamFightRules {
    /** The round length Wathe starts the mode with when the start command names none, in minutes. / 开局命令未指定时的对局时长（分钟）。 */
    public static final int DEFAULT_MINUTES = 10;
    public static final int MIN_PLAYERS = 2;
    /** Teams are numbered from 1; a round has at least two. / 队伍从 1 开始编号；一局至少两队。 */
    public static final int MIN_TEAMS = 2;
    /** The opening during which no player can hurt another. / 开局的非交战时间，期间玩家之间无法互相伤害。 */
    public static final int TRUCE_TICKS = 30 * 20;
    public static final int START_COINS = 200;
    public static final int KILL_REWARD = 100;
    /** The price of each of the two Operator shop services. / 干员商店两项服务各自的价格。 */
    public static final int REFILL_PRICE = 100;
    /** The Operator shop's M32A1 launcher (BEAR's, smoke only) and one 40 mm smoke round. / 干员商店的 M32A1 发射器（BEAR 的，仅烟雾弹）与一发 40 毫米烟雾弹。 */
    public static final int LAUNCHER_PRICE = 50;
    public static final int SMOKE_ROUND_PRICE = 25;
    /** The most static ropes a loadout carries (owner 2026-12-05: "最多只能拿 4 条"). / 一份配装最多携带的静力绳数量（所有者 2026-12-05）。 */
    public static final int MAX_STATIC_ROPES = 4;
    /** The most M67 grenades a loadout carries (owner 2026-12-05: "M67 给的上限是 4 个"). / 一份配装最多携带的 M67 手雷数量（所有者 2026-12-05）。 */
    public static final int MAX_M67 = 4;
    /** Above the Pig God's 90, so the Operator's answer is the one that counts. / 高于猪神的 90，使干员的回答生效。 */
    public static final int INSTINCT_PRIORITY = 100;
    /** The outline of a teammate through instinct. / 本能中队友轮廓的颜色。 */
    public static final int TEAMMATE_COLOR = 0x55FF55;

    /** The zone starts to close once the round has run this long. / 对局进行到这个时长后开始缩圈。 */
    public static final int ZONE_START_TICKS = 5 * 60 * 20;
    /** A notice this long before it starts. / 缩圈开始前这么久发出提示。 */
    public static final int ZONE_WARNING_TICKS = 30 * 20;
    /** The zone reaches its final size this long before the round's time runs out. / 圈在对局时间耗尽前这么久缩到最终大小。 */
    public static final int ZONE_HOLD_TICKS = 60 * 20;
    /** It never closes faster than this, however little time is left. / 无论剩余时间多短，缩圈用时不少于此。 */
    public static final int ZONE_MIN_SHRINK_TICKS = 30 * 20;
    /** Side of the final square, in blocks. / 最终方形区域的边长（格）。 */
    public static final double ZONE_FINAL_SIZE = 16.0;
    /** Added around the play area for the starting square. / 起始方形在游玩区域四周额外留出的距离。 */
    public static final double ZONE_MARGIN = 4.0;
    /** Vanilla damage per second to a living Operator outside the zone (20 body points). / 圈外存活干员每秒受到的原版伤害（合 20 点部位血量）。 */
    public static final float ZONE_DAMAGE = 2.0F;
    public static final int ZONE_DAMAGE_INTERVAL = 20;

    private TeamFightRules() {
    }

    /**
     * The Operator's base maximum of each part, indexed by {@link BodyPart#ordinal()} (owner 2026-12-05): head 45,
     * chest 180, abdomen 140, each arm 110, each leg 120, each foot 40 (raised the same day after the owner tried TACZ's
     * gun damage against the first numbers). {@code /sparkdlc:teamFight healthSet} overrides
     * single parts.
     * 干员各部位的基础上限，以 {@link BodyPart#ordinal()} 为下标（所有者 2026-12-05）：头 45、胸 180、腹 140、手臂各 110、腿各 120、
     * 脚各 40。{@code /sparkdlc:teamFight healthSet} 可逐个部位覆盖。
     */
    public static int[] defaultPartMax() {
        int[] max = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            max[part.ordinal()] = switch (part) {
                case HEAD -> 45;
                case CHEST -> 180;
                case ABDOMEN -> 140;
                case LEFT_ARM, RIGHT_ARM -> 110;
                case LEFT_LEG, RIGHT_LEG -> 120;
                case LEFT_FOOT, RIGHT_FOOT -> 40;
            };
        }
        return max;
    }

    /**
     * How many teams a round has: the map's configured maximum (unset, i.e. below {@link #MIN_TEAMS}, counts as
     * two), never more than its team spawn points when it has at least two of them, never more than the players, and
     * at least two.
     * 一局有多少支队伍：取地图设定的上限（未设定即小于 {@link #MIN_TEAMS} 时按两队），地图有至少两个团队出生点时不超过出生点数，
     * 不超过玩家数，且至少两队。
     */
    public static int teamCount(int configuredTeams, int spawnPoints, int players) {
        int teams = Math.max(MIN_TEAMS, configuredTeams);
        if (spawnPoints >= MIN_TEAMS) {
            teams = Math.min(teams, spawnPoints);
        }
        return Math.max(MIN_TEAMS, Math.min(teams, players));
    }

    /** The team (from 1) of the {@code index}-th player of a shuffled list: dealt round robin. / 洗牌后第 {@code index} 名玩家的队伍（从 1 起）：轮流分配。 */
    public static int teamOf(int index, int teams) {
        return index % teams + 1;
    }

    /**
     * The reserve rounds a gun starts with and a refill restores, by TACZ's gun type (owner 2026-12-05: about 180
     * for a rifle, 20 for a sniper rifle, 300 to 400 for a machine gun). Carried as dummy ammo, on top of a full
     * magazine. An unknown type gets four magazines, at least 60.
     * 枪械开局携带、补充时恢复的备弹数，按 TACZ 的枪械类型（所有者 2026-12-05：步枪约 180，狙击枪 20，机枪 300 至 400）。以虚拟弹药的
     * 形式携带，另有满弹匣。未知类型为四个弹匣，至少 60。
     */
    public static int reserveFor(String type, int magazine) {
        return switch (type) {
            case "rifle", "smg" -> 180;
            case "mg" -> 350;
            case "sniper" -> 20;
            case "dmr", "pistol" -> 60;
            case "shotgun" -> 32;
            default -> Math.max(60, 4 * Math.max(0, magazine));
        };
    }

    /**
     * The winner of a round: the team number, 0 while it is undecided, -1 for a draw. With time left a team wins when
     * it is the only one with a living member (nobody alive is a draw). When time is up the team with the most living
     * members wins, then the most kills; still tied is a draw. Arrays are indexed by team - 1.
     * 一局的胜者：队伍编号；未分出胜负为 0，平局为 -1。时间未到时，只剩一支队伍有存活成员即获胜（无人存活为平局）。时间耗尽时存活
     * 人数最多的队伍获胜，其次比击杀数；仍相同则平局。数组以“队伍编号 - 1”为下标。
     */
    public static int winner(int[] alive, int[] kills, boolean timeUp) {
        int living = 0;
        int last = 0;
        for (int team = 0; team < alive.length; team++) {
            if (alive[team] > 0) {
                living++;
                last = team + 1;
            }
        }
        if (living == 0) {
            return -1;
        }
        if (living == 1) {
            return last;
        }
        if (!timeUp) {
            return 0;
        }
        int best = 0;
        boolean tied = false;
        for (int team = 1; team < alive.length; team++) {
            int byAlive = Integer.compare(alive[team], alive[best]);
            int order = byAlive != 0 ? byAlive : Integer.compare(kills[team], kills[best]);
            if (order > 0) {
                best = team;
                tied = false;
            } else if (order == 0) {
                tied = true;
            }
        }
        return tied ? -1 : best + 1;
    }

    /**
     * For how long the zone closes, given the round ticks left when it starts: until {@link #ZONE_HOLD_TICKS} before
     * the end, at least {@link #ZONE_MIN_SHRINK_TICKS}.
     * 已知缩圈开始时对局剩余的刻数，求缩圈用时：缩到距结束 {@link #ZONE_HOLD_TICKS} 为止，至少 {@link #ZONE_MIN_SHRINK_TICKS}。
     */
    public static int zoneShrinkTicks(int ticksLeft) {
        return Math.max(ZONE_MIN_SHRINK_TICKS, ticksLeft - ZONE_HOLD_TICKS);
    }

    /** The side of the zone {@code elapsed} ticks into its closing. / 缩圈进行 {@code elapsed} 刻时圈的边长。 */
    public static double zoneSize(double startSize, int elapsed, int shrinkTicks) {
        if (elapsed <= 0) {
            return startSize;
        }
        if (elapsed >= shrinkTicks || startSize <= ZONE_FINAL_SIZE) {
            return Math.min(startSize, ZONE_FINAL_SIZE);
        }
        return startSize + (ZONE_FINAL_SIZE - startSize) * elapsed / shrinkTicks;
    }
}
