package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.mapedit.net.MapEnvironmentS2CPayload;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.WatheConfig;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.TrainWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.index.WatheParticles;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Client boundary of the map environment: the per-world snapshot cache, the editor preview state with
 * its own independent clock, and the glue the thin rendering mixins read. Nothing here ever touches
 * the real train component, the player or the game state — the preview is presentation only.
 *
 * <p>Cache rules: snapshots are keyed by the physical world id and a stale revision never replaces a
 * newer one; a packet that arrives before the world switch simply waits in the cache and applies when
 * the player enters. Leaving a world drops its entry (a recycled world instance restarts its revision
 * counter, so a leftover entry would reject every fresh packet), and a disconnect or a new session
 * drops everything.</p>
 *
 * <p>Preview rules: the toggle only has an effect while the player stands in the editing copy the
 * snapshot belongs to ({@code editor} packets); switching worlds, switching the tool off or closing
 * the session clears it through {@link #clearPreview()}. Pausing playback freezes the clock but keeps
 * the preview scene; the clock advances {@link #previewSpeed()} per tick, 1.0 being the natural train
 * scroll rate once the speed override of 130 is applied by the resolver.</p>
 * 地图环境的客户端边界：按世界的快照缓存、带独立时钟的编辑预览状态，以及薄渲染 mixin 读取的黏合。
 * 这里绝不触碰真实的列车组件、玩家或游戏状态——预览仅用于呈现。
 */
public final class MapEnvironmentClient {
    /** Highest accepted preview speed multiplier; 1.0 is the natural scroll of a running train. / 预览速度倍率上限；1.0 是行进列车的自然滚动。 */
    public static final double MAX_PREVIEW_SPEED = 4.0;
    /** The reference train speed the resolver hands out for a forced TRAIN scene. / 解析器为强制 TRAIN 场景给出的参考列车速度。 */
    private static final double SNOW_DENSITY_BOUND = 4.0;
    private static final double WIND_BOUND = 16.0;
    /** Wathe kills a snowflake whose horizontal speed reaches exactly 0 ("hit a wall"). / Wathe 会把水平速度恰好为 0 的雪花当作「撞墙」杀死。 */
    private static final double MIN_DRIFT = 1.0E-3;
    /** The legacy spawn speed of the train drift, blocks per tick. / 旧生成中列车漂移的速度，格/tick。 */
    private static final double TRAIN_DRIFT = 2.0;
    private static final double SPAWN_BEHIND = 20.0;
    private static final double SPAWN_SPREAD = 10.0;

    /** One cached snapshot; a null {@code configuration} is the tombstone of a cleared world, kept so a stale packet can never resurrect it. / 一条缓存快照；{@code configuration} 为 null 是已清除世界的墓碑，保留它使过期包绝不能复活该世界。 */
    private record Entry(long revision, @Nullable NbtCompound configuration, boolean editor) {
    }

    /** Bounded so a long session of world hopping cannot grow memory without end; eviction of a very old
     * tombstone is acceptable because the worlds behind it are long gone. / 有界缓存，长时间跳世界的会话不会
     * 无限增长内存；驱逐非常旧的墓碑是可接受的，因为它背后的世界早已不存在。 */
    private static final int MAX_ENTRIES = 16;

    private static final Map<Identifier, Entry> entries = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Identifier, Entry> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    private static boolean previewEnabled;
    private static boolean previewPlaying = true;
    private static double previewSpeed = 1.0;

    private static boolean clockEngaged;
    private static double clockNow;
    private static double clockNext;

    private static @Nullable Identifier currentWorld;
    private static boolean dirty = true;
    private static @Nullable MapEnvironmentProfile profile;

    // Resolution by-products the thin mixins consume; only meaningful while profile != null. / 薄 mixin 消费的解析副产品；仅在 profile 非空时有意义。
    private static @Nullable Vec3d nightFogColor;
    private static double snowDensity = 1.0;
    private static double windX;
    private static double windY;
    private static double windZ;
    private static String insideSound = "";
    private static String outsideSound = "";

    private MapEnvironmentClient() {
    }

    // ---------------------------------------------------------------------------------------------
    // Registration / 注册
    // ---------------------------------------------------------------------------------------------

    public static void register() {
        // The JOIN snapshot may beat the version handshake: cache it unconditionally (bounded) and gate
        // the presentation on confirmation in resolve() instead, or the world's first environment state
        // would be lost with no resend. / JOIN 快照可能先于版本握手到达：无条件（有界）缓存它，把呈现的
        // 确认闸门放在 resolve() 里，否则该世界的首个环境状态会丢失且没有重发。
        ClientPlayNetworking.registerGlobalReceiver(MapEnvironmentS2CPayload.ID, (packet, context) ->
                context.client().execute(() ->
                        accept(packet.worldId(), packet.revision(), packet.configuration(), packet.editor(), packet.empty())));
        ClientTickEvents.END_CLIENT_TICK.register(MapEnvironmentClient::tick);
        MapSceneryClient.register();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clearConnectionState());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                client.execute(MapEnvironmentClient::clearConnectionState));
    }

    // ---------------------------------------------------------------------------------------------
    // Fixed UI API / 固定 UI API
    // ---------------------------------------------------------------------------------------------

    /** The raw preview toggle the user asked for; whether it can present anything depends on the world. / 用户要求的预览开关原值；能否真正呈现取决于所在世界。 */
    public static boolean previewEnabled() {
        return previewEnabled;
    }

    public static void setPreview(boolean enabled) {
        if (previewEnabled == enabled) {
            return;
        }
        previewEnabled = enabled;
        if (!enabled) {
            disengageClock();
        }
        markDirty();
    }

    /** Playback of the preview clock; pausing keeps the preview scene, it only freezes the time. / 预览时钟的播放状态；暂停保留预览场景，仅冻结时间。 */
    public static boolean previewPlaying() {
        return previewPlaying;
    }

    public static void setPreviewPlaying(boolean playing) {
        previewPlaying = playing;
    }

    public static double previewSpeed() {
        return previewSpeed;
    }

    public static void setPreviewSpeed(double speed) {
        if (!Double.isFinite(speed)) {
            return;
        }
        previewSpeed = MathHelper.clamp(speed, 0.0, MAX_PREVIEW_SPEED);
    }

    /**
     * Drops the whole preview state without touching the packet cache: the toggle, the playback and the
     * clock. Safe to call with no client instance around — it never reads one — so session teardown in
     * plain unit tests can run it. / 丢弃整个预览状态而不触碰包缓存：开关、播放与时钟。没有客户端实例时调用
     * 也安全——它从不读取实例——因此纯单元测试中的会话拆除可以执行它。
     */
    public static void clearPreview() {
        MapSceneryClient.clear();
        previewEnabled = false;
        previewPlaying = true;
        disengageClock();
        markDirty();
    }

    // ---------------------------------------------------------------------------------------------
    // Packet cache / 包缓存
    // ---------------------------------------------------------------------------------------------

    /**
     * The cache acceptance rule, pure for tests: a stale revision never replaces a newer entry, an empty
     * snapshot clears, and everything else stores. / 缓存接受规则，为测试保持纯粹：过期修订绝不替换更新的
     * 条目，空快照清除，其余存储。
     */
    public static boolean accepts(@Nullable Long cachedRevision, long incoming) {
        return cachedRevision == null || incoming >= cachedRevision;
    }

    public static void accept(Identifier worldId, long revision, NbtCompound configuration, boolean editor, boolean empty) {
        Entry cached = entries.get(worldId);
        // The revision gate applies to every packet, a clearing one included: a stale clear must never
        // drop a newer snapshot, and a stale snapshot must never resurrect a cleared world — the clear
        // leaves a tombstone carrying its revision instead of forgetting it. / 修订闸门适用于每个包，
        // 包括清除包：过期清除绝不能删除更新的快照，过期快照也绝不能复活已清除的世界——清除会留下
        // 携带其修订的墓碑，而不是遗忘它。
        if (!accepts(cached == null ? null : cached.revision(), revision)) {
            return;
        }
        if (empty) {
            entries.put(worldId, new Entry(revision, null, false));
            markDirty();
            return;
        }
        entries.put(worldId, new Entry(revision, configuration.copy(), editor));
        markDirty();
    }

    /** The cached snapshot of one world, for tests and the resolver; a cleared world's tombstone is not an entry. / 一个世界的缓存快照，供测试与解析器使用；已清除世界的墓碑不算条目。 */
    public static boolean hasEntry(Identifier worldId) {
        Entry entry = entries.get(worldId);
        return entry != null && entry.configuration() != null;
    }

    /** Only the local prediction of landing sounds; damage remains server-side.
     * 只影响本地预测的摔伤音效，伤害仍由服务端判定。 */
    public static boolean suppressesFallSounds(ClientPlayerEntity player) {
        if (player != MinecraftClient.getInstance().player || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        Entry entry = entries.get(player.getWorld().getRegistryKey().getValue());
        return entry != null && !entry.editor() && MapRules.fallDamageDisabled(entry.configuration(), null);
    }

    public static boolean editorEntry(Identifier worldId) {
        Entry entry = entries.get(worldId);
        return entry != null && entry.configuration() != null && entry.editor();
    }

    /** A detached configuration snapshot for the scenery controller; reading it never resolves the presentation gates. */
    public static @Nullable MapEnvironmentS2CPayload scenerySnapshot() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.world == null) return null;
        Identifier id = client.world.getRegistryKey().getValue();
        Entry entry = entries.get(id);
        return entry == null || entry.configuration() == null ? null
                : new MapEnvironmentS2CPayload(id, entry.revision(), entry.configuration(), entry.editor());
    }

    /** True while any environment snapshot drives the current world — the legacy snow source must stay out. / 当前世界由任意环境快照驱动时为真——旧雪源必须让位。 */
    public static boolean environmentPresent() {
        return currentProfile() != null;
    }

    // ---------------------------------------------------------------------------------------------
    // Preview effectiveness / 预览生效
    // ---------------------------------------------------------------------------------------------

    /**
     * True while the preview actually presents: the toggle is on AND the player stands in a world whose
     * snapshot is an editing copy. / 预览真正呈现时为真：开关打开且玩家身处其快照为编辑副本的世界。
     */
    public static boolean previewActive() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!previewEnabled || client.world == null || MapSceneryClient.inspection()) {
            return false;
        }
        return editorEntry(client.world.getRegistryKey().getValue());
    }

    // ---------------------------------------------------------------------------------------------
    // Clock / 时钟
    // ---------------------------------------------------------------------------------------------

    private static void disengageClock() {
        clockEngaged = false;
    }

    /**
     * The presentation override of the train time the scenery and wheels read, or {@code raw} whenever no
     * local clock drives the scene. Two cases share the one clock: the editor preview (pausable, speeded
     * by the user's multiplier) and a live match whose map forces TRAIN motion while the real speed is 0 —
     * the server never advances the time then, so the scenery would freeze without this purely visual
     * clock, which runs at rate 1 and honours the client pause like Wathe's own time. Engaged lazily from
     * the time on screen so the picture never jumps, and never touched for INHERIT — the sabotage adapter
     * keeps its own semantics there. / 外景与车轮读取的列车时间的呈现覆盖，没有本地时钟驱动场景时为
     * {@code raw}。两种情况共用同一时钟：编辑预览（可暂停、按用户倍率）和正式比赛中地图强制 TRAIN 行进
     * 而真实速度为 0——服务端此时从不推进时间，没有这个纯视觉时钟外景就会冻结；该时钟以速率 1 运行并像
     * Wathe 自己的时间一样尊重客户端暂停。从屏幕上的当前时间惰性衔接，因此画面不跳变；INHERIT 从不
     * 触碰——破坏适配在那里保持自己的语义。
     */
    public static float renderTime(float raw, float tickDelta) {
        MapEnvironmentProfile effective = currentProfile();
        if (effective == null || !effective.moving()) {
            clockEngaged = false;
            return raw;
        }
        boolean previewClock = previewActive();
        boolean runtimeClock = !previewClock && effective.speed() > 0 && standingTrain();
        if (!previewClock && !runtimeClock) {
            clockEngaged = false;
            return raw;
        }
        if (!clockEngaged) {
            clockEngaged = true;
            clockNow = raw;
            clockNext = raw;
        }
        return (float) (MathHelper.lerp(tickDelta, clockNow, clockNext) - tickDelta);
    }

    /** True while the synced real train stands still in a running scene — the server-side time then never advances. / 同步的真实列车在行进场景中静止时为真——服务端时间此时从不推进。 */
    private static boolean standingTrain() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            return false;
        }
        TrainWorldComponent train = TrainWorldComponent.KEY.get(client.world);
        return train == null || train.getSpeed() <= 0;
    }

    /** How fast the presentation clock advances this tick: the user's multiplier in a preview, the natural rate 1 in a match; both freeze behind the pause menu. / 呈现时钟本 tick 的推进速度：预览中按用户倍率，正式比赛为自然速率 1；两者在暂停菜单后都冻结。 */
    private static double clockRate(boolean previewClock, boolean paused) {
        if (paused) {
            return 0.0;
        }
        return previewClock ? previewSpeed : 1.0;
    }

    /** Pure clock step for tests: one tick of playback advances the trailing edge by the speed; a paused clock collapses both ends onto each other. / 供测试的纯时钟步进：播放中后沿推进一个速度单位；暂停的时钟两端互相重合。 */
    public static double[] stepClock(double now, double next, boolean playing, double speed) {
        double stepped = now;
        double trailing = next;
        if (playing) {
            stepped = trailing;
            trailing = trailing + speed;
        } else {
            trailing = stepped;
        }
        return new double[]{stepped, trailing};
    }

    // ---------------------------------------------------------------------------------------------
    // Resolution / 解析
    // ---------------------------------------------------------------------------------------------

    /** The effective profile of the current world, or null when no environment snapshot applies — in which case every mixin must leave Wathe exactly as it was. / 当前世界的有效环境解析；无适用环境快照时为 null——此时每个 mixin 必须让 Wathe 保持原样。 */
    public static @Nullable MapEnvironmentProfile currentProfile() {
        if (dirty) {
            dirty = false;
            resolve();
        }
        return profile;
    }

    private static void markDirty() {
        dirty = true;
    }

    private static void resolve() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        profile = null;
        nightFogColor = null;
        // Snapshots of an unconfirmed connection stay cached but never present: a foreign server must not
        // be able to drive rendering through a forged payload. / 未确认连接上的快照保持缓存但绝不呈现：
        // 外来服务器绝不能通过伪造负载驱动渲染。
        if (world == null || !SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }
        Entry entry = entries.get(world.getRegistryKey().getValue());
        if (entry == null || entry.configuration() == null) {
            return;
        }
        NbtCompound config = entry.configuration();

        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        TrainWorldComponent train = TrainWorldComponent.KEY.get(world);
        boolean gameActive = game != null && game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE;
        int rawSpeed = train == null ? 0 : train.getSpeed();
        boolean nativeMoving = gameActive && train != null && rawSpeed > 0;
        boolean nativeSnowing = train != null && ((MapEnvironmentTrainAccess) train).sparkdlc$rawSnow();
        boolean nativeFoggy = train != null && ((MapEnvironmentTrainAccess) train).sparkdlc$rawFog();

        snowDensity = clamped(MapEditEnvironment.getNumber(config, MapEditEnvironment.NumberField.SNOW_DENSITY), 0.0, SNOW_DENSITY_BOUND, 1.0);
        windX = clamped(MapEditEnvironment.getNumber(config, MapEditEnvironment.NumberField.WIND_X), -WIND_BOUND, WIND_BOUND, 0.0);
        windY = clamped(MapEditEnvironment.getNumber(config, MapEditEnvironment.NumberField.WIND_Y), -WIND_BOUND, WIND_BOUND, 0.0);
        windZ = clamped(MapEditEnvironment.getNumber(config, MapEditEnvironment.NumberField.WIND_Z), -WIND_BOUND, WIND_BOUND, 0.0);
        insideSound = MapEditEnvironment.getSound(config, MapEditEnvironment.SoundField.INSIDE);
        outsideSound = MapEditEnvironment.getSound(config, MapEditEnvironment.SoundField.OUTSIDE);
        boolean requiresMoving = MapEditEnvironment.getFlag(config, MapEditEnvironment.FlagField.AMBIENCE_REQUIRE_MOVING);

        boolean preview = previewActive();
        NbtCompound fog = config.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(MapEditEnvironment.GROUP_FOG);
        if ((entry.editor() ? preview : gameActive) && fog.contains("night_color", NbtElement.INT_TYPE)) {
            nightFogColor = Vec3d.unpackRgb(fog.getInt("night_color"));
        }
        profile = MapEnvironmentProfile.resolve(new MapEnvironmentProfile.Input(
                MapEditEnvironment.motion(config),
                MapEditEnvironment.snow(config),
                entry.editor(),
                preview,
                gameActive,
                nativeMoving,
                nativeSnowing,
                nativeFoggy,
                rawSpeed,
                MapEditEnvironment.getFlag(config, MapEditEnvironment.FlagField.CAMERA_SHAKE),
                requiresMoving,
                !fog.isEmpty()
        ));
    }

    /**
     * Wathe tints moving trains at exactly 18000. An authored night color follows the map clock instead,
     * fading over dusk and dawn even on stationary maps and on subsequent days.
     * Wathe 只在行进且时刻恰为 18000 时着色。地图设置的夜雾按日钟在晨昏渐变，静止及跨日均生效。
     */
    public static Vec3d nightFogColor(ClientWorld world, Vec3d original) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (world != client.world || currentProfile() == null || nightFogColor == null || client.player == null
                || client.player.hasStatusEffect(StatusEffects.BLINDNESS)) {
            return original;
        }
        long time = Math.floorMod(world.getTimeOfDay(), 24000L);
        long intoNight = Math.min(time - 13000L, 23000L - time);
        if (intoNight <= 0) return original;
        return intoNight >= 1000 ? nightFogColor : original.lerp(nightFogColor, intoNight / 1000.0);
    }

    private static double clamped(double value, double min, double max, double fallback) {
        if (!Double.isFinite(value)) {
            return fallback;
        }
        return MathHelper.clamp(value, min, max);
    }

    // ---------------------------------------------------------------------------------------------
    // Mixin glue / mixin 黏合
    // ---------------------------------------------------------------------------------------------

    /**
     * A snapshot can precede Wathe's first world tick. Its Sodium hook reads trainComponent.getTime()
     * whenever isTrainMoving() is true, so keep Wathe's stopped state until it binds the component.
     * 快照可能先于 Wathe 的首个世界 tick 到达。其 Sodium 钩子在行驶时直接读取 trainComponent.getTime()，
     * 因此在 Wathe 绑定组件前保留原本的停车状态。
     */
    private static @Nullable MapEnvironmentProfile trainProfile() {
        return WatheClient.trainComponent == null ? null : currentProfile();
    }

    /** Speed override for {@code WatheClient.getTrainSpeed}; null keeps the original answer. / {@code WatheClient.getTrainSpeed} 的速度覆盖；null 保持原答案。 */
    public static @Nullable Float trainSpeedOverride() {
        MapEnvironmentProfile effective = trainProfile();
        return effective == null ? null : effective.speed();
    }

    /** Presentation override for {@code WatheClient.isTrainMoving}; null keeps the original answer. / {@code WatheClient.isTrainMoving} 的呈现覆盖；null 保持原答案。 */
    public static @Nullable Boolean trainMovingOverride() {
        if (MapSceneryClient.suppressesLegacy() && !MapSceneryClient.readingEffects()) return false;
        MapEnvironmentProfile effective = trainProfile();
        return effective == null ? null : effective.moving();
    }

    /** The ambience gate the sound predicates use: sound identity plus the resolved movement/game rules, which the resolver already folded into {@code ambience}. / 声音谓词使用的氛围闸门：声音身份加解析后的行进/对局规则，解析器已将其折叠进 {@code ambience}。 */
    public static @Nullable Boolean ambienceActive(String soundId, boolean inside) {
        MapEnvironmentProfile effective = currentProfile();
        if (effective == null) {
            return null;
        }
        String configured = inside ? insideSound : outsideSound;
        if (!soundId.equals(configured)) {
            return false;
        }
        return effective.ambience();
    }

    /**
     * The configured ambience sound for one side while the profile says the ambience plays, or null when
     * no environment drives the world or the ambience is gated off. The caller owns every native-sound
     * exclusion (the three loops Wathe itself registers are already driven through the isAmbienceActive
     * override), the inside/outside visibility test and the sound lifecycle. / 解析认为氛围应播放时一侧的
     * 配置音效，无环境驱动或氛围被闸门关闭时为 null。调用方负责全部原生音效排除（Wathe 自己注册的
     * 三个循环已经由 isAmbienceActive 覆盖驱动）、室内/室外可见性判定与声音生命周期。
     */
    public static @Nullable String ambienceSound(boolean inside) {
        MapEnvironmentProfile effective = currentProfile();
        if (effective == null || !effective.ambience()) {
            return null;
        }
        String configured = inside ? insideSound : outsideSound;
        return configured.isBlank() ? null : configured;
    }

    /** Fog override for {@code TrainWorldComponent.isFoggy}; null keeps the synced state. / {@code TrainWorldComponent.isFoggy} 的雾覆盖；null 保持同步状态。 */
    public static @Nullable Boolean foggyOverride() {
        MapEnvironmentProfile effective = currentProfile();
        return effective == null ? null : effective.foggy();
    }

    /** The camera-shake config gate: a disabled shake in the profile wins over the map's synced flag. / 镜头抖动配置闸门：解析中关闭的抖动胜过地图同步的开关。 */
    public static boolean cameraShakeEnabled(boolean syncedEnabled) {
        MapEnvironmentProfile effective = currentProfile();
        if (effective == null) {
            return syncedEnabled;
        }
        return effective.cameraShake();
    }

    /** True while the resolved profile actually snows; a flake that outlives its snow dies instead of hanging in the air. / 解析真正下雪时为真；活得比雪更久的雪花立即死亡，不会悬在空中。 */
    public static boolean snowfalling() {
        MapEnvironmentProfile effective = currentProfile();
        return effective != null && effective.snowing();
    }

    /** Current snow wind, blocks per tick; zero without an environment. / 当前风雪，格/tick；无环境时为零。 */
    public static double windX() {
        return currentProfile() == null ? 0.0 : windX;
    }

    public static double windY() {
        return currentProfile() == null ? 0.0 : windY;
    }

    public static double windZ() {
        return currentProfile() == null ? 0.0 : windZ;
    }

    // ---------------------------------------------------------------------------------------------
    // Snow spawning / 雪花生成
    // ---------------------------------------------------------------------------------------------

    /**
     * The single snow source of a world with an environment snapshot, run at the tail of the client
     * world tick — the exact legacy spawn geometry scaled by the map's density and pushed by its wind,
     * so the INHERIT inheritance is the legacy blizzard bit for bit while explicit modes share one
     * mutually exclusive path. The legacy {@code wathe$addSnowflakes} handler is suppressed for these
     * worlds through the {@code isSnowing} gate. / 有环境快照世界的唯一雪源，在客户端世界 tick 末尾运行——
     * 精确的旧生成几何按地图密度缩放并被风向推动，因此 INHERIT 继承就是逐位一致的旧暴风雪，而显式模式
     * 共用一条互斥路径。这些世界的旧 {@code wathe$addSnowflakes} 处理器通过 {@code isSnowing} 闸门抑制。
     */
    public static void tickSnow(ClientWorld world) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (world != client.world) {
            return;
        }
        MapEnvironmentProfile effective = currentProfile();
        if (effective == null || !effective.snowing() || WatheConfig.snowOptLevel == WatheConfig.SnowModeConfig.TURN_OFF) {
            return;
        }
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        net.minecraft.util.math.random.Random random = player.getRandom();
        double wanted = WatheConfig.snowflakeChance * 2 * snowDensity;
        int count = (int) wanted;
        if (random.nextDouble() < wanted - count) {
            count++;
        }
        double playerX = player.getX();
        double playerY = player.getY();
        double playerZ = player.getZ();
        net.minecraft.util.math.Vec3d playerVel = player.getVelocity();
        double velX = playerVel.getX();
        double velY = playerVel.getY();
        double velZ = playerVel.getZ();
        double drift = effective.moving() ? TRAIN_DRIFT : 0.0;
        for (int i = 0; i < count; i++) {
            double posX = snowSpawnX(playerX, random.nextFloat(), velX, effective.moving());
            double posY = playerY + (random.nextFloat() * 2.0F - 1.0F) * SPAWN_SPREAD + velY;
            double posZ = playerZ + (random.nextFloat() * 2.0F - 1.0F) * SPAWN_SPREAD + velZ;
            int topY = world.getTopY(Heightmap.Type.MOTION_BLOCKING, spawnColumn(posX), spawnColumn(posZ));
            if (posY < topY) {
                continue;
            }
            double velocityX = drift + windX + velX;
            if (Math.abs(velocityX) < MIN_DRIFT) {
                velocityX = velocityX < 0 ? -MIN_DRIFT : MIN_DRIFT;
            }
            world.addParticle(WatheParticles.SNOWFLAKE, posX, posY, posZ, velocityX, velY, velZ);
        }
    }

    /**
     * Where a snowflake appears along X, pure for tests: a moving scene keeps the legacy spawn twenty
     * blocks behind the player plus their own velocity, because the drift carries the flakes past the
     * windows; a stationary scene scatters them within {@link #SPAWN_SPREAD} around the player instead —
     * nothing carries them anywhere, so a fixed far spawn would snow somewhere the player never sees.
     * 雪花沿 X 的生成位置，为测试保持纯粹：行进场景保持旧逻辑在玩家身后 20 格生成并加玩家自身速度，
     * 因为漂移会把雪花带过车窗；静止场景改为在玩家周围 {@link #SPAWN_SPREAD} 范围内散布——没有任何东西
     * 会把雪花推向玩家，固定远处生成会让雪下在玩家永远看不到的地方。
     */
    public static double snowSpawnX(double playerX, double unitRandom, double velX, boolean moving) {
        if (moving) {
            return playerX - SPAWN_BEHIND + unitRandom + velX;
        }
        return playerX + (unitRandom * 2.0 - 1.0) * SPAWN_SPREAD + velX;
    }

    /** The heightmap column of a coordinate: floored, so a negative fractional position does not look one column off. / 坐标的高度图列：向下取整，负的小数位置不会看错一列。 */
    public static int spawnColumn(double coordinate) {
        return MathHelper.floor(coordinate);
    }

    // ---------------------------------------------------------------------------------------------
    // Lifecycle / 生命周期
    // ---------------------------------------------------------------------------------------------

    private static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        Identifier id = world == null ? null : world.getRegistryKey().getValue();
        if (!Objects.equals(id, currentWorld)) {
            if (currentWorld != null) {
                // A recycled instance restarts its revision counter; the leftover entry would reject every fresh packet. / 回收的实例会重启修订计数；遗留条目会拒绝所有新包。
                entries.remove(currentWorld);
            }
            currentWorld = id;
            // Switching worlds — including the first transfer into the editing copy — drops the preview. / 切换世界——包括首次传送进编辑副本——丢弃预览。
            clearPreview();
        }
        if (clockEngaged && world != null) {
            boolean previewClock = previewActive();
            boolean playing = previewClock ? previewPlaying : true;
            double[] stepped = stepClock(clockNow, clockNext, playing, clockRate(previewClock, client.isPaused()));
            clockNow = stepped[0];
            clockNext = stepped[1];
        }
        markDirty();
    }

    private static void clearConnectionState() {
        entries.clear();
        currentWorld = null;
        clearPreview();
    }
}
