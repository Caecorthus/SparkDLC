package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Lights-out panel built by random presses from a dark board, so a solution always exists. / 由暗板随机按动生成的灭灯面板，保证必有解。 */
public final class LightsOutGame extends MapGameLogic {
    private static final int SIZE = 5, MOVE_LIMIT = 40;
    private final boolean[] lit = new boolean[SIZE * SIZE];
    private int moves;

    public LightsOutGame(long seed, long started) {
        super(seed, started);
        do {
            for (int i = 0; i < lit.length; i++) lit[i] = false;
            int presses = 6 + random.nextInt(5);
            for (int i = 0; i < presses; i++) press(random.nextInt(SIZE * SIZE));
        } while (dark());
    }

    /** The one move of the game, also used to build the board so every panel is solvable. / 游戏唯一的操作，也用于生成面板，保证每块面板可解。 */
    private void press(int cell) {
        int x = cell % SIZE, y = cell / SIZE;
        toggle(x, y); toggle(x - 1, y); toggle(x + 1, y); toggle(x, y - 1); toggle(x, y + 1);
    }

    private void toggle(int x, int y) {
        if (x < 0 || x >= SIZE || y < 0 || y >= SIZE) return;
        int cell = y * SIZE + x;
        lit[cell] = !lit[cell];
    }

    private boolean dark() {
        for (boolean lamp : lit) if (lamp) return false;
        return true;
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"toggle".equals(action) || first < 0 || first >= SIZE * SIZE) return false;
        press(first);
        moves++;
        if (dark()) complete = true;
        else if (moves >= MOVE_LIMIT) failed = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        var state = new int[SIZE * SIZE];
        for (int i = 0; i < state.length; i++) state[i] = lit[i] ? 1 : 0;
        view.putIntArray("lit", state);
        view.putInt("moves", moves);
        view.putInt("limit", MOVE_LIMIT);
        view.putInt("size", SIZE);
    }
}
