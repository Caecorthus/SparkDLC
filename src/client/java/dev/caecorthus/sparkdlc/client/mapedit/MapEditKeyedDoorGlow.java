package dev.caecorthus.sparkdlc.client.mapedit;

import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block.TrainDoorBlock;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;

/**
 * The editor's keyed-room-door glow: while the point preview is on, real Wathe small doors whose block entity carries
 * a configured key name near the editor silhouette through the shared outline pass, in the key violet. The door is
 * what it is in the world — no entity is spawned, no stand-in block is substituted — and the scan is read-only.
 * 编辑器的带钥匙房门 glow：点位预览开启时，附近钥匙名已配置的真实 Wathe 小门以钥匙紫色经共享描边通道成剪影。门保持
 * 它在世界中的原样——不生成实体、不替换替身方块——扫描只读。
 *
 * <p>The whole lifecycle rides the answer: the provider answers positions only while the point preview is on inside
 * a live editing session world ({@link MapEditClientState#toolsActive()}, {@link MapEditClientState#hasSession()},
 * {@link MapEditClientState#inSessionWorld}), so preview off, leaving the editor or switching worlds empties the
 * answer the very next frame and nothing has to be torn down. Two door kinds never answer: unkeyed public doors —
 * an empty key name is exactly Wathe's "opens for everyone" state — and anything that is not a room small door: the
 * ticket gates of the linked-map scenes are rebuilt on vanilla doors and therefore never carry a small-door block
 * entity at all, while train doors — the keyed pair doors of the coupling cars — are {@link TrainDoorBlock}s
 * whatever their key name says. / 整个生命周期跟随答案：provider 只在实时编辑会话世界中点位预览开启时回答位置
 * （{@link MapEditClientState#toolsActive()}、{@link MapEditClientState#hasSession()}、{@link MapEditClientState#inSessionWorld}），
 * 因此关闭预览、离开编辑器或切换世界都会在下一帧清空答案，无需任何拆除。两种门永远不回答：未配置钥匙的公共门——
 * 空钥匙名正是 Wathe 的“任何人可开”状态——以及一切不是房间小门的门类：联动地图场景的票闸重建在原版门上，因此根本
 * 不携带小门方块实体；而列车外门——联动车厢的带钥匙对门——无论钥匙名如何都是 {@link TrainDoorBlock}。
 *
 * <p>Cost is bounded twice over. The scan itself runs at most once every few ticks or after moving a few blocks,
 * walks only the already-loaded chunks overlapping a small radius around the player and never triggers a chunk load;
 * the per-frame answer then reuses the last scan's immutable positions, and the outline pass additionally draws at
 * most sixteen of them per frame. Doors are keyed block entities with fixed positions — they do not stream in and
 * out like entities — so a scan a few ticks old is still exact, and a door placed or re-keyed inside the window
 * appears at the next rescan. / 开销有两层有界。扫描本身最多每数 tick 一次或移动数格后一次，只遍历与玩家周围小半径
 * 相交的已加载区块，绝不触发区块加载；每帧的答案直接复用最近一次扫描的不可变位置，描边通道每帧最多再画十六个。
 * 门是位置固定的带钥匙方块实体——不像实体那样流入流出——因此数 tick 旧的扫描仍然精确，窗口内新放置或重新配置钥匙的
 * 门在下一次扫描时出现。
 */
public final class MapEditKeyedDoorGlow {
    /** The provider id the outline pass knows this source by. / 描边渲染识别此来源的 provider id。 */
    public static final String PROVIDER_ID = "mapedit_keyed_doors";
    /** The key violet of the silhouette, distinct from the cyan point preview and the gold task guidance. / 剪影的钥匙紫色。 */
    public static final int KEY_VIOLET = 0xB388FF;
    /** The scan radius around the player, in blocks. / 以玩家为中心的扫描半径（格）。 */
    private static final double RADIUS = 32.0;
    /** Doors farther than a sphere of this radius never answer. / 超出此半径球体的门不回答。 */
    private static final double RADIUS_SQUARED = RADIUS * RADIUS;
    /** Positions kept per scan; the outline pass's own per-frame cap applies on top. / 单次扫描保留的位置数上限。 */
    private static final int MAX_POSITIONS = 32;
    /** A scan stays valid this many world ticks. / 一次扫描的有效期（世界 tick）。 */
    private static final long REFRESH_TICKS = 10;
    /** Moving this far from the scan centre rescans early, squared. / 距扫描中心超过此距离（平方）提前重扫。 */
    private static final double MOVE_RESCAN_SQUARED = 6.0 * 6.0;

    private static @Nullable ClientWorld scanWorld;
    private static double scanX, scanY, scanZ;
    private static long scanTime = Long.MIN_VALUE;
    private static List<BlockPos> positions = List.of();

    private MapEditKeyedDoorGlow() {
    }

    /**
     * The targets the outline pass draws this frame: the lower-half positions of keyed small doors within the scan
     * radius, or nothing at all. Runs on the render thread at most once per frame through
     * {@code TaskNavigationOutlines}; everything it touches is client-visible state it never mutates.
     * 描边渲染本帧绘制的目标：扫描半径内带钥匙小门的下半位置，或什么都没有。经 {@code TaskNavigationOutlines}
     * 每帧最多在渲染线程运行一次；它触碰的一切都是绝不修改的客户端可见状态。
     */
    public static List<BlockPos> targets() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;
        if (world == null || player == null || !MapEditClientState.previewEnabled() || !MapEditClientState.toolsActive()
                || !MapEditClientState.hasSession() || !MapEditClientState.inSessionWorld(world.getRegistryKey())) {
            // Drop the cached world so an editing copy left behind is not kept alive. / 释放缓存的世界，离开的编辑副本不被保留。
            scanWorld = null;
            positions = List.of();
            scanTime = Long.MIN_VALUE;
            return List.of();
        }
        double x = player.getX(), y = player.getY(), z = player.getZ();
        long now = world.getTime();
        double dx = x - scanX, dy = y - scanY, dz = z - scanZ;
        if (world != scanWorld || now - scanTime >= REFRESH_TICKS || now < scanTime
                || dx * dx + dy * dy + dz * dz > MOVE_RESCAN_SQUARED) {
            scan(world, x, y, z, now);
        }
        return positions;
    }

    /**
     * One bounded sweep of the loaded chunks overlapping the radius: every small-door block entity whose own chunk
     * was already loaded, whose lower-half state really is a small door — and not a train door — and whose key name
     * is configured. Positions are sorted nearest-first before the cap, so an overcrowded scan still shows the doors
     * the editor actually stands between instead of an arbitrary corner of the map. / 对半径相交的已加载区块的一次有界
     * 遍历：满足方块实体所在区块已加载、下半状态确为小门——且不是列车外门——并已配置钥匙名的全部小门方块实体。位置先按
     * 近者优先排序再截取，因此密度过高的扫描展示的是编辑者实际身处其间的门，而不是地图某个任意角落。
     */
    private static void scan(ClientWorld world, double x, double y, double z, long now) {
        scanWorld = world;
        scanX = x;
        scanY = y;
        scanZ = z;
        scanTime = now;
        int minChunkX = net.minecraft.util.math.MathHelper.floor(x - RADIUS) >> 4;
        int maxChunkX = net.minecraft.util.math.MathHelper.floor(x + RADIUS) >> 4;
        int minChunkZ = net.minecraft.util.math.MathHelper.floor(z - RADIUS) >> 4;
        int maxChunkZ = net.minecraft.util.math.MathHelper.floor(z + RADIUS) >> 4;
        List<BlockPos> found = new ArrayList<>();
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                // A missing chunk contributes nothing rather than loading one. / 缺失的区块不贡献内容，绝不主动加载。
                WorldChunk chunk = world.getChunkManager().getWorldChunk(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof SmallDoorBlockEntity door) || door.getKeyName().isEmpty()) {
                        continue;
                    }
                    BlockPos pos = door.getPos();
                    double ox = pos.getX() + 0.5 - x, oy = pos.getY() + 0.5 - y, oz = pos.getZ() + 0.5 - z;
                    if (ox * ox + oy * oy + oz * oz > RADIUS_SQUARED) {
                        continue;
                    }
                    BlockState state = world.getBlockState(pos);
                    if (!(state.getBlock() instanceof SmallDoorBlock) || state.getBlock() instanceof TrainDoorBlock
                            || state.get(SmallDoorBlock.HALF) != DoubleBlockHalf.LOWER) {
                        continue;
                    }
                    found.add(pos.toImmutable());
                }
            }
        }
        // Nearest first always: the outline pass draws only the first sixteen. / 始终近者优先：描边每帧只画前十六个。
        found.sort(Comparator.comparingDouble(pos -> pos.getSquaredDistance(x, y, z)));
        positions = List.copyOf(found.size() > MAX_POSITIONS ? found.subList(0, MAX_POSITIONS) : found);
    }
}
