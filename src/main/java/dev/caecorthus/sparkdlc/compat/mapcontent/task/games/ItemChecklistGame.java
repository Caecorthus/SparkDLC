package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Stockroom checklist: memorise the four items shown briefly, then pick exactly them from the shelf. / 库房清单：记住短暂展示的四件物品，再从货架上精确挑出。 */
public final class ItemChecklistGame extends MapGameLogic {
    private static final int POOL = 8, TARGETS = 4, PEEK_TICKS = 100;
    private final int[] targets = new int[TARGETS];
    private final boolean[] picked = new boolean[POOL];
    private long time;

    public ItemChecklistGame(long seed, long started) {
        super(seed, started);
        var order = new int[POOL];
        for (int i = 0; i < POOL; i++) order[i] = i;
        for (int i = POOL - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swap = order[i]; order[i] = order[j]; order[j] = swap;
        }
        System.arraycopy(order, 0, targets, 0, TARGETS);
    }

    @Override public boolean realtime() { return true; }
    @Override protected void tick() { time++; }

    private boolean isTarget(int item) {
        for (int target : targets) if (target == item) return true;
        return false;
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"pick".equals(action) || first < 0 || first >= POOL || time < PEEK_TICKS) return false;
        if (picked[first]) return true;
        picked[first] = true;
        if (isTarget(first)) {
            if (++correct >= TARGETS) complete = true;
        } else if (++wrong >= 3) failed = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("elapsed", (int) time);
        view.putInt("phase", time < PEEK_TICKS ? 0 : 1);
        view.putInt("peek", PEEK_TICKS);
        view.putInt("pool", POOL);
        var chosen = new int[POOL];
        for (int i = 0; i < POOL; i++) chosen[i] = picked[i] ? 1 : 0;
        view.putIntArray("picked", chosen);
        if (time < PEEK_TICKS) view.putIntArray("targets", targets.clone());
    }
}
