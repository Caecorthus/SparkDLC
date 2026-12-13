/*
 * Behavioral port of StarRailExpress's sandstorm spawning and skybox gating — licensed GPL-3.0 by
 * their authors; original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneAmbienceParticles;
import dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneAmbienceS2CPacket;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

/**
 * The client boundary of the scene ambience visuals: the per-world cache of the round-synced
 * state, the round latch that mirrors the original hysteresis, the original sandstorm spawner and
 * the answers the sky hook reads. Everything here is presentation only, driven by exactly three
 * mirrored keys of the scene settings; a world that never publishes scene ambience (every map
 * without {@code sandEnabled}/{@code skyboxEnabled}, and every world while no round runs) is left
 * completely untouched — vanilla sky, no particles.
 * 场景氛围视觉的客户端边界：按世界缓存的局中同步状态、镜像原作滞回的回合门闩、原作的风沙生成器，
 * 以及天空钩子读取的答案。这里的一切都只是表现，只由场景设置的三个镜像键驱动；从不发布场景氛围的世界
 * （一切没有 sandEnabled/skyboxEnabled 的地图，以及无局运行的任何世界）完全不受影响——原版天空、无粒子。
 *
 * <p>Cache rules mirror the environment module's: snapshots are keyed by the physical world id, leaving
 * a world drops its entry, and a disconnect drops everything. The clear the server sends at round end
 * is stored as a tombstone so its explicit "off" survives until the next round's snapshot replaces it.
 * 缓存规则与环境模块一致：快照按物理世界 id 键控，离开世界丢弃其条目，断线丢弃一切。服务端局末发来的
 * 清除存为墓碑，使其明确的「关」存续到下一局快照将其替换为止。</p>
 */
public final class SceneAmbienceClient {
    /** Throttle of the original sandstorm: one update every 3 client ticks. / 原作风沙的节流：每 3 客户端 tick 更新一次。 */
    private static final int SAND_UPDATE_INTERVAL = 3;
    /** Particles per update, the original count — denser than snow on purpose. / 每次更新的粒子数，即原作数量——刻意比雪更密集。 */
    private static final int SAND_PARTICLES_PER_TICK = 500;
    private static final int MAX_ENTRIES = 16;

    /** One cached ambience state; a null configuration is the tombstone of a round-end clear. / 一条缓存氛围状态；configuration 为 null 是局末清除的墓碑。 */
    private record Entry(boolean sandstorm, @Nullable SceneSkyboxType skybox) {
    }

    private static final Map<Identifier, Entry> entries = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Identifier, Entry> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    private static @Nullable Identifier currentWorld;
    private static int sandFrameCount;
    /** The hysteresis latch of the original: once started, the visuals stay until the game is truly inactive. / 原作的滞回门闩：一旦开始，视觉保持到游戏真正回到未开始。 */
    private static boolean startedLatch;

    private SceneAmbienceClient() {
    }

    /**
     * The one registration entry of the scene ambience visuals: packet receiver, particle factory,
     * the sandstorm tick spawner and the skybox core shader. Call once from the map-content client
     * registration. The sky hook itself is a mixin wired in the client mixin config.
     * 场景氛围视觉的唯一注册入口：数据包接收器、粒子工厂、风沙 tick 生成器与天空盒核心着色器。
     * 在地图内容客户端注册中调用一次。天空钩子本身是客户端 mixin 配置中接线的 mixin。
     */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SceneAmbienceS2CPacket.ID, (packet, context) ->
                context.client().execute(() -> accept(packet.worldId(), packet.state())));
        ParticleFactoryRegistry.getInstance().register(SceneAmbienceParticles.SCENE_SAND,
                SceneSandParticle.Factory::new);
        ClientTickEvents.END_CLIENT_TICK.register(SceneAmbienceClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                client.execute(SceneAmbienceClient::clearConnectionState));
        SceneSkyboxRenderer.register();
    }

    // ---------------------------------------------------------------------------------------------
    // Snapshot cache / 快照缓存
    // ---------------------------------------------------------------------------------------------

    private static void accept(Identifier worldId, NbtCompound state) {
        boolean sand = state.getBoolean("sandEnabled");
        SceneSkyboxType skybox = state.getBoolean("skyboxEnabled")
                ? SceneSkyboxType.parse(state.getString("skyboxType")) : null;
        entries.put(worldId, new Entry(sand, skybox));
    }

    /** The cached ambience of the current world, or null when this world never published any. / 当前世界的缓存氛围；该世界从未发布过时为 null。 */
    private static @Nullable Entry currentEntry() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || !SparkDlcServerConnection.isConfirmedServer()) {
            return null;
        }
        return entries.get(client.world.getRegistryKey().getValue());
    }

    // ---------------------------------------------------------------------------------------------
    // Round gate / 回合闸门
    // ---------------------------------------------------------------------------------------------

    /**
     * Whether the round counts as started, with the original hysteresis: INACTIVE resets the latch
     * and everything past STARTING sets it, so an occasional out-of-order sync that flaps the status
     * between ACTIVE and STARTING never flickers the sky or the storm.
     * 游戏是否算已开始，带原作滞回：INACTIVE 复位门闩，越过 STARTING 的一切置位它，因此偶发的乱序同步
     * 让状态在 ACTIVE 与 STARTING 间来回跳也不会让天空或风沙闪烁。
     */
    private static boolean roundStarted() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null) {
            startedLatch = false;
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.getNullable(world);
        if (game == null) {
            return false;
        }
        GameWorldComponent.GameStatus status = game.getGameStatus();
        if (status == GameWorldComponent.GameStatus.INACTIVE) {
            startedLatch = false;
        } else if (status != GameWorldComponent.GameStatus.STARTING) {
            startedLatch = true;
        }
        return startedLatch;
    }

    // ---------------------------------------------------------------------------------------------
    // Skybox / 天空盒
    // ---------------------------------------------------------------------------------------------

    /**
     * The skybox type the sky hook should draw right now, or null to keep the vanilla sky: the
     * world must carry a synced skybox of this round and the round must count as started. Read
     * fresh on every frame, exactly like the original read its component every frame.
     * 天空钩子此刻应绘制的天空盒类型；保留原版天空时为 null：世界必须携带本局同步的天空盒且回合
     * 算作已开始。每帧现读，与原作每帧读组件完全一致。
     */
    public static @Nullable SceneSkyboxType activeSkybox() {
        Entry entry = currentEntry();
        if (entry == null || entry.skybox() == null || !roundStarted()) {
            return null;
        }
        return entry.skybox();
    }

    // ---------------------------------------------------------------------------------------------
    // Sandstorm / 风沙
    // ---------------------------------------------------------------------------------------------

    /**
     * True while the original sandstorm visual runs in the current world. The original gated on a
     * moving train because its sandstorm lived on the moving-train maps; here the scene's own key
     * is the whole condition, the same key the server-side thirst and hurricanes already answer to.
     * 当前世界原作风沙视觉运行时为真。原作以列车行进为条件是因为它的风沙长在行进列车的地图上；
     * 这里场景自己的键就是全部条件，与服务端口渴和飓风早已响应的是同一个键。
     */
    public static boolean sandstorming() {
        Entry entry = currentEntry();
        return entry != null && entry.sandstorm() && roundStarted();
    }

    private static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        Identifier id = world == null ? null : world.getRegistryKey().getValue();
        if (!Objects.equals(id, currentWorld)) {
            if (currentWorld != null) {
                entries.remove(currentWorld);
            }
            currentWorld = id;
            startedLatch = false;
        }
        spawnSand(client, world);
    }

    /**
     * The original sandstorm spawner, ported bit for bit: throttled to every 3 client ticks, 500
     * flakes scattered in the wider storm volume around the player, a quarter of them sky-checked,
     * each launched with the storm drift plus the player's own velocity.
     * 原作的风沙生成器逐位移植：节流到每 3 客户端 tick 一次，500 片散布在玩家周身更大的风暴体积内，
     * 四分之一做天空可见检查，每片以风暴漂移加玩家自身速度发射。
     */
    private static void spawnSand(MinecraftClient client, @Nullable ClientWorld world) {
        if (world == null || !sandstorming()) {
            return;
        }
        sandFrameCount++;
        if (sandFrameCount % SAND_UPDATE_INTERVAL != 0) {
            return;
        }
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        Random random = player.getRandom();
        Vec3d playerVel = player.getVelocity();

        double playerX = player.getX();
        double playerY = player.getY();
        double playerZ = player.getZ();

        for (int i = 0; i < SAND_PARTICLES_PER_TICK; i++) {
            float randX = random.nextFloat();
            float randY = random.nextFloat();
            float randZ = random.nextFloat();

            // Sandstorm particles spawn across the wider volume around the player. / 沙尘暴粒子：在玩家周围更大的范围生成。
            double posX = playerX - 25f + randX * 10f + playerVel.x;
            double posY = playerY + (randY * 2 - 1) * 12f + playerVel.y;
            double posZ = playerZ + (randZ * 2 - 1) * 12f + playerVel.z;

            // Only a quarter of the flakes pay for the sky test. / 只在部分粒子上检查天空可见性。
            boolean shouldCheckSky = (i % 4 == 0);
            if (!shouldCheckSky || world.isSkyVisible(BlockPos.ofFloored(posX, posY, posZ))) {
                world.addParticle(SceneAmbienceParticles.SCENE_SAND, posX, posY, posZ,
                        2 + playerVel.x, playerVel.y, playerVel.z);
            }
        }
    }

    private static void clearConnectionState() {
        entries.clear();
        currentWorld = null;
        startedLatch = false;
    }
}
