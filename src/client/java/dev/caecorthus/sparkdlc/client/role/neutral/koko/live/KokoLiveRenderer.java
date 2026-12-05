package dev.caecorthus.sparkdlc.client.role.neutral.koko.live;

import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveFrame;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveInput;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveRules;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * Pixel-art painter of a Koko stream frame, shared by her fullscreen minigame screen (~300 px) and the viewers' small
 * window (~120 px). Everything is plain {@link DrawContext#fill} rectangles inside the given rect: a dark screen with a
 * thin border, the progress line "progress / goal" on top, the game field fitted below it (aspect kept, centred, whole
 * pixels per unit when there is room), and a slight red tint for a HARD stream. Moving things (ball, paddles, cars) are
 * extrapolated from the frame's velocities by {@code ticksSinceFrame}, clamped to {@link #MAX_EXTRAPOLATION_TICKS}.
 * Display only: it never changes the frame.
 * 可可直播帧的像素风绘制器，由她的全屏小游戏界面（约 300 像素）与观众的小窗口（约 120 像素）共用。全部用
 * {@link DrawContext#fill} 矩形画在给定区域内：带细边框的深色屏幕、顶部的 "进度 / 目标" 行、其下方适配的游戏场地（保持宽高比、
 * 居中，空间足够时每单位取整数像素），困难直播时整体略带红色。移动物体（球、球拍、车辆）依据帧内速度按
 * {@code ticksSinceFrame} 外推，最多 {@link #MAX_EXTRAPOLATION_TICKS}。仅用于展示：从不修改帧。
 */
public final class KokoLiveRenderer {
    /** Frames come every server tick; never guess further than this. / 帧每个服务端刻到达一次；外推不超过此值。 */
    public static final float MAX_EXTRAPOLATION_TICKS = 2.0F;

    private static final int SCREEN = 0xFF0E0C16;
    private static final int BORDER = 0xFF6B6491;
    private static final int FIELD = 0xFF17141F;
    private static final int TEXT = 0xFFE6E1FF;
    private static final int HARD_TINT = 0x2CFF2030;

    private static final int SNAKE_CHECKER = 0xFF1C1927;
    private static final int SNAKE_BODY = 0xFF3FA34D;
    private static final int SNAKE_BODY_DARK = 0xFF35893F;
    private static final int SNAKE_HEAD = 0xFF9BFF7A;
    private static final int SNAKE_EYE = 0xFF0E0C16;
    private static final int BEAN = 0xFFFF4D6D;
    private static final int BEAN_SHINE = 0xFFFFC2CE;

    private static final int PONG_NET = 0xFF2E2A42;
    private static final int PONG_WALL = 0xFF3A3552;
    private static final int PONG_PLAYER = 0xFFB5AFE2;
    private static final int PONG_OPPONENT = 0xFFE07A5F;
    private static final int PONG_BALL = 0xFFF5F5F5;

    private static final int SIDEWALK = 0xFF4A4458;
    private static final int SIDEWALK_FAR = 0xFF46584A;
    private static final int SIDEWALK_JOINT = 0xFF3B3648;
    private static final int ROAD = 0xFF26242E;
    private static final int LANE_DASH = 0xFF6E6A7A;
    private static final int[] CARS = {0xFFE63946, 0xFFF4A261, 0xFF2A9D8F, 0xFF4A86C5, 0xFFE9C46A};
    private static final int CAR_GLASS = 0xFF1A2333;
    private static final int SKIN = 0xFFFFD9B8;
    private static final int HAIR = 0xFF6F5A8C;
    private static final int DRESS = 0xFFB5AFE2;
    private static final int LEGS = 0xFF5B5577;
    private static final int COOLDOWN = 0xFFFFD166;

    private KokoLiveRenderer() {
    }

    /**
     * Draws the frame's game field fitted into the rect (aspect kept, centred), pixel-art style, a slight red tint
     * when {@code frame.hard()}, and the progress line "progress / goal" inside the rect's top. {@code ticksSinceFrame}
     * (>= 0) lets moving things be extrapolated smoothly between 20 Hz frames. Draws nothing outside the rect.
     * 把帧的游戏场地适配绘制到矩形内（保持宽高比、居中），像素风格；{@code frame.hard()} 时略带红色，并在矩形顶部内侧绘制
     * "进度 / 目标"。{@code ticksSinceFrame}（>= 0）用于在 20 Hz 帧之间平滑外推移动物体。不在矩形外绘制任何内容。
     */
    public static void render(DrawContext context, TextRenderer textRenderer, KokoLiveFrame frame, int x, int y,
                              int width, int height, float ticksSinceFrame) {
        if (width < 8 || height < 8) {
            return;
        }
        context.fill(x, y, x + width, y + height, BORDER);
        context.fill(x + 1, y + 1, x + width - 1, y + height - 1, SCREEN);
        int header = textRenderer.fontHeight + 3;
        int areaX = x + 3;
        int areaY = y + header;
        int areaWidth = width - 6;
        int areaHeight = height - header - 3;
        float ticks = Float.isFinite(ticksSinceFrame)
                ? Math.max(0.0F, Math.min(MAX_EXTRAPOLATION_TICKS, ticksSinceFrame)) : 0.0F;
        // Velocities are per sim tick; a hard stream runs 1.5 sim ticks per tick. / 速度以模拟刻计；困难直播每刻 1.5 个模拟刻。
        float simTicks = ticks * KokoLiveRules.simTicksPerServerTick(frame.hard());
        if (areaWidth >= 8 && areaHeight >= 8) {
            switch (frame) {
                case KokoLiveFrame.Snake snake -> drawSnake(context, textRenderer, snake, areaX, areaY, areaWidth,
                        areaHeight);
                case KokoLiveFrame.Pong pong -> drawPong(context, textRenderer, pong, areaX, areaY, areaWidth,
                        areaHeight, simTicks);
                case KokoLiveFrame.Crossing crossing -> drawCrossing(context, crossing, areaX, areaY, areaWidth,
                        areaHeight, simTicks);
            }
        }
        if (frame.hard()) {
            context.fill(x + 1, y + 1, x + width - 1, y + height - 1, HARD_TINT);
        }
        Text progress = Text.translatable("hud.sparkdlc.koko.live.progress", frame.progress(), frame.goal());
        drawCentredText(context, textRenderer, progress, x + 2, y + 2, width - 4, header - 2, 1.0F, TEXT);
    }

    private static void drawSnake(DrawContext context, TextRenderer textRenderer, KokoLiveFrame.Snake frame, int x,
                                  int y, int width, int height) {
        int grid = KokoLiveRules.SNAKE_GRID;
        int cell = Math.max(1, Math.min(width, height) / grid);
        View view = View.of(x, y, width, height, grid, grid, cell);
        view.fill(context, 0, 0, grid, grid, FIELD);
        for (int cy = 0; cy < grid; cy++) {
            for (int cx = (cy + 1) % 2; cx < grid; cx += 2) {
                view.fill(context, cx, cy, cx + 1, cy + 1, SNAKE_CHECKER);
            }
        }
        float inset = cell >= 5 ? 1.0F / cell : 0.0F;
        if (frame.bean() >= 0) {
            float bx = KokoLiveRules.snakeCellX(frame.bean());
            float by = KokoLiveRules.snakeCellY(frame.bean());
            float beanInset = cell >= 4 ? 0.22F : 0.0F;
            view.fill(context, bx + beanInset, by + beanInset, bx + 1 - beanInset, by + 1 - beanInset, BEAN);
            if (cell >= 6) {
                view.fill(context, bx + beanInset + 1.0F / cell, by + beanInset + 1.0F / cell,
                        bx + beanInset + 2.0F / cell, by + beanInset + 2.0F / cell, BEAN_SHINE);
            }
        }
        List<Integer> cells = frame.cells();
        // Each segment is bridged to the next one, so the body reads as one line. / 每节与下一节相连，身体看起来是一条线。
        for (int i = cells.size() - 1; i >= 1; i--) {
            int a = cells.get(i);
            int b = cells.get(i - 1);
            int left = Math.min(KokoLiveRules.snakeCellX(a), KokoLiveRules.snakeCellX(b));
            int top = Math.min(KokoLiveRules.snakeCellY(a), KokoLiveRules.snakeCellY(b));
            int right = Math.max(KokoLiveRules.snakeCellX(a), KokoLiveRules.snakeCellX(b)) + 1;
            int bottom = Math.max(KokoLiveRules.snakeCellY(a), KokoLiveRules.snakeCellY(b)) + 1;
            view.fill(context, left + inset, top + inset, right - inset, bottom - inset,
                    i % 2 == 0 ? SNAKE_BODY_DARK : SNAKE_BODY);
        }
        int head = cells.get(0);
        float hx = KokoLiveRules.snakeCellX(head);
        float hy = KokoLiveRules.snakeCellY(head);
        view.fill(context, hx + inset, hy + inset, hx + 1 - inset, hy + 1 - inset, SNAKE_HEAD);
        if (cell >= 6) {
            drawSnakeEyes(context, view, frame.direction(), hx, hy, cell);
        }
        if (frame.warmup() > 0) {
            drawCountdown(context, textRenderer, view, frame.warmup());
        }
    }

    private static void drawSnakeEyes(DrawContext context, View view, int direction, float hx, float hy, int cell) {
        float eye = Math.max(1, cell / 6) / (float) cell;
        float near = 0.25F;
        float far = 0.75F - eye;
        float lead = 0.62F;
        float[][] eyes = switch (direction) {
            case KokoLiveInput.UP -> new float[][]{{near, 1 - lead - eye}, {far, 1 - lead - eye}};
            case KokoLiveInput.DOWN -> new float[][]{{near, lead}, {far, lead}};
            case KokoLiveInput.LEFT -> new float[][]{{1 - lead - eye, near}, {1 - lead - eye, far}};
            default -> new float[][]{{lead, near}, {lead, far}};
        };
        for (float[] e : eyes) {
            view.fill(context, hx + e[0], hy + e[1], hx + e[0] + eye, hy + e[1] + eye, SNAKE_EYE);
        }
    }

    private static void drawPong(DrawContext context, TextRenderer textRenderer, KokoLiveFrame.Pong frame, int x,
                                 int y, int width, int height, float simTicks) {
        float fieldWidth = KokoLiveRules.PONG_WIDTH;
        float fieldHeight = KokoLiveRules.PONG_HEIGHT;
        View view = View.fit(x, y, width, height, fieldWidth, fieldHeight);
        view.fill(context, 0, 0, fieldWidth, fieldHeight, FIELD);
        float pixel = 1.0F / view.scale();
        view.fill(context, 0, 0, pixel, fieldHeight, PONG_WALL);
        view.fill(context, fieldWidth - pixel, 0, fieldWidth, fieldHeight, PONG_WALL);
        float netY = fieldHeight / 2.0F;
        for (float dash = 1.0F; dash < fieldWidth; dash += 4.0F) {
            view.fill(context, dash, netY - pixel / 2.0F, dash + 2.0F, netY + pixel / 2.0F, PONG_NET);
        }
        float halfPaddle = KokoLiveRules.PONG_PADDLE_WIDTH / 2.0F;
        float halfPaddleHeight = KokoLiveRules.PONG_PADDLE_HEIGHT / 2.0F;
        float opponentX = clamp(frame.opponentX() + frame.opponentVx() * simTicks, halfPaddle, fieldWidth - halfPaddle);
        float playerX = clamp(frame.playerX() + frame.playerVx() * simTicks, halfPaddle, fieldWidth - halfPaddle);
        float opponentY = KokoLiveRules.pongPaddleY(false);
        float playerY = KokoLiveRules.pongPaddleY(true);
        view.fill(context, opponentX - halfPaddle, opponentY - halfPaddleHeight, opponentX + halfPaddle,
                opponentY + halfPaddleHeight, PONG_OPPONENT);
        view.fill(context, playerX - halfPaddle, playerY - halfPaddleHeight, playerX + halfPaddle,
                playerY + halfPaddleHeight, PONG_PLAYER);
        float halfBall = KokoLiveRules.PONG_BALL_SIZE / 2.0F;
        float ballX = frame.ballX();
        float ballY = frame.ballY();
        if (!frame.ballResting()) {
            ballX += frame.ballVx() * simTicks;
            ballY += frame.ballVy() * simTicks;
        }
        ballX = clamp(ballX, halfBall, fieldWidth - halfBall);
        ballY = clamp(ballY, halfBall, fieldHeight - halfBall);
        view.fill(context, ballX - halfBall, ballY - halfBall, ballX + halfBall, ballY + halfBall, PONG_BALL);
        if (frame.warmup() > 0) {
            drawCountdown(context, textRenderer, view, frame.warmup());
        }
    }

    private static void drawCrossing(DrawContext context, KokoLiveFrame.Crossing frame, int x, int y, int width,
                                     int height, float simTicks) {
        float fieldWidth = KokoLiveRules.CROSSING_WIDTH;
        int rows = KokoLiveRules.CROSSING_START_ROW + 1;
        View view = View.fit(x, y, width, height, fieldWidth, rows);
        float pixel = 1.0F / view.scale();
        view.fill(context, 0, KokoLiveRules.CROSSING_FAR_ROW, fieldWidth, KokoLiveRules.CROSSING_FAR_ROW + 1,
                SIDEWALK_FAR);
        view.fill(context, 0, KokoLiveRules.CROSSING_START_ROW, fieldWidth, KokoLiveRules.CROSSING_START_ROW + 1,
                SIDEWALK);
        if (view.scale() >= 4.0F) {
            for (int joint = 1; joint < fieldWidth; joint++) {
                view.fill(context, joint, KokoLiveRules.CROSSING_FAR_ROW, joint + pixel,
                        KokoLiveRules.CROSSING_FAR_ROW + 1, SIDEWALK_JOINT);
                view.fill(context, joint, KokoLiveRules.CROSSING_START_ROW, joint + pixel,
                        KokoLiveRules.CROSSING_START_ROW + 1, SIDEWALK_JOINT);
            }
        }
        view.fill(context, 0, 1, fieldWidth, KokoLiveRules.CROSSING_START_ROW, ROAD);
        for (int row = 2; row < KokoLiveRules.CROSSING_START_ROW; row++) {
            for (float dash = 0.3F; dash < fieldWidth; dash += 1.2F) {
                view.fill(context, dash, row - pixel / 2.0F, dash + 0.6F, row + pixel / 2.0F, LANE_DASH);
            }
        }
        List<KokoLiveFrame.Crossing.Lane> lanes = frame.lanes();
        for (int lane = 0; lane < lanes.size(); lane++) {
            KokoLiveFrame.Crossing.Lane data = lanes.get(lane);
            int row = lane + 1;
            for (int i = 0; i < data.cars().size(); i++) {
                KokoLiveFrame.Crossing.Car car = data.cars().get(i);
                float start = KokoLiveRules.wrapRing(car.start() + data.velocity() * simTicks);
                int color = CARS[(lane * 2 + i) % CARS.length];
                drawCar(context, view, start, car.length(), row, data.velocity() >= 0.0F, color);
                drawCar(context, view, start - KokoLiveRules.CROSSING_RING, car.length(), row,
                        data.velocity() >= 0.0F, color);
            }
        }
        drawWalker(context, view, frame.playerRow(), frame.moveCooldown(), pixel);
    }

    private static void drawCar(DrawContext context, View view, float start, float length, int row, boolean right,
                                int color) {
        float end = start + length;
        if (end <= 0.0F || start >= KokoLiveRules.CROSSING_WIDTH) {
            return;
        }
        view.fill(context, start, row + 0.18F, end, row + 0.82F, color);
        // Windscreen at the front. / 车头的挡风玻璃。
        float glass = Math.min(0.35F, length / 4.0F);
        float glassStart = right ? end - glass - 0.12F : start + 0.12F;
        view.fill(context, glassStart, row + 0.28F, glassStart + glass, row + 0.72F, CAR_GLASS);
    }

    private static void drawWalker(DrawContext context, View view, int row, int moveCooldown, float pixel) {
        float centre = KokoLiveRules.CROSSING_PLAYER_X;
        view.fill(context, centre - 0.2F, row + 0.1F, centre + 0.2F, row + 0.2F, HAIR);
        view.fill(context, centre - 0.2F, row + 0.2F, centre + 0.2F, row + 0.45F, SKIN);
        view.fill(context, centre - 0.28F, row + 0.45F, centre + 0.28F, row + 0.78F, DRESS);
        view.fill(context, centre - 0.22F, row + 0.78F, centre - 0.06F, row + 0.95F, LEGS);
        view.fill(context, centre + 0.06F, row + 0.78F, centre + 0.22F, row + 0.95F, LEGS);
        if (moveCooldown > 0) {
            // Shrinking bar over her head: time until the next move. / 头顶逐渐缩短的条：距下次移动的时间。
            float fraction = Math.min(1.0F, moveCooldown / (float) KokoLiveRules.MOVE_COOLDOWN_SIM_TICKS);
            view.fill(context, centre - 0.4F, row + 0.02F, centre - 0.4F + 0.8F * fraction,
                    row + 0.02F + Math.max(pixel, 0.06F), COOLDOWN);
        }
    }

    private static void drawCountdown(DrawContext context, TextRenderer textRenderer, View view, int warmup) {
        int seconds = (warmup + KokoLiveRules.SIM_TICKS_PER_SECOND - 1) / KokoLiveRules.SIM_TICKS_PER_SECOND;
        Text text = Text.literal(Integer.toString(seconds));
        int lineHeight = textRenderer.fontHeight;
        float scale = view.height() >= lineHeight * 8 ? 2.0F : 1.0F;
        int boxHeight = Math.round(lineHeight * scale);
        drawCentredText(context, textRenderer, text, view.x(), view.y() + (view.height() - boxHeight) / 2,
                view.width(), boxHeight, scale, TEXT);
    }

    /**
     * Text centred in the box at up to {@code maxScale}, scaled down to fit it.
     * 在框内居中的文字，最多 {@code maxScale} 倍，放不下时缩小。
     */
    private static void drawCentredText(DrawContext context, TextRenderer textRenderer, Text text, int x, int y,
                                        int width, int height, float maxScale, int color) {
        int textWidth = textRenderer.getWidth(text);
        int lineHeight = textRenderer.fontHeight;
        if (textWidth <= 0 || width <= 0 || height <= 0) {
            return;
        }
        float scale = Math.min(Math.min(maxScale, width / (float) textWidth), height / (float) lineHeight);
        if (scale <= 0.0F) {
            return;
        }
        float drawnWidth = textWidth * scale;
        float drawnHeight = lineHeight * scale;
        context.getMatrices().push();
        context.getMatrices().translate(x + (width - drawnWidth) / 2.0F, y + (height - drawnHeight) / 2.0F, 0.0F);
        context.getMatrices().scale(scale, scale, 1.0F);
        context.drawTextWithShadow(textRenderer, text, 0, 0, color);
        context.getMatrices().pop();
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }

    /**
     * A field of {@code fieldWidth} x {@code fieldHeight} units drawn at {@code scale} pixels per unit; every fill is
     * clipped to it and is at least one pixel thick.
     * 以每单位 {@code scale} 像素绘制的 {@code fieldWidth} x {@code fieldHeight} 场地；每次填充都裁剪在其内，且至少一像素粗。
     */
    private record View(int x, int y, int width, int height, float scale) {
        static View fit(int x, int y, int width, int height, float fieldWidth, float fieldHeight) {
            float scale = Math.min(width / fieldWidth, height / fieldHeight);
            // Whole pixels per unit once there is room, for crisp pixel art. / 空间足够时每单位取整数像素，像素画更清晰。
            if (scale >= 2.0F) {
                scale = (float) Math.floor(scale);
            }
            return of(x, y, width, height, fieldWidth, fieldHeight, scale);
        }

        static View of(int x, int y, int width, int height, float fieldWidth, float fieldHeight, float scale) {
            int drawnWidth = Math.min(width, Math.round(fieldWidth * scale));
            int drawnHeight = Math.min(height, Math.round(fieldHeight * scale));
            return new View(x + (width - drawnWidth) / 2, y + (height - drawnHeight) / 2, drawnWidth, drawnHeight,
                    scale);
        }

        void fill(DrawContext context, float x0, float y0, float x1, float y1, int color) {
            int left = x + Math.round(x0 * scale);
            int top = y + Math.round(y0 * scale);
            int right = x + Math.round(x1 * scale);
            int bottom = y + Math.round(y1 * scale);
            if (right <= left) {
                right = left + 1;
            }
            if (bottom <= top) {
                bottom = top + 1;
            }
            left = Math.max(left, x);
            top = Math.max(top, y);
            right = Math.min(right, x + width);
            bottom = Math.min(bottom, y + height);
            if (right > left && bottom > top) {
                context.fill(left, top, right, bottom, color);
            }
        }
    }
}
