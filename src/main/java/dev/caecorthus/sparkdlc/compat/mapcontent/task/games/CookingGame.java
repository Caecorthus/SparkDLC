package dev.caecorthus.sparkdlc.compat.mapcontent.task.games;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/** Pan catching: steer the pan and catch five of the target ingredient as food rains down. / 移动平底锅，在食材雨中接住五份目标食材。 */
public final class CookingGame extends MapGameLogic {
    private final java.util.List<Food> foods = new java.util.ArrayList<>();
    private int pan = 120, target, spawnTimer = 30, spawned, direction;

    private static final class Food {
        int x, type;
        double y = -24;
        Food(int x, int type) { this.x = x; this.type = type; }
    }

    public CookingGame(long seed, long started) {
        super(seed, started);
        target = random.nextInt(5);
    }

    @Override public boolean realtime() { return true; }
    @Override protected boolean continuous(String action) { return "pan".equals(action); }

    @Override protected boolean continuousInput(String action, int first, int second, long now) {
        // Mouse placement is bounded; a separate keyboard direction advances at the original 8 px/tick. / 鼠标落点有界；键盘方向仍按原速每刻 8 像素推进。
        pan = clamp(first, 0, 280);
        direction = clamp(second, -1, 1);
        return true;
    }

    @Override protected void tick() {
        pan = clamp(pan + direction * 8, 0, 280);
        if (--spawnTimer <= 0) {
            spawnTimer = 18 + random.nextInt(25);
            spawned++;
            foods.add(new Food(20 + random.nextInt(276), spawned % 5 == 0 ? target : random.nextInt(5)));
        }
        var iterator = foods.iterator();
        while (iterator.hasNext()) {
            var food = iterator.next();
            food.y += 6.5;
            if (food.y + 24 >= 138 && food.y + 24 <= 158 && food.x + 24 > pan && food.x < pan + 80) {
                if (food.type == target && ++correct >= 5) complete = true;
                iterator.remove();
            } else if (food.y > 180) iterator.remove();
        }
    }

    @Override protected void fill(NbtCompound view) {
        view.putInt("pan", pan);
        view.putInt("target", target);
        var list = new NbtList();
        for (var food : foods) {
            var tag = new NbtCompound();
            tag.putInt("x", food.x);
            tag.putDouble("y", food.y);
            tag.putInt("type", food.type);
            list.add(tag);
        }
        view.put("foods", list);
    }
}
