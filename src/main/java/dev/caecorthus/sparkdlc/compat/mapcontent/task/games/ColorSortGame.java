package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Tube pouring: sort the four colours into tubes of four matching layers using two spare tubes. / 倒管分色：借助两根空管把四种颜色归入四层同色的管子。 */
public final class ColorSortGame extends MapGameLogic {
    private final int[] tubes = new int[24];

    public ColorSortGame(long seed, long started) {
        super(seed, started);
        java.util.Arrays.fill(tubes, -1);
        // Four colors, four layers each, two empty tubes. This mixed layout has a solution. / 四色各四层，另有两根空管；该混合布局有解。
        int[] layout = {0, 0, 1, 1, 1, 1, 0, 0, 2, 2, 3, 3, 3, 3, 2, 2};
        System.arraycopy(layout, 0, tubes, 0, layout.length);
        int shift = random.nextInt(4);
        for (int i = 0; i < 16; i++) tubes[i] = (tubes[i] + shift) % 4;
    }

    private int top(int tube) {
        for (int i = 3; i >= 0; i--) if (tubes[tube * 4 + i] >= 0) return i;
        return -1;
    }

    private boolean sorted() {
        for (int t = 0; t < 6; t++) {
            int top = top(t);
            if (top < 0) continue;
            if (top != 3) return false;
            for (int l = 1; l < 4; l++) if (tubes[t * 4 + l] != tubes[t * 4]) return false;
        }
        return true;
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"pour".equals(action) || first < 0 || first >= 6 || second < 0 || second >= 6 || first == second) return false;
        int from = top(first), to = top(second);
        if (from < 0 || to == 3 || to >= 0 && tubes[second * 4 + to] != tubes[first * 4 + from]) return false;
        tubes[second * 4 + to + 1] = tubes[first * 4 + from];
        tubes[first * 4 + from] = -1;
        complete = sorted();
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putIntArray("tubes", tubes.clone());
    }
}
