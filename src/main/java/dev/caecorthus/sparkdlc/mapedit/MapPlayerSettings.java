package dev.caecorthus.sparkdlc.mapedit;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;

/**
 * The per-map player baseline in the map-edit configuration tree, edited on the Map properties page:
 * a base movement speed multiplier and a base maximum stamina multiplier. Both live in this module's
 * subtree {@code MapConfiguration.sparkdlc_player}; an absent leaf means 1.0 (no change). Reads are
 * lenient (a corrupt leaf reads as 1.0, clamped into range), writes are strict.
 * 地图编辑配置树中的按图玩家基准，在“地图属性”页编辑：玩家基础移速倍率与基础体力上限倍率。两者位于本模块
 * 子树 {@code MapConfiguration.sparkdlc_player}；叶子缺失即 1.0（不改变）。读侧宽松（损坏叶子读作 1.0，
 * 并夹到范围内），写侧严格。
 */
public final class MapPlayerSettings {
    public static final String KEY = "sparkdlc_player";

    public enum Field {
        MOVE_SPEED("move_speed", 0.1, 5.0),
        MAX_STAMINA("max_stamina", 0.1, 10.0);

        public final String key;
        public final double min, max;

        Field(String key, double min, double max) {
            this.key = key;
            this.min = min;
            this.max = max;
        }
    }

    public static final double DEFAULT = 1.0;

    private MapPlayerSettings() {
    }

    private static NbtCompound settings(NbtCompound root) {
        return root.getCompound("MapConfiguration").getCompound(KEY);
    }

    private static NbtCompound editable(NbtCompound root) {
        if (!root.contains("MapConfiguration", NbtElement.COMPOUND_TYPE)) root.put("MapConfiguration", new NbtCompound());
        var configuration = root.getCompound("MapConfiguration");
        if (!configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) configuration.put(KEY, new NbtCompound());
        return configuration.getCompound(KEY);
    }

    /** The effective multiplier: 1.0 when absent or unreadable, otherwise clamped into the field's range. */
    public static double get(NbtCompound root, Field field) {
        NbtCompound values = settings(root);
        if (!values.contains(field.key, NbtElement.NUMBER_TYPE)) return DEFAULT;
        double value = values.getDouble(field.key);
        if (!Double.isFinite(value)) return DEFAULT;
        return Math.max(field.min, Math.min(field.max, value));
    }

    /** The stored value as written, unclamped: 1.0 when absent, NaN when not a number. The editor shows it so an
     * invalid imported value can be seen and replaced. / 存储的原值，不夹取：缺失为 1.0，非数字为 NaN。编辑器展示它，
     * 使导入的无效值可见并可替换。 */
    public static double raw(NbtCompound root, Field field) {
        NbtCompound values = settings(root);
        if (!values.contains(field.key)) return DEFAULT;
        return values.contains(field.key, NbtElement.NUMBER_TYPE) ? values.getDouble(field.key) : Double.NaN;
    }

    /** Whether a stored leaf is present but fails validation. / 存储的叶子存在但未通过校验。 */
    public static boolean invalid(NbtCompound root, Field field) {
        return validate(root).contains("player." + field.key + ":range");
    }

    /** Writes a multiplier; exactly 1.0 removes the leaf so the map keeps inheriting the default. */
    public static void set(NbtCompound root, Field field, double value) {
        if (!Double.isFinite(value) || value < field.min || value > field.max) {
            throw new IllegalArgumentException("player." + field.key + ":range");
        }
        if (value == DEFAULT) {
            var configuration = root.getCompound("MapConfiguration");
            if (configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) {
                configuration.getCompound(KEY).remove(field.key);
                if (configuration.getCompound(KEY).isEmpty()) configuration.remove(KEY);
            }
            return;
        }
        editable(root).putDouble(field.key, value);
    }

    public static List<String> validate(NbtCompound root) {
        var configuration = root.getCompound("MapConfiguration");
        if (configuration.contains(KEY) && !configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) return List.of("player:compound");
        var values = settings(root);
        List<String> errors = new ArrayList<>();
        for (Field field : Field.values()) {
            if (!values.contains(field.key)) continue;
            double value = values.getDouble(field.key);
            if (!values.contains(field.key, NbtElement.NUMBER_TYPE) || !Double.isFinite(value)
                    || value < field.min || value > field.max) errors.add("player." + field.key + ":range");
        }
        return List.copyOf(errors);
    }

    /** Three-way leaf merge like the task and environment modules: a leaf the user changed wins. */
    public static NbtCompound mergeFields(NbtCompound base, NbtCompound remote, NbtCompound mine) {
        NbtCompound result = remote.copy();
        var before = settings(base);
        var local = settings(mine);
        for (Field field : Field.values()) {
            if (Objects.equals(before.get(field.key), local.get(field.key))) continue;
            if (local.contains(field.key)) {
                editable(result).put(field.key, local.get(field.key).copy());
            } else {
                var configuration = result.getCompound("MapConfiguration");
                if (configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) {
                    configuration.getCompound(KEY).remove(field.key);
                    if (configuration.getCompound(KEY).isEmpty()) configuration.remove(KEY);
                }
            }
        }
        return result;
    }
}
