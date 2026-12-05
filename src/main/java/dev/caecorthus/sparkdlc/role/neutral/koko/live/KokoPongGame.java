package dev.caecorthus.sparkdlc.role.neutral.koko.live;

/**
 * 弹球板 Pong: her paddle at the bottom (held LEFT / RIGHT), an opponent paddle at the top. The ball is served from
 * the centre downwards at a random angle that misses a paddle left in the middle. Where the ball meets a paddle sets
 * the bounce angle (up to {@link KokoLiveRules#PONG_MAX_BOUNCE_DEGREES} at the edge), and every hit speeds it up a
 * little. The opponent is slower than she is, reacts late and aims with a random error, so angled returns beat it.
 * Ball past the top = +1 and a new serve from the centre; ball past the bottom = FAILURE.
 * 弹球板：她的球拍在底部（按住左 / 右），对手球拍在顶部。球从中央向下发出，角度随机，且一定会越过停在中间不动的球拍。
 * 球打在球拍上的位置决定反弹角度（打在边缘时最大 {@link KokoLiveRules#PONG_MAX_BOUNCE_DEGREES}），每次击球都会稍微加速。
 * 对手比她慢、反应较晚且瞄准带随机误差，因此斜线回球可以打穿它。球越过顶部 = +1，并从中央重新发球；球越过底部即失败。
 */
public final class KokoPongGame extends KokoLiveGame {
    private static final float HALF_BALL = KokoLiveRules.PONG_BALL_SIZE / 2.0F;
    private static final float HALF_PADDLE = KokoLiveRules.PONG_PADDLE_WIDTH / 2.0F;
    private static final float MIN_PADDLE_X = HALF_PADDLE;
    private static final float MAX_PADDLE_X = KokoLiveRules.PONG_WIDTH - HALF_PADDLE;
    /** The ball's centre y where it touches her paddle / the opponent's. / 球碰到她的球拍 / 对手球拍时的球心 y。 */
    private static final float PLAYER_CONTACT_Y = KokoLiveRules.pongPaddleY(true)
            - KokoLiveRules.PONG_PADDLE_HEIGHT / 2.0F - HALF_BALL;
    private static final float OPPONENT_CONTACT_Y = KokoLiveRules.pongPaddleY(false)
            + KokoLiveRules.PONG_PADDLE_HEIGHT / 2.0F + HALF_BALL;

    private int held;
    private int warmup = KokoLiveRules.WARMUP_SIM_TICKS;
    private int serveDelay;
    private float ballX;
    private float ballY;
    private float ballVx;
    private float ballVy;
    private float speed;
    private float playerX = KokoLiveRules.PONG_WIDTH / 2.0F;
    private float playerVx;
    private float opponentX = KokoLiveRules.PONG_WIDTH / 2.0F;
    private float opponentVx;
    private float opponentError;
    private float wanderTarget = KokoLiveRules.PONG_WIDTH / 2.0F;

    KokoPongGame(boolean hard, long seed) {
        super(KokoLiveGameKind.PONG, hard, seed);
        serve(0);
    }

    @Override
    public void applyInput(int held, int pressed) {
        if (running()) {
            this.held = held;
        }
    }

    @Override
    protected void simTick() {
        movePlayer();
        moveOpponent();
        if (warmup > 0) {
            warmup--;
            return;
        }
        if (serveDelay > 0) {
            serveDelay--;
            return;
        }
        moveBall();
    }

    private void movePlayer() {
        int direction = ((held & KokoLiveInput.RIGHT) != 0 ? 1 : 0) - ((held & KokoLiveInput.LEFT) != 0 ? 1 : 0);
        float next = clamp(playerX + direction * KokoLiveRules.PONG_PLAYER_SPEED, MIN_PADDLE_X, MAX_PADDLE_X);
        playerVx = next - playerX;
        playerX = next;
    }

    private void moveOpponent() {
        boolean ballMoving = warmup == 0 && serveDelay == 0;
        boolean tracking = ballMoving && ballVy < 0.0F && ballY < KokoLiveRules.PONG_OPPONENT_REACT_Y;
        float target = tracking ? ballX + opponentError : wanderTarget;
        float maxStep = tracking ? KokoLiveRules.PONG_OPPONENT_SPEED : KokoLiveRules.PONG_OPPONENT_WANDER_SPEED;
        float next = clamp(opponentX + clamp(target - opponentX, -maxStep, maxStep), MIN_PADDLE_X, MAX_PADDLE_X);
        opponentVx = next - opponentX;
        opponentX = next;
        if (!tracking && Math.abs(wanderTarget - opponentX) < 0.5F) {
            wanderTarget = randomPaddleX();
        }
    }

    private void moveBall() {
        float previousX = ballX;
        float previousY = ballY;
        ballX += ballVx;
        ballY += ballVy;
        if (ballX < HALF_BALL) {
            ballX = 2.0F * HALF_BALL - ballX;
            ballVx = -ballVx;
        } else if (ballX > KokoLiveRules.PONG_WIDTH - HALF_BALL) {
            ballX = 2.0F * (KokoLiveRules.PONG_WIDTH - HALF_BALL) - ballX;
            ballVx = -ballVx;
        }
        if (ballVy > 0.0F && previousY <= PLAYER_CONTACT_Y && ballY >= PLAYER_CONTACT_Y) {
            float contactX = contactX(previousX, previousY, PLAYER_CONTACT_Y);
            if (Math.abs(contactX - playerX) <= HALF_PADDLE + HALF_BALL) {
                bounce(contactX, PLAYER_CONTACT_Y, playerX, -1.0F);
                // A fresh aim error for the opponent on every return. / 每次回球都给对手一个新的瞄准误差。
                opponentError = (float) ((random.nextDouble() * 2.0 - 1.0) * KokoLiveRules.PONG_OPPONENT_ERROR);
                return;
            }
        } else if (ballVy < 0.0F && previousY >= OPPONENT_CONTACT_Y && ballY <= OPPONENT_CONTACT_Y) {
            float contactX = contactX(previousX, previousY, OPPONENT_CONTACT_Y);
            if (Math.abs(contactX - opponentX) <= HALF_PADDLE + HALF_BALL) {
                bounce(contactX, OPPONENT_CONTACT_Y, opponentX, 1.0F);
                wanderTarget = randomPaddleX();
                return;
            }
        }
        if (ballY < 0.0F) {
            if (!score()) {
                serve(KokoLiveRules.PONG_SERVE_DELAY_SIM_TICKS);
            }
        } else if (ballY > KokoLiveRules.PONG_HEIGHT) {
            fail();
        }
    }

    /**
     * The ball's x where its path crossed {@code contactY} this tick, folded back into the field.
     * 本刻球的路径穿过 {@code contactY} 时的 x，折回场地内。
     */
    private float contactX(float previousX, float previousY, float contactY) {
        float t = ballY == previousY ? 1.0F : (contactY - previousY) / (ballY - previousY);
        float x = previousX + (ballX - previousX) * t;
        return clamp(x, HALF_BALL, KokoLiveRules.PONG_WIDTH - HALF_BALL);
    }

    /** {@code verticalSign} -1 sends the ball up, 1 down. / {@code verticalSign} 为 -1 时向上反弹，1 时向下。 */
    private void bounce(float contactX, float contactY, float paddleX, float verticalSign) {
        float offset = clamp((contactX - paddleX) / (HALF_PADDLE + HALF_BALL), -1.0F, 1.0F);
        double angle = Math.toRadians(offset * KokoLiveRules.PONG_MAX_BOUNCE_DEGREES);
        speed = Math.min(KokoLiveRules.PONG_MAX_SPEED, speed * KokoLiveRules.PONG_SPEEDUP);
        ballX = contactX;
        ballY = contactY;
        ballVx = (float) (Math.sin(angle) * speed);
        ballVy = (float) (Math.cos(angle) * speed) * verticalSign;
    }

    private void serve(int delay) {
        serveDelay = delay;
        speed = KokoLiveRules.PONG_SERVE_SPEED;
        ballX = KokoLiveRules.PONG_WIDTH / 2.0F;
        ballY = KokoLiveRules.PONG_HEIGHT / 2.0F;
        double degrees = KokoLiveRules.PONG_SERVE_MIN_DEGREES
                + random.nextDouble() * (KokoLiveRules.PONG_SERVE_MAX_DEGREES - KokoLiveRules.PONG_SERVE_MIN_DEGREES);
        double angle = Math.toRadians(random.nextBoolean() ? degrees : -degrees);
        ballVx = (float) (Math.sin(angle) * speed);
        ballVy = (float) (Math.cos(angle) * speed);
        wanderTarget = randomPaddleX();
    }

    private float randomPaddleX() {
        return (float) (MIN_PADDLE_X + random.nextDouble() * (MAX_PADDLE_X - MIN_PADDLE_X));
    }

    @Override
    public KokoLiveFrame frame() {
        return new KokoLiveFrame.Pong(hard(), progress(), goal(), warmup, serveDelay, ballX, ballY, ballVx, ballVy,
                playerX, playerVx, opponentX, opponentVx);
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }
}
