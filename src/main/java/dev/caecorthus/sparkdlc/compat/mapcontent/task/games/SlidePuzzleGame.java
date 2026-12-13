package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Sliding tile puzzle scrambled by legal moves from the solved board, so the answer always exists. / 由完成局面经合法移动打乱的滑动拼图，答案必然存在。 */
public final class SlidePuzzleGame extends MapGameLogic {
    private static final int SIZE = 3, MOVE_LIMIT = 70;
    private final int[] tiles = new int[SIZE * SIZE];
    private int hole = SIZE * SIZE - 1, moves;

    public SlidePuzzleGame(long seed, long started) {
        super(seed, started);
        for (int i = 0; i < tiles.length; i++) tiles[i] = i;
        // Legal random moves only; the loop simply continues while the board is still solved. / 只做合法的随机移动；只要棋盘仍处完成态循环就继续。
        int previous = -1, steps = 40;
        while (steps > 0 || solved()) {
            steps--;
            var options = new java.util.ArrayList<Integer>();
            int x = hole % SIZE, y = hole / SIZE;
            if (x > 0) options.add(hole - 1);
            if (x < SIZE - 1) options.add(hole + 1);
            if (y > 0) options.add(hole - SIZE);
            if (y < SIZE - 1) options.add(hole + SIZE);
            if (previous >= 0 && options.size() > 1) options.remove((Integer) previous);
            int pick = options.get(random.nextInt(options.size()));
            previous = hole;
            tiles[hole] = tiles[pick];
            tiles[pick] = SIZE * SIZE - 1;
            hole = pick;
        }
    }

    private boolean solved() {
        for (int i = 0; i < tiles.length; i++) if (tiles[i] != i) return false;
        return true;
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"slide".equals(action) || first < 0 || first >= SIZE * SIZE) return false;
        int x = first % SIZE, y = first / SIZE, hx = hole % SIZE, hy = hole / SIZE;
        if (Math.abs(x - hx) + Math.abs(y - hy) != 1) return false;
        tiles[hole] = tiles[first];
        tiles[first] = SIZE * SIZE - 1;
        hole = first;
        if (++moves > MOVE_LIMIT) failed = true;
        if (solved()) complete = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putIntArray("tiles", tiles.clone());
        view.putInt("hole", hole);
        view.putInt("moves", moves);
        view.putInt("limit", MOVE_LIMIT);
        view.putInt("size", SIZE);
    }
}
