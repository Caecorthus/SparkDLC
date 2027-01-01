package dev.caecorthus.sparkdlc.mapedit;

import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Round rules a map or the shared lobby sets: time of day and flow, fall damage, round length, game mode,
 * the player bounds of the vote, (map only) random tick speed and role dividends, and (lobby only) automatic start and the vote
 * itself. Both levels use the same subtree {@code MapConfiguration.sparkdlc_rules}: a map's in its configuration
 * document, the lobby's in {@code sparkdlc/lobby.nbt}. An absent leaf inherits: a map leaf falls back to the lobby's, a
 * lobby leaf to what the server did before these rules existed. Reads are lenient (a corrupt leaf reads as absent),
 * writes are strict.
 * 地图或共享大厅设定的对局规则：游戏时间及其是否流逝、摔落伤害、对局时长、游戏模式、投票人数范围、（仅地图）随机刻速度与阵营除数，以及（仅大厅）自动开始
 * 与投票本身。
 * 两级使用同一子树 {@code MapConfiguration.sparkdlc_rules}：地图的在其配置文档中，大厅的在 {@code sparkdlc/lobby.nbt} 中。
 * 缺失的叶子即继承：地图叶子回落到大厅的，大厅叶子回落到这些规则出现之前服务器的行为。读侧宽松（损坏叶子读作缺失），写侧严格。
 */
public final class MapRules {
    public static final String KEY = "sparkdlc_rules";
    /** The time of day value meaning "the map's own time". / 表示“地图原有时间”的时间值。 */
    public static final int MAP_TIME = -1;
    /** Wathe's three times of day. / Wathe 的三个时刻。 */
    public static final int DAY = 6000, SUNDOWN = 12800, NIGHT = 18000;
    /** Time flow: the map's own daylight rule, frozen at the set time, or the normal day cycle. / 时间流逝。 */
    public static final int FLOW_MAP = 0, FLOW_FROZEN = 1, FLOW_CYCLE = 2;
    /** Round length 0 means the game mode's own length. / 对局时长 0 表示游戏模式自身的时长。 */
    public static final int MODE_LENGTH = 0;
    /** The fewest players a vote needs before these rules existed (Wathe's constant). / 规则出现前投票所需最少人数。 */
    public static final int DEFAULT_MIN_PLAYERS = 6;
    public static final int DEFAULT_VOTE_SECONDS = 30;
    public static final String GAME_MODE = "game_mode";
    /** The name and description the vote shows (map only). / 投票界面显示的名称与简介（仅地图）。 */
    public static final String DISPLAY_NAME = "display_name", DESCRIPTION = "description";
    public static final int MAX_NAME = 64, MAX_DESCRIPTION = 256;

    /** Where a field may be set. / 字段可设置的层级。 */
    public enum Scope { BOTH, MAP, LOBBY }

    public enum Field {
        TIME_OF_DAY("time_of_day", MAP_TIME, 23999, Scope.BOTH),
        TIME_FLOW("time_flow", FLOW_MAP, FLOW_CYCLE, Scope.BOTH),
        DISABLE_FALL_DAMAGE("disable_fall_damage", 0, 1, Scope.BOTH),
        // Bound the work per ticking section to ten times vanilla. / 每个区段的随机刻次数限为原版默认值的十倍。
        RANDOM_TICK_SPEED("random_tick_speed", 0, 10 * net.minecraft.world.GameRules.DEFAULT_RANDOM_TICK_SPEED, Scope.MAP),
        ROUND_MINUTES("round_minutes", MODE_LENGTH, 60, Scope.BOTH),
        MIN_PLAYERS("min_players", 1, 100, Scope.BOTH),
        MAX_PLAYERS("max_players", 1, 100, Scope.MAP),
        // One member per this many players; an absent one keeps the server's `/wathe gameSettings set roleDividend`.
        // The lower bounds, and the killers' upper one, are that command's.
        // 每这么多名玩家出一名成员；缺失时沿用服务器的 `/wathe gameSettings set roleDividend`。各项下限以及杀手的上限与该指令一致。
        KILLER_DIVIDEND("killer_dividend", 3, 6, Scope.MAP),
        VIGILANTE_DIVIDEND("vigilante_dividend", 3, 100, Scope.MAP),
        NEUTRAL_DIVIDEND("neutral_dividend", 3, 100, Scope.MAP),
        THIRD_FACTION_DIVIDEND("third_faction_dividend", 3, 100, Scope.MAP),
        GHOST_DIVIDEND("ghost_dividend", 1, 100, Scope.MAP),
        AUTO_START("auto_start", 0, 1, Scope.LOBBY),
        AUTO_START_SECONDS("auto_start_seconds", 1, 600, Scope.LOBBY),
        AUTO_START_PLAYERS("auto_start_players", 1, 100, Scope.LOBBY),
        VOTE_SECONDS("vote_seconds", 5, 300, Scope.LOBBY),
        VOTE_CANDIDATES("vote_candidates", 0, 32, Scope.LOBBY),
        VOTE_AVOID_RECENT("vote_avoid_recent", 0, 10, Scope.LOBBY);

        public final String key;
        public final int min, max;
        public final Scope scope;

        Field(String key, int min, int max, Scope scope) {
            this.key = key;
            this.min = min;
            this.max = max;
            this.scope = scope;
        }

        public boolean accepts(int value) { return value >= min && value <= max; }
    }

    private MapRules() { }

    private static NbtCompound rules(@Nullable NbtCompound root) {
        return root == null ? new NbtCompound() : root.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(KEY);
    }

    private static NbtCompound editable(NbtCompound root) {
        if (!root.contains(MapEditConfig.KEY_MAP_CONFIGURATION, NbtElement.COMPOUND_TYPE)) {
            root.put(MapEditConfig.KEY_MAP_CONFIGURATION, new NbtCompound());
        }
        var configuration = root.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION);
        if (!configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) configuration.put(KEY, new NbtCompound());
        return configuration.getCompound(KEY);
    }

    private static void removeLeaf(NbtCompound root, String key) {
        var configuration = root.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION);
        if (!configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) return;
        configuration.getCompound(KEY).remove(key);
        if (configuration.getCompound(KEY).isEmpty()) configuration.remove(KEY);
    }

    /** The stored value when present and valid, otherwise empty (inherit). / 存在且有效时的存储值，否则为空（继承）。 */
    public static OptionalInt get(@Nullable NbtCompound root, Field field) {
        NbtCompound values = rules(root);
        if (!values.contains(field.key, NbtElement.INT_TYPE)) return OptionalInt.empty();
        int value = values.getInt(field.key);
        return field.accepts(value) ? OptionalInt.of(value) : OptionalInt.empty();
    }

    /** Writes a value, or removes the leaf for {@code null} so the level inherits again. / 写入值；null 删除叶子恢复继承。 */
    public static void set(NbtCompound root, Field field, @Nullable Integer value) {
        if (value == null) {
            removeLeaf(root, field.key);
            return;
        }
        if (!field.accepts(value)) throw new IllegalArgumentException("rules." + field.key + ":range");
        editable(root).putInt(field.key, value);
    }

    /** The stored game mode id, or null to inherit; an empty string means the lobby's own mode. / 存储的模式 id。 */
    public static @Nullable String gameMode(@Nullable NbtCompound root) {
        NbtCompound values = rules(root);
        if (!values.contains(GAME_MODE, NbtElement.STRING_TYPE)) return null;
        String value = values.getString(GAME_MODE);
        return value.isEmpty() || Identifier.tryParse(value) != null ? value : null;
    }

    public static void setGameMode(NbtCompound root, @Nullable String value) {
        if (value == null) {
            removeLeaf(root, GAME_MODE);
            return;
        }
        if (!value.isEmpty() && Identifier.tryParse(value) == null) throw new IllegalArgumentException("rules.game_mode:id");
        editable(root).putString(GAME_MODE, value);
    }

    /** The map's own vote text, or null to keep the one it was imported with. / 地图自己的投票文字；null 保留导入时的。 */
    public static @Nullable String text(@Nullable NbtCompound root, String key) {
        NbtCompound values = rules(root);
        if (!values.contains(key, NbtElement.STRING_TYPE)) return null;
        String value = values.getString(key);
        int limit = key.equals(DISPLAY_NAME) ? MAX_NAME : MAX_DESCRIPTION;
        return value.length() <= limit && !(key.equals(DISPLAY_NAME) && value.isBlank()) ? value : null;
    }

    public static void setText(NbtCompound root, String key, @Nullable String value) {
        if (value == null) {
            removeLeaf(root, key);
            return;
        }
        int limit = key.equals(DISPLAY_NAME) ? MAX_NAME : MAX_DESCRIPTION;
        if (value.length() > limit || key.equals(DISPLAY_NAME) && value.isBlank()) throw new IllegalArgumentException("rules." + key + ":text");
        editable(root).putString(key, value);
    }

    private static final String LOBBY_EFFECTS = "lobby_effects";
    // A removed mod must not invalidate the entire lobby. Use the same file limit as role and trait overrides.
    // 移除模组不能使整组大厅规则失效。存档上限沿用职业与词条的设置上限。
    public static final int MAX_LOBBY_EFFECTS = 1024;

    /** Effect levels start at one. A duration of -1 lasts until the player leaves this lobby visit. */
    public record LobbyEffect(Identifier id, int level, int seconds) {
        public static final int MAX_SECONDS = 1_000_000;
        public LobbyEffect {
            if (id == null || id.toString().length() > 256 || level < 1 || level > 256
                    || seconds != -1 && (seconds < 1 || seconds > MAX_SECONDS))
                throw new IllegalArgumentException("rules.lobby_effects:range");
        }
        public boolean available() {
            return Registries.STATUS_EFFECT.containsId(id);
        }
    }

    public static List<LobbyEffect> lobbyEffects(@Nullable NbtCompound root) {
        var raw = rules(root).get(LOBBY_EFFECTS);
        if (raw == null) return List.of();
        if (!(raw instanceof NbtList list) || list.size() > MAX_LOBBY_EFFECTS)
            throw new IllegalArgumentException("rules.lobby_effects:list");
        var effects = new ArrayList<LobbyEffect>();
        var seen = new java.util.HashSet<Identifier>();
        for (var item : list) {
            if (!(item instanceof NbtCompound entry) || entry.getSize() != 3
                    || !entry.contains("level", NbtElement.INT_TYPE) || !entry.contains("seconds", NbtElement.INT_TYPE))
                throw new IllegalArgumentException("rules.lobby_effects:entry");
            var id = Identifier.tryParse(entry.getString("id"));
            if (id == null || !seen.add(id)) throw new IllegalArgumentException("rules.lobby_effects:id");
            effects.add(new LobbyEffect(id, entry.getInt("level"), entry.getInt("seconds")));
        }
        return List.copyOf(effects);
    }

    public static void setLobbyEffects(NbtCompound root, List<LobbyEffect> effects) {
        if (effects.isEmpty()) {
            removeLeaf(root, LOBBY_EFFECTS);
            return;
        }
        if (effects.size() > MAX_LOBBY_EFFECTS || effects.stream().map(LobbyEffect::id).distinct().count() != effects.size())
            throw new IllegalArgumentException("rules.lobby_effects:list");
        NbtList list = new NbtList();
        for (var effect : effects) {
            NbtCompound entry = new NbtCompound();
            entry.putString("id", effect.id().toString());
            entry.putInt("level", effect.level());
            entry.putInt("seconds", effect.seconds());
            list.add(entry);
        }
        editable(root).put(LOBBY_EFFECTS, list);
    }

    public static List<String> validate(NbtCompound root) {
        var configuration = root.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION);
        if (configuration.contains(KEY) && !configuration.contains(KEY, NbtElement.COMPOUND_TYPE)) return List.of("rules:compound");
        NbtCompound values = rules(root);
        List<String> errors = new ArrayList<>();
        if (values.contains(LOBBY_EFFECTS)) {
            try { lobbyEffects(root); }
            catch (IllegalArgumentException invalid) { errors.add(invalid.getMessage()); }
        }
        for (Field field : Field.values()) {
            if (values.contains(field.key) && (!values.contains(field.key, NbtElement.INT_TYPE)
                    || !field.accepts(values.getInt(field.key)))) errors.add("rules." + field.key + ":range");
        }
        if (values.contains(GAME_MODE) && (!values.contains(GAME_MODE, NbtElement.STRING_TYPE)
                || !values.getString(GAME_MODE).isEmpty() && Identifier.tryParse(values.getString(GAME_MODE)) == null)) {
            errors.add("rules.game_mode:id");
        }
        for (String key : List.of(DISPLAY_NAME, DESCRIPTION)) {
            if (values.contains(key) && (!values.contains(key, NbtElement.STRING_TYPE) || text(root, key) == null)) errors.add("rules." + key + ":text");
        }
        OptionalInt min = get(root, Field.MIN_PLAYERS), max = get(root, Field.MAX_PLAYERS);
        if (min.isPresent() && max.isPresent() && min.getAsInt() > max.getAsInt()) errors.add("rules.players:order");
        return List.copyOf(errors);
    }

    /** Three-way leaf merge like the other map modules: a leaf the user changed wins. / 三方叶子合并。 */
    public static NbtCompound mergeFields(NbtCompound base, NbtCompound remote, NbtCompound mine) {
        NbtCompound result = remote.copy();
        NbtCompound before = rules(base), local = rules(mine);
        List<String> leaves = new ArrayList<>();
        for (Field field : Field.values()) leaves.add(field.key);
        leaves.add(GAME_MODE);
        leaves.add(DISPLAY_NAME);
        leaves.add(DESCRIPTION);
        for (String key : leaves) {
            if (Objects.equals(before.get(key), local.get(key))) continue;
            if (local.contains(key)) editable(result).put(key, local.get(key).copy());
            else removeLeaf(result, key);
        }
        return result;
    }

    /**
     * Copies the rules leaves of {@code patch} over {@code target}; a patch leaf set to an empty compound clears. The
     * patch comes from a client: a key that is no rule, or a value of another type than its rule has, is left out, so
     * the lobby file only ever holds rules. / 把 {@code patch} 中的规则叶子覆盖到 {@code target}；设为空 compound 的叶子表示
     * 清除。补丁来自客户端：不是规则的键、或类型与该规则不符的值一律略过，大厅文件里因此只会有规则。
     */
    public static void apply(NbtCompound target, NbtCompound patch) {
        NbtCompound values = rules(patch);
        for (String key : values.getKeys()) {
            NbtElement value = values.get(key);
            if (value instanceof NbtCompound clear && clear.isEmpty()) removeLeaf(target, key);
            else if (value.getType() == leafType(key)) editable(target).put(key, value.copy());
        }
    }

    /** The NBT type of the rules leaf {@code key}, or -1 when no rule has that key. / 规则叶子的 NBT 类型；不是规则的键为 -1。 */
    private static int leafType(String key) {
        if (key.equals(LOBBY_EFFECTS)) return NbtElement.LIST_TYPE;
        if (key.equals(GAME_MODE) || key.equals(DISPLAY_NAME) || key.equals(DESCRIPTION)) return NbtElement.STRING_TYPE;
        for (Field field : Field.values()) {
            if (field.key.equals(key)) return NbtElement.INT_TYPE;
        }
        return -1;
    }

    /**
     * Adds to {@code patch} every rules leaf {@code draft} changed against {@code base}: the new value, or an empty
     * compound for a leaf removed (inherit again) — the shape {@link #apply} reads. / 把 {@code draft} 相对 {@code base}
     * 改动的规则叶子加入 {@code patch}：新值，或表示删除（恢复继承）的空 compound——即 {@link #apply} 读取的形状。
     */
    public static void addLobbyPatch(NbtCompound patch, @Nullable NbtCompound base, NbtCompound draft) {
        NbtCompound before = rules(base), after = rules(draft);
        java.util.Set<String> keys = new java.util.LinkedHashSet<>(before.getKeys());
        keys.addAll(after.getKeys());
        for (String key : keys) {
            if (Objects.equals(before.get(key), after.get(key))) continue;
            editable(patch).put(key, after.contains(key) ? after.get(key).copy() : new NbtCompound());
        }
    }

    // ------------------------------------------------------------------------------------------------ effective values

    /** A map leaf, else the lobby's, else {@code fallback}. / 地图叶子，否则大厅叶子，否则 {@code fallback}。 */
    public static int effective(@Nullable NbtCompound map, @Nullable NbtCompound lobby, Field field, int fallback) {
        OptionalInt own = field.scope == Scope.LOBBY ? OptionalInt.empty() : get(map, field);
        if (own.isPresent()) return own.getAsInt();
        OptionalInt shared = field.scope == Scope.MAP ? OptionalInt.empty() : get(lobby, field);
        return shared.isPresent() ? shared.getAsInt() : fallback;
    }

    /** The round's time of day, or {@link #MAP_TIME} for the map's own. / 对局时刻；地图原有时间为 {@link #MAP_TIME}。 */
    public static int timeOfDay(@Nullable NbtCompound map, @Nullable NbtCompound lobby) {
        return effective(map, lobby, Field.TIME_OF_DAY, MAP_TIME);
    }

    public static int timeFlow(@Nullable NbtCompound map, @Nullable NbtCompound lobby) {
        return effective(map, lobby, Field.TIME_FLOW, FLOW_MAP);
    }

    /** An explicit zero keeps the normal damage checks, even if the lobby disables falls. / 显式允许时沿用原有伤害判定。 */
    public static boolean fallDamageDisabled(@Nullable NbtCompound map, @Nullable NbtCompound lobby) {
        return effective(map, lobby, Field.DISABLE_FALL_DAMAGE, 0) == 1;
    }

    /** The round length in minutes, or {@link #MODE_LENGTH} for the game mode's own. / 对局分钟数。 */
    public static int roundMinutes(@Nullable NbtCompound map, @Nullable NbtCompound lobby) {
        return effective(map, lobby, Field.ROUND_MINUTES, MODE_LENGTH);
    }

    /** The game mode id to start, or an empty string for the mode the lobby started with. / 开局模式 id。 */
    public static String gameMode(@Nullable NbtCompound map, @Nullable NbtCompound lobby) {
        String own = gameMode(map);
        if (own != null) return own;
        String shared = gameMode(lobby);
        return shared == null ? "" : shared;
    }

    /**
     * Preview the draft without applying start-time roster limits to the editors standing in the copy.
     * 预览草稿时，不以编辑副本里的编辑人数判断开局人数是否足够。
     */
    public static GameMode editorMode(@Nullable NbtCompound map, @Nullable NbtCompound lobby, GameMode worldMode) {
        String id = gameMode(map, lobby);
        return id.isEmpty() ? worldMode : WatheGameModes.GAME_MODES.getOrDefault(Identifier.of(id), worldMode);
    }

    /**
     * The fewest players a map's vote needs: its own rule, else the bound its definition was imported with, else the
     * lobby's, else six. / 地图投票所需最少人数：自身规则，否则导入时定义中的下限，否则大厅的，否则 6。
     */
    public static int minPlayers(@Nullable NbtCompound map, @Nullable NbtCompound lobby) {
        OptionalInt own = get(map, Field.MIN_PLAYERS);
        if (own.isPresent()) return own.getAsInt();
        int[] defined = definedBounds(map);
        if (defined != null) return defined[0];
        return get(lobby, Field.MIN_PLAYERS).orElse(DEFAULT_MIN_PLAYERS);
    }

    /**
     * The most players a map seats: its own rule, else its imported definition's bound, else the sum of its room
     * capacities, else the server's cap. / 地图可容纳的最多人数：自身规则，否则导入定义的上限，否则房间容量之和，否则服务器上限。
     */
    public static int maxPlayers(@Nullable NbtCompound map, int serverCap) {
        OptionalInt own = get(map, Field.MAX_PLAYERS);
        if (own.isPresent()) return own.getAsInt();
        int[] defined = definedBounds(map);
        if (defined != null) return defined[1];
        int capacity = capacity(map);
        return capacity > 0 ? capacity : Math.max(1, serverCap);
    }

    /** Where a bound comes from, for the editor's inherited hint. / 人数来源，供编辑器的继承提示使用。 */
    public enum BoundSource { OWN, DEFINITION, LOBBY, CAPACITY, SERVER }

    public static BoundSource minSource(@Nullable NbtCompound map) {
        if (get(map, Field.MIN_PLAYERS).isPresent()) return BoundSource.OWN;
        return definedBounds(map) != null ? BoundSource.DEFINITION : BoundSource.LOBBY;
    }

    public static BoundSource maxSource(@Nullable NbtCompound map) {
        if (get(map, Field.MAX_PLAYERS).isPresent()) return BoundSource.OWN;
        if (definedBounds(map) != null) return BoundSource.DEFINITION;
        return capacity(map) > 0 ? BoundSource.CAPACITY : BoundSource.SERVER;
    }

    /** The consistent player bounds of the map's imported {@code MapDefinition}, or null. / 导入定义中一致的人数范围。 */
    public static @Nullable int[] definedBounds(@Nullable NbtCompound map) {
        if (map == null || !map.contains("MapDefinition", NbtElement.COMPOUND_TYPE)) return null;
        NbtCompound definition = map.getCompound("MapDefinition");
        if (!definition.contains("MinPlayers", NbtElement.INT_TYPE) || !definition.contains("MaxPlayers", NbtElement.INT_TYPE)) return null;
        int min = definition.getInt("MinPlayers"), max = definition.getInt("MaxPlayers");
        return min >= 1 && max >= min ? new int[]{min, max} : null;
    }

    /** The sum of the room capacities; 0 for a roomless map, whose single spawn seats everyone. / 房间容量之和；无房间地图为 0。 */
    public static int capacity(@Nullable NbtCompound map) {
        if (map == null) return 0;
        int total = 0;
        for (var room : MapEditConfig.rooms(map)) total += Math.max(0, room.maxPlayers());
        return total;
    }

    /** Vote bounds after the rules: {@code {min, max}}, min never above max. / 规则下的投票人数范围。 */
    public static int[] voteBounds(@Nullable NbtCompound map, @Nullable NbtCompound lobby, int serverCap) {
        int max = maxPlayers(map, serverCap);
        int min = Math.min(minPlayers(map, lobby), max);
        return new int[]{Math.max(1, min), max};
    }
}
