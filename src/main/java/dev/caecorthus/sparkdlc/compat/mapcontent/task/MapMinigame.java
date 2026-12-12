package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import java.util.Arrays;
import java.util.Random;
import net.minecraft.nbt.NbtCompound;

/** Deterministic server-owned challenge state. Clients submit actions, never completion flags. */
public final class MapMinigame {
    private final String type;
    private final Random random;
    private final long started;
    private long lastAction = -1, simulated;
    private int correct, wrong, left, right;
    private boolean subtract, complete, failed;
    private final int[] choices = new int[4];
    private final int[] tubes = new int[24];
    private final java.util.List<Food> foods = new java.util.ArrayList<>();
    private int pan = 120, target, spawnTimer = 30, spawned, direction;
    private static final class Food {
        int x, type; double y = -24;
        Food(int x, int type) { this.x = x; this.type = type; }
    }
    public MapMinigame(String type, long seed, long now) {
        if (!java.util.List.of("math", "color_sort", "cooking").contains(type)) throw new IllegalArgumentException("Unsupported challenge");
        this.type = type; random = new Random(seed); started = simulated = now;
        if ("math".equals(type)) question();
        if ("cooking".equals(type)) target = random.nextInt(5);
        if ("color_sort".equals(type)) {
            Arrays.fill(tubes, -1);
            // Four colors, four layers each, two empty tubes. This mixed layout has a solution.
            int[] layout = {0, 0, 1, 1, 1, 1, 0, 0, 2, 2, 3, 3, 3, 3, 2, 2};
            System.arraycopy(layout, 0, tubes, 0, layout.length);
            int shift = random.nextInt(4);
            for (int i = 0; i < 16; i++) tubes[i] = (tubes[i] + shift) % 4;
        }
    }
    private void question() {
        left = random.nextInt(25); right = random.nextInt(25); subtract = random.nextBoolean();
        int answer = subtract ? left - right : left + right;
        int slot = random.nextInt(4);
        for (int i = 0; i < 4; i++) choices[i] = answer + (i - slot) * (random.nextInt(3) + 1);
        choices[slot] = answer;
    }
    public boolean act(String action, int first, int second, long now) {
        advance(now);
        if (complete || failed || now < started || now <= lastAction) return false;
        if ("math".equals(type)) {
            if (!"choose".equals(action) || first < 0 || first >= 4) return false;
            lastAction = now;
            if (choices[first] == (subtract ? left - right : left + right)) correct++; else wrong++;
            complete = correct >= 5; failed = wrong >= 5;
            if (!complete && !failed) question();
            return true;
        }
        if ("color_sort".equals(type)) {
            if (!"pour".equals(action) || first < 0 || first >= 6 || second < 0 || second >= 6 || first == second) return false;
            int from = top(first), to = top(second);
            if (from < 0 || to == 3 || to >= 0 && tubes[second * 4 + to] != tubes[first * 4 + from]) return false;
            tubes[second * 4 + to + 1] = tubes[first * 4 + from]; tubes[first * 4 + from] = -1;
            lastAction = now; complete = sorted(); return true;
        }
        if ("cooking".equals(type) && "pan".equals(action)) {
            // Mouse placement is bounded; a separate keyboard direction advances at the original 8 px/tick.
            pan = Math.max(0, Math.min(280, first)); direction = Math.max(-1, Math.min(1, second));
            lastAction = now; return true;
        }
        return false;
    }
    private int top(int tube) { for (int i = 3; i >= 0; i--) if (tubes[tube * 4 + i] >= 0) return i; return -1; }
    private boolean sorted() {
        for (int t = 0; t < 6; t++) {
            int top = top(t); if (top < 0) continue; if (top != 3) return false;
            for (int l = 1; l < 4; l++) if (tubes[t * 4 + l] != tubes[t * 4]) return false;
        }
        return true;
    }
    public void advance(long now) {
        if (now < simulated || complete || failed) return;
        if (now - started > 2400) { failed = true; return; }
        if (!"cooking".equals(type)) { simulated = now; return; }
        while (simulated < now && !complete) {
            simulated++; pan = Math.max(0, Math.min(280, pan + direction * 8));
            if (--spawnTimer <= 0) {
                spawnTimer = 18 + random.nextInt(25); spawned++;
                foods.add(new Food(20 + random.nextInt(276), spawned % 5 == 0 ? target : random.nextInt(5)));
            }
            var iterator = foods.iterator();
            while (iterator.hasNext()) {
                var food = iterator.next(); food.y += 6.5;
                if (food.y + 24 >= 138 && food.y + 24 <= 158 && food.x + 24 > pan && food.x < pan + 80) {
                    if (food.type == target && ++correct >= 5) complete = true;
                    iterator.remove();
                } else if (food.y > 180) iterator.remove();
            }
        }
    }
    public boolean complete() { return complete; }
    public boolean failed() { return failed; }
    public NbtCompound snapshot() {
        NbtCompound view = new NbtCompound();
        view.putString("type", type); view.putInt("correct", correct); view.putInt("wrong", wrong);
        view.putBoolean("complete", complete); view.putBoolean("failed", failed);
        view.putInt("left", left); view.putInt("right", right); view.putBoolean("subtract", subtract);
        view.putIntArray("choices", choices.clone()); view.putIntArray("tubes", tubes.clone());
        view.putInt("pan", pan); view.putInt("target", target);
        var list = new net.minecraft.nbt.NbtList();
        for (var food : foods) {
            var tag = new NbtCompound(); tag.putInt("x", food.x); tag.putDouble("y", food.y); tag.putInt("type", food.type); list.add(tag);
        }
        view.put("foods", list);
        return view;
    }
}
