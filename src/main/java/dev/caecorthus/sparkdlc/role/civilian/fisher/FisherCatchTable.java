package dev.caecorthus.sparkdlc.role.civilian.fisher;

import net.minecraft.util.math.random.Random;

/**
 * Pure weighted draw over {@link FisherCatch}; the server passes its own world random.
 * 对 {@link FisherCatch} 的纯加权抽取；服务端传入自己的世界随机数。
 */
public final class FisherCatchTable {
    public static final int TOTAL_WEIGHT = totalWeight();
    /** Summed weight of the rare catches, the pool of a guaranteed cast. / 稀有渔获的权重和，即保底抽取的池子。 */
    public static final int RARE_WEIGHT = rareWeight();

    private FisherCatchTable() {
    }

    public static FisherCatch roll(Random random) {
        return pick(random.nextInt(TOTAL_WEIGHT));
    }

    /**
     * One cast after {@code dryCasts} bait casts in a row without a rare catch. Owner 2026-12-14: once
     * {@link FisherRules#RARE_PITY_DRY_CASTS} casts came up dry, this cast is a Swordfish or a Glimmerfish, drawn by
     * their own weights; otherwise the ordinary table.
     * 连续 {@code dryCasts} 次用鱼饵没钓到稀有渔获后的一竿。所有者 2026-12-14：连续
     * {@link FisherRules#RARE_PITY_DRY_CASTS} 次落空后，这一竿必出剑鱼或灵光鱼（按二者自身权重抽）；否则按普通表。
     */
    public static FisherCatch roll(Random random, int dryCasts) {
        if (dryCasts >= FisherRules.RARE_PITY_DRY_CASTS) {
            return pickRare(random.nextInt(RARE_WEIGHT));
        }
        return roll(random);
    }

    /** Maps a roll in {@code [0, RARE_WEIGHT)} to its rare catch. / 把 {@code [0, RARE_WEIGHT)} 内的点数映射到稀有渔获。 */
    static FisherCatch pickRare(int roll) {
        if (roll < 0 || roll >= RARE_WEIGHT) {
            throw new IllegalArgumentException("rare roll out of range: " + roll);
        }
        int cumulative = 0;
        for (FisherCatch fisherCatch : FisherCatch.values()) {
            if (!fisherCatch.isRare()) {
                continue;
            }
            cumulative += fisherCatch.weight();
            if (roll < cumulative) {
                return fisherCatch;
            }
        }
        throw new IllegalStateException("unreachable");
    }

    /** Maps a roll in {@code [0, TOTAL_WEIGHT)} to its catch. / 把 {@code [0, TOTAL_WEIGHT)} 内的点数映射到渔获。 */
    static FisherCatch pick(int roll) {
        if (roll < 0 || roll >= TOTAL_WEIGHT) {
            throw new IllegalArgumentException("roll out of range: " + roll);
        }
        int cumulative = 0;
        for (FisherCatch fisherCatch : FisherCatch.values()) {
            cumulative += fisherCatch.weight();
            if (roll < cumulative) {
                return fisherCatch;
            }
        }
        throw new IllegalStateException("unreachable");
    }

    private static int totalWeight() {
        int total = 0;
        for (FisherCatch fisherCatch : FisherCatch.values()) {
            total += fisherCatch.weight();
        }
        return total;
    }

    private static int rareWeight() {
        int total = 0;
        for (FisherCatch fisherCatch : FisherCatch.values()) {
            if (fisherCatch.isRare()) {
                total += fisherCatch.weight();
            }
        }
        return total;
    }
}
