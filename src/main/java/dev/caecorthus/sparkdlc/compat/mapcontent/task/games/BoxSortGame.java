package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Warehouse sort: eight labelled boxes belong into the matching one of three colour bins. / 仓库分拣：八个贴标箱子各自归入三个颜色货位中对应的一个。 */
public final class BoxSortGame extends MapGameLogic {
    private static final int BOXES = 8;
    private final int[] types = new int[BOXES], bins = new int[BOXES];

    public BoxSortGame(long seed, long started) {
        super(seed, started);
        java.util.Arrays.fill(bins, -1);
        for (int i = 0; i < BOXES; i++) types[i] = random.nextInt(3);
        for (int i = BOXES - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swap = types[i]; types[i] = types[j]; types[j] = swap;
        }
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"place".equals(action) || first < 0 || first >= BOXES || second < 0 || second > 2 || bins[first] >= 0) return false;
        if (second == types[first]) {
            bins[first] = second;
            if (++correct >= BOXES) complete = true;
        } else if (++wrong >= 5) failed = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putIntArray("types", types.clone());
        view.putIntArray("bins", bins.clone());
        view.putInt("count", BOXES);
    }
}
