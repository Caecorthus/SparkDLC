package dev.caecorthus.sparkdlc.mapedit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

/**
 * Typed access to the scenery-loop section of the map-edit configuration tree, stored inside the
 * module's own namespace as {@code MapConfiguration.sparkdlc_environment.scenery_loop}. A scene is a
 * loop of clips: each clip pins a source box of the map itself, and the client renderer arranges the
 * clips into a moving period around the configured center. The document shape:
 * <ul>
 * <li>{@code enabled} byte, {@code speed}/{@code offset}/{@code gap} doubles, {@code reverse} byte;</li>
 * <li>{@code center} compound of {@code x/y/z} doubles plus {@code yaw}/{@code pitch} floats — the world
 * reference point of the display window, absent while unconfigured;</li>
 * <li>{@code clips} list of compounds, each a stable {@code id}, a display {@code name} and an optional
 * {@code source} box of integral block coordinates — absent while the clip still waits for its
 * selection.</li>
 * </ul>
 * Like the rest of the environment model, reads are lenient (corrupt leaves read as absent, malformed
 * clips are skipped) while writes are strict and validation reports every problem as
 * {@code <leaf path>:<rule>}. The canonical write preserves unknown keys — of the loop compound and of
 * each clip by id — so a newer writer never erases data it does not understand. A missing or disabled
 * loop inherits the classic theme; it never means "no scenery".
 * 地图编辑配置树外景循环部分的类型化访问，存储于本模块命名空间
 * {@code MapConfiguration.sparkdlc_environment.scenery_loop}。场景是片段的循环：每个片段钉住地图自身的
 * 一个源盒，客户端渲染器把片段排布成绕配置中心运动的周期。与环境模型其余部分一致，读侧宽松（损坏
 * 叶子按缺失读取、畸形片段跳过），写侧严格，校验把每个问题报告为 {@code <叶子路径>:<规则>}。规范化
 * 写入保留未知键——循环compound与每个片段按下——新写入者绝不抹除自己不理解的数据。缺失或禁用的
 * 循环继承经典主题；它绝不意味着"没有外景"。
 */
public final class MapSceneryConfig {
    private MapSceneryConfig() {
    }

    /** The loop subtree inside {@code sparkdlc_environment}. / {@code sparkdlc_environment} 内的循环子树。 */
    public static final String KEY = "scenery_loop";

    // Budget constants, shared by validation and the network extraction. / 校验与网络提取共用的预算常数。
    public static final int MAX_CLIPS = 16;
    public static final long MAX_TOTAL_VOLUME = 4_194_304L;
    public static final int MAX_CLIP_ID_LENGTH = 64;
    public static final int MAX_CLIP_NAME_LENGTH = 64;
    private static final double SPEED_MAX = 128.0;
    private static final double GAP_MAX = 1024.0;
    private static final double OFFSET_ABS_MAX = 1_000_000.0;
    private static final double COORDINATE_ABS_MAX = 30_000_000.0;
    private static final double CENTER_Y_MIN = -2048.0;
    private static final double CENTER_Y_MAX = 4096.0;
    private static final long BOX_AXIS_MAX = 4096L;

    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_SPEED = "speed";
    private static final String KEY_OFFSET = "offset";
    private static final String KEY_GAP = "gap";
    private static final String KEY_REVERSE = "reverse";
    private static final String KEY_CENTER = "center";
    private static final String KEY_CLIPS = "clips";
    private static final String KEY_ID = "id";
    private static final String KEY_NAME = "name";
    private static final String KEY_SOURCE = "source";

    // ---------------------------------------------------------------------------------------------
    // Model records / 模型记录
    // ---------------------------------------------------------------------------------------------

    /** One loop clip: a stable id, a display name and the source box once the selection exists. / 一个循环片段：稳定 id、显示名与选区完成后的源盒。 */
    public record Clip(String id, String name, @Nullable Box source) {
        /** The length this clip occupies along the loop axis: the source box's X width. / 片段在循环轴上占据的长度：源盒的 X 宽度。 */
        public double length() {
            return source == null ? 0.0 : source.getLengthX();
        }
    }

    /** The whole scenery loop. {@code center} is null until the operator picks one; {@code speed} is
     * blocks per second, {@code offset} the phase shift along the motion axis, {@code gap} the spacing
     * inserted after every clip. / 整个外景循环。{@code center} 在操作者取点前为 null；{@code speed} 为
     * 每秒格数，{@code offset} 为沿运动轴的相位偏移，{@code gap} 为每个片段后插入的间距。 */
    public record Scene(boolean enabled, @Nullable MapEditConfig.OrientedPos center, double speed,
                        double offset, double gap, boolean reverse, List<Clip> clips) {
        public Scene {
            clips = List.copyOf(clips);
        }

        /** The loop's full period: every clip's length plus one gap after each. A scene without clips
         * has no period. / 循环的完整周期：每个片段的长度加其后各一个间距。没有片段的场景没有周期。 */
        public double period() {
            double total = 0.0;
            for (Clip clip : clips) {
                total += clip.length() + gap;
            }
            return total;
        }

        /** The empty default: disabled, no center, the classic theme keeps rendering. / 空默认值：禁用、无中心，经典主题继续渲染。 */
        public static Scene empty() {
            return new Scene(false, null, 8.0, 0.0, 0.0, false, List.of());
        }
    }

    /** The scalar numeric fields of the loop. / 循环的标量数值字段。 */
    public enum NumberField {
        SPEED(KEY_SPEED, 0.0, SPEED_MAX),
        OFFSET(KEY_OFFSET, -OFFSET_ABS_MAX, OFFSET_ABS_MAX),
        GAP(KEY_GAP, 0.0, GAP_MAX);

        private final String leaf;
        private final double min;
        private final double max;

        NumberField(String leaf, double min, double max) {
            this.leaf = leaf;
            this.min = min;
            this.max = max;
        }

        public String path() {
            return KEY + "." + leaf;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tree access / 树访问
    // ---------------------------------------------------------------------------------------------

    private static @Nullable NbtCompound findLoop(NbtCompound root) {
        NbtCompound configuration = root.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION);
        NbtElement environment = configuration.get(MapEditEnvironment.KEY_CUSTOM_ENVIRONMENT);
        if (!(environment instanceof NbtCompound custom)) {
            return null;
        }
        NbtElement loop = custom.get(KEY);
        return loop instanceof NbtCompound compound ? compound : null;
    }

    private static NbtCompound loop(NbtCompound root) {
        NbtCompound configuration = MapEditConfig.configuration(root);
        if (!configuration.contains(MapEditEnvironment.KEY_CUSTOM_ENVIRONMENT, NbtElement.COMPOUND_TYPE)) {
            configuration.put(MapEditEnvironment.KEY_CUSTOM_ENVIRONMENT, new NbtCompound());
        }
        NbtCompound environment = configuration.getCompound(MapEditEnvironment.KEY_CUSTOM_ENVIRONMENT);
        if (!environment.contains(KEY, NbtElement.COMPOUND_TYPE)) {
            environment.put(KEY, new NbtCompound());
        }
        return environment.getCompound(KEY);
    }

    /** Removes the loop subtree when empty, and the custom environment when nothing remains in it. / 循环子树为空时移除它，自定义环境也随之清空时一并移除。 */
    private static void prune(NbtCompound root) {
        NbtCompound configuration = MapEditConfig.configuration(root);
        NbtElement environment = configuration.get(MapEditEnvironment.KEY_CUSTOM_ENVIRONMENT);
        if (!(environment instanceof NbtCompound custom)) {
            return;
        }
        NbtElement loop = custom.get(KEY);
        if (loop instanceof NbtCompound compound && compound.getKeys().isEmpty()) {
            custom.remove(KEY);
        }
        if (custom.getKeys().isEmpty()) {
            configuration.remove(MapEditEnvironment.KEY_CUSTOM_ENVIRONMENT);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Read / 读取
    // ---------------------------------------------------------------------------------------------

    /**
     * The effective scene of the document: the stored values where present and well-formed, defaults
     * everywhere else. Malformed clips are skipped rather than guessed at; a missing or disabled loop
     * means the classic inheritance. / 文档的有效场景：存在且形状良好处取存储值，其余取默认。畸形片段
     * 跳过而非猜测；缺失或禁用的循环意味着经典继承。
     */
    public static Scene read(NbtCompound root) {
        NbtCompound loop = findLoop(root);
        if (loop == null) {
            return Scene.empty();
        }
        boolean enabled = loop.contains(KEY_ENABLED, NbtElement.BYTE_TYPE) && loop.getBoolean(KEY_ENABLED);
        double speed = numberOr(loop, KEY_SPEED, 8.0);
        double offset = numberOr(loop, KEY_OFFSET, 0.0);
        double gap = numberOr(loop, KEY_GAP, 0.0);
        boolean reverse = loop.contains(KEY_REVERSE, NbtElement.BYTE_TYPE) && loop.getBoolean(KEY_REVERSE);
        MapEditConfig.OrientedPos center = readCenter(loop);
        List<Clip> clips = new ArrayList<>();
        if (loop.contains(KEY_CLIPS, NbtElement.LIST_TYPE)) {
            for (int i = 0; i < loop.getList(KEY_CLIPS, NbtElement.COMPOUND_TYPE).size(); i++) {
                Clip clip = readClip(loop.getList(KEY_CLIPS, NbtElement.COMPOUND_TYPE).getCompound(i));
                if (clip != null) {
                    clips.add(clip);
                }
            }
        }
        return new Scene(enabled, center, speed, offset, gap, reverse, clips);
    }

    private static double numberOr(NbtCompound loop, String key, double fallback) {
        NbtElement element = loop.get(key);
        if (element instanceof net.minecraft.nbt.AbstractNbtNumber number) {
            double value = number.doubleValue();
            if (Double.isFinite(value)) {
                return value;
            }
        }
        return fallback;
    }

    private static @Nullable MapEditConfig.OrientedPos readCenter(NbtCompound loop) {
        NbtElement element = loop.get(KEY_CENTER);
        if (!(element instanceof NbtCompound center)) {
            return null;
        }
        if (!center.contains("x", NbtElement.DOUBLE_TYPE) || !center.contains("y", NbtElement.DOUBLE_TYPE)
                || !center.contains("z", NbtElement.DOUBLE_TYPE)) {
            return null;
        }
        double x = center.getDouble("x");
        double y = center.getDouble("y");
        double z = center.getDouble("z");
        float yaw = center.contains("yaw", NbtElement.FLOAT_TYPE) ? center.getFloat("yaw") : 0.0f;
        float pitch = center.contains("pitch", NbtElement.FLOAT_TYPE) ? center.getFloat("pitch") : 0.0f;
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            return null;
        }
        return new MapEditConfig.OrientedPos(x, y, z, yaw, pitch);
    }

    private static @Nullable Clip readClip(NbtCompound tag) {
        String id = tag.contains(KEY_ID, NbtElement.STRING_TYPE) ? tag.getString(KEY_ID) : null;
        if (id == null || id.isBlank()) {
            return null;
        }
        String name = tag.contains(KEY_NAME, NbtElement.STRING_TYPE) ? tag.getString(KEY_NAME) : "";
        return new Clip(id, name, readBox(tag.get(KEY_SOURCE)));
    }

    private static @Nullable Box readBox(@Nullable NbtElement element) {
        if (!(element instanceof NbtCompound box)) {
            return null;
        }
        String[] keys = {"min_x", "min_y", "min_z", "max_x", "max_y", "max_z"};
        double[] values = new double[6];
        for (int i = 0; i < keys.length; i++) {
            if (!(box.get(keys[i]) instanceof net.minecraft.nbt.AbstractNbtNumber number)) {
                return null;
            }
            values[i] = number.doubleValue();
            if (!Double.isFinite(values[i])) {
                return null;
            }
        }
        return new Box(values[0], values[1], values[2], values[3], values[4], values[5]);
    }

    // ---------------------------------------------------------------------------------------------
    // Write / 写入
    // ---------------------------------------------------------------------------------------------

    /**
     * Replaces the loop with the canonical form of {@code scene}. Unknown keys of the existing loop
     * compound survive, and unknown keys of each clip survive by id — the write only owns the keys it
     * writes. / 以 {@code scene} 的规范形态替换循环。既有循环compound的未知键存活，每个片段的未知键
     * 按 id 存活——写入只拥有它写出的键。
     */
    public static void write(NbtCompound root, Scene scene) {
        // Validate before mutating anything: a refused box must leave the document untouched, never
        // half-written. / 先校验再变更：被拒绝的盒必须让文档保持原样，绝不写一半。
        for (Clip clip : scene.clips()) {
            if (clip.source() != null) {
                checkBoxWriteable(clip.source());
            }
        }
        NbtCompound loop = loop(root);
        NbtCompound existing = loop.copy();
        loop.getKeys().clear();
        for (String key : existing.getKeys()) {
            if (!isCanonicalLoopKey(key)) {
                loop.put(key, existing.get(key).copy());
            }
        }
        loop.putBoolean(KEY_ENABLED, scene.enabled());
        loop.putDouble(KEY_SPEED, scene.speed());
        loop.putDouble(KEY_OFFSET, scene.offset());
        loop.putDouble(KEY_GAP, scene.gap());
        loop.putBoolean(KEY_REVERSE, scene.reverse());
        if (scene.center() != null) {
            NbtCompound center = new NbtCompound();
            center.putDouble("x", scene.center().x());
            center.putDouble("y", scene.center().y());
            center.putDouble("z", scene.center().z());
            center.putFloat("yaw", scene.center().yaw());
            center.putFloat("pitch", scene.center().pitch());
            loop.put(KEY_CENTER, center);
        }
        Map<String, NbtCompound> existingClips = clipsById(existing);
        NbtList clips = new NbtList();
        for (Clip clip : scene.clips()) {
            clips.add(writeClip(clip, existingClips.get(clip.id())));
        }
        loop.put(KEY_CLIPS, clips);
    }

    private static boolean isCanonicalLoopKey(String key) {
        return switch (key) {
            case KEY_ENABLED, KEY_SPEED, KEY_OFFSET, KEY_GAP, KEY_REVERSE, KEY_CENTER, KEY_CLIPS -> true;
            default -> false;
        };
    }

    private static Map<String, NbtCompound> clipsById(NbtCompound loop) {
        Map<String, NbtCompound> byId = new LinkedHashMap<>();
        if (!loop.contains(KEY_CLIPS, NbtElement.LIST_TYPE)) {
            return byId;
        }
        NbtList list = loop.getList(KEY_CLIPS, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound clip = list.getCompound(i);
            if (clip.contains(KEY_ID, NbtElement.STRING_TYPE)) {
                byId.putIfAbsent(clip.getString(KEY_ID), clip);
            }
        }
        return byId;
    }

    private static NbtCompound writeClip(Clip clip, @Nullable NbtCompound existing) {
        NbtCompound tag = new NbtCompound();
        if (existing != null) {
            for (String key : existing.getKeys()) {
                if (!key.equals(KEY_ID) && !key.equals(KEY_NAME) && !key.equals(KEY_SOURCE)) {
                    tag.put(key, existing.get(key).copy());
                }
            }
        }
        tag.putString(KEY_ID, clip.id());
        tag.putString(KEY_NAME, clip.name());
        if (clip.source() != null) {
            tag.put(KEY_SOURCE, writeBox(clip.source()));
        }
        return tag;
    }

    /**
     * Source boxes persist integral block coordinates: the extraction reads sections, never fractions.
     * The typed write refuses anything it cannot represent — a non-finite or non-integral corner or a
     * corner outside the horizontal world bounds — instead of silently normalizing it, so an invalid
     * selection never turns into a different box than the editor drew. / 源盒以整块坐标持久化：提取按
     * section 读取，绝无小数。类型化写入拒绝一切无法表示的输入——非有限、非整数的角或超出水平世界
     * 边界的角——绝不静默规范化，因此无效选区永不变成与编辑者所画不同的盒。
     */
    private static NbtCompound writeBox(Box box) {
        checkBoxWriteable(box);
        NbtCompound tag = new NbtCompound();
        tag.putInt("min_x", (int) box.minX);
        tag.putInt("min_y", (int) box.minY);
        tag.putInt("min_z", (int) box.minZ);
        tag.putInt("max_x", (int) box.maxX);
        tag.putInt("max_y", (int) box.maxY);
        tag.putInt("max_z", (int) box.maxZ);
        return tag;
    }

    private static void checkBoxWriteable(Box box) {
        double[] corners = {box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ};
        for (double corner : corners) {
            if (!Double.isFinite(corner)) {
                throw new IllegalArgumentException("clip source corner must be finite, got " + corner);
            }
            if (corner != Math.rint(corner) || corner < Integer.MIN_VALUE || corner > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("clip source corner must be an integral block coordinate, got " + corner);
            }
        }
        if (Math.abs(box.minX) > COORDINATE_ABS_MAX || Math.abs(box.maxX) > COORDINATE_ABS_MAX
                || Math.abs(box.minZ) > COORDINATE_ABS_MAX || Math.abs(box.maxZ) > COORDINATE_ABS_MAX) {
            throw new IllegalArgumentException("clip source corner outside the world bounds");
        }
        if (box.maxX <= box.minX || box.maxY <= box.minY || box.maxZ <= box.minZ) {
            throw new IllegalArgumentException("clip source box must not be inverted or degenerate");
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Scalar and structural edits / 标量与结构编辑
    // ---------------------------------------------------------------------------------------------

    public static double getNumber(NbtCompound root, NumberField field) {
        NbtCompound loop = findLoop(root);
        if (loop == null) {
            return field == NumberField.SPEED ? 8.0 : 0.0;
        }
        return numberOr(loop, field.leaf, field == NumberField.SPEED ? 8.0 : 0.0);
    }

    /**
     * Writes one scalar leaf. The value must be finite and inside the field's bounds; ordering against
     * other fields is validation's job, exactly like the environment numbers. / 写入一个标量叶子。值
     * 必须有限且位于字段边界内；与其他字段的顺序关系是校验的职责，与环境数值完全一致。
     */
    public static void setNumber(NbtCompound root, NumberField field, double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(field.path() + " must be finite, got " + value);
        }
        if (value < field.min || value > field.max) {
            throw new IllegalArgumentException(field.path() + " out of bounds [" + field.min + ", " + field.max + "]: " + value);
        }
        loop(root).putDouble(field.leaf, value);
    }

    public static void setEnabled(NbtCompound root, boolean enabled) {
        loop(root).putBoolean(KEY_ENABLED, enabled);
    }

    public static void setReverse(NbtCompound root, boolean reverse) {
        loop(root).putBoolean(KEY_REVERSE, reverse);
    }

    /** Writes or clears the display center; null removes the leaf so the scene reads unconfigured again. / 写入或清除播放中心；null 移除叶子使场景重新读作未配置。 */
    public static void setCenter(NbtCompound root, @Nullable MapEditConfig.OrientedPos center) {
        NbtCompound loop = loop(root);
        if (center == null) {
            loop.remove(KEY_CENTER);
            return;
        }
        if (!Double.isFinite(center.x()) || !Double.isFinite(center.y()) || !Double.isFinite(center.z())
                || !Float.isFinite(center.yaw()) || !Float.isFinite(center.pitch())) {
            throw new IllegalArgumentException(KEY + "." + KEY_CENTER + " must be finite");
        }
        NbtCompound tag = new NbtCompound();
        tag.putDouble("x", center.x());
        tag.putDouble("y", center.y());
        tag.putDouble("z", center.z());
        tag.putFloat("yaw", center.yaw());
        tag.putFloat("pitch", center.pitch());
        loop.put(KEY_CENTER, tag);
    }

    /**
     * Appends a new clip with a freshly generated stable id and no source yet — the selection happens
     * afterwards. Returns the id. / 追加一个带新生成稳定 id、尚无源盒的片段——框选在其后发生。返回 id。
     */
    public static String addClip(NbtCompound root, String name) {
        Scene scene = read(root);
        java.util.Set<String> existing = new java.util.HashSet<>();
        for (Clip clip : scene.clips()) {
            existing.add(clip.id());
        }
        String id;
        do {
            id = "clip-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        } while (existing.contains(id));
        List<Clip> clips = new ArrayList<>(scene.clips());
        clips.add(new Clip(id, name == null ? "" : name, null));
        write(root, new Scene(scene.enabled(), scene.center(), scene.speed(), scene.offset(), scene.gap(),
                scene.reverse(), clips));
        return id;
    }

    /** Replaces the clip of the same id, preserving the unknown keys the stored entry carries. Returns false when no such clip exists. / 按 id 替换片段，保留存储项携带的未知键。无此片段时返回 false。 */
    public static boolean updateClip(NbtCompound root, Clip replacement) {
        Scene scene = read(root);
        List<Clip> clips = new ArrayList<>(scene.clips());
        for (int i = 0; i < clips.size(); i++) {
            if (clips.get(i).id().equals(replacement.id())) {
                clips.set(i, replacement);
                write(root, new Scene(scene.enabled(), scene.center(), scene.speed(), scene.offset(),
                        scene.gap(), scene.reverse(), clips));
                return true;
            }
        }
        return false;
    }

    /** Removes the clip of the id. Returns false when no such clip exists. / 移除该 id 的片段。无此片段时返回 false。 */
    public static boolean removeClip(NbtCompound root, String id) {
        Scene scene = read(root);
        List<Clip> clips = new ArrayList<>(scene.clips());
        boolean removed = clips.removeIf(clip -> clip.id().equals(id));
        if (removed) {
            write(root, new Scene(scene.enabled(), scene.center(), scene.speed(), scene.offset(),
                    scene.gap(), scene.reverse(), clips));
        }
        return removed;
    }

    /**
     * Moves the clip of the id by {@code delta} positions inside the order, clamped to the list bounds.
     * Returns false when no such clip exists. / 把该 id 的片段在顺序中移动 {@code delta} 位，钳制在
     * 列表边界内。无此片段时返回 false。
     */
    public static boolean moveClip(NbtCompound root, String id, int delta) {
        Scene scene = read(root);
        List<Clip> clips = new ArrayList<>(scene.clips());
        int from = -1;
        for (int i = 0; i < clips.size(); i++) {
            if (clips.get(i).id().equals(id)) {
                from = i;
                break;
            }
        }
        if (from < 0) {
            return false;
        }
        Clip clip = clips.remove(from);
        int to = Math.max(0, Math.min(clips.size(), from + delta));
        clips.add(to, clip);
        write(root, new Scene(scene.enabled(), scene.center(), scene.speed(), scene.offset(),
                scene.gap(), scene.reverse(), clips));
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Snapshot for the wire / 网络快照
    // ---------------------------------------------------------------------------------------------

    /**
     * The bounded loop snapshot: only the canonical loop keys, in their stored types, or an absent leaf
     * when the loop does not exist. Unknown keys never travel. The result is a detached copy. / 有界
     * 循环快照：只有规范化循环键、保持存储类型，循环不存在时叶子缺失。未知键绝不随行。结果是分离副本。
     */
    public static @Nullable NbtCompound snapshot(NbtCompound root) {
        NbtCompound loop = findLoop(root);
        if (loop == null) {
            return null;
        }
        NbtCompound out = new NbtCompound();
        for (String key : new String[]{KEY_ENABLED, KEY_SPEED, KEY_OFFSET, KEY_GAP, KEY_REVERSE}) {
            NbtElement element = loop.get(key);
            if (element != null) {
                out.put(key, element.copy());
            }
        }
        if (loop.get(KEY_CENTER) instanceof NbtCompound center) {
            NbtCompound canonical = new NbtCompound();
            for (String key : new String[]{"x", "y", "z", "yaw", "pitch"}) {
                NbtElement element = center.get(key);
                if (element != null) {
                    canonical.put(key, element.copy());
                }
            }
            out.put(KEY_CENTER, canonical);
        }
        // Clips are canonicalized entry by entry: the wire shape owns exactly id, name and source,
        // so unknown keys of the stored entries never travel to a client. / 片段逐项规范化：线上
        // 形状恰好只拥有 id、name 与 source，存储项的未知键绝不流向客户端。
        if (loop.contains(KEY_CLIPS, NbtElement.LIST_TYPE)) {
            NbtList source = loop.getList(KEY_CLIPS, NbtElement.COMPOUND_TYPE);
            NbtList clips = new NbtList();
            for (int i = 0; i < source.size(); i++) {
                NbtCompound entry = source.getCompound(i);
                NbtCompound canonical = new NbtCompound();
                for (String key : new String[]{KEY_ID, KEY_NAME, KEY_SOURCE}) {
                    NbtElement element = entry.get(key);
                    if (element != null) {
                        canonical.put(key, element.copy());
                    }
                }
                clips.add(canonical);
            }
            out.put(KEY_CLIPS, clips);
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Validation / 校验
    // ---------------------------------------------------------------------------------------------

    /**
     * Every concrete loop problem of the tree, one string per problem in the form
     * {@code scenery_loop.<leaf>:<rule>}. Structural problems (budgets, degenerate boxes, duplicates)
     * are reported whether the loop is enabled or not; the active-scene requirements — a center, and a
     * source on every clip — apply only while the loop is enabled, because a disabled scene inherits
     * the classic theme and asks for nothing. / 树的全部具体循环问题，每问题一个
     * {@code scenery_loop.<叶子>:<规则>} 字符串。结构问题（预算、退化盒、重复）无论循环是否启用都报告；
     * 激活场景要求——中心与每个片段的源盒——仅在启用时适用，因为禁用的场景继承经典主题、一无所求。
     */
    public static List<String> validate(NbtCompound root) {
        List<String> problems = new ArrayList<>();
        NbtCompound loop = findLoop(root);
        if (loop == null) {
            return problems;
        }
        boolean enabled = loop.contains(KEY_ENABLED, NbtElement.BYTE_TYPE) && loop.getBoolean(KEY_ENABLED);
        checkScalars(loop, problems);
        checkCenter(loop, enabled, problems);
        checkClips(loop, enabled, problems);
        return problems;
    }

    private static void checkScalars(NbtCompound loop, List<String> problems) {
        for (NumberField field : NumberField.values()) {
            NbtElement element = loop.get(field.leaf);
            if (element == null) {
                continue;
            }
            if (!(element instanceof net.minecraft.nbt.AbstractNbtNumber number)) {
                problems.add(field.path() + ":wrong_type");
                continue;
            }
            double value = number.doubleValue();
            if (!Double.isFinite(value)) {
                problems.add(field.path() + ":non_finite");
                continue;
            }
            if (value < field.min || value > field.max) {
                problems.add(field.path() + (field.min == 0.0 && value < 0.0 ? ":negative" : ":out_of_bounds"));
            }
        }
        for (String flag : new String[]{KEY_ENABLED, KEY_REVERSE}) {
            NbtElement element = loop.get(flag);
            if (element != null && element.getType() != NbtElement.BYTE_TYPE) {
                problems.add(KEY + "." + flag + ":wrong_type");
            }
        }
    }

    private static void checkCenter(NbtCompound loop, boolean enabled, List<String> problems) {
        String path = KEY + "." + KEY_CENTER;
        NbtElement element = loop.get(KEY_CENTER);
        if (element == null) {
            if (enabled) {
                problems.add(path + ":missing_center");
            }
            return;
        }
        if (!(element instanceof NbtCompound center)) {
            problems.add(path + ":wrong_type");
            return;
        }
        if (!center.contains("x", NbtElement.DOUBLE_TYPE) || !center.contains("y", NbtElement.DOUBLE_TYPE)
                || !center.contains("z", NbtElement.DOUBLE_TYPE)) {
            problems.add(path + ":incomplete");
            return;
        }
        double x = center.getDouble("x");
        double y = center.getDouble("y");
        double z = center.getDouble("z");
        float yaw = center.contains("yaw", NbtElement.FLOAT_TYPE) ? center.getFloat("yaw") : 0.0f;
        float pitch = center.contains("pitch", NbtElement.FLOAT_TYPE) ? center.getFloat("pitch") : 0.0f;
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(yaw)) {
            problems.add(path + ":non_finite");
            return;
        }
        if (pitch != 0.0f) {
            problems.add(path + ":pitch_not_zero");
        }
        if (Math.abs(x) > COORDINATE_ABS_MAX || Math.abs(z) > COORDINATE_ABS_MAX
                || y < CENTER_Y_MIN || y > CENTER_Y_MAX) {
            problems.add(path + ":out_of_world");
        }
    }

    private static void checkClips(NbtCompound loop, boolean enabled, List<String> problems) {
        NbtElement element = loop.get(KEY_CLIPS);
        if (element == null) {
            if (enabled) {
                problems.add(KEY + "." + KEY_CLIPS + ":missing_clips");
            }
            return;
        }
        if (element.getType() != NbtElement.LIST_TYPE) {
            problems.add(KEY + "." + KEY_CLIPS + ":wrong_type");
            return;
        }
        NbtList list = loop.getList(KEY_CLIPS, NbtElement.COMPOUND_TYPE);
        if (list.size() > MAX_CLIPS) {
            problems.add(KEY + "." + KEY_CLIPS + ":too_many");
        }
        if (enabled && list.isEmpty()) {
            problems.add(KEY + "." + KEY_CLIPS + ":missing_clips");
        }
        long totalVolume = 0;
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            totalVolume += checkClip(list.getCompound(i), enabled, ids, problems);
        }
        if (totalVolume > MAX_TOTAL_VOLUME) {
            problems.add(KEY + "." + KEY_CLIPS + ":volume_budget");
        }
    }

    private static long checkClip(NbtCompound clip, boolean enabled, java.util.Set<String> ids, List<String> problems) {
        String id = clip.contains(KEY_ID, NbtElement.STRING_TYPE) ? clip.getString(KEY_ID) : "";
        String path = KEY + "." + KEY_CLIPS + "." + (id.isBlank() ? "?" : id);
        if (id.isBlank() || id.length() > MAX_CLIP_ID_LENGTH) {
            problems.add(path + ":invalid_id");
        } else if (!ids.add(id)) {
            problems.add(path + ":duplicate_id");
        }
        if (clip.contains(KEY_NAME, NbtElement.STRING_TYPE)
                && clip.getString(KEY_NAME).length() > MAX_CLIP_NAME_LENGTH) {
            problems.add(path + ":name_too_long");
        }
        NbtElement sourceElement = clip.get(KEY_SOURCE);
        if (sourceElement == null) {
            if (enabled) {
                problems.add(path + ":missing_source");
            }
            return 0;
        }
        Box source = readBox(sourceElement);
        if (source == null) {
            problems.add(path + ".source:wrong_type");
            return 0;
        }
        boolean integral = source.minX == Math.rint(source.minX) && source.minY == Math.rint(source.minY)
                && source.minZ == Math.rint(source.minZ) && source.maxX == Math.rint(source.maxX)
                && source.maxY == Math.rint(source.maxY) && source.maxZ == Math.rint(source.maxZ);
        if (!integral) {
            problems.add(path + ".source:not_integral");
        }
        if (source.getLengthX() <= 0 || source.getLengthY() <= 0 || source.getLengthZ() <= 0) {
            problems.add(path + ".source:degenerate");
            return 0;
        }
        if (Math.abs(source.minX) > COORDINATE_ABS_MAX || Math.abs(source.maxX) > COORDINATE_ABS_MAX
                || Math.abs(source.minZ) > COORDINATE_ABS_MAX || Math.abs(source.maxZ) > COORDINATE_ABS_MAX) {
            problems.add(path + ".source:out_of_world");
        }
        if (source.getLengthX() > BOX_AXIS_MAX || source.getLengthY() > BOX_AXIS_MAX
                || source.getLengthZ() > BOX_AXIS_MAX) {
            problems.add(path + ".source:axis_budget");
        }
        long volume = (long) source.getLengthX() * (long) source.getLengthY() * (long) source.getLengthZ();
        return volume;
    }

    // ---------------------------------------------------------------------------------------------
    // Field-level three-way merge / 字段级三路合并
    // ---------------------------------------------------------------------------------------------

    /**
     * Merges the loop of {@code mine} into a copy of {@code remote}: scalar fields per leaf, clips per
     * stable id — additions survive on both sides, local removals win, content follows the side that
     * changed it, and a deliberate local reorder of the shared clips wins over the server's order while
     * an untouched order follows it. None of the three inputs is modified or aliased. / 把 {@code mine}
     * 的循环合并进 {@code remote} 的副本：标量字段逐叶子，片段按稳定 id——双方的添加都存活，本地删除
     * 胜出，内容跟随改动的一侧，对共享片段的有意本地排序胜过服务端顺序，而未动的顺序跟随服务端。
     * 三个输入都既不被修改也不被别名。
     */
    public static NbtCompound mergeFields(NbtCompound base, NbtCompound remote, NbtCompound mine) {
        NbtCompound merged = remote.copy();
        NbtCompound baseLoop = findLoop(base);
        NbtCompound mineLoop = findLoop(mine);
        mergeScalar(merged, baseLoop, mineLoop, KEY_ENABLED);
        mergeScalar(merged, baseLoop, mineLoop, KEY_REVERSE);
        for (NumberField field : NumberField.values()) {
            mergeScalar(merged, baseLoop, mineLoop, field.leaf);
        }
        mergeScalar(merged, baseLoop, mineLoop, KEY_CENTER);
        mergeClips(merged, baseLoop, mineLoop, findLoop(remote));
        prune(merged);
        return merged;
    }

    private static @Nullable NbtElement leafOf(@Nullable NbtCompound loop, String key) {
        return loop == null ? null : loop.get(key);
    }

    private static void mergeScalar(NbtCompound merged, @Nullable NbtCompound baseLoop,
                                    @Nullable NbtCompound mineLoop, String key) {
        NbtElement baseLeaf = leafOf(baseLoop, key);
        NbtElement mineLeaf = leafOf(mineLoop, key);
        if (Objects.equals(baseLeaf, mineLeaf)) {
            return; // untouched locally: the server's copy already carries the server value
        }
        NbtCompound target = loop(merged);
        if (mineLeaf == null) {
            target.remove(key);
        } else {
            target.put(key, mineLeaf.copy());
        }
    }

    private static void mergeClips(NbtCompound merged, @Nullable NbtCompound baseLoop,
                                   @Nullable NbtCompound mineLoop, @Nullable NbtCompound remoteLoop) {
        Map<String, NbtCompound> baseClips = baseLoop == null ? Map.of() : clipsById(baseLoop);
        Map<String, NbtCompound> mineClips = mineLoop == null ? Map.of() : clipsById(mineLoop);
        Map<String, NbtCompound> remoteClips = remoteLoop == null ? Map.of() : clipsById(remoteLoop);

        // Content per id: the side that changed relative to base wins; additions exist on their side only.
        Map<String, NbtCompound> content = new LinkedHashMap<>();
        java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        ids.addAll(baseClips.keySet());
        ids.addAll(remoteClips.keySet());
        ids.addAll(mineClips.keySet());
        for (String id : ids) {
            NbtCompound baseClip = baseClips.get(id);
            NbtCompound mineClip = mineClips.get(id);
            NbtCompound remoteClip = remoteClips.get(id);
            if (baseClip == null) {
                NbtCompound added = mineClip != null ? mineClip : remoteClip;
                if (added != null) {
                    content.put(id, added.copy());
                }
                continue;
            }
            if (mineClip == null && remoteClip == null) {
                continue; // both sides deleted it
            }
            if (mineClip == null) {
                if (remoteClip != null && Objects.equals(baseClip, remoteClip)) {
                    continue; // local deletion wins over an untouched server copy
                }
                // The server changed it and the local side deleted it: the deletion is the user's
                // explicit intent on their own working copy, so it wins the same way field resets do.
                continue;
            }
            if (!Objects.equals(baseClip, mineClip) || remoteClip == null) {
                content.put(id, mineClip.copy());
            } else {
                content.put(id, remoteClip.copy());
            }
        }

        // Order: a deliberate local reorder of the shared clips wins; otherwise the server's order leads.
        List<String> order = new ArrayList<>();
        List<String> remoteOrder = orderOf(remoteLoop);
        List<String> mineOrder = orderOf(mineLoop);
        List<String> baseOrder = orderOf(baseLoop);
        boolean locallyReordered = locallyReordered(baseOrder, mineOrder);
        if (locallyReordered) {
            order.addAll(mineOrder);
            for (String id : remoteOrder) {
                if (!order.contains(id)) {
                    order.add(id);
                }
            }
        } else {
            order.addAll(remoteOrder);
            for (String id : mineOrder) {
                if (!order.contains(id)) {
                    order.add(id);
                }
            }
        }
        for (String id : content.keySet()) {
            if (!order.contains(id)) {
                order.add(id);
            }
        }

        NbtList clips = new NbtList();
        java.util.Set<String> written = new java.util.HashSet<>();
        for (String id : order) {
            NbtCompound clip = content.get(id);
            if (clip != null && written.add(id)) {
                clips.add(clip);
            }
        }
        if (clips.isEmpty()) {
            // An empty clip list and an absent one are the same scene; the canonical form is absence,
            // and the subtree must not materialize in a document that never had a loop. / 空片段列表
            // 与缺失的列表是同一场景；规范形态是缺失，且子树绝不在从未有过循环的文档中实体化。
            NbtCompound existing = findLoop(merged);
            if (existing != null) {
                existing.remove(KEY_CLIPS);
            }
            return;
        }
        loop(merged).put(KEY_CLIPS, clips);
    }

    private static List<String> orderOf(@Nullable NbtCompound loop) {
        if (loop == null || !loop.contains(KEY_CLIPS, NbtElement.LIST_TYPE)) {
            return List.of();
        }
        List<String> order = new ArrayList<>();
        NbtList list = loop.getList(KEY_CLIPS, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound clip = list.getCompound(i);
            if (clip.contains(KEY_ID, NbtElement.STRING_TYPE)) {
                order.add(clip.getString(KEY_ID));
            }
        }
        return order;
    }

    /** True when the local side deliberately reordered clips it shares with the base: comparing only the
     * intersection, so concurrent additions on either side never masquerade as a reorder. / 本地对与
     * 基准共享的片段做了有意排序时为真：只比较交集，因此任一侧的并发添加绝不伪装成排序改动。 */
    private static boolean locallyReordered(List<String> baseOrder, List<String> mineOrder) {
        List<String> sharedInBase = new ArrayList<>();
        for (String id : baseOrder) {
            if (mineOrder.contains(id)) {
                sharedInBase.add(id);
            }
        }
        List<String> sharedInMine = new ArrayList<>();
        for (String id : mineOrder) {
            if (baseOrder.contains(id)) {
                sharedInMine.add(id);
            }
        }
        return !sharedInBase.equals(sharedInMine);
    }

    /** The leaf path half of one validation problem. / 校验问题的叶子路径部分。 */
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
