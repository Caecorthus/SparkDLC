package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Kitchen slicing: drop the blade exactly when the sweeping marker crosses one of the guide lines. / 后厨切配：在扫动的刀标线恰好经过参考线时下刀。 */
public final class SliceFoodGame extends MapGameLogic {
    private static final int CUTS = 5;
    private final int[] lines = new int[CUTS];
    private int cut, cursor;
    private boolean rising = true;

    public SliceFoodGame(long seed, long started) {
        super(seed, started);
        for (int i = 0; i < CUTS; i++) lines[i] = 28 + i * 56 + random.nextInt(17) - 8;
    }

    @Override public boolean realtime() { return true; }
    @Override protected void tick() {
        if (rising) {
            if (++cursor >= 300) { cursor = 300; rising = false; }
        } else if (--cursor <= 0) { cursor = 0; rising = true; }
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"slice".equals(action) || cut >= CUTS) return false;
        if (Math.abs(cursor - lines[cut]) <= 8) {
            if (++cut >= CUTS) complete = true;
            correct = cut;
        } else if (++wrong >= 4) failed = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("cursor", cursor);
        view.putIntArray("lines", lines.clone());
        view.putInt("cut", cut);
        view.putInt("cuts", CUTS);
    }
}
