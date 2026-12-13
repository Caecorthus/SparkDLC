package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/** Sewer pipe flight: flap through the moving gaps and survive thirty seconds without a collision. / 下水道管道飞行：扇翅穿过移动的缺口，三十秒无碰撞即完成。 */
public final class PipeBirdGame extends MapGameLogic {
    private static final int WIDTH = 320, HEIGHT = 170, BIRD_X = 72, RADIUS = 7, PIPE_W = 34, GAP = 66;
    private static final int SURVIVE_TICKS = 600, SPACING = 95, MAX_PIPES = 6;
    private final int[] pipeX = new int[MAX_PIPES], gapY = new int[MAX_PIPES];
    private final boolean[] active = new boolean[MAX_PIPES];
    private double birdY = HEIGHT / 2.0, velocity;
    private long time;

    public PipeBirdGame(long seed, long started) {
        super(seed, started);
    }

    @Override public boolean realtime() { return true; }
    @Override protected void tick() {
        time++;
        birdY += velocity;
        velocity = Math.min(4.2, Math.max(-4.5, velocity + 0.45));
        if (birdY < RADIUS || birdY > HEIGHT - RADIUS) { failed = true; return; }
        for (int slot = 0; slot < MAX_PIPES; slot++) {
            if (!active[slot]) continue;
            pipeX[slot] -= 3;
            if (pipeX[slot] + PIPE_W < 0) active[slot] = false;
        }
        int rightmost = -SPACING;
        for (int slot = 0; slot < MAX_PIPES; slot++) if (active[slot]) rightmost = Math.max(rightmost, pipeX[slot]);
        if (rightmost + SPACING <= WIDTH) {
            for (int slot = 0; slot < MAX_PIPES; slot++) {
                if (!active[slot]) {
                    active[slot] = true;
                    pipeX[slot] = WIDTH + 4;
                    gapY[slot] = 28 + random.nextInt(HEIGHT - 56 - GAP);
                    break;
                }
            }
        }
        for (int slot = 0; slot < MAX_PIPES; slot++) {
            if (!active[slot]) continue;
            if (BIRD_X + RADIUS > pipeX[slot] && BIRD_X - RADIUS < pipeX[slot] + PIPE_W) {
                if (birdY - RADIUS < gapY[slot] || birdY + RADIUS > gapY[slot] + GAP) { failed = true; return; }
            }
        }
        if (time >= SURVIVE_TICKS) complete = true;
    }

    // A flap is a control impulse: idempotent within one tick, so it rides the continuous lane
    // and never queues behind the acknowledgement round-trip. / 扇翅是控件脉冲：一刻内幂等，因此
    // 走连续通道，绝不在确认往返之后排队。
    @Override protected boolean continuous(String action) { return "flap".equals(action); }

    @Override protected boolean continuousInput(String action, int first, int second, long now) {
        velocity = Math.max(-4.5, velocity - 4.2);
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("elapsed", (int) time);
        view.putInt("survive", SURVIVE_TICKS);
        view.putInt("birdY", (int) birdY);
        var list = new NbtList();
        for (int slot = 0; slot < MAX_PIPES; slot++) {
            if (!active[slot]) continue;
            var pipe = new NbtCompound();
            pipe.putInt("x", pipeX[slot]);
            pipe.putInt("gap", gapY[slot]);
            list.add(pipe);
        }
        view.put("pipes", list);
    }
}
