package dev.caecorthus.sparkdlc.mapedit;

import java.util.List;
import java.util.Locale;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;

/** Map-owned task settings, independent of Wathe's four ordinal-based task types. */
public final class MapTaskConfiguration {
    public static final String KEY = "sparkdlc_tasks";
    // The three original kinds first, then the eighteen ids of the desert hotel and the sewers in the
    // order their blocks appear in the maps. / 原三种在前，其后按地图中点位顺序列出沙漠旅馆与下水道的十八种 id。
    public static final List<String> MINIGAMES = List.of("math", "cooking", "color_sort",
            "lockpick", "break_jar", "play_music", "box_sort", "item_checklist", "link_match", "mix_drink", "memory_match",
            "maze", "lights_out", "make_change", "clean_debris", "mouse_whack", "pipe_bird", "signal_calibration",
            "swipe_card", "slice_food", "puzzle");
    public static final int MAX_COINS = 10000, MAX_TOKENS = 1000, MAX_SANITY_PERCENT = 100;
    public enum TaskType {
        SLEEP("sleep"), OUTSIDE("outside"), EAT("eat"), DRINK("drink"),
        // The StarRailExpress mood tasks SparkDLC appends to Wathe's task enum (same constant names). They are
        // native tasks too, but a map hands them out only once its editor switched them on: each needs fixtures
        // (a lectern, a toilet, note blocks...) most maps do not have. / SparkDLC 追加到 Wathe 任务枚举的残月理智
        // 任务（常量名相同）。它们同样是原生任务，但地图只有在编辑器中开启后才会发放：每一种都需要多数地图没有的设施。
        READ_BOOK("read_book"), EXERCISE("exercise"), MEDITATE("meditate"), BATHE("bathe"), TOILET("toilet"),
        CHAIR("chair"), NOTE_BLOCK("note_block"), BE_ALONE("be_alone"),
        TRANSPORT("transport"), PRAY("pray"),
        // StarRailExpress's other point-bound scene tasks: a stove to light and stay by, a bush to trim, a hay mat
        // to jump on and the five Jiangnan folk fixtures. / 残月其余依赖点位的场景任务：点燃并守着的炉灶、修剪的
        // 灌木、蹦跶的草垫，以及江南五种民俗任务台。
        LIGHT_STOVE("light_stove"), PRUNE_BUSH("prune_bush"), HARVEST_CROP("harvest_crop"), BREW_TEA("brew_tea"),
        DYE_CLOTH("dye_cloth"), WRITE_SCROLL("write_scroll"), DRAW_WELL_WATER("draw_well_water"), STRIKE_GONG("strike_gong"),
        MATH("math"), COOKING("cooking"), COLOR_SORT("color_sort"),
        LOCKPICK("lockpick"), BREAK_JAR("break_jar"), PLAY_MUSIC("play_music"), BOX_SORT("box_sort"),
        ITEM_CHECKLIST("item_checklist"), LINK_MATCH("link_match"), MIX_DRINK("mix_drink"), MEMORY_MATCH("memory_match"),
        MAZE("maze"), LIGHTS_OUT("lights_out"), MAKE_CHANGE("make_change"), CLEAN_DEBRIS("clean_debris"),
        MOUSE_WHACK("mouse_whack"), PIPE_BIRD("pipe_bird"), SIGNAL_CALIBRATION("signal_calibration"),
        SWIPE_CARD("swipe_card"), SLICE_FOOD("slice_food"), PUZZLE("puzzle");
        public final String key;
        TaskType(String key) { this.key = key; }
        public boolean nativeTask() { return ordinal() <= BE_ALONE.ordinal(); }
        /** A native task that stays off until the map switches it on. / 地图开启前保持关闭的原生任务。 */
        public boolean optIn() { return ordinal() >= READ_BOOK.ordinal() && ordinal() <= BE_ALONE.ordinal(); }
        public boolean minigame() { return ordinal() >= MATH.ordinal(); }
        /** The feature switching this scene task, or null for a native or minigame task. / 开关该场景任务的功能项，原生与小游戏任务为 null。 */
        public Feature sceneFeature() {
            if (nativeTask() || minigame()) return null;
            for (Feature feature : Feature.SCENE) if (feature.key.equals(key)) return feature;
            return null;
        }
        public String id() { return minigame() ? "minigame:" + key : key; }
        public static TaskType fromId(String id) {
            for (var type : values()) if (type.id().equals(id)) return type;
            throw new IllegalArgumentException("Unknown map task: " + id);
        }
    }
    public enum RewardMode { INHERIT, CUSTOM }
    public record Reward(RewardMode mode, int coins, int tokens, int sanityPercent) {
        public Reward {
            if (mode == null || coins < 0 || coins > MAX_COINS || tokens < 0 || tokens > MAX_TOKENS
                    || sanityPercent < 0 || sanityPercent > MAX_SANITY_PERCENT) throw new IllegalArgumentException("Task reward out of range");
        }
    }
    public static boolean taskEnabled(NbtCompound root, TaskType type) {
        if (type.nativeTask()) return settings(root).contains("native_" + type.key)
                ? settings(root).getBoolean("native_" + type.key) : !type.optIn();
        if (type.minigame()) return enabled(root, Feature.MINIGAMES) && minigameEnabled(root, type.key);
        return enabled(root, type.sceneFeature());
    }
    public static boolean sceneTasksEnabled(NbtCompound root) {
        for (Feature feature : Feature.SCENE) if (enabled(root, feature)) return true;
        if (!enabled(root, Feature.MINIGAMES)) return false;
        for (String id : MINIGAMES) if (minigameEnabled(root, id)) return true;
        return false;
    }
    public static void setTaskEnabled(NbtCompound root, TaskType type, boolean value) {
        if (type.nativeTask()) editable(root).putBoolean("native_" + type.key, value);
        else if (type.minigame()) setMinigameEnabled(root, type.key, value);
        else setEnabled(root, type.sceneFeature(), value);
    }
    public static Reward reward(NbtCompound root, TaskType type) {
        var value = settings(root).getCompound("task_rewards").getCompound(type.id());
        if (!value.getBoolean("custom")) return new Reward(RewardMode.INHERIT, 0,
                type.minigame() ? number(root, NumberField.TOKEN_REWARD) : 0, type.minigame() ? 0 : 50);
        // A malformed imported reward must still be viewable in the editor. Keep the original NBT
        // for validation and never grant an out-of-range amount.
        return new Reward(RewardMode.CUSTOM, amount(value, "coins", MAX_COINS), amount(value, "tokens", MAX_TOKENS),
                amount(value, "sanity_percent", MAX_SANITY_PERCENT));
    }
    private static int amount(NbtCompound value, String key, int max) {
        return validAmount(value, key, max) ? value.getInt(key) : 0;
    }
    private static boolean validAmount(NbtCompound value, String key, int max) {
        return value.contains(key, NbtElement.NUMBER_TYPE) && value.getDouble(key) == value.getInt(key)
                && value.getInt(key) >= 0 && value.getInt(key) <= max;
    }
    private static NbtCompound editableReward(NbtCompound root, TaskType type) {
        var values = editable(root);
        if (!values.contains("task_rewards", NbtElement.COMPOUND_TYPE)) values.put("task_rewards", new NbtCompound());
        var rewards = values.getCompound("task_rewards");
        if (!rewards.contains(type.id(), NbtElement.COMPOUND_TYPE)) rewards.put(type.id(), new NbtCompound());
        return rewards.getCompound(type.id());
    }
    public static void setReward(NbtCompound root, TaskType type, Reward reward) {
        var value = editableReward(root, type);
        value.putBoolean("custom", reward.mode() == RewardMode.CUSTOM);
        value.putInt("coins", reward.coins()); value.putInt("tokens", reward.tokens()); value.putInt("sanity_percent", reward.sanityPercent());
    }
    public enum Feature {
        TRANSPORT("transport"), PRAY("pray"), MINIGAMES("minigames"),
        LIGHT_STOVE("light_stove"), PRUNE_BUSH("prune_bush"), HARVEST_CROP("harvest_crop"), BREW_TEA("brew_tea"),
        DYE_CLOTH("dye_cloth"), WRITE_SCROLL("write_scroll"), DRAW_WELL_WATER("draw_well_water"), STRIKE_GONG("strike_gong");
        /** Every feature that switches one scene task, in editor order. / 每个开关一种场景任务的功能项，按编辑器顺序。 */
        public static final List<Feature> SCENE = List.of(TRANSPORT, PRAY, LIGHT_STOVE, PRUNE_BUSH, HARVEST_CROP,
                BREW_TEA, DYE_CLOTH, WRITE_SCROLL, DRAW_WELL_WATER, STRIKE_GONG);
        public final String key;
        Feature(String key) { this.key = key; }
    }
    public enum NumberField {
        REFRESH_SECONDS("refresh_seconds", 75, 5, 3600),
        COOLDOWN_SECONDS("cooldown_seconds", 200, 0, 3600),
        TOKEN_REWARD("token_reward", 2, 0, 1000);
        public final String key;
        public final int defaultValue, min, max;
        NumberField(String key, int value, int min, int max) {
            this.key = key; this.defaultValue = value; this.min = min; this.max = max;
        }
    }
    private MapTaskConfiguration() { }
    private static NbtCompound settings(NbtCompound root) {
        return root.getCompound("MapConfiguration").getCompound(KEY);
    }
    public static boolean enabled(NbtCompound root, Feature feature) { return settings(root).getBoolean(feature.key); }
    public static int number(NbtCompound root, NumberField field) {
        NbtCompound settings = settings(root);
        return settings.contains(field.key, NbtElement.NUMBER_TYPE)
                ? Math.max(field.min, Math.min(field.max, settings.getInt(field.key))) : field.defaultValue;
    }
    private static NbtCompound editable(NbtCompound root) {
        if (!root.contains("MapConfiguration", NbtElement.COMPOUND_TYPE)) root.put("MapConfiguration", new NbtCompound());
        var configuration = root.getCompound("MapConfiguration");
        if (!configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) configuration.put(KEY, new NbtCompound());
        return configuration.getCompound(KEY);
    }
    public static void setEnabled(NbtCompound root, Feature feature, boolean enabled) { editable(root).putBoolean(feature.key, enabled); }
    public static void setNumber(NbtCompound root, NumberField field, int value) {
        if (value < field.min || value > field.max) throw new IllegalArgumentException("task." + field.key + ":range");
        editable(root).putInt(field.key, value);
    }
    public static boolean minigameEnabled(NbtCompound root, String id) {
        return MINIGAMES.contains(id) && (!settings(root).contains("game_" + id) || settings(root).getBoolean("game_" + id));
    }
    public static void setMinigameEnabled(NbtCompound root, String id, boolean enabled) {
        if (!MINIGAMES.contains(id)) throw new IllegalArgumentException("Unsupported task minigame");
        editable(root).putBoolean("game_" + id, enabled);
    }
    public static NbtCompound mergeFields(NbtCompound base, NbtCompound remote, NbtCompound mine) {
        NbtCompound result = remote.copy();
        var before = settings(base); var local = settings(mine);
        java.util.List<String> leaves = new java.util.ArrayList<>();
        for (var feature : Feature.values()) leaves.add(feature.key);
        for (var field : NumberField.values()) leaves.add(field.key);
        for (String game : MINIGAMES) leaves.add("game_" + game);
        for (var type : TaskType.values()) if (type.nativeTask()) leaves.add("native_" + type.key);
        for (String key : leaves) {
            if (!java.util.Objects.equals(before.get(key), local.get(key))) {
                if (local.contains(key)) editable(result).put(key, local.get(key).copy());
                else editable(result).remove(key);
            }
        }
        for (var type : TaskType.values()) {
            var baseReward = before.getCompound("task_rewards").getCompound(type.id());
            var localReward = local.getCompound("task_rewards").getCompound(type.id());
            for (String key : List.of("custom", "coins", "tokens", "sanity_percent")) {
                if (!java.util.Objects.equals(baseReward.get(key), localReward.get(key))) {
                    if (localReward.contains(key)) editableReward(result, type).put(key, localReward.get(key).copy());
                    else editableReward(result, type).remove(key);
                }
            }
        }
        return result;
    }
    public static List<String> validate(NbtCompound root) {
        var errors = new java.util.ArrayList<String>();
        var configuration = root.getCompound("MapConfiguration");
        if (configuration.contains(KEY) && !configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) return List.of("tasks:compound");
        var values = settings(root);
        for (var field : NumberField.values()) {
            if (values.contains(field.key) && (!values.contains(field.key, NbtElement.NUMBER_TYPE)
                    || !Double.isFinite(values.getDouble(field.key)) || values.getDouble(field.key) != values.getInt(field.key)
                    || values.getInt(field.key) < field.min || values.getInt(field.key) > field.max)) errors.add("tasks." + field.key + ":range");
        }
        for (var feature : Feature.values()) {
            if (values.contains(feature.key) && (!values.contains(feature.key, NbtElement.BYTE_TYPE)
                    || values.getByte(feature.key) < 0 || values.getByte(feature.key) > 1)) errors.add("tasks." + feature.key + ":boolean");
        }
        for (String game : MINIGAMES) {
            String key = "game_" + game;
            if (values.contains(key) && (!values.contains(key, NbtElement.BYTE_TYPE)
                    || values.getByte(key) < 0 || values.getByte(key) > 1)) errors.add("tasks." + key + ":boolean");
        }
        for (var type : TaskType.values()) {
            String flag = "native_" + type.key;
            if (type.nativeTask() && values.contains(flag) && (!values.contains(flag, NbtElement.BYTE_TYPE)
                    || values.getByte(flag) < 0 || values.getByte(flag) > 1)) errors.add("tasks." + flag + ":boolean");
        }
        if (values.contains("task_rewards") && !values.contains("task_rewards", NbtElement.COMPOUND_TYPE)) errors.add("tasks.rewards:compound");
        var rewards = values.getCompound("task_rewards");
        for (var type : TaskType.values()) {
            if (rewards.contains(type.id()) && !rewards.contains(type.id(), NbtElement.COMPOUND_TYPE)) { errors.add("tasks.reward." + type.id() + ":compound"); continue; }
            var value = rewards.getCompound(type.id());
            if (value.contains("custom") && (!value.contains("custom", NbtElement.BYTE_TYPE) || value.getByte("custom") < 0 || value.getByte("custom") > 1)) errors.add("tasks.reward.mode:boolean");
            for (String key : List.of("coins", "tokens", "sanity_percent")) {
                int max = key.equals("coins") ? MAX_COINS : key.equals("tokens") ? MAX_TOKENS : MAX_SANITY_PERCENT;
                if (value.contains(key) && !validAmount(value, key, max)) errors.add("tasks.reward." + key + ":range");
            }
        }
        return List.copyOf(errors);
    }
    /** Bridges only explicit source settings; absent settings stay disabled. Input is never modified. */
    public static NbtCompound fromMetadata(NbtCompound metadata) {
        NbtCompound result = metadata.copy();
        NbtCompound configuration = result.getCompound("MapConfiguration");
        if (configuration.contains(KEY)) return result;
        NbtCompound sourceData = metadata.getCompound("SparkDLCImport").getCompound("sourceData");
        NbtCompound source = sourceData.getCompound("settings");
        NbtCompound tasks = new NbtCompound();
        tasks.putBoolean("minigames", source.getBoolean("minigameQuestEnabled"));
        // An explicit empty source list selects no games; legacy packages with no list keep the defaults.
        if (sourceData.get("availableMinigameIds") instanceof NbtList available
                && (available.isEmpty() || available.getHeldType() == NbtElement.STRING_TYPE)) {
            for (String id : MINIGAMES) {
                tasks.putBoolean("game_" + id, available.stream().anyMatch(value -> id.equals(value.asString())));
            }
        }
        var enabled = source.getList("enableSceneTask", NbtElement.STRING_TYPE);
        var disabled = source.getList("disabledTasks", NbtElement.STRING_TYPE);
        for (Feature feature : Feature.SCENE) {
            boolean selected = enabled.stream().anyMatch(value -> value.asString().toLowerCase(Locale.ROOT).equals(feature.key));
            boolean excluded = disabled.stream().anyMatch(value -> value.asString().toLowerCase(Locale.ROOT).equals(feature.key));
            tasks.putBoolean(feature.key, selected && !excluded);
        }
        configuration.put(KEY, tasks);
        result.put("MapConfiguration", configuration);
        return result;
    }
}
