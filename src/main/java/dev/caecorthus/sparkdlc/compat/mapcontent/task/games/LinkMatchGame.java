package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Wire panel: join each coloured terminal on the left with its twin on the shuffled right column. / 接线面板：把左侧每个彩色端子与乱序右列中的同色端子接通。 */
public final class LinkMatchGame extends MapGameLogic {
    private static final int WIRES = 4;
    private final int[] right = new int[WIRES], links = new int[WIRES];

    public LinkMatchGame(long seed, long started) {
        super(seed, started);
        java.util.Arrays.fill(links, -1);
        for (int i = 0; i < WIRES; i++) right[i] = i;
        do {
            for (int i = WIRES - 1; i > 0; i--) {
                int j = random.nextInt(i + 1);
                int swap = right[i]; right[i] = right[j]; right[j] = swap;
            }
        } while (identity());
    }

    private boolean identity() {
        for (int i = 0; i < WIRES; i++) if (right[i] != i) return false;
        return true;
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"link".equals(action) || first < 0 || first >= WIRES || second < 0 || second >= WIRES || links[first] >= 0) return false;
        for (int wire = 0; wire < WIRES; wire++) if (wire != first && links[wire] == second) return false;
        if (right[second] == first) {
            links[first] = second;
            if (++correct >= WIRES) complete = true;
        } else if (++wrong >= 6) failed = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putIntArray("right", right.clone());
        view.putIntArray("links", links.clone());
        view.putInt("wires", WIRES);
    }
}
