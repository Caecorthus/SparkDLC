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
        // native tasks too, but off until a map's editor switches them on: each needs fixtures (a lectern, a
        // toilet, note blocks...) most maps do not have. A map converted from StarRailExpress starts with them on
        // (bridgeStarRailMoodTasks). / SparkDLC 追加到 Wathe 任务枚举的残月理智任务（常量名相同）。它们同样是原生
        // 任务，但在地图编辑器开启前保持关闭：每一种都需要多数地图没有的设施。由残月转换来的地图默认开启它们
        // （bridgeStarRailMoodTasks）。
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
        /**
         * A native task that is off while its switch is absent; a StarRailExpress map's bridge writes the switch on.
         * 开关缺失时关闭的原生任务；残月地图的桥接会把开关写为开启。
         */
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
        TRANSPORT("transport", "noellesroles:transport_point"), PRAY("pray", "noellesroles:scene_statue"),
        MINIGAMES("minigames", null),
        LIGHT_STOVE("light_stove", "noellesroles:scene_stove"), PRUNE_BUSH("prune_bush", "noellesroles:scene_bush"),
        HARVEST_CROP("harvest_crop", "noellesroles:scene_crop"), BREW_TEA("brew_tea", "starrailexpress:jiangnan_tea_stove"),
        DYE_CLOTH("dye_cloth", "starrailexpress:jiangnan_dye_rack"),
        WRITE_SCROLL("write_scroll", "starrailexpress:jiangnan_calligraphy_desk"),
        DRAW_WELL_WATER("draw_well_water", "starrailexpress:jiangnan_well_winch"),
        STRIKE_GONG("strike_gong", "starrailexpress:jiangnan_opera_gong");
        /** Every feature that switches one scene task, in editor order. / 每个开关一种场景任务的功能项，按编辑器顺序。 */
        public static final List<Feature> SCENE = List.of(TRANSPORT, PRAY, LIGHT_STOVE, PRUNE_BUSH, HARVEST_CROP,
                BREW_TEA, DYE_CLOTH, WRITE_SCROLL, DRAW_WELL_WATER, STRIKE_GONG);
        public final String key;
        /** The block a player uses for this scene task, or null for the minigame switch. / 该场景任务的点位方块；小游戏总开关为 null。 */
        public final String pointBlock;
        Feature(String key, String pointBlock) { this.key = key; this.pointBlock = pointBlock; }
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
        leaves.addAll(SCENE_LEAVES);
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
        for (String key : List.of(SCENE_STATUS_BAR, SCENE_CLEAN_DUST_AVAILABLE, SCENE_CLEAN_DUST)) {
            if (values.contains(key) && (!values.contains(key, NbtElement.BYTE_TYPE)
                    || values.getByte(key) < 0 || values.getByte(key) > 1)) errors.add("tasks." + key + ":boolean");
        }
        if (values.contains(SCENE_STATUS_BAR_KIND) && (!values.contains(SCENE_STATUS_BAR_KIND, NbtElement.STRING_TYPE)
                || !List.of("", "THIRST", "POLLUTION").contains(values.getString(SCENE_STATUS_BAR_KIND))))
            errors.add("tasks." + SCENE_STATUS_BAR_KIND + ":value");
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
    /**
     * The metadata with its task settings bridged from the import record ({@code SparkDLCImport}). A map with no task
     * settings gets them from the source: minigames and scene tasks only where the source names them, the scene
     * mechanics the source has, and StarRailExpress's own mood task pool on a StarRailExpress map. A map that has
     * task settings only gains the leaves it lacks; a leaf that exists is never overwritten. Input is never modified.
     * 返回任务设置已按导入记录（{@code SparkDLCImport}）桥接的元数据。没有任务设置的地图从来源获得：小游戏与场景任务仅在
     * 来源明确列出时开启，场景机制随来源，残月地图另得残月自身的理智任务池。已有任务设置的地图只补齐缺少的叶子，
     * 已存在的叶子绝不覆盖。不修改输入。
     */
    public static NbtCompound fromMetadata(NbtCompound metadata) {
        NbtCompound result = metadata.copy();
        bridge(result, metadata.getCompound("SparkDLCImport"));
        return result;
    }

    /**
     * The same bridge for a stored configuration document (root-shaped, as {@code SlimeMapEdits.draftConfig} exposes
     * it): a draft or recovery document saved before a task leaf existed must gain exactly what the published
     * configuration of its pinned baseline gains, or the workspace reports draft changes nobody made and a
     * StarRailExpress draft publishes Wathe's pool. {@code baseMetadata} is that baseline's metadata; only its
     * {@code SparkDLCImport} is read. Existing leaves and unknown keys are kept; neither input is modified.
     * 对已存储的配置文档（根形状，与 {@code SlimeMapEdits.draftConfig} 暴露的一致）做同样的桥接：早于某个任务叶子保存的
     * 草稿或恢复文档，必须获得与其固定基线的已发布配置完全相同的补齐，否则工作区会报告无人做过的草稿改动，残月草稿还会
     * 发布 Wathe 的任务池。{@code baseMetadata} 为该基线的元数据，只读取其中的 {@code SparkDLCImport}。已存在的叶子与
     * 未知键保持不变；两个输入都不被修改。
     */
    public static NbtCompound bridgeDocument(NbtCompound configDocument, NbtCompound baseMetadata) {
        NbtCompound result = configDocument.copy();
        bridge(result, baseMetadata.getCompound("SparkDLCImport"));
        return result;
    }

    /** Bridges {@code root.MapConfiguration.sparkdlc_tasks} in place. / 就地桥接 {@code root.MapConfiguration.sparkdlc_tasks}。 */
    private static void bridge(NbtCompound root, NbtCompound imported) {
        NbtCompound configuration = root.getCompound("MapConfiguration");
        NbtCompound sourceData = imported.getCompound("sourceData");
        NbtCompound source = sourceData.getCompound("settings");
        if (configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) {
            NbtCompound tasks = configuration.getCompound(KEY);
            bridgeSceneMechanics(tasks, source);
            bridgeStarRailMoodTasks(tasks, imported);
            return;
        }
        // Task settings of the wrong type stay as they are for validate to report. / 类型错误的任务设置原样保留，交由 validate 报告。
        if (configuration.contains(KEY)) return;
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
        bridgeSceneMechanics(tasks, source);
        bridgeStarRailMoodTasks(tasks, imported);
        configuration.put(KEY, tasks);
        root.put("MapConfiguration", configuration);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Scene mechanics / 场景机制
    // ---------------------------------------------------------------------------------------------------------------
    /*
     * The two scene mechanics a converted map may carry beside its tasks: a status bar (the desert hotel's thirst or
     * the sewers' pollution) and the sewers' dust cleaning. The source package decides whether the map has them at
     * all; the editor decides whether they run. The kind and availability leaves only mirror the source and never
     * change; the two switches start on wherever the source had the mechanic.
     * 转换地图在任务之外可能带有的两种场景机制：状态条（沙漠旅馆的口渴或下水道的污染）与下水道清灰。来源包决定地图是否拥有它们，
     * 编辑器决定它们是否运行。种类与可用性叶子只镜像来源、永不改变；两个开关在来源拥有该机制处默认开启。
     */
    private static final String SCENE_STATUS_BAR_KIND = "scene_status_bar_kind";
    private static final String SCENE_STATUS_BAR = "scene_status_bar";
    private static final String SCENE_CLEAN_DUST_AVAILABLE = "scene_clean_dust_available";
    private static final String SCENE_CLEAN_DUST = "scene_clean_dust";
    private static final List<String> SCENE_LEAVES = List.of(SCENE_STATUS_BAR_KIND, SCENE_STATUS_BAR,
            SCENE_CLEAN_DUST_AVAILABLE, SCENE_CLEAN_DUST);
    // What tools/sremap_convert writes into SparkDLCImport.converter, before "/<version>".
    // tools/sremap_convert 写入 SparkDLCImport.converter 的值在 "/<版本>" 之前的部分。
    private static final String STAR_RAIL_CONVERTER = "sremap2sparkmap";

    /**
     * Fills the scene-mechanic leaves a configuration lacks from the source settings; true when it wrote any.
     * 按来源设置补齐配置缺少的场景机制叶子；写入任何叶子时返回 true。
     */
    private static boolean bridgeSceneMechanics(NbtCompound tasks, NbtCompound source) {
        boolean wrote = false;
        if (!tasks.contains(SCENE_STATUS_BAR_KIND, NbtElement.STRING_TYPE)) {
            String bar = source.getString("mapStatusBar").toUpperCase(Locale.ROOT);
            String kind = bar.equals("THIRST") || bar.equals("POLLUTION") ? bar : "";
            tasks.putString(SCENE_STATUS_BAR_KIND, kind);
            if (!tasks.contains(SCENE_STATUS_BAR)) tasks.putBoolean(SCENE_STATUS_BAR, !kind.isEmpty());
            wrote = true;
        }
        if (!tasks.contains(SCENE_CLEAN_DUST_AVAILABLE, NbtElement.BYTE_TYPE)) {
            boolean dust = source.getList("enableSceneTask", NbtElement.STRING_TYPE).stream()
                    .anyMatch(value -> value.asString().equalsIgnoreCase("CLEAN_DUST"));
            tasks.putBoolean(SCENE_CLEAN_DUST_AVAILABLE, dust);
            if (!tasks.contains(SCENE_CLEAN_DUST)) tasks.putBoolean(SCENE_CLEAN_DUST, dust);
            wrote = true;
        }
        return wrote;
    }

    /**
     * Fills the native task switches a StarRailExpress map lacks with that mod's own pool: it hands out the same eleven
     * mood tasks on every map (sleep, eat, drink and the eight appended ones) and never Wathe's outside task, minus the
     * map's {@code disabledTasks}. Its read-book constant is spelled {@code RAED_BOOK}, and the list may hold either
     * case. {@code imported} is the map's {@code SparkDLCImport}: it is a StarRailExpress map when its
     * {@code converter} starts with {@code sremap2sparkmap} (the converter copies the source settings verbatim, so a
     * manifest that disables nothing has no list) or when its settings carry a {@code disabledTasks} list (packages
     * with no converter name); an absent list disables nothing. Switches already present, the editor's included,
     * stay as they are. True when it wrote any.
     * 用残月自身的任务池补齐残月地图缺少的原生任务开关：残月在每张地图发放同样的十一种理智任务（睡觉、进食、饮水与八种追加任务），
     * 从不发放 Wathe 的外出任务，再减去地图的 {@code disabledTasks}。其读书常量拼作 {@code RAED_BOOK}，列表大小写均可能。
     * {@code imported} 为地图的 {@code SparkDLCImport}：其 {@code converter} 以 {@code sremap2sparkmap} 开头
     * （转换器逐字复制来源设置，未禁用任何任务的清单没有该列表），或其设置带有 {@code disabledTasks} 列表（没有转换器名的包）
     * 时即为残月地图；列表缺失视为未禁用任何任务。已存在的开关（含编辑器写入的）保持不变。写入任何开关时返回 true。
     */
    private static boolean bridgeStarRailMoodTasks(NbtCompound tasks, NbtCompound imported) {
        NbtCompound source = imported.getCompound("sourceData").getCompound("settings");
        if (!imported.getString("converter").startsWith(STAR_RAIL_CONVERTER)
                && !source.contains("disabledTasks", NbtElement.LIST_TYPE)) return false;
        var disabled = new java.util.HashSet<String>();
        for (var value : source.getList("disabledTasks", NbtElement.STRING_TYPE)) disabled.add(value.asString().toUpperCase(Locale.ROOT));
        boolean wrote = false;
        for (TaskType type : TaskType.values()) {
            if (!type.nativeTask() || tasks.contains("native_" + type.key)) continue;
            String name = type == TaskType.READ_BOOK ? "RAED_BOOK" : type.name();
            boolean on = type != TaskType.OUTSIDE && !disabled.contains(name) && !disabled.contains(type.name());
            tasks.putBoolean("native_" + type.key, on);
            wrote = true;
        }
        return wrote;
    }

    /** The map's status bar, "THIRST" or "POLLUTION", or empty when it has none. / 地图的状态条种类；没有则为空。 */
    public static String statusBarKind(NbtCompound root) { return settings(root).getString(SCENE_STATUS_BAR_KIND); }
    public static boolean statusBarEnabled(NbtCompound root) {
        return !statusBarKind(root).isEmpty() && settings(root).getBoolean(SCENE_STATUS_BAR);
    }
    public static void setStatusBarEnabled(NbtCompound root, boolean enabled) { editable(root).putBoolean(SCENE_STATUS_BAR, enabled); }
    public static boolean cleanDustAvailable(NbtCompound root) { return settings(root).getBoolean(SCENE_CLEAN_DUST_AVAILABLE); }
    public static boolean cleanDustEnabled(NbtCompound root) {
        return cleanDustAvailable(root) && settings(root).getBoolean(SCENE_CLEAN_DUST);
    }
    public static void setCleanDustEnabled(NbtCompound root, boolean enabled) { editable(root).putBoolean(SCENE_CLEAN_DUST, enabled); }

    /**
     * The source scene settings with the editor's switches applied: a switched-off status bar or dust cleaning simply
     * is not there, and nothing else changes (a source without a scene task list gains none). {@code root} must be a
     * bridged configuration ({@link #fromMetadata}, {@link #bridgeDocument} or a live copy's configuration document):
     * raw template metadata that predates the switches reads as "everything off".
     * 应用编辑器开关后的来源场景设置：关闭的状态条或清灰直接不存在，其余不变（来源没有场景任务列表时不会新增）。
     * {@code root} 必须是已桥接的配置（{@link #fromMetadata}、{@link #bridgeDocument} 或活动副本的配置文档）：
     * 早于这些开关的原始模板元数据会被读作“全部关闭”。
     */
    public static NbtCompound effectiveSceneSettings(NbtCompound root, NbtCompound sourceSettings) {
        NbtCompound settings = sourceSettings.copy();
        if (!statusBarEnabled(root)) settings.remove("mapStatusBar");
        if (!cleanDustEnabled(root) && sourceSettings.get("enableSceneTask") instanceof NbtList tasks) {
            NbtList kept = new NbtList();
            for (NbtElement value : tasks) {
                if (!value.asString().equalsIgnoreCase("CLEAN_DUST")) kept.add(value.copy());
            }
            settings.put("enableSceneTask", kept);
        }
        return settings;
    }
}
