package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Cash drawer: hand back the exact change out of four denominations, with limited coins per kind. / 收银找零：用四种面额凑出精确零钱，每种硬币数量有限。 */
public final class MakeChangeGame extends MapGameLogic {
    private static final int DENOMS = 4, ERR_LIMIT = 5;
    private static final int[] VALUES = {1, 5, 10, 25};
    private final int[] till = new int[DENOMS], given = new int[DENOMS];
    private int due;

    public MakeChangeGame(long seed, long started) {
        super(seed, started);
        for (int i = 0; i < DENOMS; i++) till[i] = 4 + random.nextInt(5);
        do {
            due = 11 + random.nextInt(75);
        } while (!solvable(due));
    }

    private boolean solvable(int amount) {
        var remaining = till.clone();
        int left = amount;
        for (int i = DENOMS - 1; i >= 0; i--) {
            int use = Math.min(remaining[i], left / VALUES[i]);
            remaining[i] -= use;
            left -= use * VALUES[i];
        }
        return left == 0;
    }

    private int total() {
        int sum = 0;
        for (int i = 0; i < DENOMS; i++) sum += given[i] * VALUES[i];
        return sum;
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (first < 0 || first >= DENOMS) return false;
        if ("give".equals(action)) {
            if (given[first] >= till[first]) return false;
            given[first]++;
            int total = total();
            if (total == due) complete = true;
            else if (total > due && ++wrong >= ERR_LIMIT) failed = true;
            return true;
        }
        if ("take".equals(action)) {
            if (given[first] <= 0) return false;
            given[first]--;
            return true;
        }
        return false;
    }

    @Override protected void fill(NbtCompound view) {
        view.putIntArray("values", VALUES.clone());
        view.putIntArray("till", till.clone());
        view.putIntArray("given", given.clone());
        view.putInt("due", due);
    }
}
