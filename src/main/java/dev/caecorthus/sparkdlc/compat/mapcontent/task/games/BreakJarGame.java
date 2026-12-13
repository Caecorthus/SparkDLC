package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/** Falling jars: break eight by clicking them mid-flight before they smash on the ground. / 坠落的罐子：在落地前点击击碎八个。 */
public final class BreakJarGame extends MapGameLogic {
    private static final int MAX_JARS = 6, GOAL = 8;
    private final int[] x = new int[MAX_JARS], hits = new int[MAX_JARS];
    private final long[] expiry = new long[MAX_JARS];
    private int spawnTimer = 4, spawned;
    private long time;

    public BreakJarGame(long seed, long started) {
        super(seed, started);
    }

    @Override public boolean realtime() { return true; }
    @Override protected void tick() {
        time++;
        if (--spawnTimer <= 0) {
            spawnTimer = 16 + random.nextInt(16);
            // Keep spawning until the round ends: a missed jar must be replaceable. / 持续生成直到本局结束：漏掉的罐子必须能补上。
            {
                for (int slot = 0; slot < MAX_JARS; slot++) {
                    if (expiry[slot] == 0) {
                        spawned++;
                        x[slot] = 16 + random.nextInt(268);
                        hits[slot] = 0;
                        expiry[slot] = time + 34 + random.nextInt(12);
                        break;
                    }
                }
            }
        }
        for (int slot = 0; slot < MAX_JARS; slot++) {
            if (expiry[slot] != 0 && time > expiry[slot]) {
                expiry[slot] = 0;
                if (++wrong >= 5) failed = true;
            }
        }
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"hit".equals(action) || first < 0 || first >= MAX_JARS) return false;
        if (expiry[first] == 0) { wrong++; failed = wrong >= 5; return true; }
        int strength = 2 + spawned % 2;
        if (++hits[first] >= strength) {
            expiry[first] = 0;
            if (++correct >= GOAL) complete = true;
        }
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        var list = new NbtList();
        for (int slot = 0; slot < MAX_JARS; slot++) {
            if (expiry[slot] == 0) continue;
            var jar = new NbtCompound();
            jar.putInt("slot", slot);
            jar.putInt("x", x[slot]);
            jar.putInt("left", (int) Math.max(0, expiry[slot] - time));
            jar.putInt("total", 46);
            jar.putInt("hits", hits[slot]);
            jar.putInt("strength", 2 + spawned % 2);
            list.add(jar);
        }
        view.put("jars", list);
        view.putInt("goal", GOAL);
    }
}
