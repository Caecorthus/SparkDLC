package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Sewer grate cleanup: spot and scrub away eight pieces of debris scattered over the channel. / 下水道清污：找出并刷掉散落在渠面上的八块碎屑。 */
public final class CleanDebrisGame extends MapGameLogic {
    private static final int PIECES = 8;
    private final int[] xs = new int[PIECES], ys = new int[PIECES], kinds = new int[PIECES];
    private final boolean[] cleared = new boolean[PIECES];

    public CleanDebrisGame(long seed, long started) {
        super(seed, started);
        for (int i = 0; i < PIECES; i++) {
            xs[i] = 12 + random.nextInt(296);
            ys[i] = 12 + random.nextInt(120);
            kinds[i] = random.nextInt(3);
        }
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"clean".equals(action) || first < 0 || first >= PIECES || cleared[first]) return false;
        cleared[first] = true;
        if (++correct >= PIECES) complete = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putIntArray("xs", xs.clone());
        view.putIntArray("ys", ys.clone());
        view.putIntArray("kinds", kinds.clone());
        var state = new int[PIECES];
        for (int i = 0; i < PIECES; i++) state[i] = cleared[i] ? 1 : 0;
        view.putIntArray("cleared", state);
        view.putInt("count", PIECES);
    }
}
