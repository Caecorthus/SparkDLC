package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/** Whack-a-mouse over nine burrows: hit twelve before the tally of whiffs and escapes reaches five. / 九洞打鼠：在空挥加逃脱累计到五之前打中十二只。 */
public final class MouseWhackGame extends MapGameLogic {
    private static final int HOLES = 9, SLOTS = 3, GOAL = 12, ERR_LIMIT = 5;
    private final int[] hole = new int[SLOTS];
    private final long[] expiry = new long[SLOTS];
    private int spawnTimer = 6, spawned;
    private long time;

    public MouseWhackGame(long seed, long started) {
        super(seed, started);
        java.util.Arrays.fill(hole, -1);
    }

    @Override public boolean realtime() { return true; }
    @Override protected void tick() {
        time++;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (expiry[slot] != 0 && time > expiry[slot]) {
                expiry[slot] = 0;
                hole[slot] = -1;
                if (++wrong >= ERR_LIMIT) failed = true;
            }
        }
        if (--spawnTimer <= 0) {
            spawnTimer = 10 + random.nextInt(14);
            if (spawned < GOAL + ERR_LIMIT) {
                for (int slot = 0; slot < SLOTS; slot++) {
                    if (expiry[slot] == 0) {
                        int candidate;
                        boolean occupied;
                        do {
                            candidate = random.nextInt(HOLES);
                            occupied = false;
                            for (int other = 0; other < SLOTS; other++) if (expiry[other] != 0 && hole[other] == candidate) occupied = true;
                        } while (occupied);
                        spawned++;
                        hole[slot] = candidate;
                        expiry[slot] = time + 24 + random.nextInt(15);
                        break;
                    }
                }
            }
        }
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"whack".equals(action) || first < 0 || first >= HOLES) return false;
        int hitSlot = -1;
        for (int slot = 0; slot < SLOTS; slot++) if (expiry[slot] != 0 && hole[slot] == first) hitSlot = slot;
        if (hitSlot >= 0) {
            expiry[hitSlot] = 0;
            hole[hitSlot] = -1;
            if (++correct >= GOAL) complete = true;
        } else if (++wrong >= ERR_LIMIT) failed = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        var list = new NbtList();
        for (int slot = 0; slot < SLOTS; slot++) {
            if (expiry[slot] == 0) continue;
            var mouse = new NbtCompound();
            mouse.putInt("hole", hole[slot]);
            mouse.putInt("left", (int) Math.max(0, expiry[slot] - time));
            list.add(mouse);
        }
        view.put("mice", list);
        view.putInt("holes", HOLES);
        view.putInt("goal", GOAL);
    }
}
