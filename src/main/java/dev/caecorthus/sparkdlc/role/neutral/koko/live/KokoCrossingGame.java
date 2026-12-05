package dev.caecorthus.sparkdlc.role.neutral.koko.live;

import java.util.ArrayList;
import java.util.List;

/**
 * 过马路 Crossing: seven lanes between the start sidewalk (bottom) and the far sidewalk (top). Each lane has its own
 * random direction and speed and one to three cars of random length on a ring longer than the visible road, so cars
 * keep driving out one side and in at the other. Every gap between two cars is at least
 * {@link KokoLiveRules#crossingMinGap}, which keeps her column free for
 * {@link KokoLiveRules#CROSSING_SAFE_DWELL_SIM_TICKS} sim ticks: no lane is ever closed. A pressed UP / DOWN moves her
 * one row, then {@link KokoLiveRules#MOVE_COOLDOWN_SIM_TICKS} sim ticks must pass before the next move (presses in
 * between are dropped). Reaching the far sidewalk = +1, and she starts over on the start sidewalk. A car over her
 * column while she stands in its lane is FAILURE; both sidewalks are safe.
 * 过马路：起点人行道（底部）与对面人行道（顶部）之间有七条车道。每条车道的方向与速度随机，有一到三辆随机长度的车，行驶在比
 * 可见路面更长的环上，因此车辆不断从一侧驶出、从另一侧驶入。任意两车之间的空隙至少为 {@link KokoLiveRules#crossingMinGap}，
 * 能让她所在的列空出 {@link KokoLiveRules#CROSSING_SAFE_DWELL_SIM_TICKS} 个模拟刻：没有哪条车道会被堵死。按下上 / 下移动
 * 一行，之后需等待 {@link KokoLiveRules#MOVE_COOLDOWN_SIM_TICKS} 个模拟刻才能再次移动（期间的按键被丢弃）。到达对面人行道
 * = +1，然后她回到起点人行道重新开始。她站在某条车道时有车覆盖她所在的列即失败；两侧人行道都是安全的。
 */
public final class KokoCrossingGame extends KokoLiveGame {
    private static final int LANES = KokoLiveRules.CROSSING_LANES;

    /** Signed velocity per lane, index 0 = row 1. / 每条车道带符号的速度，下标 0 = 第 1 行。 */
    private final float[] velocity = new float[LANES];
    private final float[][] carStart = new float[LANES][];
    private final float[][] carLength = new float[LANES][];
    private int playerRow = KokoLiveRules.CROSSING_START_ROW;
    private int moveCooldown;
    /** -1 up, 1 down, 0 none; consumed by the next sim tick. / -1 向上、1 向下、0 无；由下一个模拟刻消耗。 */
    private int pendingMove;

    KokoCrossingGame(boolean hard, long seed) {
        super(KokoLiveGameKind.CROSSING, hard, seed);
        for (int lane = 0; lane < LANES; lane++) {
            generateLane(lane);
        }
    }

    private void generateLane(int lane) {
        float speed = (float) (KokoLiveRules.CROSSING_MIN_SPEED
                + random.nextDouble() * (KokoLiveRules.CROSSING_MAX_SPEED - KokoLiveRules.CROSSING_MIN_SPEED));
        velocity[lane] = random.nextBoolean() ? speed : -speed;
        float minGap = KokoLiveRules.crossingMinGap(speed);
        int count = KokoLiveRules.CROSSING_MIN_CARS
                + random.nextInt(KokoLiveRules.CROSSING_MAX_CARS - KokoLiveRules.CROSSING_MIN_CARS + 1);
        float[] lengths = new float[count];
        float total = 0.0F;
        for (int i = 0; i < count; i++) {
            lengths[i] = KokoLiveRules.CROSSING_MIN_CAR_LENGTH
                    + 0.5F * random.nextInt(KokoLiveRules.CROSSING_CAR_LENGTH_STEPS);
            total += lengths[i];
        }
        // Drop cars until every gap fits. / 减少车辆直到每个空隙都放得下。
        while (count > 1 && total + count * minGap > KokoLiveRules.CROSSING_RING) {
            count--;
            total -= lengths[count];
        }
        // The slack beyond the minimum gaps is shared out at random. / 最小空隙之外的余量随机分配。
        float slack = Math.max(0.0F, KokoLiveRules.CROSSING_RING - total - count * minGap);
        double[] weights = new double[count];
        double weightSum = 0.0;
        for (int i = 0; i < count; i++) {
            weights[i] = 0.25 + random.nextDouble();
            weightSum += weights[i];
        }
        carStart[lane] = new float[count];
        carLength[lane] = new float[count];
        float position = (float) (random.nextDouble() * KokoLiveRules.CROSSING_RING);
        for (int i = 0; i < count; i++) {
            carStart[lane][i] = KokoLiveRules.wrapRing(position);
            carLength[lane][i] = lengths[i];
            position += lengths[i] + minGap + (float) (slack * weights[i] / weightSum);
        }
    }

    @Override
    public void applyInput(int held, int pressed) {
        if (!running()) {
            return;
        }
        if ((pressed & KokoLiveInput.UP) != 0) {
            pendingMove = -1;
        } else if ((pressed & KokoLiveInput.DOWN) != 0) {
            pendingMove = 1;
        }
    }

    @Override
    protected void simTick() {
        for (int lane = 0; lane < LANES; lane++) {
            for (int i = 0; i < carStart[lane].length; i++) {
                carStart[lane][i] = KokoLiveRules.wrapRing(carStart[lane][i] + velocity[lane]);
            }
        }
        if (moveCooldown > 0) {
            moveCooldown--;
        }
        int move = pendingMove;
        pendingMove = 0;
        if (move != 0 && moveCooldown == 0) {
            int row = Math.max(KokoLiveRules.CROSSING_FAR_ROW, Math.min(KokoLiveRules.CROSSING_START_ROW,
                    playerRow + move));
            if (row != playerRow) {
                playerRow = row;
                moveCooldown = KokoLiveRules.MOVE_COOLDOWN_SIM_TICKS;
                if (playerRow == KokoLiveRules.CROSSING_FAR_ROW) {
                    if (score()) {
                        return;
                    }
                    playerRow = KokoLiveRules.CROSSING_START_ROW;
                }
            }
        }
        if (hit()) {
            fail();
        }
    }

    private boolean hit() {
        if (playerRow <= KokoLiveRules.CROSSING_FAR_ROW || playerRow >= KokoLiveRules.CROSSING_START_ROW) {
            return false;
        }
        int lane = playerRow - 1;
        for (int i = 0; i < carStart[lane].length; i++) {
            if (KokoLiveRules.crossingCarHitsPlayer(carStart[lane][i], carLength[lane][i])) {
                return true;
            }
        }
        return false;
    }

    @Override
    public KokoLiveFrame frame() {
        List<KokoLiveFrame.Crossing.Lane> lanes = new ArrayList<>(LANES);
        for (int lane = 0; lane < LANES; lane++) {
            List<KokoLiveFrame.Crossing.Car> cars = new ArrayList<>(carStart[lane].length);
            for (int i = 0; i < carStart[lane].length; i++) {
                cars.add(new KokoLiveFrame.Crossing.Car(carStart[lane][i], carLength[lane][i]));
            }
            lanes.add(new KokoLiveFrame.Crossing.Lane(velocity[lane], cars));
        }
        return new KokoLiveFrame.Crossing(hard(), progress(), goal(), playerRow, moveCooldown, lanes);
    }
}
