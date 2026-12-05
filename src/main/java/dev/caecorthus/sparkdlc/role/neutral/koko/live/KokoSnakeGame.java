package dev.caecorthus.sparkdlc.role.neutral.koko.live;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * 贪吃蛇 Snake: an 8x8 grid, a snake of 4 heading right, one bean on a random free cell, one step every
 * {@link KokoLiveRules#SNAKE_STEP_SIM_TICKS} sim ticks. A pressed direction is queued (up to
 * {@link KokoLiveRules#SNAKE_TURN_BUFFER} turns, so a quick double turn is not lost); a turn back onto itself or the
 * current heading is ignored. Each bean is +1 length and +1 progress; the wall or her own body is FAILURE. A full grid
 * with no free cell left for a bean counts as SUCCESS.
 * 贪吃蛇：8x8 网格，长度 4 的蛇向右出发，豆子出现在随机空格上，每 {@link KokoLiveRules#SNAKE_STEP_SIM_TICKS} 个模拟刻走
 * 一步。按下的方向会排队（最多 {@link KokoLiveRules#SNAKE_TURN_BUFFER} 次转向，快速连续转向不会丢失）；掉头或与当前方向
 * 相同的输入被忽略。每颗豆子长度 +1、进度 +1；撞墙或撞到自己即失败。网格被填满、没有空格放豆子时算作成功。
 */
public final class KokoSnakeGame extends KokoLiveGame {
    private static final int GRID = KokoLiveRules.SNAKE_GRID;
    private static final int[] DIRECTIONS = {KokoLiveInput.UP, KokoLiveInput.DOWN, KokoLiveInput.LEFT,
            KokoLiveInput.RIGHT};

    /** Head first. / 头在前。 */
    private final ArrayDeque<Integer> body = new ArrayDeque<>();
    private final boolean[] occupied = new boolean[GRID * GRID];
    private final ArrayDeque<Integer> turns = new ArrayDeque<>();
    private int direction = KokoLiveInput.RIGHT;
    private int bean = -1;
    private int warmup = KokoLiveRules.WARMUP_SIM_TICKS;
    private int stepTimer = KokoLiveRules.SNAKE_STEP_SIM_TICKS;

    KokoSnakeGame(boolean hard, long seed) {
        super(KokoLiveGameKind.SNAKE, hard, seed);
        for (int i = 0; i < KokoLiveRules.SNAKE_START_LENGTH; i++) {
            int cell = KokoLiveRules.snakeCell(KokoLiveRules.SNAKE_START_HEAD_X - i, KokoLiveRules.SNAKE_START_ROW);
            body.addLast(cell);
            occupied[cell] = true;
        }
        spawnBean();
    }

    @Override
    public void applyInput(int held, int pressed) {
        if (!running()) {
            return;
        }
        for (int turn : DIRECTIONS) {
            if ((pressed & turn) != 0) {
                queueTurn(turn);
            }
        }
    }

    private void queueTurn(int turn) {
        int last = turns.isEmpty() ? direction : turns.peekLast();
        if (turn == last || turn == opposite(last) || turns.size() >= KokoLiveRules.SNAKE_TURN_BUFFER) {
            return;
        }
        turns.addLast(turn);
    }

    @Override
    protected void simTick() {
        if (warmup > 0) {
            warmup--;
            return;
        }
        if (--stepTimer > 0) {
            return;
        }
        stepTimer = KokoLiveRules.SNAKE_STEP_SIM_TICKS;
        step();
    }

    private void step() {
        if (!turns.isEmpty()) {
            direction = turns.pollFirst();
        }
        int head = body.peekFirst();
        int x = KokoLiveRules.snakeCellX(head) + dx(direction);
        int y = KokoLiveRules.snakeCellY(head) + dy(direction);
        if (x < 0 || y < 0 || x >= GRID || y >= GRID) {
            fail();
            return;
        }
        int next = KokoLiveRules.snakeCell(x, y);
        boolean eats = next == bean;
        int tail = body.peekLast();
        // The tail leaves its cell in the same step unless the snake grows. / 除非蛇变长，尾巴在同一步离开原格子。
        if (occupied[next] && (eats || next != tail)) {
            fail();
            return;
        }
        if (!eats) {
            body.pollLast();
            occupied[tail] = false;
        }
        body.addFirst(next);
        occupied[next] = true;
        if (eats) {
            bean = -1;
            if (!score()) {
                spawnBean();
            }
        }
    }

    private void spawnBean() {
        int free = GRID * GRID - body.size();
        if (free <= 0) {
            bean = -1;
            succeed();
            return;
        }
        int pick = random.nextInt(free);
        for (int cell = 0; cell < occupied.length; cell++) {
            if (!occupied[cell] && pick-- == 0) {
                bean = cell;
                return;
            }
        }
    }

    @Override
    public KokoLiveFrame frame() {
        List<Integer> cells = new ArrayList<>(body);
        return new KokoLiveFrame.Snake(hard(), progress(), goal(), warmup, direction, cells, bean);
    }

    private static int opposite(int direction) {
        return switch (direction) {
            case KokoLiveInput.UP -> KokoLiveInput.DOWN;
            case KokoLiveInput.DOWN -> KokoLiveInput.UP;
            case KokoLiveInput.LEFT -> KokoLiveInput.RIGHT;
            default -> KokoLiveInput.LEFT;
        };
    }

    private static int dx(int direction) {
        return direction == KokoLiveInput.LEFT ? -1 : direction == KokoLiveInput.RIGHT ? 1 : 0;
    }

    private static int dy(int direction) {
        return direction == KokoLiveInput.UP ? -1 : direction == KokoLiveInput.DOWN ? 1 : 0;
    }
}
