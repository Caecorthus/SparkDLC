package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Tumbler timing: set five pins by clicking while the oscillating pick rests inside its notch. / 弹子对时：在振荡拨片落入缺口时点击，依次定下五个弹子。 */
public final class LockpickGame extends MapGameLogic {
    private static final int PINS = 5;
    private final int[] speed = new int[PINS], target = new int[PINS], width = new int[PINS];
    private int pin, elapsed, strikes;

    public LockpickGame(long seed, long started) {
        super(seed, started);
        for (int i = 0; i < PINS; i++) {
            speed[i] = 3 + random.nextInt(5);
            target[i] = 14 + random.nextInt(70);
            width[i] = 10 + random.nextInt(6);
        }
    }

    @Override public boolean realtime() { return true; }
    @Override protected void tick() { elapsed++; }

    private int position() {
        // A two-tick client refresh must never skip even the narrowest target.
        int cycle = 24 * speed[pin];
        int phase = elapsed % cycle;
        int half = cycle / 2;
        int triangle = phase < half ? phase : cycle - phase;
        return triangle * 100 / half;
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"click".equals(action)) return false;
        int pos = position();
        if (Math.abs(pos - target[pin]) <= width[pin] / 2) {
            correct++;
            strikes = 0;
            if (++pin >= PINS) complete = true;
        } else if (++strikes >= 3) failed = true;
        else wrong++;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("pin", pin);
        view.putInt("pins", PINS);
        view.putInt("strikes", strikes);
        if (complete) return;
        view.putInt("pos", position());
        view.putInt("speed", speed[pin]);
        view.putInt("target", target[pin]);
        view.putInt("width", width[pin]);
    }
}
