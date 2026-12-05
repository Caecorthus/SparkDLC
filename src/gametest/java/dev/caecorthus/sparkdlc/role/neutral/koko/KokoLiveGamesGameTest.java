package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveFrame;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveGame;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveGameKind;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveInput;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveOutcome;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveRules;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/**
 * Koko's three stream minigames, driven only through their public API with fixed seeds, so every run is the same:
 * the frame wire format, the snake's wall / self / bean rules and a full win, Pong's idle loss and a tracking
 * player's win, and Crossing's safe sidewalk, move cooldown and the 1.5x hard clock. Every loop is bounded.
 * 可可的三个直播小游戏，只通过公开 API 并以固定种子驱动，因此每次运行结果相同：帧网络格式、贪吃蛇的撞墙 / 撞自己 / 吃豆规则与
 * 完整胜利、弹球板不动即输与追球玩家获胜、过马路的安全人行道、移动冷却与困难模式 1.5 倍时钟。所有循环都有上限。
 */
public final class KokoLiveGamesGameTest implements FabricGameTest {
    private static final int GRID = KokoLiveRules.SNAKE_GRID;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void framesSurviveTheWire(TestContext test) {
        for (KokoLiveGameKind kind : KokoLiveGameKind.values()) {
            test.assertEquals(kind, KokoLiveGameKind.fromWire(kind.wire()), "wire id of " + kind);
            for (boolean hard : new boolean[]{false, true}) {
                KokoLiveGame game = KokoLiveGame.create(kind, hard, 7L);
                for (int tick = 0; tick < 45; tick++) {
                    game.serverTick();
                }
                KokoLiveFrame frame = game.frame();
                test.assertEquals(kind, frame.kind(), "frame kind");
                test.assertEquals(hard, frame.hard(), "frame hard flag");
                PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
                KokoLiveFrame.write(buf, frame);
                KokoLiveFrame read = KokoLiveFrame.read(buf);
                test.assertEquals(frame, read, kind + " frame round trip");
                test.assertEquals(0, buf.readableBytes(), kind + " frame reads every byte");
            }
        }
        PacketByteBuf bad = new PacketByteBuf(Unpooled.buffer());
        bad.writeByte(99);
        bad.writeBoolean(false);
        bad.writeByte(0);
        bad.writeByte(1);
        boolean rejected = false;
        try {
            KokoLiveFrame.read(bad);
        } catch (DecoderException expected) {
            rejected = true;
        }
        test.assertTrue(rejected, "an unknown game kind is rejected");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void goalsFollowTheMode(TestContext test) {
        int[] normal = {12, 3, 2};
        int[] hard = {18, 5, 3};
        KokoLiveGameKind[] kinds = {KokoLiveGameKind.SNAKE, KokoLiveGameKind.PONG, KokoLiveGameKind.CROSSING};
        for (int i = 0; i < kinds.length; i++) {
            test.assertEquals(normal[i], KokoLiveGame.create(kinds[i], false, 1L).goal(), kinds[i] + " normal goal");
            test.assertEquals(hard[i], KokoLiveGame.create(kinds[i], true, 1L).goal(), kinds[i] + " hard goal");
            test.assertEquals(hard[i], KokoLiveGame.create(kinds[i], true, 1L).frame().goal(), kinds[i] + " frame goal");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void snakeHitsTheWall(TestContext test) {
        KokoLiveGame game = KokoLiveGame.create(KokoLiveGameKind.SNAKE, false, 1L);
        KokoLiveFrame.Snake last = snake(game);
        for (int tick = 0; tick < 200 && game.outcome() == KokoLiveOutcome.RUNNING; tick++) {
            last = snake(game);
            game.serverTick();
        }
        test.assertEquals(KokoLiveOutcome.FAILURE, game.outcome(), "running into the right wall fails");
        test.assertEquals(GRID - 1, KokoLiveRules.snakeCellX(snake(game).cells().get(0)), "the head stopped at the wall");
        test.assertEquals(last.cells(), snake(game).cells(), "the failing step does not move the snake");
        game.applyInput(KokoLiveInput.UP, KokoLiveInput.UP);
        game.serverTick();
        test.assertEquals(KokoLiveOutcome.FAILURE, game.outcome(), "a finished game stays finished");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void snakeEatsGrowsAndWins(TestContext test) {
        for (boolean hard : new boolean[]{false, true}) {
            KokoLiveGame game = KokoLiveGame.create(KokoLiveGameKind.SNAKE, hard, 3L);
            for (int tick = 0; tick < 8_000 && game.outcome() == KokoLiveOutcome.RUNNING; tick++) {
                steerAlongCycle(game);
                game.serverTick();
                test.assertEquals(KokoLiveRules.SNAKE_START_LENGTH + game.progress(), snake(game).cells().size(),
                        "each bean adds one segment");
            }
            test.assertEquals(KokoLiveOutcome.SUCCESS, game.outcome(), "following a closed tour eats every bean");
            test.assertEquals(game.goal(), game.progress(), "success at the goal");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void snakeBitesItself(TestContext test) {
        KokoLiveGame game = KokoLiveGame.create(KokoLiveGameKind.SNAKE, false, 5L);
        int head = snake(game).cells().get(0);
        boolean started = false;
        // Grow to five segments along the safe tour, then turn into a tight square right after a step.
        // 沿安全路线长到五节，然后在某一步之后立即转一个小方块。
        for (int tick = 0; tick < 8_000 && game.outcome() == KokoLiveOutcome.RUNNING; tick++) {
            int now = snake(game).cells().get(0);
            boolean stepped = now != head;
            head = now;
            if (stepped && game.progress() >= 1) {
                started = true;
                break;
            }
            steerAlongCycle(game);
            game.serverTick();
        }
        test.assertTrue(started, "the snake grew");
        KokoLiveFrame.Snake frame = snake(game);
        int direction = frame.direction();
        int x = KokoLiveRules.snakeCellX(head);
        int y = KokoLiveRules.snakeCellY(head);
        int side = direction == KokoLiveInput.LEFT || direction == KokoLiveInput.RIGHT
                ? (y > 0 ? KokoLiveInput.UP : KokoLiveInput.DOWN)
                : (x > 0 ? KokoLiveInput.LEFT : KokoLiveInput.RIGHT);
        game.applyInput(0, side);
        game.applyInput(0, opposite(direction));
        int steps = 0;
        boolean thirdQueued = false;
        for (int tick = 0; tick < 100 && game.outcome() == KokoLiveOutcome.RUNNING; tick++) {
            game.serverTick();
            int now = snake(game).cells().get(0);
            if (now != head) {
                head = now;
                steps++;
            }
            if (steps == 1 && !thirdQueued) {
                game.applyInput(0, opposite(side));
                thirdQueued = true;
            }
        }
        test.assertEquals(KokoLiveOutcome.FAILURE, game.outcome(), "turning back into the body fails");
        test.assertEquals(2, steps, "the square's first two steps were inside the grid, the third hit the neck");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void pongIdleLoses(TestContext test) {
        for (boolean hard : new boolean[]{false, true}) {
            for (long seed = 0; seed < 8; seed++) {
                KokoLiveGame game = KokoLiveGame.create(KokoLiveGameKind.PONG, hard, seed);
                for (int tick = 0; tick < 200 && game.outcome() == KokoLiveOutcome.RUNNING; tick++) {
                    game.serverTick();
                }
                test.assertEquals(KokoLiveOutcome.FAILURE, game.outcome(), "the serve passes a paddle left in the middle");
                test.assertEquals(0, game.progress(), "no goal without play");
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void pongTrackerWins(TestContext test) {
        for (boolean hard : new boolean[]{false, true}) {
            for (long seed = 1; seed <= 3; seed++) {
                KokoLiveGame game = KokoLiveGame.create(KokoLiveGameKind.PONG, hard, seed);
                int progress = 0;
                for (int tick = 0; tick < 4_000 && game.outcome() == KokoLiveOutcome.RUNNING; tick++) {
                    KokoLiveFrame.Pong frame = (KokoLiveFrame.Pong) game.frame();
                    game.applyInput(trackBall(frame), 0);
                    game.serverTick();
                    if (game.progress() != progress) {
                        test.assertEquals(progress + 1, game.progress(), "one goal at a time");
                        progress = game.progress();
                        KokoLiveFrame.Pong served = (KokoLiveFrame.Pong) game.frame();
                        if (game.outcome() == KokoLiveOutcome.RUNNING) {
                            test.assertTrue(served.serveDelay() > 0 && served.ballVy() > 0.0F
                                    && served.ballX() == KokoLiveRules.PONG_WIDTH / 2.0F
                                    && served.ballY() == KokoLiveRules.PONG_HEIGHT / 2.0F,
                                    "a goal re-serves from the centre, downwards");
                        }
                    }
                }
                test.assertEquals(KokoLiveOutcome.SUCCESS, game.outcome(), "a player who tracks and angles the ball wins");
                test.assertEquals(game.goal(), game.progress(), "success at the goal");
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void crossingSidewalkIsSafe(TestContext test) {
        for (boolean hard : new boolean[]{false, true}) {
            for (long seed = 0; seed < 4; seed++) {
                KokoLiveGame game = KokoLiveGame.create(KokoLiveGameKind.CROSSING, hard, seed);
                for (int tick = 0; tick < 2_000; tick++) {
                    game.applyInput(KokoLiveInput.ALL, KokoLiveInput.DOWN);
                    game.serverTick();
                }
                test.assertEquals(KokoLiveOutcome.RUNNING, game.outcome(), "waiting on the start sidewalk never fails");
                test.assertEquals(KokoLiveRules.CROSSING_START_ROW, crossing(game).playerRow(), "DOWN on the sidewalk");
                test.assertEquals(0, game.progress(), "no crossing while waiting");
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void crossingMoveCooldown(TestContext test) {
        KokoLiveGame game = KokoLiveGame.create(KokoLiveGameKind.CROSSING, false, 11L);
        int firstLane = KokoLiveRules.CROSSING_START_ROW - 1;
        for (int tick = 0; tick < 2_000 && !clearFor(crossing(game), firstLane, 16); tick++) {
            game.serverTick();
        }
        test.assertTrue(clearFor(crossing(game), firstLane, 16), "the first lane opens up");
        game.applyInput(KokoLiveInput.UP, KokoLiveInput.UP);
        game.serverTick();
        test.assertEquals(firstLane, crossing(game).playerRow(), "UP moves one lane");
        test.assertEquals(KokoLiveRules.MOVE_COOLDOWN_SIM_TICKS, crossing(game).moveCooldown(), "the move starts the cooldown");
        for (int tick = 1; tick < KokoLiveRules.MOVE_COOLDOWN_SIM_TICKS; tick++) {
            game.applyInput(KokoLiveInput.UP, KokoLiveInput.UP);
            game.serverTick();
            test.assertEquals(firstLane, crossing(game).playerRow(), "no second move inside the cooldown");
        }
        test.assertEquals(KokoLiveOutcome.RUNNING, game.outcome(), "the lane stayed clear");
        game.applyInput(KokoLiveInput.DOWN, KokoLiveInput.DOWN);
        game.serverTick();
        test.assertEquals(KokoLiveRules.CROSSING_START_ROW, crossing(game).playerRow(), "a move once the cooldown ends");
        test.assertEquals(KokoLiveOutcome.RUNNING, game.outcome(), "back on the sidewalk");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void hardRunsOneAndAHalfTimesFaster(TestContext test) {
        for (KokoLiveGameKind kind : KokoLiveGameKind.values()) {
            KokoLiveGame normal = KokoLiveGame.create(kind, false, 2L);
            KokoLiveGame hard = KokoLiveGame.create(kind, true, 2L);
            for (int tick = 0; tick < 20; tick++) {
                normal.serverTick();
                hard.serverTick();
            }
            test.assertEquals(20L, normal.simTicks(), kind + " normal: one sim tick per server tick");
            test.assertEquals(30L, hard.simTicks(), kind + " hard: three sim ticks every two server ticks");
        }
        KokoLiveGame normal = KokoLiveGame.create(KokoLiveGameKind.CROSSING, false, 2L);
        KokoLiveGame hard = KokoLiveGame.create(KokoLiveGameKind.CROSSING, true, 2L);
        KokoLiveFrame.Crossing.Lane before = crossing(normal).lanes().get(0);
        test.assertEquals(before, crossing(hard).lanes().get(0), "the same seed builds the same road");
        for (int tick = 0; tick < 20; tick++) {
            normal.serverTick();
            hard.serverTick();
        }
        float start = before.cars().get(0).start();
        float velocity = before.velocity();
        float normalMoved = KokoLiveRules.wrapRing(crossing(normal).lanes().get(0).cars().get(0).start() - start);
        float hardMoved = KokoLiveRules.wrapRing(crossing(hard).lanes().get(0).cars().get(0).start() - start);
        test.assertTrue(Math.abs(normalMoved - KokoLiveRules.wrapRing(velocity * 20)) < 1.0E-3F, "normal cars: 20 sim ticks");
        test.assertTrue(Math.abs(hardMoved - KokoLiveRules.wrapRing(velocity * 30)) < 1.0E-3F, "hard cars: 30 sim ticks");
        test.complete();
    }

    private static KokoLiveFrame.Snake snake(KokoLiveGame game) {
        return (KokoLiveFrame.Snake) game.frame();
    }

    private static KokoLiveFrame.Crossing crossing(KokoLiveGame game) {
        return (KokoLiveFrame.Crossing) game.frame();
    }

    /**
     * Presses the direction towards the next cell of a closed tour of the grid that contains the start position (rows
     * 1, 3, 5, 7 run right over columns 0-6, the others left, column 7 leads back up), so the snake never meets a wall
     * or its own body and passes every cell.
     * 按下通往网格闭合巡游路线下一格的方向（该路线包含起始位置：第 1、3、5、7 行在第 0-6 列向右，其余行向左，第 7 列向上返回），
     * 因此蛇不会撞墙或撞到自己，且会经过每一个格子。
     */
    private static void steerAlongCycle(KokoLiveGame game) {
        int head = snake(game).cells().get(0);
        int x = KokoLiveRules.snakeCellX(head);
        int y = KokoLiveRules.snakeCellY(head);
        int direction;
        if (x == GRID - 1) {
            direction = y > 0 ? KokoLiveInput.UP : KokoLiveInput.LEFT;
        } else if (y % 2 == 1) {
            direction = x < GRID - 2 ? KokoLiveInput.RIGHT : y == GRID - 1 ? KokoLiveInput.RIGHT : KokoLiveInput.DOWN;
        } else {
            direction = x > 0 ? KokoLiveInput.LEFT : KokoLiveInput.DOWN;
        }
        game.applyInput(0, direction);
    }

    private static int opposite(int direction) {
        return switch (direction) {
            case KokoLiveInput.UP -> KokoLiveInput.DOWN;
            case KokoLiveInput.DOWN -> KokoLiveInput.UP;
            case KokoLiveInput.LEFT -> KokoLiveInput.RIGHT;
            default -> KokoLiveInput.LEFT;
        };
    }

    /**
     * Held keys of a player who moves her paddle under the ball's landing point, hitting it off-centre so the return
     * is angled away from the opponent.
     * 一名玩家的按键：把球拍移到球的落点下方，并用偏离中心的位置击球，使回球斜向远离对手。
     */
    private static int trackBall(KokoLiveFrame.Pong frame) {
        float target = frame.ballX();
        if (frame.ballVy() > 0.0F) {
            float halfBall = KokoLiveRules.PONG_BALL_SIZE / 2.0F;
            float contactY = KokoLiveRules.pongPaddleY(true) - KokoLiveRules.PONG_PADDLE_HEIGHT / 2.0F - halfBall;
            float landing = frame.ballX() + frame.ballVx() * (contactY - frame.ballY()) / frame.ballVy();
            // Fold the straight path at the side walls. / 在两侧墙壁处折回直线路径。
            float span = KokoLiveRules.PONG_WIDTH - 2.0F * halfBall;
            float folded = ((landing - halfBall) % (2.0F * span) + 2.0F * span) % (2.0F * span);
            landing = (folded > span ? 2.0F * span - folded : folded) + halfBall;
            float away = frame.opponentX() < KokoLiveRules.PONG_WIDTH / 2.0F ? -6.0F : 6.0F;
            target = landing - away;
        }
        if (target > frame.playerX() + 1.0F) {
            return KokoLiveInput.RIGHT;
        }
        return target < frame.playerX() - 1.0F ? KokoLiveInput.LEFT : 0;
    }

    /** Whether no car of {@code row}'s lane covers her column in the next {@code simTicks}. / 未来 {@code simTicks} 内该车道是否没有车覆盖她所在的列。 */
    private static boolean clearFor(KokoLiveFrame.Crossing frame, int row, int simTicks) {
        KokoLiveFrame.Crossing.Lane lane = frame.lanes().get(row - 1);
        for (int tick = 0; tick <= simTicks; tick++) {
            for (KokoLiveFrame.Crossing.Car car : lane.cars()) {
                if (KokoLiveRules.crossingCarHitsPlayer(KokoLiveRules.wrapRing(car.start() + lane.velocity() * tick),
                        car.length())) {
                    return false;
                }
            }
        }
        return true;
    }
}
