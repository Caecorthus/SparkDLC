package dev.caecorthus.sparkdlc.round.mapreset;

import java.util.List;

/**
 * Pure rules for the lobby map reset: which starts reset the map first, progress display, the per-tick budget, the
 * auto-start hold and which administrator commands are refused while a reset runs.
 * 大厅地图重置的纯规则：哪些开局先重置地图、进度显示、每 tick 预算、自动开局的等待判断，以及重置期间拒绝哪些管理员命令。
 */
public final class LobbyMapResetRules {
    /** Synced progress value meaning "no reset to show". / 同步进度值，表示"没有要显示的重置"。 */
    public static final int INACTIVE = -1;
    /** Synced progress value shown briefly after a reset completed. / 重置完成后短暂显示的同步进度值。 */
    public static final int COMPLETE = 100;
    /**
     * Rough cost of rewriting one differing block and of its neighbor updates, counted in compared blocks. They only
     * shape the progress display.
     * 重写一个差异方块及其邻居更新的大致开销，以"比较一个方块"为单位。仅用于进度显示。
     */
    public static final long REWRITE_WEIGHT = 64L;
    public static final long NEIGHBOR_WEIGHT = 16L;

    /** Server-thread time the reset may use per tick. / 每 tick 重置可占用的服务端线程时间。 */
    public static final long TICK_BUDGET_NANOS = 8_000_000L;
    /** Steps (a compared row segment or one rewritten block) between two clock reads inside one tick. / 同一 tick 内两次读取时钟之间执行的步数（比较一段行，或重写一个方块）。 */
    public static final int CLOCK_CHECK_INTERVAL = 32;
    /** Give up when the template or paste chunks are still not loaded after this long. / 模板或粘贴区块这么久仍未加载时放弃。 */
    public static final int CHUNK_LOAD_TIMEOUT_TICKS = 60 * 20;
    /** How long "complete" stays on screen. / "完成"在屏幕上停留的时长。 */
    public static final int COMPLETE_DISPLAY_TICKS = 3 * 20;
    /** Keep the train chunks loaded this long after the round in that world started. / 该世界开局后继续保持车厢区块加载的时长。 */
    public static final int TICKET_HOLD_AFTER_START_TICKS = 10 * 20;
    /** Release the train chunks when no round started this long after the reset. / 重置后这么久仍未开局时释放车厢区块。 */
    public static final int TICKET_IDLE_RELEASE_TICKS = 30 * 60 * 20;

    static final String WATHE_ROOT_LITERAL = "wathe";
    /**
     * The prefix of the roots Wathe registers itself ({@code wathe:mapvote}). They stay in the command tree beside
     * {@code /wathe mapvote} as the same command, so a chain may begin with either spelling.
     * Wathe 自行注册的根节点的前缀（{@code wathe:mapvote}）。它们作为同一条命令与 {@code /wathe mapvote} 并存于命令树中，
     * 因此字面量链可能以任一写法开头。
     */
    static final String WATHE_COLON_PREFIX = "wathe:";
    static final String MAP_VOTE_LITERAL = "mapvote";
    static final String MAP_VARIABLES_LITERAL = "mapVariables";
    static final String SET_LITERAL = "set";

    private LobbyMapResetRules() {
    }

    /** A value in [0, 99] means a reset is running. / 取值在 [0, 99] 表示重置正在进行。 */
    public static boolean isResetting(int progress) {
        return progress >= 0 && progress < COMPLETE;
    }

    /**
     * Progress while resetting, capped at 99 so 100 only ever means "done". The work is every template block compared
     * once, plus each differing block rewritten and its neighbors updated. How many blocks differ is only known once
     * the comparison ends, so the caller passes the count found so far and keeps the largest value it has shown.
     * 重置中的进度，上限为 99，保证 100 只表示"完成"。工作量为模板的每个方块比较一次，加上每个差异方块的重写与邻居更新。
     * 差异方块的数量在比较结束后才确定，因此调用方传入目前找到的数量，并保留已显示过的最大值。
     */
    public static int percent(long compared, long templateBlocks, long differing, long rewritten, long notified) {
        if (templateBlocks <= 0) {
            return 0;
        }
        long differingBlocks = Math.max(differing, 0);
        long done = clamp(compared, templateBlocks)
                + REWRITE_WEIGHT * clamp(rewritten, differingBlocks)
                + NEIGHBOR_WEIGHT * clamp(notified, differingBlocks);
        long total = templateBlocks + (REWRITE_WEIGHT + NEIGHBOR_WEIGHT) * differingBlocks;
        return (int) Math.min(COMPLETE - 1, done * COMPLETE / total);
    }

    private static long clamp(long value, long max) {
        return Math.min(Math.max(value, 0), max);
    }

    /**
     * A start that Wathe would accept, on a map not already prepared, runs the lobby reset first and is replayed
     * afterwards. Starts Wathe refuses itself (not inactive, a vote, too few ready players) stay Wathe's to refuse.
     * Wathe 会接受的开局，若地图尚未准备好，先运行大厅重置，结束后重放。Wathe 自己会拒绝的开局
     * （非空闲、投票中、准备人数不足）仍交给 Wathe 拒绝。
     */
    public static boolean resetsBeforeStart(boolean inactive, boolean votingActive, boolean prepared, int readyPlayers,
                                            int minPlayers) {
        return inactive && !votingActive && !prepared && readyPlayers >= minPlayers;
    }

    /**
     * Wathe's auto start fires once its countdown reaches zero and then restarts it from the full start time. Once
     * that start has become a reset, the countdown waits at zero instead, until the replayed start takes over. It
     * still restarts as usual when the ready area drops below the minimum.
     * Wathe 的自动开局在倒计时归零时触发，随后从完整时长重新计时。该次开局转为重置后，倒计时改为停在零，
     * 直到重放的开局接手。准备区人数低于下限时仍照常重新计时。
     */
    public static boolean holdsAutoStart(boolean resetting, int startTime, int time, int readyPlayers, int minPlayers) {
        return resetting && startTime > 0 && time <= 0 && readyPlayers >= minPlayers;
    }

    /**
     * The literal chain of a parsed command, including literals after {@code execute ... run}. Map voting would move
     * everyone to another map, and map variables would change the template or areas mid-copy, so both are refused.
     * {@code /wathe mapVariables help} stays available.
     * 已解析命令的字面量链，包含 {@code execute ... run} 之后的部分。地图投票会把所有人传送到另一张地图，
     * 地图变量会在复制中途改动模板或区域，因此两者都被拒绝；{@code /wathe mapVariables help} 仍可使用。
     */
    public static boolean blocksCommand(List<String> typedLiterals) {
        List<String> literals = canonicalWatheRoots(typedLiterals);
        for (int i = 0; i < literals.size(); i++) {
            String literal = literals.get(i);
            if (!WATHE_ROOT_LITERAL.equals(literal) || i + 1 >= literals.size()) {
                continue;
            }
            String subcommand = literals.get(i + 1);
            if (MAP_VOTE_LITERAL.equals(subcommand)) {
                return true;
            }
            if (MAP_VARIABLES_LITERAL.equals(subcommand)
                    && i + 2 < literals.size()
                    && SET_LITERAL.equals(literals.get(i + 2))) {
                return true;
            }
        }
        return false;
    }

    /** A map-variables write outside a reset makes a finished reset stale. / 重置之外写入地图变量会让已完成的重置失效。 */
    public static boolean editsMapVariables(List<String> typedLiterals) {
        List<String> literals = canonicalWatheRoots(typedLiterals);
        for (int i = 0; i + 2 < literals.size(); i++) {
            if (WATHE_ROOT_LITERAL.equals(literals.get(i))
                    && MAP_VARIABLES_LITERAL.equals(literals.get(i + 1))
                    && SET_LITERAL.equals(literals.get(i + 2))) {
                return true;
            }
        }
        return false;
    }

    /**
     * The chain with every colon root of Wathe written the canonical way: {@code wathe:mapvote} becomes
     * {@code wathe}, {@code mapvote}. Both spellings run the same command, so both must meet the same rule.
     * 把链中 Wathe 的每个冒号根节点改写为规范写法：{@code wathe:mapvote} 变为 {@code wathe}、{@code mapvote}。
     * 两种写法执行的是同一条命令，因此必须适用同一条规则。
     */
    static List<String> canonicalWatheRoots(List<String> literals) {
        List<String> canonical = new java.util.ArrayList<>(literals.size() + 1);
        for (String literal : literals) {
            if (literal.startsWith(WATHE_COLON_PREFIX) && literal.length() > WATHE_COLON_PREFIX.length()) {
                canonical.add(WATHE_ROOT_LITERAL);
                canonical.add(literal.substring(WATHE_COLON_PREFIX.length()));
            } else {
                canonical.add(literal);
            }
        }
        return canonical;
    }
}
