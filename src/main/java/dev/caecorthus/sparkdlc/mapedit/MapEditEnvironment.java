package dev.caecorthus.sparkdlc.mapedit;

import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Typed access to the environment section of the map-edit configuration tree, shared by the editor
 * screen, the server write path, the three-way merge and the client synchronization snapshot. Every
 * function consumes the root {@link NbtCompound} of the document — the compound that carries
 * {@code MapVariables} and {@code MapConfiguration} — and resolves the environment leaves inside
 * {@code MapConfiguration}:
 * <ul>
 * <li>the native Wathe codec keys, written under their real names and types
 * ({@code scenery.height_offset} an int, {@code fog.end_moving} a float, {@code ambience.inside_sound}
 * a string, …), with defaults read from Wathe's own {@code DEFAULT} records;</li>
 * <li>this module's own subtree {@code sparkdlc_environment} with {@code motion}, {@code snow},
 * {@code wind_x/y/z} and {@code snow_density}; a missing subtree inherits the classic train theme
 * instead of disabling anything.</li>
 * </ul>
 * Missing keys mean inheritance, never "off": reading falls back to the effective default, writing a
 * value stores the leaf, and removing the leaf (or {@link #reset}) restores inheritance. Reads are
 * lenient — a wrong-typed or corrupt leaf reads as absent — while writes are strict: non-finite,
 * non-integral and out-of-bounds values are refused with an explicit error, so a corrupt tree can only
 * enter through the file system, never through the editor. Cross-field rules (ordered ranges, fog
 * ordering) belong to {@link #validate}: the form writes one field at a time and must be free to pass
 * through a transiently reversed range on its way to a new consistent pair.
 * 地图编辑配置树环境部分的类型化访问，编辑界面、服务端写入路径、三路合并与客户端同步快照共用。所有函数
 * 以文档根 {@link NbtCompound} 为输入——即携带 {@code MapVariables} 与 {@code MapConfiguration} 的
 * compound——并在 {@code MapConfiguration} 内解析环境叶子：Wathe 原生 codec 键按真实名称与类型读写，
 * 默认值取自 Wathe 自己的 {@code DEFAULT} 记录；本模块子树 {@code sparkdlc_environment} 缺省继承经典列车
 * 主题。缺失的键意味着继承而绝非关闭：读取回落到有效默认值，写入存叶子，删除叶子（或 {@link #reset}）
 * 恢复继承。读侧宽松——类型错误或损坏的叶子按缺失读取；写侧严格——非有限、非整与越界的值以明确错误
 * 拒绝。跨字段规则（有序范围、雾顺序）属于 {@link #validate}：表单一次写一个字段，必须允许在通向
 * 新的一致值对途中经过瞬时反向的范围。
 */
public final class MapEditEnvironment {
    private MapEditEnvironment() {
    }

    // ---------------------------------------------------------------------------------------------
    // Tree layout / 树布局
    // ---------------------------------------------------------------------------------------------

    /** The module-owned subtree inside {@code MapConfiguration}: absent means the classic inheritance. / 本模块在 MapConfiguration 内的子树：缺失即经典继承。 */
    public static final String KEY_CUSTOM_ENVIRONMENT = "sparkdlc_environment";
    public static final String GROUP_SCENERY = "scenery";
    public static final String GROUP_VISIBILITY = "visibility";
    public static final String GROUP_FOG = "fog";
    public static final String GROUP_CAMERA_SHAKE = "camera_shake";
    public static final String GROUP_AMBIENCE = "ambience";

    /** Sanity bounds of the writable numbers. They are editor input rails, not physical laws: a hand-authored
     * template outside them still loads on the read side, but the editor refuses to write it. / 可写数值的合理边界。
     * 它们是编辑器输入护栏而非物理定律：越界的手写模板读侧仍能加载，但编辑器拒绝写入。 */
    private static final double SCENERY_HORIZONTAL_BOUND = 1_000_000.0;
    private static final double SCENERY_HEIGHT_BOUND = 1024.0;
    private static final double VISIBILITY_BOUND = 4096.0;
    private static final double FOG_DISTANCE_BOUND = 1024.0;
    private static final double WIND_BOUND = 16.0;
    private static final double SNOW_DENSITY_BOUND = 4.0;
    private static final double COLOR_BOUND = 4294967295.0;

    private static final MapEnhancementsConfiguration.SceneryConfig SCENERY_DEFAULT =
            MapEnhancementsConfiguration.SceneryConfig.DEFAULT;
    private static final MapEnhancementsConfiguration.VisibilityConfig VISIBILITY_DEFAULT =
            MapEnhancementsConfiguration.VisibilityConfig.DEFAULT;
    private static final MapEnhancementsConfiguration.FogConfig FOG_DEFAULT =
            MapEnhancementsConfiguration.FogConfig.DEFAULT;
    private static final MapEnhancementsConfiguration.CameraShakeConfig CAMERA_SHAKE_DEFAULT =
            MapEnhancementsConfiguration.CameraShakeConfig.DEFAULT;
    private static final MapEnhancementsConfiguration.AmbienceConfig AMBIENCE_DEFAULT =
            MapEnhancementsConfiguration.AmbienceConfig.DEFAULT;

    /** Numeric leaves the editor owns. {@code integral} mirrors the codec type: ints stay ints, floats stay
     * floats, so a written tree round-trips through Wathe's codec byte-for-byte. / 编辑器负责的数值叶子。
     * {@code integral} 镜像 codec 类型：int 仍是 int、float 仍是 float，写出的树经 Wathe codec 逐字节往返。 */
    public enum NumberField {
        SCENERY_HEIGHT(GROUP_SCENERY, "height_offset", true, -SCENERY_HEIGHT_BOUND, SCENERY_HEIGHT_BOUND),
        SCENERY_MIN_X(GROUP_SCENERY, "min_x", true, -SCENERY_HORIZONTAL_BOUND, SCENERY_HORIZONTAL_BOUND),
        SCENERY_MAX_X(GROUP_SCENERY, "max_x", true, -SCENERY_HORIZONTAL_BOUND, SCENERY_HORIZONTAL_BOUND),
        SCENERY_MIN_Z(GROUP_SCENERY, "min_z", true, -SCENERY_HORIZONTAL_BOUND, SCENERY_HORIZONTAL_BOUND),
        SCENERY_MAX_Z(GROUP_SCENERY, "max_z", true, -SCENERY_HORIZONTAL_BOUND, SCENERY_HORIZONTAL_BOUND),
        VISIBILITY_DAY(GROUP_VISIBILITY, "day", true, 0.0, VISIBILITY_BOUND),
        VISIBILITY_NIGHT(GROUP_VISIBILITY, "night", true, 0.0, VISIBILITY_BOUND),
        VISIBILITY_SUNDOWN(GROUP_VISIBILITY, "sundown", true, 0.0, VISIBILITY_BOUND),
        FOG_START(GROUP_FOG, "start", false, 0.0, FOG_DISTANCE_BOUND),
        FOG_END_MOVING(GROUP_FOG, "end_moving", false, 0.0, FOG_DISTANCE_BOUND),
        FOG_END_STATIONARY(GROUP_FOG, "end_stationary", false, 0.0, FOG_DISTANCE_BOUND),
        FOG_NIGHT_COLOR(GROUP_FOG, "night_color", true, 0.0, COLOR_BOUND),
        WIND_X(KEY_CUSTOM_ENVIRONMENT, "wind_x", false, -WIND_BOUND, WIND_BOUND),
        WIND_Y(KEY_CUSTOM_ENVIRONMENT, "wind_y", false, -WIND_BOUND, WIND_BOUND),
        WIND_Z(KEY_CUSTOM_ENVIRONMENT, "wind_z", false, -WIND_BOUND, WIND_BOUND),
        SNOW_DENSITY(KEY_CUSTOM_ENVIRONMENT, "snow_density", false, 0.0, SNOW_DENSITY_BOUND);

        private final String group;
        private final String leaf;
        private final boolean integral;
        private final double min;
        private final double max;

        NumberField(String group, String leaf, boolean integral, double min, double max) {
            this.group = group;
            this.leaf = leaf;
            this.integral = integral;
            this.min = min;
            this.max = max;
        }

        /** {@code group.leaf}, the path form used in validation problems and documentation. / {@code group.leaf}，校验问题与文档使用的路径形态。 */
        public String path() {
            return group + "." + leaf;
        }
    }

    /** Boolean leaves the editor owns. / 编辑器负责的布尔叶子。 */
    public enum FlagField {
        CAMERA_SHAKE(GROUP_CAMERA_SHAKE, "enabled"),
        AMBIENCE_REQUIRE_MOVING(GROUP_AMBIENCE, "require_train_moving");

        private final String group;
        private final String leaf;

        FlagField(String group, String leaf) {
            this.group = group;
            this.leaf = leaf;
        }

        public String path() {
            return group + "." + leaf;
        }
    }

    /** Sound-event leaves the editor owns. / 编辑器负责的音效叶子。 */
    public enum SoundField {
        INSIDE(GROUP_AMBIENCE, "inside_sound"),
        OUTSIDE(GROUP_AMBIENCE, "outside_sound");

        private final String group;
        private final String leaf;

        SoundField(String group, String leaf) {
            this.group = group;
            this.leaf = leaf;
        }

        public String path() {
            return group + "." + leaf;
        }
    }

    /** Scenery motion mode of the custom subtree; persisted lowercase. / 自定义子树的外景运动模式；小写持久化。 */
    public enum Motion { INHERIT, STATIC, TRAIN }

    /** Map-level snow switch of the custom subtree; persisted lowercase. / 自定义子树的地图级风雪开关；小写持久化。 */
    public enum Snow { INHERIT, OFF, ON }

    private static final String KEY_MOTION = "motion";
    private static final String KEY_SNOW = "snow";

    // ---------------------------------------------------------------------------------------------
    // Tree access / 树访问
    // ---------------------------------------------------------------------------------------------

    private static @Nullable NbtCompound findGroup(NbtCompound root, String group) {
        NbtCompound configuration = root.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION);
        NbtElement element = configuration.get(group);
        return element instanceof NbtCompound compound ? compound : null;
    }

    private static NbtCompound group(NbtCompound root, String group) {
        NbtCompound configuration = MapEditConfig.configuration(root);
        if (!configuration.contains(group, NbtElement.COMPOUND_TYPE)) {
            configuration.put(group, new NbtCompound());
        }
        return configuration.getCompound(group);
    }

    /** Removes {@code group} when it is an empty compound; an absent subtree and an empty one are the same
     * configuration. / 当 {@code group} 是空 compound 时移除它；缺失的子树与空子树是同一份配置。 */
    private static void pruneGroup(NbtCompound root, String group) {
        NbtCompound configuration = MapEditConfig.configuration(root);
        NbtElement element = configuration.get(group);
        if (element instanceof NbtCompound compound && compound.getKeys().isEmpty()) {
            configuration.remove(group);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Effective defaults / 有效默认值
    // ---------------------------------------------------------------------------------------------

    /** The default one absent leaf inherits, read from Wathe's own {@code DEFAULT} records. / 缺失叶子继承的默认值，取自 Wathe 自己的 DEFAULT 记录。 */
    public static double defaultNumber(NumberField field) {
        return switch (field) {
            case SCENERY_HEIGHT -> SCENERY_DEFAULT.heightOffset();
            case SCENERY_MIN_X -> SCENERY_DEFAULT.minX();
            case SCENERY_MAX_X -> SCENERY_DEFAULT.maxX();
            case SCENERY_MIN_Z -> SCENERY_DEFAULT.minZ();
            case SCENERY_MAX_Z -> SCENERY_DEFAULT.maxZ();
            case VISIBILITY_DAY -> VISIBILITY_DEFAULT.day();
            case VISIBILITY_NIGHT -> VISIBILITY_DEFAULT.night();
            case VISIBILITY_SUNDOWN -> VISIBILITY_DEFAULT.sundown();
            case FOG_START -> FOG_DEFAULT.start();
            case FOG_END_MOVING -> FOG_DEFAULT.endMoving();
            case FOG_END_STATIONARY -> FOG_DEFAULT.endStationary();
            case FOG_NIGHT_COLOR -> Integer.toUnsignedLong(FOG_DEFAULT.nightColor());
            case WIND_X, WIND_Y, WIND_Z -> 0.0;
            case SNOW_DENSITY -> 1.0;
        };
    }

    public static boolean defaultFlag(FlagField field) {
        return switch (field) {
            case CAMERA_SHAKE -> CAMERA_SHAKE_DEFAULT.enabled();
            case AMBIENCE_REQUIRE_MOVING -> AMBIENCE_DEFAULT.requireTrainMoving();
        };
    }

    public static String defaultSound(SoundField field) {
        java.util.Optional<String> sound = switch (field) {
            case INSIDE -> AMBIENCE_DEFAULT.insideSound();
            case OUTSIDE -> AMBIENCE_DEFAULT.outsideSound();
        };
        return sound.orElse("");
    }

    // ---------------------------------------------------------------------------------------------
    // Lenient reads / 宽松读取
    // ---------------------------------------------------------------------------------------------

    /**
     * The effective value of one numeric leaf: the stored value when present and numeric (the night color also
     * accepts Wathe's hex-string form), the default otherwise. Non-finite numbers read as absent, so a corrupt
     * file can never put NaN onto the wire. / 一个数值叶子的有效值：存在且为数值时取存储值（夜雾颜色另接受
     * Wathe 的十六进制字符串形态），否则取默认值。非有限数值按缺失读取，损坏的文件绝不能把 NaN 送上网络。
     */
    public static double getNumber(NbtCompound root, NumberField field) {
        NbtCompound subtree = findGroup(root, field.group);
        if (subtree == null) {
            return defaultNumber(field);
        }
        NbtElement element = subtree.get(field.leaf);
        Double parsed = numeric(element, field == NumberField.FOG_NIGHT_COLOR);
        if (parsed == null || !Double.isFinite(parsed)) {
            return defaultNumber(field);
        }
        return parsed;
    }

    private static @Nullable Double numeric(@Nullable NbtElement element, boolean hexStringAllowed) {
        if (hexStringAllowed && element != null && element.getType() == NbtElement.INT_TYPE) {
            return (double) Integer.toUnsignedLong(((net.minecraft.nbt.AbstractNbtNumber) element).intValue());
        }
        if (element instanceof net.minecraft.nbt.AbstractNbtNumber number) {
            return number.doubleValue();
        }
        if (hexStringAllowed && element != null && element.getType() == NbtElement.STRING_TYPE) {
            return parseHexColor(((net.minecraft.nbt.NbtString) element).asString());
        }
        return null;
    }

    /** Wathe's night_color codec accepts {@code #RRGGBB} / {@code 0xAARRGGBB} strings; the numeric model normalizes
     * them to the unsigned 32-bit value. / Wathe 的 night_color codec 接受 {@code #RRGGBB} / {@code 0xAARRGGBB}
     * 字符串；数值模型把它们归一化为无符号 32 位值。 */
    static @Nullable Double parseHexColor(String text) {
        String digits = null;
        if (text.startsWith("#")) {
            digits = text.substring(1);
        } else if (text.startsWith("0x") || text.startsWith("0X")) {
            digits = text.substring(2);
        }
        if (digits == null || digits.isEmpty() || digits.length() > 8) {
            return null;
        }
        try {
            return (double) Long.parseLong(digits, 16);
        } catch (NumberFormatException malformed) {
            return null;
        }
    }

    /**
     * The effective value of one boolean leaf: the stored byte when present, the default otherwise. / 一个布尔
     * 叶子的有效值：存在时取存储的字节，否则取默认值。
     */
    public static boolean getFlag(NbtCompound root, FlagField field) {
        NbtCompound subtree = findGroup(root, field.group);
        if (subtree == null || !subtree.contains(field.leaf, NbtElement.BYTE_TYPE)) {
            return defaultFlag(field);
        }
        return subtree.getBoolean(field.leaf);
    }

    /**
     * The effective sound identifier of one leaf: the stored string when present, Wathe's default sound otherwise.
     * A blank stored string reads as absent. / 一个叶子的有效音效标识：存在时取存储字符串，否则取 Wathe 默认音效。
     * 存储的空白字符串按缺失读取。
     */
    public static String getSound(NbtCompound root, SoundField field) {
        NbtCompound subtree = findGroup(root, field.group);
        if (subtree != null && subtree.contains(field.leaf, NbtElement.STRING_TYPE)) {
            String value = subtree.getString(field.leaf);
            if (!value.isBlank()) {
                return value;
            }
        }
        return defaultSound(field);
    }

    /** The scenery motion mode; a missing or unrecognized leaf inherits. / 外景运动模式；缺失或无法识别的叶子按继承读取。 */
    public static Motion motion(NbtCompound root) {
        String value = modeString(root, KEY_MOTION);
        if (value == null) {
            return Motion.INHERIT;
        }
        return switch (value) {
            case "static" -> Motion.STATIC;
            case "train" -> Motion.TRAIN;
            default -> Motion.INHERIT;
        };
    }

    /** The map-level snow switch; a missing or unrecognized leaf inherits. / 地图级风雪开关；缺失或无法识别的叶子按继承读取。 */
    public static Snow snow(NbtCompound root) {
        String value = modeString(root, KEY_SNOW);
        if (value == null) {
            return Snow.INHERIT;
        }
        return switch (value) {
            case "off" -> Snow.OFF;
            case "on" -> Snow.ON;
            default -> Snow.INHERIT;
        };
    }

    private static @Nullable String modeString(NbtCompound root, String leaf) {
        NbtCompound subtree = findGroup(root, KEY_CUSTOM_ENVIRONMENT);
        if (subtree == null || !subtree.contains(leaf, NbtElement.STRING_TYPE)) {
            return null;
        }
        return subtree.getString(leaf).toLowerCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------------------------------------
    // Strict writes / 严格写入
    // ---------------------------------------------------------------------------------------------

    /**
     * Writes one numeric leaf, storing ints as ints and floats as floats exactly like the Wathe codec. The value
     * must be finite, inside the field's sanity bounds and — for the integral leaves — exactly integral;
     * violations throw {@link IllegalArgumentException} naming the field. Cross-field ordering is NOT checked
     * here: the form writes one field at a time and {@link #validate} guards the final candidate.
     * 写入一个数值叶子，与 Wathe codec 完全一致地把 int 存成 int、float 存成 float。值必须有限、位于字段合理
     * 边界内，且——对整型叶子——精确为整数；违规抛出指明字段的 {@link IllegalArgumentException}。此处不检查
     * 跨字段顺序：表单一次写一个字段，{@link #validate} 守护最终候选。
     */
    public static void setNumber(NbtCompound root, NumberField field, double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(field.path() + " must be finite, got " + value);
        }
        if (value < field.min || value > field.max) {
            throw new IllegalArgumentException(field.path() + " out of bounds [" + field.min + ", " + field.max + "]: " + value);
        }
        if (field.integral && value != Math.rint(value)) {
            throw new IllegalArgumentException(field.path() + " must be an exact integer, got " + value);
        }
        NbtCompound subtree = group(root, field.group);
        if (field == NumberField.FOG_NIGHT_COLOR) {
            // The unsigned 32-bit color round-trips through a signed int: the codec's numeric form is an int.
            subtree.putInt(field.leaf, (int) (long) value);
        } else if (field.integral) {
            subtree.putInt(field.leaf, (int) value);
        } else if (field.group.equals(KEY_CUSTOM_ENVIRONMENT)) {
            subtree.putDouble(field.leaf, value);
        } else {
            subtree.putFloat(field.leaf, (float) value);
        }
    }

    /** Writes one boolean leaf. / 写入一个布尔叶子。 */
    public static void setFlag(NbtCompound root, FlagField field, boolean value) {
        group(root, field.group).putBoolean(field.leaf, value);
    }

    /**
     * Writes one sound leaf; a blank sound removes the leaf so the default ambience inherits again. A non-blank
     * sound must be a valid identifier. / 写入一个音效叶子；空白音效移除叶子使默认氛围重新继承。非空白音效必须
     * 是合法标识符。
     */
    public static void setSound(NbtCompound root, SoundField field, String sound) {
        NbtCompound subtree = group(root, field.group);
        if (sound == null || sound.isBlank()) {
            subtree.remove(field.leaf);
            pruneGroup(root, field.group);
            return;
        }
        String trimmed = sound.trim();
        if (Identifier.tryParse(trimmed) == null) {
            throw new IllegalArgumentException(field.path() + " is not a valid sound identifier: " + trimmed);
        }
        subtree.putString(field.leaf, trimmed);
    }

    /** Writes the motion mode; {@link Motion#INHERIT} removes the leaf, because inheritance IS the absence of a choice. / 写入运动模式；{@link Motion#INHERIT} 移除叶子，因为继承就是不做选择。 */
    public static void setMotion(NbtCompound root, Motion motion) {
        writeMode(root, KEY_MOTION, motion == null ? Motion.INHERIT : motion,
                motion == Motion.TRAIN ? "train" : "static");
    }

    /** Writes the snow switch; {@link Snow#INHERIT} removes the leaf. / 写入风雪开关；{@link Snow#INHERIT} 移除叶子。 */
    public static void setSnow(NbtCompound root, Snow snow) {
        writeMode(root, KEY_SNOW, snow == null ? Snow.INHERIT : snow, snow == Snow.ON ? "on" : "off");
    }

    private static void writeMode(NbtCompound root, String leaf, Enum<?> value, String nonInheritText) {
        NbtCompound subtree = group(root, KEY_CUSTOM_ENVIRONMENT);
        if (value.name().equals("INHERIT")) {
            subtree.remove(leaf);
            pruneGroup(root, KEY_CUSTOM_ENVIRONMENT);
            return;
        }
        subtree.putString(leaf, nonInheritText);
    }

    // ---------------------------------------------------------------------------------------------
    // Reset / 复位
    // ---------------------------------------------------------------------------------------------

    /**
     * Removes every environment leaf this module owns — the editable native leaves and the whole
     * {@code sparkdlc_environment} subtree — restoring full inheritance. Rooms, the non-editable native
     * keys (camera shake amplitudes, blacklist, movement, …) and everything else in the document stay
     * untouched. / 移除本模块负责的全部环境叶子——可编辑的原生叶子与整个 {@code sparkdlc_environment}
     * 子树——恢复完整继承。房间、不可编辑的原生键（抖动幅度、黑名单、移动……）以及文档中其余一切保持不动。
     */
    public static void reset(NbtCompound root) {
        for (NumberField field : NumberField.values()) {
            if (field.group.equals(KEY_CUSTOM_ENVIRONMENT)) {
                continue; // the whole custom subtree goes below
            }
            NbtCompound subtree = findGroup(root, field.group);
            if (subtree != null) {
                subtree.remove(field.leaf);
            }
        }
        for (FlagField field : FlagField.values()) {
            NbtCompound subtree = findGroup(root, field.group);
            if (subtree != null) {
                subtree.remove(field.leaf);
            }
        }
        for (SoundField field : SoundField.values()) {
            NbtCompound subtree = findGroup(root, field.group);
            if (subtree != null) {
                subtree.remove(field.leaf);
            }
        }
        NbtCompound configuration = MapEditConfig.configuration(root);
        configuration.remove(KEY_CUSTOM_ENVIRONMENT);
        for (String group : new String[]{GROUP_SCENERY, GROUP_VISIBILITY, GROUP_FOG, GROUP_CAMERA_SHAKE, GROUP_AMBIENCE}) {
            pruneGroup(root, group);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Snapshot for the wire / 网络快照
    // ---------------------------------------------------------------------------------------------

    /**
     * The bounded environment snapshot for client synchronization: the same root shape the document has, but
     * carrying only the environment leaves of the fixed native key set plus the custom subtree. Unknown keys —
     * and every non-environment part of the document, rooms included — never travel. Wrong-typed leaves are
     * dropped, and the night color is normalized to its numeric form, so the snapshot is always decodable.
     * The result is a detached copy; mutating it never touches the source.
     * 客户端同步用的有界环境快照：与文档相同的根形态，但只携带固定原生键集的环境叶子加自定义子树。未知键——
     * 以及文档中一切非环境部分（含房间）——绝不随行。类型错误的叶子被丢弃，夜雾颜色归一化为数值形态，
     * 因此快照总是可解码的。结果是分离副本；修改它不会影响来源。
     */
    public static NbtCompound snapshot(NbtCompound root) {
        NbtCompound out = new NbtCompound();
        NbtCompound target = new NbtCompound();
        copySnapshotGroup(root, target, GROUP_SCENERY,
                new String[]{"height_offset", "min_x", "max_x", "min_z", "max_z"});
        copySnapshotGroup(root, target, GROUP_VISIBILITY, new String[]{"day", "night", "sundown"});
        copySnapshotGroup(root, target, GROUP_FOG, new String[]{"start", "end_moving", "end_stationary"});
        copySnapshotColor(root, target);
        copySnapshotGroup(root, target, GROUP_CAMERA_SHAKE,
                new String[]{"enabled", "amplitude_indoor", "amplitude_outdoor", "strength_indoor", "strength_outdoor"});
        copySnapshotGroup(root, target, GROUP_AMBIENCE,
                new String[]{"require_train_moving", "inside_sound", "outside_sound"});
        copySnapshotGroup(root, target, KEY_CUSTOM_ENVIRONMENT,
                new String[]{KEY_MOTION, KEY_SNOW, "wind_x", "wind_y", "wind_z", "snow_density"});
        // Preserve the authored switch even when the native codec only knows the particle count.
        NbtCompound particles = findGroup(root, "snow_particles");
        if (snow(root) == Snow.INHERIT && particles != null
                && ((particles.contains("enabled", NbtElement.NUMBER_TYPE) && !particles.getBoolean("enabled"))
                || (particles.contains("count", NbtElement.NUMBER_TYPE) && particles.getDouble("count") <= 0))) {
            NbtCompound custom = target.getCompound(KEY_CUSTOM_ENVIRONMENT);
            custom.putString(KEY_SNOW, "off");
            target.put(KEY_CUSTOM_ENVIRONMENT, custom);
        }
        // The scenery loop rides the same custom subtree, bounded by its own module: unknown keys and
        // oversized entries never travel. / 外景循环随同一自定义子树传输，由其自身模块界定：未知键与
        // 超预算条目绝不随行。
        NbtCompound loopSnapshot = MapSceneryConfig.snapshot(root);
        if (loopSnapshot != null) {
            NbtCompound custom = target.contains(KEY_CUSTOM_ENVIRONMENT, NbtElement.COMPOUND_TYPE)
                    ? target.getCompound(KEY_CUSTOM_ENVIRONMENT) : new NbtCompound();
            custom.put(MapSceneryConfig.KEY, loopSnapshot);
            target.put(KEY_CUSTOM_ENVIRONMENT, custom);
        }
        out.put(MapEditConfig.KEY_MAP_CONFIGURATION, target);
        return out;
    }

    private static void copySnapshotGroup(NbtCompound root, NbtCompound target, String group, String[] leaves) {
        NbtCompound subtree = findGroup(root, group);
        if (subtree == null) {
            return;
        }
        NbtCompound copy = null;
        for (String leaf : leaves) {
            NbtElement element = subtree.get(leaf);
            if (element == null) {
                continue;
            }
            if (copy == null) {
                copy = new NbtCompound();
            }
            copy.put(leaf, element.copy());
        }
        if (copy != null) {
            target.put(group, copy);
        }
    }

    private static void copySnapshotColor(NbtCompound root, NbtCompound target) {
        NbtCompound subtree = findGroup(root, GROUP_FOG);
        if (subtree == null) {
            return;
        }
        Double color = numeric(subtree.get("night_color"), true);
        if (color == null || !Double.isFinite(color)) {
            return;
        }
        NbtCompound fog = target.contains(GROUP_FOG, NbtElement.COMPOUND_TYPE)
                ? target.getCompound(GROUP_FOG) : new NbtCompound();
        double bounded = Math.min(COLOR_BOUND, Math.max(0.0, color));
        fog.putInt("night_color", (int) (long) bounded);
        target.put(GROUP_FOG, fog);
    }

    // ---------------------------------------------------------------------------------------------
    // Field-level three-way merge / 字段级三路合并
    // ---------------------------------------------------------------------------------------------

    /**
     * Merges the environment leaves of {@code mine} into a copy of {@code remote}, field by field: a leaf
     * the local user changed relative to {@code base} replaces the server's value, a leaf they did not
     * touch keeps it. Presence itself is a value — deleting a leaf back to inheritance is an edit, and
     * merges as one. Comparison is normalized (an int and a double of the same number are the same value,
     * as are a color's int and hex-string forms), so a mere storage-type shift never masquerades as a
     * local edit. The result is a detached copy of {@code remote}: none of the three inputs is modified
     * or aliased, so callers may hand in live documents safely. / 把 {@code mine} 的环境叶子逐字段合并进
     * {@code remote} 的副本：本地用户相对 {@code base} 改过的叶子替换服务端的值，没动过的保留服务端值。
     * 存在性本身也是值——删回继承是一种编辑，也按编辑合并。比较经归一化（同一数值的 int 与 double 视为
     * 同值，颜色的 int 与十六进制字符串形态亦然），因此纯粹的存储类型变化绝不伪装成本地编辑。结果是
     * {@code remote} 的分离副本：三个输入都既不被修改也不被别名，调用方可以安全地传入活动文档。
     */
    public static NbtCompound mergeFields(NbtCompound base, NbtCompound remote, NbtCompound mine) {
        NbtCompound merged = remote.copy();
        for (NumberField field : NumberField.values()) {
            if (!sameNumericLeaf(base, mine, field.group, field.leaf, field == NumberField.FOG_NIGHT_COLOR)) {
                copyLeaf(mine, merged, field.group, field.leaf);
            }
        }
        for (FlagField field : FlagField.values()) {
            if (!sameLeaf(base, mine, field.group, field.leaf)) {
                copyLeaf(mine, merged, field.group, field.leaf);
            }
        }
        for (SoundField field : SoundField.values()) {
            if (!sameLeaf(base, mine, field.group, field.leaf)) {
                copyLeaf(mine, merged, field.group, field.leaf);
            }
        }
        for (String leaf : new String[]{KEY_MOTION, KEY_SNOW}) {
            if (!sameLeaf(base, mine, KEY_CUSTOM_ENVIRONMENT, leaf)) {
                copyLeaf(mine, merged, KEY_CUSTOM_ENVIRONMENT, leaf);
            }
        }
        // The scenery loop is one structured leaf of the same subtree; its own module owns the
        // per-clip/per-field merge over it. / 外景循环是同一子树的一个结构化叶子；其逐片段逐字段合并
        // 由它自己的模块负责。
        merged = MapSceneryConfig.mergeFields(base, merged, mine);
        for (String group : new String[]{GROUP_SCENERY, GROUP_VISIBILITY, GROUP_FOG, GROUP_CAMERA_SHAKE, GROUP_AMBIENCE,
                KEY_CUSTOM_ENVIRONMENT}) {
            pruneGroup(merged, group);
        }
        return merged;
    }

    private static @Nullable NbtElement leaf(NbtCompound root, String group, String key) {
        NbtCompound subtree = findGroup(root, group);
        return subtree == null ? null : subtree.get(key);
    }

    private static boolean sameLeaf(NbtCompound first, NbtCompound second, String group, String key) {
        return Objects.equals(leaf(first, group, key), leaf(second, group, key));
    }

    private static boolean sameNumericLeaf(NbtCompound first, NbtCompound second, String group, String key, boolean hexStringAllowed) {
        Double a = numeric(leaf(first, group, key), hexStringAllowed);
        Double b = numeric(leaf(second, group, key), hexStringAllowed);
        if (a == null || b == null) {
            return Objects.equals(leaf(first, group, key), leaf(second, group, key));
        }
        return a.doubleValue() == b.doubleValue();
    }

    /** Copies one leaf's presence state from {@code source} into {@code target}: present copies the value, absent removes. / 把一个叶子的存在状态从 {@code source} 复制进 {@code target}：存在复制值，缺失则移除。 */
    private static void copyLeaf(NbtCompound source, NbtCompound target, String group, String key) {
        NbtElement element = leaf(source, group, key);
        NbtCompound configuration = MapEditConfig.configuration(target);
        if (element == null) {
            NbtElement existing = configuration.get(group);
            if (existing instanceof NbtCompound compound) {
                compound.remove(key);
            }
            return;
        }
        group(target, group).put(key, element.copy());
    }

    // ---------------------------------------------------------------------------------------------
    // Validation / 校验
    // ---------------------------------------------------------------------------------------------

    /**
     * Every concrete environment problem of the tree, one string per problem in the form
     * {@code <leaf path>:<rule>} — for example {@code scenery.min_x:reversed_range} or
     * {@code fog.start:negative}. An absent leaf is never a problem (it inherits); a present one is
     * checked for type, finiteness, integrality, bounds and cross-field ordering. / 树的全部具体环境
     * 问题，每问题一个 {@code <叶子路径>:<规则>} 形态的字符串——例如 {@code scenery.min_x:reversed_range}
     * 或 {@code fog.start:negative}。缺失的叶子绝不是问题（它继承）；存在的叶子检查类型、有限性、整性、
     * 边界与跨字段顺序。
     */
    public static List<String> validate(NbtCompound root) {
        List<String> problems = new ArrayList<>();
        double[] values = new double[NumberField.values().length];
        boolean[] finite = new boolean[NumberField.values().length];
        for (NumberField field : NumberField.values()) {
            values[field.ordinal()] = checkNumber(root, field, problems);
            finite[field.ordinal()] = Double.isFinite(values[field.ordinal()]);
        }
        // Cross-field ordering runs on the effective values: an absent end inherits the default, and the
        // comparison still means exactly what the renderer will do. / 跨字段顺序在有效值上运行：缺失的端点
        // 继承默认值，比较仍精确表达渲染器将执行的行为。
        if (finite[NumberField.SCENERY_MIN_X.ordinal()] && finite[NumberField.SCENERY_MAX_X.ordinal()]
                && values[NumberField.SCENERY_MIN_X.ordinal()] >= values[NumberField.SCENERY_MAX_X.ordinal()]) {
            problems.add(NumberField.SCENERY_MIN_X.path() + ":reversed_range");
        }
        if (finite[NumberField.SCENERY_MIN_Z.ordinal()] && finite[NumberField.SCENERY_MAX_Z.ordinal()]
                && values[NumberField.SCENERY_MIN_Z.ordinal()] >= values[NumberField.SCENERY_MAX_Z.ordinal()]) {
            problems.add(NumberField.SCENERY_MIN_Z.path() + ":reversed_range");
        }
        double fogStart = values[NumberField.FOG_START.ordinal()];
        if (finite[NumberField.FOG_START.ordinal()]) {
            if (finite[NumberField.FOG_END_MOVING.ordinal()]
                    && fogStart >= values[NumberField.FOG_END_MOVING.ordinal()]) {
                problems.add(NumberField.FOG_END_MOVING.path() + ":fog_before_start");
            }
            if (finite[NumberField.FOG_END_STATIONARY.ordinal()]
                    && fogStart >= values[NumberField.FOG_END_STATIONARY.ordinal()]) {
                problems.add(NumberField.FOG_END_STATIONARY.path() + ":fog_before_start");
            }
        }
        checkFlags(root, problems);
        checkSounds(root, problems);
        checkModes(root, problems);
        problems.addAll(MapSceneryConfig.validate(root));
        return problems;
    }

    private static double checkNumber(NbtCompound root, NumberField field, List<String> problems) {
        NbtElement element = leaf(root, field.group, field.leaf);
        if (element == null) {
            return defaultNumber(field);
        }
        Double parsed = numeric(element, field == NumberField.FOG_NIGHT_COLOR);
        if (parsed == null) {
            problems.add(field.path() + ":wrong_type");
            return Double.NaN;
        }
        if (!Double.isFinite(parsed)) {
            problems.add(field.path() + ":non_finite");
            return Double.NaN;
        }
        double value = parsed;
        if (field.integral && value != Math.rint(value)) {
            problems.add(field.path() + ":not_integral");
            return Double.NaN;
        }
        if (value < field.min || value > field.max) {
            problems.add(field.path() + (field.min == 0.0 && value < 0.0 ? ":negative" : ":out_of_bounds"));
            return Double.NaN;
        }
        if (field == NumberField.FOG_NIGHT_COLOR && element.getType() == NbtElement.STRING_TYPE
                && !isHexColor(((net.minecraft.nbt.NbtString) element).asString())) {
            problems.add(field.path() + ":invalid_color");
            return Double.NaN;
        }
        return value;
    }

    private static boolean isHexColor(String text) {
        return parseHexColor(text) != null;
    }

    private static void checkFlags(NbtCompound root, List<String> problems) {
        for (FlagField field : FlagField.values()) {
            NbtElement element = leaf(root, field.group, field.leaf);
            if (element != null && element.getType() != NbtElement.BYTE_TYPE) {
                problems.add(field.path() + ":wrong_type");
            }
        }
    }

    private static void checkSounds(NbtCompound root, List<String> problems) {
        for (SoundField field : SoundField.values()) {
            NbtElement element = leaf(root, field.group, field.leaf);
            if (element == null) {
                continue;
            }
            if (element.getType() != NbtElement.STRING_TYPE) {
                problems.add(field.path() + ":wrong_type");
                continue;
            }
            String value = ((net.minecraft.nbt.NbtString) element).asString();
            if (!value.isBlank() && Identifier.tryParse(value) == null) {
                problems.add(field.path() + ":invalid_identifier");
            }
        }
    }

    private static void checkModes(NbtCompound root, List<String> problems) {
        NbtCompound subtree = findGroup(root, KEY_CUSTOM_ENVIRONMENT);
        if (subtree == null) {
            return;
        }
        checkMode(problems, subtree, KEY_CUSTOM_ENVIRONMENT + "." + KEY_MOTION, "inherit", "static", "train");
        checkMode(problems, subtree, KEY_CUSTOM_ENVIRONMENT + "." + KEY_SNOW, "inherit", "off", "on");
    }

    private static void checkMode(List<String> problems, NbtCompound subtree, String path, String... allowed) {
        NbtElement element = subtree.get(path.substring(path.indexOf('.') + 1));
        if (element == null) {
            return;
        }
        if (element.getType() != NbtElement.STRING_TYPE) {
            problems.add(path + ":wrong_type");
            return;
        }
        String value = ((net.minecraft.nbt.NbtString) element).asString().toLowerCase(Locale.ROOT);
        for (String candidate : allowed) {
            if (candidate.equals(value)) {
                return;
            }
        }
        problems.add(path + ":invalid_mode");
    }

    /** The leaf path half of one validation problem, for field-level display. / 校验问题的叶子路径部分，供字段级展示。 */
    public static String problemField(String problem) {
        int separator = problem.lastIndexOf(':');
        return separator < 0 ? problem : problem.substring(0, separator);
    }

    /** The rule half of one validation problem. / 校验问题的规则部分。 */
    public static String problemRule(String problem) {
        int separator = problem.lastIndexOf(':');
        return separator < 0 ? problem : problem.substring(separator + 1);
    }
}
