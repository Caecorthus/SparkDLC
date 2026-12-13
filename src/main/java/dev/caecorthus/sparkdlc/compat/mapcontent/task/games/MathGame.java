package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;

/** Mental arithmetic: five correct answers out of the four choices before five mistakes. / 心算：在答错五题之前从四个选项中答对五题。 */
public final class MathGame extends MapGameLogic {
    private final int[] choices = new int[4];
    private int left, right;
    private boolean subtract;

    public MathGame(long seed, long started) {
        super(seed, started);
        question();
    }

    private void question() {
        left = random.nextInt(25);
        right = random.nextInt(25);
        subtract = random.nextBoolean();
        int answer = subtract ? left - right : left + right;
        int slot = random.nextInt(4);
        for (int i = 0; i < 4; i++) choices[i] = answer + (i - slot) * (random.nextInt(3) + 1);
        choices[slot] = answer;
    }

    @Override protected boolean discrete(String action, int first, int second) {
        if (!"choose".equals(action) || first < 0 || first >= 4) return false;
        if (choices[first] == (subtract ? left - right : left + right)) correct++;
        else wrong++;
        complete = correct >= 5;
        failed = wrong >= 5;
        if (!complete && !failed) question();
        return true;
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("left", left);
        view.putInt("right", right);
        view.putBoolean("subtract", subtract);
        view.putIntArray("choices", choices.clone());
    }
}
