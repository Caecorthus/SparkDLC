package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Concentration grid: flip pairs of cards and clear all eight pairs before too many mismatches. / 翻牌记忆：翻开成对的卡牌，在失误超限前清完全部八对。 */
public final class MemoryMatchGame extends MapGameLogic {
    private static final int CARDS = 16, PAIRS = 8, FLIP_BACK = 24;
    private final int[] cards = new int[CARDS];
    private final boolean[] matched = new boolean[CARDS];
    private int firstFlip = -1, secondFlip = -1, flipTimer;
    private long time;

    public MemoryMatchGame(long seed, long started) {
        super(seed, started);
        for (int i = 0; i < CARDS; i++) cards[i] = i / 2;
        for (int i = CARDS - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swap = cards[i]; cards[i] = cards[j]; cards[j] = swap;
        }
    }

    @Override public boolean realtime() { return true; }
    @Override protected void tick() {
        time++;
        if (secondFlip >= 0 && --flipTimer <= 0) {
            firstFlip = secondFlip = -1;
        }
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"flip".equals(action) || first < 0 || first >= CARDS || secondFlip >= 0 || matched[first] || first == firstFlip) return false;
        if (firstFlip < 0) { firstFlip = first; return true; }
        secondFlip = first;
        flipTimer = FLIP_BACK;
        if (cards[firstFlip] == cards[first]) {
            matched[firstFlip] = matched[first] = true;
            if (++correct >= PAIRS) complete = true;
        } else if (++wrong >= 10) failed = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("first", firstFlip);
        view.putInt("second", secondFlip);
        view.putInt("flipLeft", flipTimer);
        var state = new int[CARDS];
        for (int i = 0; i < CARDS; i++) state[i] = matched[i] ? 2 : i == firstFlip || i == secondFlip ? 1 : 0;
        view.putIntArray("state", state);
        view.putInt("pairs", PAIRS);
        // Face values leave the server only for the cards already turned over or cleared. / 牌面只在翻开或消除后才离开服务端。
        var shown = new int[CARDS];
        for (int i = 0; i < CARDS; i++) shown[i] = state[i] == 0 ? -1 : cards[i];
        view.putIntArray("cards", shown);
    }
}
