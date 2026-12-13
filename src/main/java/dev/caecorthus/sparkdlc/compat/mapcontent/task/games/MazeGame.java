package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Seeded perfect maze on a 7x7 grid: walk the dot from the top-left cell to the bottom-right exit. / 种子生成的 7x7 完美迷宫：把棋子从左上格走到右下出口。 */
public final class MazeGame extends MapGameLogic {
    private static final int SIZE = 7, MOVE_LIMIT = 90;
    // Wall bits per cell: 1 north, 2 east, 4 south, 8 west. / 每格墙壁位：1 北、2 东、4 南、8 西。
    private final byte[] walls = new byte[SIZE * SIZE];
    private int pos, moves;

    public MazeGame(long seed, long started) {
        super(seed, started);
        for (int i = 0; i < walls.length; i++) walls[i] = 15;
        carve(0, new boolean[SIZE * SIZE]);
    }

    private void carve(int cell, boolean[] seen) {
        seen[cell] = true;
        int[] order = {0, 1, 2, 3};
        for (int i = 3; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swap = order[i]; order[i] = order[j]; order[j] = swap;
        }
        for (int side : order) {
            int x = cell % SIZE, y = cell / SIZE;
            int nx = x + (side == 1 ? 1 : side == 3 ? -1 : 0), ny = y + (side == 2 ? 1 : side == 0 ? -1 : 0);
            if (nx < 0 || nx >= SIZE || ny < 0 || ny >= SIZE) continue;
            int next = ny * SIZE + nx;
            if (seen[next]) continue;
            walls[cell] &= (byte) ~(1 << side);
            walls[next] &= (byte) ~(1 << (side ^ 2));
            carve(next, seen);
        }
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"move".equals(action) || first < 0 || first > 3) return false;
        if ((walls[pos] & (1 << first)) != 0) return true;
        int x = pos % SIZE, y = pos / SIZE;
        x += first == 1 ? 1 : first == 3 ? -1 : 0;
        y += first == 2 ? 1 : first == 0 ? -1 : 0;
        if (x < 0 || x >= SIZE || y < 0 || y >= SIZE) return true;
        pos = y * SIZE + x;
        if (++moves > MOVE_LIMIT) failed = true;
        if (pos == SIZE * SIZE - 1) complete = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        var packed = new int[SIZE * SIZE];
        for (int i = 0; i < packed.length; i++) packed[i] = walls[i] & 15;
        view.putIntArray("walls", packed);
        view.putInt("pos", pos);
        view.putInt("moves", moves);
        view.putInt("limit", MOVE_LIMIT);
        view.putInt("size", SIZE);
    }
}
