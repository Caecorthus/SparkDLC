package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Radio calibration: tune the receiver onto the target frequency and hold it steady for two seconds. / 信号校准：把接收频率调上目标频率并稳定保持两秒。 */
public final class SignalCalibrationGame extends MapGameLogic {
    private final int target;
    private int frequency, hold;

    public SignalCalibrationGame(long seed, long started) {
        super(seed, started);
        target = 20 + random.nextInt(61);
        frequency = 10 + random.nextInt(81);
        if (Math.abs(frequency - target) < 8) frequency = frequency < 50 ? frequency + 16 : frequency - 16;
    }

    @Override public boolean realtime() { return true; }
    @Override protected void tick() {
        if (Math.abs(frequency - target) <= 2) {
            if (++hold >= 40) complete = true;
        } else hold = 0;
    }

    @Override protected boolean continuous(String action) { return "tune".equals(action); }

    @Override protected boolean continuousInput(String action, int first, int second, long now) {
        frequency = clamp(first, 0, 100);
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("frequency", frequency);
        view.putInt("target", target);
        view.putInt("hold", hold);
    }
}
