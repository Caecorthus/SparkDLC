package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * Ambient climate of the scene maps: the desert sandstorm, the station skybox and the swim
 * restriction. The sandstorm and the skybox are the original client-rendered visuals — a camera
 * sphere running the original procedural station-sky shader, and the original rotating sand
 * particles — both gated by the world's own scene keys, so each of the four source maps lights up
 * only its own share and every other world is untouched. Those visuals live on the client; what
 * this server instance honestly does:
 * <p>
 * 场景地图的环境氛围：沙漠风沙、空港天空盒与禁泳。风沙与天空盒是原作客户端渲染的视觉——
 * 跑原作程序化 station_sky 着色器的相机球面，以及原作旋转沙粒——两者都由世界自己的场景键驱动，
 * 四张来源地图各自点亮属于自己的部分，其他世界一概不受影响。这些视觉在客户端；本服务端实例如实做的事：
 * <ul>
 * <li>风沙/星空：把本世界的氛围状态（sandEnabled、skyboxEnabled、skyboxType）按局发布给世界里的玩家，
 * 晚入局者在下一次 tick 收到补发；局末发布一次清除。</li>
 * <li>禁泳：canSwim=false 时，水中玩家的疾跑被压掉，游泳姿态失去触发条件，只能涉水——与原版客户端拦截疾跑入水等价的服务端效果。</li>
 * </ul>
 * Time, weather, daylight cycle and base fog are owned by the wiring layer and never touched here.
 * 时间、天气、昼夜循环与基础雾归接线层负责，这里一概不碰。
 */
public final class SceneAmbience {
    /** NBT keys mirrored to the client; the exact settings keys of the imported scene schema. / 镜像到客户端的 NBT 键；即导入场景模式的原设置键。 */
    static final String KEY_SAND = "sandEnabled";
    static final String KEY_SKYBOX = "skyboxEnabled";
    static final String KEY_SKYBOX_TYPE = "skyboxType";

    private final ServerWorld world;
    private final boolean swimBanned;
    private final NbtCompound published;
    /** Players who already hold this round's snapshot; respawned or re-entering players join as new entities. / 已持有本局快照的玩家；重生或重新进入的玩家以新实体加入。 */
    private final Set<ServerPlayerEntity> synced = new HashSet<>();

    SceneAmbience(ServerWorld world, NbtCompound settings) {
        this.world = world;
        this.swimBanned = settings.contains("canSwim") && !settings.getBoolean("canSwim");
        this.published = snapshot(settings);
    }

    /** Registers the payload type once, from common mod init. / 在公共初始化注册一次负载类型。 */
    public static void register() {
        PayloadTypeRegistry.playS2C().register(SceneAmbienceS2CPacket.ID, SceneAmbienceS2CPacket.CODEC);
    }

    /** The wire snapshot of this world's ambience keys; both flags off means the clear. / 本世界氛围键的线上快照；两个开关都关即清除。 */
    private static NbtCompound snapshot(NbtCompound settings) {
        NbtCompound out = new NbtCompound();
        out.putBoolean(KEY_SAND, settings.getBoolean(KEY_SAND));
        String type = settings.getString(KEY_SKYBOX_TYPE).trim();
        out.putBoolean(KEY_SKYBOX, settings.getBoolean(KEY_SKYBOX) && !type.isEmpty());
        out.putString(KEY_SKYBOX_TYPE, type);
        return out;
    }

    private boolean publishesVisuals() {
        return published.getBoolean(KEY_SAND) || published.getBoolean(KEY_SKYBOX);
    }

    boolean hasSwimBan() {
        return swimBanned;
    }

    void tick(List<ServerPlayerEntity> players) {
        for (ServerPlayerEntity player : players) {
            if (swimBanned && player.isSprinting() && player.isInsideWaterOrBubbleColumn()) {
                player.setSprinting(false);
            }
        }
        syncLatecomers();
    }

    /**
     * The ambience reaches every player of the world once per round — spectators included, they watch
     * the same sky — and a player who joined the world after the round started is caught up here.
     * Players in other worlds are never touched. / 氛围按局送达世界中的每名玩家一次——旁观者也在内，
     * 他们看的是同一片天——局开始后才进入世界的玩家在这里获得补发。其他世界的玩家绝不受波及。
     */
    private void syncLatecomers() {
        if (!publishesVisuals()) return;
        List<ServerPlayerEntity> everyone = world.getPlayers();
        synced.removeIf(player -> player.isRemoved() || player.getWorld() != world);
        boolean anyNew = false;
        for (ServerPlayerEntity player : everyone) {
            if (!synced.contains(player)) { anyNew = true; break; }
        }
        if (!anyNew) return;
        SceneAmbienceS2CPacket packet = new SceneAmbienceS2CPacket(world.getRegistryKey().getValue(), published);
        for (ServerPlayerEntity player : everyone) {
            if (synced.add(player)) {
                ServerPlayNetworking.send(player, packet);
            }
        }
    }

    /** Round end: tells every player this world published visuals to that they are over. / 局末：告诉发布过视觉的所有玩家它们已结束。 */
    void close() {
        if (!publishesVisuals() || synced.isEmpty()) return;
        NbtCompound clear = new NbtCompound();
        clear.putBoolean(KEY_SAND, false);
        clear.putBoolean(KEY_SKYBOX, false);
        clear.putString(KEY_SKYBOX_TYPE, "");
        SceneAmbienceS2CPacket packet = new SceneAmbienceS2CPacket(world.getRegistryKey().getValue(), clear);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (synced.contains(player)) {
                ServerPlayNetworking.send(player, packet);
            }
        }
        synced.clear();
    }
}
