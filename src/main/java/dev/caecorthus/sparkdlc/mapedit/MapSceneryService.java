package dev.caecorthus.sparkdlc.mapedit;

import dev.caecorthus.sparkdlc.mapedit.net.MapSceneryNavigateC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapSceneryRequestC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapScenerySectionS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapSceneryViewS2CPacket;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.OptionalChunk;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.LightType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.light.ChunkLightingView;
import org.jetbrains.annotations.Nullable;

/**
 * The server side of the scenery-loop editing loop: bounded source-section extraction and the editing
 * navigation. Extraction serves one player one clip at a time — a newer request of the same clip
 * replaces the older generation, sections stream in small per-tick batches, and every byte is re-read
 * from the live copy for every generation because block edits of the material never move the
 * configuration revision. Chunk reads never block the server thread: an absent chunk is scheduled
 * through the asynchronous loader with at most one in-flight ticket per extraction, the pump simply
 * waits, and a chunk the loader cannot produce ends the generation with an explicit error frame
 * instead of a silent hole. The budgets are hard: one packet stays far under 96 KiB, one clip at 256
 * sections and the whole world at 1024 in-flight sections; reserved budget is released the moment a
 * section is consumed, so cancellation only ever releases what is still queued. Navigation accepts
 * only a target identity — the actual destination is always computed from the authoritative draft —
 * and remembers the observation pose per editor per world so the return trip restores it exactly.
 * Inspecting state is personal and cosmetic: it pauses one client's loop presentation and never
 * touches the simulation, the train or any round state.
 * 外景循环编辑回路的服务端：有界源 section 提取与编辑传送。提取一次服务一名玩家一个片段——同一
 * 片段的更新请求替代旧代次，section 按刻小批流出，每个字节都为每个代次从活动副本真正重读，因为
 * 素材的方块编辑绝不动配置修订号。区块读取绝不阻塞服务端线程：缺失的区块经异步加载器排期，每提取
 * 最多一个在途票据，泵只是等待；加载器无法产出的区块以明确的错误帧终止该代次，绝不留下沉默空洞。
 * 预算是硬的：单包远低于 96 KiB，单片段 256 section，全图在途 1024 section；预留预算在 section 被
 * 消费的瞬间释放，因此取消只释放仍在队列中的部分。传送只接受目标身份——实际目的地一律由权威草稿
 * 计算——并按编辑者按世界记忆观察姿态，返回行程精确恢复。观察状态是个人级纯装饰：它暂停一个客户端
 * 的循环呈现，绝不触碰模拟、列车或任何对局状态。
 */
public final class MapSceneryService {
    private static final int SECTIONS_PER_TICK_PER_PLAYER = 4;
    private static final int SECTIONS_PER_TICK_PER_WORLD = 16;
    private static final int MAX_SECTIONS_PER_CLIP = 256;
    private static final int MAX_INFLIGHT_SECTIONS_PER_WORLD = 1024;
    private static final long MAX_INFLIGHT_BYTES_PER_WORLD = 32L * 1024 * 1024;
    /** Estimated serialized size of one full section frame, for the byte budget. / 一个完整 section 帧的估计序列化大小，用于字节预算。 */
    private static final long SECTION_FRAME_ESTIMATE = 24L * 1024;
    /** Horizontal guard mirroring the world border: anything beyond folds badly into section coordinates. / 与世界边界镜像的水平护栏：超出者会错误折叠进 section 坐标。 */
    private static final double HORIZONTAL_ABS_MAX = 30_000_000.0;

    /**
     * The extraction's own chunk ticket: one per extraction, expiring a few ticks after its last
     * refresh so a generation orphaned by a crash unpins itself, yet refreshed for every consumed
     * section so the chunk and its lighting stay resident for the whole read. The ticket pins the
     * chunk for reading only — the futures it feeds are never cancelled, merely dropped, because a
     * vanilla {@code ChunkHolder} may share them with other consumers. / 提取自己的区块票据：每提取
     * 一张，最后一次刷新数刻后过期，使崩溃遗弃的代次自行解钉；每消费一个 section 刷新一次，让区块
     * 及其光照在整个读取期间保持驻留。票据只为读取钉住区块——它喂入的 future 绝不被取消，只被
     * 丢弃引用，因为原版 {@code ChunkHolder} 可能与其他消费者共享它们。
     */
    private static final class Tickets {
        static final ChunkTicketType<UUID> TYPE =
                ChunkTicketType.create("sparkdlc_scenery_extraction", UUID::compareTo, 5);
        // ServerChunkManager.addTicket takes a radius, not an internal ChunkHolder level.
        static final int RADIUS = 0;
    }

    private static final Map<UUID, Extraction> EXTRACTIONS = new ConcurrentHashMap<>();
    private static final Map<Identifier, Integer> INFLIGHT_SECTIONS = new ConcurrentHashMap<>();
    private static final Map<Identifier, Long> INFLIGHT_BYTES = new ConcurrentHashMap<>();
    /** The pose each editor stood in before entering the material inspection, with the world it belongs to. / 每位编辑者进入素材观察前所站的姿态，连同它所属的世界。 */
    private static final Map<UUID, Pose> REMEMBERED_POSES = new ConcurrentHashMap<>();
    private static boolean registered;

    private MapSceneryService() {
    }

    private record Pose(Identifier worldId, double x, double y, double z, float yaw, float pitch) {
    }

    /** Registers the batching tick and the cleanup listeners exactly once; the payload types and
     * receivers live in {@code MapEditPackets}. / 一次性注册分批 tick 与清理监听器；负载类型与接收器在
     * {@code MapEditPackets}。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(server -> pumpExtractions());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forgetPlayer(handler.player.getUuid()));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                forgetPlayer(player.getUuid()));
        ServerWorldEvents.UNLOAD.register((server, world) -> {
            Identifier worldId = world.getRegistryKey().getValue();
            INFLIGHT_SECTIONS.remove(worldId);
            INFLIGHT_BYTES.remove(worldId);
            EXTRACTIONS.values().removeIf(extraction -> extraction.worldId.equals(worldId));
            REMEMBERED_POSES.values().removeIf(pose -> pose.worldId().equals(worldId));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            EXTRACTIONS.clear();
            INFLIGHT_SECTIONS.clear();
            INFLIGHT_BYTES.clear();
            REMEMBERED_POSES.clear();
        });
    }

    private static void forgetPlayer(UUID playerId) {
        cancelOfPlayer(playerId);
        REMEMBERED_POSES.remove(playerId);
    }

    private static void cancelOfPlayer(UUID playerId) {
        Iterator<Map.Entry<UUID, Extraction>> entries = EXTRACTIONS.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<UUID, Extraction> entry = entries.next();
            if (entry.getValue().playerId.equals(playerId)) {
                dispose(entry.getValue());
                entries.remove();
            }
        }
    }

    /** Retires one extraction: its own chunk ticket is released in the same breath as the queued
     * budget share, so neither pins a world beyond the generation that needed it. / 退役一个提取：
     * 其自有区块票据与队列预算份额在同一呼吸间释放，二者都不会比需要它们的代次更久地钉住世界。 */
    private static void dispose(Extraction extraction) {
        extraction.releaseTicket();
        releaseRemaining(extraction);
    }

    // =============================================================================================
    // Source-section extraction / 源 section 提取
    // =============================================================================================

    /**
     * Handles one extraction request. The material is what the loop of a runtime world looks like, so
     * the gate is presence, not authorship: any player inside a slime runtime copy whose scene is
     * enabled may read the configured clips of exactly the world they stand in — match players need the
     * very same bytes the editing preview does. Every other gate fails silently except the budget and
     * consistency refusals, which answer with an explicit error frame so the client can surface the
     * reason instead of waiting forever. / 处理一次提取请求。素材就是运行副本世界循环的外观，因此门禁
     * 是在场而非作者身份：身处 slime 运行副本且其场景已启用的任何玩家，都可以读取恰好其所处世界的
     * 已配置片段——比赛玩家需要的正是编辑预览的同一份字节。除预算与一致性拒绝外每道门都静默失败——
     * 后者以明确的错误帧应答，让客户端呈现原因而非永远等待。
     */
    public static void handleRequest(ServerPlayerEntity player, MapSceneryRequestC2SPacket packet) {
        ServerWorld world = player.getServerWorld();
        Identifier worldId = world.getRegistryKey().getValue();
        if (!worldId.equals(packet.worldId())) {
            return;
        }
        UUID key = extractionKey(player.getUuid(), packet.clipId());
        if (packet.requestId() < 0L) {
            // A negative id is the generation's cancellation: it retires exactly the in-flight
            // extraction of the matching positive token — never a newer generation the client already
            // replaced it with, and MIN_VALUE, whose negation is itself, cancels nothing. / 负 id 是
            // 该代次的取消：它精确退役匹配正 token 的在途提取——绝不波及客户端已替换上的更新代次，
            // 而取负仍是自身的 MIN_VALUE 不取消任何东西。
            if (packet.requestId() != Long.MIN_VALUE) {
                Extraction extraction = EXTRACTIONS.get(key);
                if (extraction != null && extraction.requestId == -packet.requestId()) {
                    EXTRACTIONS.remove(key, extraction);
                    dispose(extraction);
                }
            }
            return;
        }
        if (packet.revision() != MapEnvironmentService.currentRevision(worldId)) {
            return;
        }
        NativeSlimeWorld instance = NativeSlimeWorld.find(world);
        if (instance == null) {
            return;
        }
        MapSceneryConfig.Scene scene = MapSceneryConfig.read(instance.configDocument());
        if (!scene.enabled()) {
            return;
        }
        MapSceneryConfig.Clip clip = null;
        for (MapSceneryConfig.Clip candidate : scene.clips()) {
            if (candidate.id().equals(packet.clipId())) {
                clip = candidate;
                break;
            }
        }
        if (clip == null) {
            return;
        }
        Extraction previous = EXTRACTIONS.remove(key);
        if (previous != null) {
            dispose(previous);
        }
        if (clip.source() == null) {
            sendError(player, packet, "clip_without_source");
            return;
        }
        if (!boundsSane(clip.source())) {
            sendError(player, packet, "invalid_source_bounds");
            return;
        }
        List<int[]> sections = sectionsOf(clip.source(), world.getBottomY(), world.getTopY());
        if (sections.isEmpty()) {
            sendError(player, packet, "clip_outside_world_height");
            return;
        }
        if (sections.size() > MAX_SECTIONS_PER_CLIP) {
            sendError(player, packet, "clip_exceeds_section_budget");
            return;
        }
        int inFlight = INFLIGHT_SECTIONS.getOrDefault(worldId, 0);
        long inFlightBytes = INFLIGHT_BYTES.getOrDefault(worldId, 0L);
        if (inFlight + sections.size() > MAX_INFLIGHT_SECTIONS_PER_WORLD
                || inFlightBytes + sections.size() * SECTION_FRAME_ESTIMATE > MAX_INFLIGHT_BYTES_PER_WORLD) {
            sendError(player, packet, "server_busy");
            return;
        }
        net.minecraft.server.MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        INFLIGHT_SECTIONS.merge(worldId, sections.size(), Integer::sum);
        INFLIGHT_BYTES.merge(worldId, sections.size() * SECTION_FRAME_ESTIMATE, Long::sum);
        EXTRACTIONS.put(key, new Extraction(server, world, player.getUuid(), worldId, packet.revision(), packet.clipId(),
                packet.requestId(), clip.source(), new ArrayDeque<>(sections)));
    }

    /** Horizontal and vertical sanity of a source box before its coordinates fold into integers:
     * finite, inside the horizontal guard, and a positive volume. / 源盒坐标折叠进整数前的水平与垂直
     * 健全性：有限、位于水平护栏内、体积为正。 */
    private static boolean boundsSane(Box box) {
        double[] corners = {box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ};
        for (double corner : corners) {
            if (!Double.isFinite(corner)) {
                return false;
            }
        }
        return Math.abs(box.minX) <= HORIZONTAL_ABS_MAX && Math.abs(box.maxX) <= HORIZONTAL_ABS_MAX
                && Math.abs(box.minZ) <= HORIZONTAL_ABS_MAX && Math.abs(box.maxZ) <= HORIZONTAL_ABS_MAX
                && box.getLengthX() > 0.0 && box.getLengthY() > 0.0 && box.getLengthZ() > 0.0;
    }

    private static UUID extractionKey(UUID playerId, String clipId) {
        return UUID.nameUUIDFromBytes((playerId + "/" + clipId).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static void sendError(ServerPlayerEntity player, MapSceneryRequestC2SPacket packet, String error) {
        NbtCompound frame = new NbtCompound();
        frame.putBoolean("last", true);
        frame.putString("error", error);
        frame.putLong("request_id", packet.requestId());
        ServerPlayNetworking.send(player, new MapScenerySectionS2CPacket(
                packet.worldId(), packet.revision(), packet.clipId(), frame));
    }

    /** Releases exactly one consumed section's share of the reservation. / 精确释放一个已消费 section 的预留份额。 */
    private static void releaseOne(Extraction extraction) {
        INFLIGHT_SECTIONS.computeIfPresent(extraction.worldId,
                (id, count) -> count - 1 <= 0 ? null : count - 1);
        INFLIGHT_BYTES.computeIfPresent(extraction.worldId,
                (id, bytes) -> bytes - SECTION_FRAME_ESTIMATE <= 0L ? null : bytes - SECTION_FRAME_ESTIMATE);
    }

    /** Releases the reservation share of every section still queued — the only release a cancelled or
     * finished extraction ever needs, because consumed sections already paid theirs back. / 释放仍在
     * 队列中的每个 section 的预留份额——取消或完成的提取只需要这一次释放，因为已消费的 section 早已
     * 各自归还。 */
    private static void releaseRemaining(Extraction extraction) {
        int remaining = extraction.queue.size();
        if (remaining <= 0) {
            return;
        }
        INFLIGHT_SECTIONS.computeIfPresent(extraction.worldId,
                (id, count) -> count - remaining <= 0 ? null : count - remaining);
        INFLIGHT_BYTES.computeIfPresent(extraction.worldId,
                (id, bytes) -> bytes - remaining * SECTION_FRAME_ESTIMATE <= 0L ? null
                        : bytes - remaining * SECTION_FRAME_ESTIMATE);
    }

    /** The absolute section coordinates the box spans, clamped to the world's vertical range and
     * ordered chunk-column-major — X then Z outer, Y inner — so consecutive sections share one chunk
     * and the single-ticket pipeline never thrashes. Sections entirely outside the world height never
     * enter the queue. / 盒跨越的绝对 section 坐标，钳制到世界垂直范围并按区块列主序——X 再 Z 为
     * 外层、Y 为内层——使连续 section 共享同一区块，单票据流水线绝不来回调换。完全处于世界高度
     * 之外的 section 绝不入队。 */
    static List<int[]> sectionsOf(Box box, int worldBottom, int worldTop) {
        List<int[]> sections = new ArrayList<>();
        int minSy = Math.max(floorSection(box.minY), floorSection(worldBottom));
        int maxSy = Math.min(floorSection(box.maxY - 1.0), floorSection(worldTop - 1.0));
        if (minSy > maxSy) return sections;
        int minSz = floorSection(box.minZ);
        int maxSz = floorSection(box.maxZ - 1.0);
        int minSx = floorSection(box.minX);
        int maxSx = floorSection(box.maxX - 1.0);
        for (int sx = minSx; sx <= maxSx; sx++) {
            for (int sz = minSz; sz <= maxSz; sz++) {
                for (int sy = minSy; sy <= maxSy; sy++) {
                    sections.add(new int[]{sx, sy, sz});
                    // One excess section is enough for the caller to reject this clip.
                    if (sections.size() > MAX_SECTIONS_PER_CLIP) return sections;
                }
            }
        }
        return sections;
    }

    private static int floorSection(double coordinate) {
        return (int) Math.floor(coordinate / 16.0);
    }

    /**
     * Packs one light level into a nibble array using the vanilla {@code ChunkNibbleArray} layout: the
     * even index occupies the low nibble of its byte, the odd index the high one — verified against the
     * decompiled {@code occupiesSmallerBits(i) = i & 1} shift of {@code 4 * that}. The renderer reads
     * the arrays through the very same vanilla class, so the two sides cannot drift apart.
     * 按原版 {@code ChunkNibbleArray} 布局把一个光照级别装进 nibble 数组：偶数索引占其字节的低
     * nibble，奇数索引占高 nibble——已对反编译的 {@code occupiesSmallerBits(i) = i & 1} 及其
     * {@code 4 * 该值} 位移求证。渲染器经由同一个原版类读取这些数组，两侧不可能漂移。
     */
    public static void packLightNibble(byte[] target, int index, int level) {
        int packed = index >> 1;
        int shift = (index & 1) * 4;
        target[packed] = (byte) ((target[packed] & ~(0xF << shift)) | ((level & 0xF) << shift));
    }

    private static void pumpExtractions() {
        if (EXTRACTIONS.isEmpty()) {
            return;
        }
        Map<Identifier, Integer> worldBudget = new ConcurrentHashMap<>();
        for (Iterator<Map.Entry<UUID, Extraction>> it = EXTRACTIONS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Extraction> entry = it.next();
            Extraction extraction = entry.getValue();
            if (!extraction.stillValid() || extraction.failed) {
                finish(extraction, it);
                continue;
            }
            extraction.resolvePendingChunk();
            if (extraction.failed) {
                finish(extraction, it);
                continue;
            }
            int remaining = worldBudget.computeIfAbsent(extraction.worldId, id -> SECTIONS_PER_TICK_PER_WORLD);
            int done = 0;
            while (done < SECTIONS_PER_TICK_PER_PLAYER && remaining > 0 && !extraction.queue.isEmpty()) {
                int[] section = extraction.queue.peek();
                Chunk chunk = extraction.readyChunk(section[0], section[2]);
                if (chunk == null) {
                    // The chunk is absent: schedule it once and wait — never block, never skip the
                    // material. The pump revisits this extraction next tick. / 区块缺失：排期一次并
                    // 等待——绝不阻塞，绝不跳过素材。泵下一刻重访该提取。
                    extraction.scheduleChunk();
                    break;
                }
                extraction.queue.poll();
                extraction.send(section, chunk);
                releaseOne(extraction);
                done++;
                remaining--;
            }
            worldBudget.put(extraction.worldId, remaining);
            if (extraction.queue.isEmpty()) {
                if (extraction.stillValid()) {
                    extraction.sendTerminal();
                }
                extraction.releaseTicket();
                it.remove();
            }
        }
    }

    private static void finish(Extraction extraction, Iterator<Map.Entry<UUID, Extraction>> it) {
        dispose(extraction);
        if (extraction.failed) {
            extraction.sendError("chunk_unavailable");
        }
        it.remove();
    }

    /** One extraction in flight. Server thread only — every field is confined to the tick pump, and the
     * chunk futures are only ever resolved there. / 一个在途提取。仅限服务端线程——所有字段都封闭在
     * tick 泵内，区块 future 也只在那里被解析。 */
    private static final class Extraction {
        final net.minecraft.server.MinecraftServer server;
        final ServerWorld world;
        final UUID playerId;
        final Identifier worldId;
        final long revision;
        final String clipId;
        final long requestId;
        final Box source;
        final Deque<int[]> queue;
        /** The chunk the currently consumed sections live in, resolved through the asynchronous loader. / 当前消费 section 所在的区块，经异步加载器解析。 */
        @Nullable Chunk currentChunk;
        long currentChunkKey = Long.MIN_VALUE;
        /** The ticket currently pinning that chunk for this extraction, or NONE while none is held. / 当前为该提取钉住该区块的票据位置，未持有时为 NONE。 */
        long ticketKey = Long.MIN_VALUE;
        final UUID ticketOwner = UUID.randomUUID();
        /** At most one load in flight per extraction; null while nothing is scheduled. / 每提取最多一个在途加载；无排期时为 null。 */
        @Nullable CompletableFuture<OptionalChunk<Chunk>> pendingLoad;
        long pendingLoadKey = Long.MIN_VALUE;
        boolean failed;

        Extraction(net.minecraft.server.MinecraftServer server, ServerWorld world, UUID playerId, Identifier worldId,
                   long revision, String clipId, long requestId, Box source, Deque<int[]> queue) {
            this.server = server;
            this.world = world;
            this.playerId = playerId;
            this.worldId = worldId;
            this.revision = revision;
            this.clipId = clipId;
            this.requestId = requestId;
            this.source = source;
            this.queue = queue;
        }

        private @Nullable ServerPlayerEntity player() {
            return server.getPlayerManager().getPlayer(playerId);
        }

        /** The extraction dies with its subject: a player who left, crossed worlds or whose revision went
         * stale never receives another frame. / 提取随其主体消亡：离开、跨世界或修订过期的玩家不再收到
         * 任何帧。 */
        boolean stillValid() {
            ServerPlayerEntity player = player();
            if (player == null || !player.getServerWorld().getRegistryKey().getValue().equals(worldId)) {
                return false;
            }
            return revision == MapEnvironmentService.currentRevision(worldId);
        }

        /** Pins one chunk with this extraction's own ticket; repeated pins of the same chunk simply
         * refresh its expiry. / 以本提取自有票据钉住一个区块；同一区块的重复钉入只是刷新其过期。 */
        void retainChunk(long chunkKey) {
            if (ticketKey == chunkKey) {
                world.getChunkManager().addTicket(Tickets.TYPE, new ChunkPos(chunkKey), Tickets.RADIUS, ticketOwner);
                return;
            }
            releaseTicket();
            world.getChunkManager().addTicket(Tickets.TYPE, new ChunkPos(chunkKey), Tickets.RADIUS, ticketOwner);
            ticketKey = chunkKey;
        }

        /** Releases the held ticket exactly once; a world that is already gone never hears about it
         * because its ticket manager died with it. / 精确一次释放持有的票据；已消亡的世界永远听不到
         * 这件事，因为它的票据管理器随它而死。 */
        void releaseTicket() {
            if (ticketKey == Long.MIN_VALUE) {
                return;
            }
            world.getChunkManager().removeTicket(Tickets.TYPE, new ChunkPos(ticketKey), Tickets.RADIUS, ticketOwner);
            ticketKey = Long.MIN_VALUE;
        }

        /** The chunk of one column when it is already resident; null while it is not — a miss never
         * triggers a synchronous load. A hit refreshes the ticket that keeps it lit. / 一列的区块已
         * 驻留时的区块本身；未驻留时为 null——缺失绝不触发同步加载。命中会刷新使其保持有光照的
         * 票据。 */
        @Nullable Chunk readyChunk(int chunkX, int chunkZ) {
            long key = ChunkPos.toLong(chunkX, chunkZ);
            if (currentChunk != null && currentChunkKey == key) {
                retainChunk(key);
                return currentChunk;
            }
            Chunk chunk = world.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
            if (chunk != null) {
                retainChunk(key);
                currentChunk = chunk;
                currentChunkKey = key;
            }
            return chunk;
        }

        /** Schedules the asynchronous load of the head section's chunk, pinned by the extraction's own
         * ticket and at most one future in flight. / 排期队首 section 区块的异步加载，由提取自有票据
         * 钉住且最多一个在途 future。 */
        void scheduleChunk() {
            if (pendingLoad != null || queue.isEmpty()) {
                return;
            }
            int[] head = queue.peek();
            pendingLoadKey = ChunkPos.toLong(head[0], head[2]);
            retainChunk(pendingLoadKey);
            pendingLoad = ((dev.caecorthus.sparkdlc.mixin.round.mapreset.SceneryChunkFutureInvoker) world.getChunkManager())
                    .sparkdlc$requestSceneryChunk(head[0], head[2], ChunkStatus.FULL, true);
        }

        /** Resolves a completed load into the cache or the failure flag; an unfinished one simply waits
         * for the next tick. The original future is never cancelled — only the reference is dropped,
         * because the vanilla chunk holder may share it with other consumers. / 把已完成的加载解析进
         * 缓存或失败标志；未完成的只是等待下一刻。原始 future 绝不被取消——只丢弃引用，因为原版
         * 区块持有者可能与其他消费者共享它。 */
        void resolvePendingChunk() {
            CompletableFuture<OptionalChunk<Chunk>> future = pendingLoad;
            if (future == null) return;
            if (!future.isDone()) {
                // Keep only this extraction's ticket alive while real IO is still outstanding.
                retainChunk(pendingLoadKey);
                return;
            }
            pendingLoad = null;
            OptionalChunk<Chunk> result;
            try {
                result = future.join();
            } catch (RuntimeException exception) {
                failed = true;
                return;
            }
            if (result == null || !result.isPresent()) {
                failed = true;
                return;
            }
            currentChunk = result.orElse(null);
            currentChunkKey = pendingLoadKey;
        }

        void send(int[] section, Chunk chunk) {
            ServerPlayerEntity player = player();
            if (player == null) {
                return;
            }
            // The pinned world — the extraction's world field — is the one the material lives in;
            // the player's world only ever matches it, proven by stillValid. / 钉住的世界——提取的
            // world 字段——是素材所在的世界；玩家的世界只可能与它一致，stillValid 已证明。
            int[] states = new int[4096];
            byte[] blockLight = new byte[2048];
            byte[] skyLight = new byte[2048];
            int air = Block.getRawIdFromState(Blocks.AIR.getDefaultState());
            int baseX = section[0] << 4;
            int baseY = section[1] << 4;
            int baseZ = section[2] << 4;
            ChunkLightingView blockLightView = world.getLightingProvider().get(LightType.BLOCK);
            ChunkLightingView skyLightView = world.getLightingProvider().get(LightType.SKY);
            BlockPos.Mutable pos = new BlockPos.Mutable();
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int index = (y << 8) | (z << 4) | x;
                        int absX = baseX + x;
                        int absY = baseY + y;
                        int absZ = baseZ + z;
                        boolean inside = absX >= source.minX && absX < source.maxX
                                && absY >= source.minY && absY < source.maxY
                                && absZ >= source.minZ && absZ < source.maxZ;
                        if (!inside) {
                            states[index] = air;
                            continue;
                        }
                        pos.set(absX, absY, absZ);
                        BlockState state = chunk.getBlockState(pos);
                        states[index] = Block.getRawIdFromState(state);
                        int block = blockLightView == null ? 0 : blockLightView.getLightLevel(pos) & 0xF;
                        int sky = skyLightView == null ? 0 : skyLightView.getLightLevel(pos) & 0xF;
                        packLightNibble(blockLight, index, block);
                        packLightNibble(skyLight, index, sky);
                    }
                }
            }
            NbtCompound frame = new NbtCompound();
            frame.putInt("sx", section[0]);
            frame.putInt("sy", section[1]);
            frame.putInt("sz", section[2]);
            frame.putIntArray("states", states);
            frame.putByteArray("block_light", blockLight);
            frame.putByteArray("sky_light", skyLight);
            frame.putLong("request_id", requestId);
            frame.putBoolean("last", false);
            ServerPlayNetworking.send(player, new MapScenerySectionS2CPacket(worldId, revision, clipId, frame));
        }

        void sendTerminal() {
            ServerPlayerEntity player = player();
            if (player == null) {
                return;
            }
            NbtCompound frame = new NbtCompound();
            frame.putBoolean("last", true);
            frame.putLong("request_id", requestId);
            ServerPlayNetworking.send(player, new MapScenerySectionS2CPacket(worldId, revision, clipId, frame));
        }

        void sendError(String error) {
            ServerPlayerEntity player = player();
            if (player == null) {
                return;
            }
            NbtCompound frame = new NbtCompound();
            frame.putBoolean("last", true);
            frame.putString("error", error);
            frame.putLong("request_id", requestId);
            ServerPlayNetworking.send(player, new MapScenerySectionS2CPacket(worldId, revision, clipId, frame));
        }
    }

    // =============================================================================================
    // Editing navigation / 编辑传送
    // =============================================================================================

    /**
     * Handles one navigation request. The destination never comes from the packet: SOURCE reads the
     * clip's box out of the authoritative draft and lands the operator beside it with a remembered
     * pose, CENTER lands them beside the configured display center, RETURN restores the remembered
     * pose and ends the inspection. Every gate — permission, session, world presence, revision,
     * existence, a closing handoff, world border — fails silently, like the workspace point navigation.
     * / 处理一次导航请求。目的地绝不来自数据包：SOURCE 从权威草稿读出片段盒并让操作者落在其旁、
     * 记忆姿态，CENTER 落在配置的播放中心旁，RETURN 恢复记忆姿态并结束观察。每道门——权限、会话、
     * 世界在场、修订、存在性、关闭交接、世界边界——都静默失败，与工作台点位导航一致。
     */
    public static void handleNavigate(ServerPlayerEntity player, MapSceneryNavigateC2SPacket packet) {
        if (!MapEditService.mayEdit(player) || MapEditService.isSwitching(player) || MapEditService.isClosing(player)) {
            return;
        }
        SlimeMapEdits.Session session = SlimeMapEdits.current(player);
        if (session == null || !session.ready() || session.world() != player.getServerWorld()
                || !session.mapId().equals(packet.mapId())) {
            return;
        }
        if (packet.revision() != SlimeMapEdits.configRevision(packet.mapId())) {
            return;
        }
        ServerWorld world = session.world();
        NativeSlimeWorld instance = NativeSlimeWorld.find(world);
        if (instance == null) {
            return;
        }
        MapSceneryConfig.Scene scene = MapSceneryConfig.read(instance.configDocument());
        switch (packet.action()) {
            case MapSceneryNavigateC2SPacket.SOURCE -> navigateToSource(player, world, scene, packet);
            case MapSceneryNavigateC2SPacket.CENTER -> navigateToCenter(player, world, scene);
            case MapSceneryNavigateC2SPacket.RETURN -> navigateBack(player, world);
            default -> {
            }
        }
    }

    private static void navigateToSource(ServerPlayerEntity player, ServerWorld world,
                                         MapSceneryConfig.Scene scene, MapSceneryNavigateC2SPacket packet) {
        MapSceneryConfig.Clip clip = null;
        for (MapSceneryConfig.Clip candidate : scene.clips()) {
            if (candidate.id().equals(packet.clipId())) {
                clip = candidate;
                break;
            }
        }
        if (clip == null || clip.source() == null) {
            return;
        }
        // The first entry into the material pins the observation pose; hopping between clips keeps the
        // original one, so RETURN always lands where the inspection actually started. / 首次进入素材
        // 钉住观察姿态；片段间跳转保留最初姿态，RETURN 因此总是落在观察真正开始的地方。
        REMEMBERED_POSES.computeIfAbsent(player.getUuid(), ignored -> new Pose(
                world.getRegistryKey().getValue(),
                player.getX(), player.getY(), player.getZ(), player.getYaw(), player.getPitch()));
        Box box = clip.source();
        double centerX = (box.minX + box.maxX) / 2.0;
        double centerZ = (box.minZ + box.maxZ) / 2.0;
        double faceZ = box.maxZ + 4.0;
        double ground = floorNear(world, centerX, box.maxY + 2.0, faceZ);
        teleport(player, world, centerX, ground, faceZ,
                yawFacing(centerX, faceZ, centerX, centerZ), 12.0f);
        ServerPlayNetworking.send(player, new MapSceneryViewS2CPacket(
                world.getRegistryKey().getValue(), true));
    }

    private static void navigateToCenter(ServerPlayerEntity player, ServerWorld world, MapSceneryConfig.Scene scene) {
        if (scene.center() == null) {
            return;
        }
        MapEditConfig.OrientedPos center = scene.center();
        double[] forward = MapSceneryTransform.forward(center.yaw());
        double x = center.x() - forward[0] * 10.0;
        double z = center.z() - forward[2] * 10.0;
        double ground = floorNear(world, x, center.y() + 6.0, z);
        teleport(player, world, x, ground, z, center.yaw(), center.pitch());
    }

    private static void navigateBack(ServerPlayerEntity player, ServerWorld world) {
        Pose pose = REMEMBERED_POSES.get(player.getUuid());
        if (pose == null || !pose.worldId().equals(world.getRegistryKey().getValue())) {
            return;
        }
        REMEMBERED_POSES.remove(player.getUuid());
        teleport(player, world, pose.x(), pose.y(), pose.z(), pose.yaw(), pose.pitch());
        ServerPlayNetworking.send(player, new MapSceneryViewS2CPacket(
                world.getRegistryKey().getValue(), false));
    }

    /** A safe stand height near one horizontal position: the highest solid ground under the probe,
     * or the probe itself over empty space — never inside a block, never below the world. / 一个水平
     * 位置附近的安全站立高度：探针下最高的实心地面，或在空处取探针本身——绝不在方块内，绝不低于世界。 */
    private static double floorNear(ServerWorld world, double x, double probeY, double z) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        pos.set((int) Math.floor(x), (int) Math.min(probeY, world.getTopY() - 1.0), (int) Math.floor(z));
        while (pos.getY() > world.getBottomY()) {
            if (!world.getBlockState(pos).isAir() && world.getBlockState(pos.up()).isAir()
                    && world.getBlockState(pos.up(2)).isAir()) {
                return pos.getY() + 1.0;
            }
            pos.setY(pos.getY() - 1);
        }
        return Math.max(probeY, world.getBottomY() + 1.0);
    }

    /** The Minecraft yaw looking from one point toward another. / 从一点望向另一点的 Minecraft yaw。 */
    private static float yawFacing(double fromX, double fromZ, double toX, double toZ) {
        double dx = toX - fromX;
        double dz = toZ - fromZ;
        if (dx == 0.0 && dz == 0.0) {
            return 0.0f;
        }
        return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
    }

    private static void teleport(ServerPlayerEntity player, ServerWorld world,
                                 double x, double y, double z, float yaw, float pitch) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch)
                || Math.abs(x) > 29999984 || Math.abs(z) > 29999984
                || y < world.getBottomY() || y >= world.getTopY()
                || !world.getWorldBorder().contains(BlockPos.ofFloored(x, y, z))) {
            return;
        }
        player.teleport(world, x, y, z, yaw, pitch);
        player.fallDistance = 0;
        player.getAbilities().flying = true;
        player.sendAbilitiesUpdate();
    }

    /** Test and debugging surface: whether the player has a remembered inspection pose. / 测试与调试表面：玩家是否有记忆的观察姿态。 */
    public static boolean hasRememberedPose(UUID playerId) {
        return REMEMBERED_POSES.containsKey(playerId);
    }
}
