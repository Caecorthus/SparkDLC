package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Card reader: drag the card through the slot in one smooth stroke, neither jerky nor creeping. / 刷卡器：以一记平滑拖动把卡划过卡槽，过快、倒退或凑不够匀速样本都会报警。 */
public final class SwipeCardGame extends MapGameLogic {
    private static final int LENGTH = 260, MIN_SAMPLES = 8, START_ZONE = 34;
    private int progress, strikes;
    private long sampleTime = -1;
    private int lastX = -1;

    public SwipeCardGame(long seed, long started) {
        super(seed, started);
    }

    @Override protected boolean continuous(String action) { return "swipe".equals(action); }

    @Override protected boolean continuousInput(String action, int first, int second, long now) {
        int x = clamp(first, 0, LENGTH);
        // The stroke has to begin at the mouth of the slot. / 一记刷卡必须从卡槽入口开始。
        if (sampleTime < 0 && x > START_ZONE) return true;
        if (sampleTime >= 0) {
            if (now <= sampleTime) return true;
            long dt = now - sampleTime;
            int delta = x - lastX;
            double speed = delta / (double) dt;
            if (delta < 0 || speed > 9.0) {
                if (++strikes >= 3) failed = true;
                // A rejected sample moves nothing. / 被拒样本不推进进度。
                return true;
            }
            if (delta >= 1 && speed >= 1.0) correct++;
        }
        sampleTime = now;
        lastX = x;
        progress = Math.max(progress, x);
        if (progress >= LENGTH) {
            if (correct >= MIN_SAMPLES) complete = true;
            else failed = true;
        }
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("progress", progress);
        view.putInt("length", LENGTH);
        view.putInt("strikes", strikes);
        view.putInt("smooth", correct);
        view.putInt("need", MIN_SAMPLES);
    }
}
