package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Bar service: pour the three ingredients of the order into the glass in their exact sequence. / 吧台调酒：按订单精确顺序向杯中注入三种配料。 */
public final class MixDrinkGame extends MapGameLogic {
    private static final int INGREDIENTS = 6, STEPS = 3;
    private final int[] recipe = new int[STEPS];
    private final int[] poured = new int[STEPS];

    public MixDrinkGame(long seed, long started) {
        super(seed, started);
        for (int i = 0; i < STEPS; i++) recipe[i] = random.nextInt(INGREDIENTS);
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"pour".equals(action) || first < 0 || first >= INGREDIENTS || correct >= STEPS) return false;
        if (recipe[correct] == first) {
            poured[correct] = first;
            if (++correct >= STEPS) complete = true;
        } else if (++wrong >= 3) failed = true;
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putIntArray("recipe", recipe.clone());
        view.putIntArray("poured", poured.clone());
        view.putInt("ingredients", INGREDIENTS);
        view.putInt("steps", STEPS);
    }
}
