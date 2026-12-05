package dev.caecorthus.sparkdlc.role.neutral.koko.live;

/**
 * Every number of Koko's three stream minigames (owner spec 2026-12-04). The simulation runs at 20 sim ticks per
 * second: normal mode advances one sim tick per server tick, HARD (a cheered stream) three sim ticks every two server
 * ticks, so everything, the move cooldown included, runs 1.5x faster. Distances are in field units: snake cells,
 * pong units, crossing cells. Velocities are per sim tick.
 * 可可三个直播小游戏的全部数值（所有者规格 2026-12-04）。模拟以每秒 20 个模拟刻运行：普通模式每个服务端刻推进 1 个模拟刻，
 * 困难模式（应援后的直播）每 2 个服务端刻推进 3 个模拟刻，因此包括移动冷却在内的一切都快 1.5 倍。距离以场地单位计：贪吃蛇的
 * 格子、弹球板的单位、过马路的格子。速度均为每模拟刻。
 */
public final class KokoLiveRules {
    public static final int SIM_TICKS_PER_SECOND = 20;
    /** Accumulator units per server tick: normal 2, hard 3; one sim tick costs 2. / 每服务端刻累加量：普通 2、困难 3；每个模拟刻消耗 2。 */
    public static final int NORMAL_ACCUMULATION = 2;
    public static final int HARD_ACCUMULATION = 3;
    public static final int ACCUMULATION_PER_SIM_TICK = 2;

    /** Sim ticks before the snake moves / the first serve, so the opened screen can be read. / 贪吃蛇开始移动、首次发球前的准备时间，便于看清刚打开的画面。 */
    public static final int WARMUP_SIM_TICKS = 30;

    public static final int SNAKE_GOAL = 12;
    public static final int SNAKE_HARD_GOAL = 18;
    public static final int PONG_GOAL = 3;
    public static final int PONG_HARD_GOAL = 5;
    public static final int CROSSING_GOAL = 2;
    public static final int CROSSING_HARD_GOAL = 3;

    // Snake: an 8x8 grid, cell index = y * SNAKE_GRID + x, y downwards. / 贪吃蛇：8x8 网格，格子下标 = y * SNAKE_GRID + x，y 向下。
    public static final int SNAKE_GRID = 8;
    public static final int SNAKE_START_LENGTH = 4;
    /** The snake starts on this row, head at {@link #SNAKE_START_HEAD_X}, heading right. / 蛇从这一行出发，头在 {@link #SNAKE_START_HEAD_X}，向右。 */
    public static final int SNAKE_START_ROW = 3;
    public static final int SNAKE_START_HEAD_X = 3;
    /** One step every 6 sim ticks: 0.3 s normal, 0.2 s hard. / 每 6 个模拟刻走一步：普通 0.3 秒、困难 0.2 秒。 */
    public static final int SNAKE_STEP_SIM_TICKS = 6;
    /** Turns queued ahead of the next steps. / 预先排队等待后续步的转向数。 */
    public static final int SNAKE_TURN_BUFFER = 2;

    // Pong: a 64 x 80 field, y downwards; her paddle at the bottom, the opponent at the top. / 弹球板：64 x 80 场地，y
    // 向下；她的球拍在底部，对手在顶部。
    public static final float PONG_WIDTH = 64.0F;
    public static final float PONG_HEIGHT = 80.0F;
    public static final float PONG_PADDLE_WIDTH = 14.0F;
    public static final float PONG_PADDLE_HEIGHT = 2.0F;
    /** Distance from a paddle's centre line to its own edge of the field. / 球拍中线到己方场地边缘的距离。 */
    public static final float PONG_PADDLE_INSET = 4.0F;
    public static final float PONG_BALL_SIZE = 3.0F;
    public static final float PONG_PLAYER_SPEED = 2.0F;
    /** The opponent while the ball comes towards it, and while it wanders. / 球朝它飞来时、以及闲逛时对手的速度。 */
    public static final float PONG_OPPONENT_SPEED = 0.6F;
    public static final float PONG_OPPONENT_WANDER_SPEED = 0.45F;
    /** The opponent aims at ball x + an error drawn in +-this for every return. / 对手瞄准球的 x 加上每次回球时在 +-此值内抽取的误差。 */
    public static final float PONG_OPPONENT_ERROR = 11.0F;
    /** The opponent reacts only once the ball is above this y. / 只有球高于此 y 时对手才开始追球。 */
    public static final float PONG_OPPONENT_REACT_Y = 32.0F;
    public static final float PONG_SERVE_SPEED = 1.5F;
    public static final float PONG_MAX_SPEED = 2.4F;
    /** Speed factor per paddle hit, up to {@link #PONG_MAX_SPEED}. / 每次击球的速度倍率，上限 {@link #PONG_MAX_SPEED}。 */
    public static final float PONG_SPEEDUP = 1.05F;
    /** Bounce angle from vertical at a paddle's very edge. / 打在球拍最边缘时反弹偏离竖直方向的角度。 */
    public static final float PONG_MAX_BOUNCE_DEGREES = 55.0F;
    /**
     * Serve angle range from vertical. Its minimum sends the serve past a paddle left in the middle, so she has to
     * move.
     * 发球偏离竖直方向的角度范围。其下限保证球会越过停在中间不动的球拍，因此她必须移动。
     */
    public static final float PONG_SERVE_MIN_DEGREES = 18.0F;
    public static final float PONG_SERVE_MAX_DEGREES = 38.0F;
    /** The ball rests at the centre this long after a goal. / 得分后球在中央停留的时长。 */
    public static final int PONG_SERVE_DELAY_SIM_TICKS = 20;

    // Crossing: rows 0 (far sidewalk) .. 8 (start sidewalk), lanes 1..7 between; x in cells across a 15-cell road; each
    // lane is a ring of CROSSING_RING cells so cars leave one side and come back from the other.
    // 过马路：第 0 行（对面人行道）到第 8 行（起点人行道），中间第 1..7 行是车道；x 以格计，路宽 15 格；每条车道是长
    // CROSSING_RING 格的环，车从一侧驶出后从另一侧回来。
    public static final int CROSSING_LANES = 7;
    public static final int CROSSING_FAR_ROW = 0;
    public static final int CROSSING_START_ROW = CROSSING_LANES + 1;
    public static final float CROSSING_WIDTH = 15.0F;
    public static final float CROSSING_RING = 24.0F;
    public static final float CROSSING_PLAYER_X = 7.5F;
    public static final float CROSSING_PLAYER_WIDTH = 0.7F;
    /** Sim ticks after a move before the next one (0.5 s normal). / 移动后到下一次移动前的模拟刻（普通 0.5 秒）。 */
    public static final int MOVE_COOLDOWN_SIM_TICKS = 10;
    public static final float CROSSING_MIN_SPEED = 0.05F;
    public static final float CROSSING_MAX_SPEED = 0.12F;
    /**
     * Every gap between two cars leaves her column free for at least this many sim ticks, so every lane can be
     * entered and left again.
     * 两车之间的每个空隙都让她所在的列至少空出这么多模拟刻，因此每条车道都能进入并离开。
     */
    public static final int CROSSING_SAFE_DWELL_SIM_TICKS = 24;
    public static final int CROSSING_MIN_CARS = 1;
    public static final int CROSSING_MAX_CARS = 3;
    public static final float CROSSING_MIN_CAR_LENGTH = 1.5F;
    /** Car lengths are MIN + 0.5 * k for k in [0, CROSSING_CAR_LENGTH_STEPS). / 车长为 MIN + 0.5 * k，k 取 [0, CROSSING_CAR_LENGTH_STEPS)。 */
    public static final int CROSSING_CAR_LENGTH_STEPS = 4;

    private KokoLiveRules() {
    }

    /** Sim ticks per server tick on average: 1, or 1.5 in hard mode. / 平均每服务端刻的模拟刻数：1，困难模式 1.5。 */
    public static float simTicksPerServerTick(boolean hard) {
        return (hard ? HARD_ACCUMULATION : NORMAL_ACCUMULATION) / (float) ACCUMULATION_PER_SIM_TICK;
    }

    public static int goal(KokoLiveGameKind kind, boolean hard) {
        return switch (kind) {
            case SNAKE -> hard ? SNAKE_HARD_GOAL : SNAKE_GOAL;
            case PONG -> hard ? PONG_HARD_GOAL : PONG_GOAL;
            case CROSSING -> hard ? CROSSING_HARD_GOAL : CROSSING_GOAL;
        };
    }

    public static int snakeCell(int x, int y) {
        return y * SNAKE_GRID + x;
    }

    public static int snakeCellX(int cell) {
        return cell % SNAKE_GRID;
    }

    public static int snakeCellY(int cell) {
        return cell / SNAKE_GRID;
    }

    /** Pong paddle centre y: hers at the bottom, the opponent's at the top. / 弹球板球拍中心 y：她的在底部，对手的在顶部。 */
    public static float pongPaddleY(boolean player) {
        return player ? PONG_HEIGHT - PONG_PADDLE_INSET : PONG_PADDLE_INSET;
    }

    /**
     * Smallest gap between two cars of a lane at {@code speed} (absolute, cells per sim tick).
     * 速度为 {@code speed}（绝对值，每模拟刻的格数）的车道上两车之间的最小间距。
     */
    public static float crossingMinGap(float speed) {
        return Math.abs(speed) * CROSSING_SAFE_DWELL_SIM_TICKS + CROSSING_PLAYER_WIDTH;
    }

    /**
     * Whether a car starting at ring position {@code start} with {@code length} covers her column; the car may wrap
     * past the ring's end.
     * 起点位于环上 {@code start}、长 {@code length} 的车是否覆盖她所在的列；车身可能跨过环的末端。
     */
    public static boolean crossingCarHitsPlayer(float start, float length) {
        float left = CROSSING_PLAYER_X - CROSSING_PLAYER_WIDTH / 2.0F;
        float right = CROSSING_PLAYER_X + CROSSING_PLAYER_WIDTH / 2.0F;
        return overlaps(start, start + length, left, right)
                || overlaps(start - CROSSING_RING, start - CROSSING_RING + length, left, right);
    }

    /** {@code value} wrapped into [0, CROSSING_RING). / 把 {@code value} 折回 [0, CROSSING_RING)。 */
    public static float wrapRing(float value) {
        float wrapped = value % CROSSING_RING;
        if (wrapped < 0.0F) {
            wrapped += CROSSING_RING;
        }
        return wrapped >= CROSSING_RING ? 0.0F : wrapped;
    }

    private static boolean overlaps(float a0, float a1, float b0, float b1) {
        return a0 < b1 && a1 > b0;
    }
}
