package dev.caecorthus.sparkdlc.mapedit;

import dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditRepairC2SPacket;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SceneryChunkFutureInvoker;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapRepair;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.OptionalChunk;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;

/** Server-authoritative repair operations; raw archived positions never arrive from the client. */
public final class MapRepairService {
    private static final ChunkTicketType<UUID> TICKET = ChunkTicketType.create("sparkdlc_map_repair", UUID::compareTo, 40);
    private static final Map<UUID, Operation> OPERATIONS = new LinkedHashMap<>();
    private static final Map<Identifier, Operation> WRITERS = new LinkedHashMap<>();
    private record Cached(ServerWorld world, SlimeMapEdits.RepairSnapshot snapshot) { }
    private static final Map<Identifier, Cached> CACHE = new LinkedHashMap<>();
    private static MinecraftServer owner;
    private static boolean registered;

    private MapRepairService() { }

    public static void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(MapRepairService::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> { if (owner == server) dispose(); });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Operation operation = OPERATIONS.get(handler.player.getUuid());
            if (operation != null) finish(operation, error("canceled", "Repair session disconnected"));
        });
    }

    public static boolean busy(Identifier map) { return WRITERS.containsKey(map); }

    public static void handle(ServerPlayerEntity player, MapEditRepairC2SPacket request) {
        if (!MapMaintenanceService.mayMaintain(player)) return;
        CompletableFuture<NbtCompound> future = request(player, request);
        if (!future.isDone()) send(player, request.mapId(), envelope(request, "working", null));
        future.whenComplete((result, failure) -> send(player, request.mapId(), failure == null ? result
                : envelope(request, "failed", error("load_failed", failure.getMessage()))));
    }

    /** Public protocol seam used by native tests as well as the authorized packet handler. */
    public static CompletableFuture<NbtCompound> request(ServerPlayerEntity player, MapEditRepairC2SPacket request) {
        MinecraftServer server = player.getServer();
        if (server == null || !server.isOnThread()) return CompletableFuture.completedFuture(
                envelope(request, "failed", error("no_session", "Repair requires the server thread")));
        if (!MapMaintenanceService.mayMaintain(player)) return CompletableFuture.completedFuture(
                envelope(request, "failed", error("unauthorized", "Administrator permission is required")));
        if (owner != server) { dispose(); owner = server; }
        SlimeMapEdits.Session session = SlimeMapEdits.current(player);
        if (session == null || !session.ready() || session.closed() || !session.mapId().equals(request.mapId())
                || session.world() != player.getServerWorld()) return CompletableFuture.completedFuture(
                        envelope(request, "failed", error("no_session", "Enter this map's editing copy first")));
        if (request.action() != MapEditRepairC2SPacket.QUERY && !session.baseRevision().equals(request.baseRevision()))
            return CompletableFuture.completedFuture(envelope(request, "failed", error("stale", "Refresh the repair report")));
        if (OPERATIONS.containsKey(player.getUuid()) || (modifies(request) && WRITERS.containsKey(request.mapId()))
                || SlimeMapEdits.publishInFlight(request.mapId()) || SlimeMapEdits.resetInFlight(request.mapId()))
            return CompletableFuture.completedFuture(envelope(request, "failed", error("busy", "Another map operation is still running")));
        if (modifies(request) && !request.confirmed()) return CompletableFuture.completedFuture(
                envelope(request, "failed", error("confirmation", "Confirm the affected positions and replacement before applying")));
        BlockState replacement = null;
        if (modifies(request)) {
            Identifier id = Identifier.tryParse(ignores(request) ? "minecraft:air" : request.blockId());
            Block block = id == null ? null : Registries.BLOCK.getOrEmpty(id).orElse(null);
            if (block == null || (!ignores(request) && block.getDefaultState().isAir())
                    || Registries.BLOCK.getId(block).toString().equals(SlimeMapRepair.PLACEHOLDER_ID))
                return CompletableFuture.completedFuture(envelope(request, "failed", error("invalid_target", "Choose a registered replacement other than the repair marker")));
            replacement = block.getDefaultState();
        }
        Operation operation = new Operation(player, session, request, replacement);
        OPERATIONS.put(player.getUuid(), operation);
        if (modifies(request)) WRITERS.put(request.mapId(), operation);
        Cached cached = CACHE.get(request.mapId());
        if (cached != null && cached.world() == session.world() && cached.snapshot().baseRevision().equals(session.baseRevision())
                && cached.snapshot().savedGeneration() == SlimeMapEdits.repairSavedGeneration(request.mapId())) {
            prepare(operation, cached.snapshot(), null);
        } else {
            SlimeMapEdits.repairSnapshot(request.mapId()).whenComplete((snapshot, failure) -> server.execute(() ->
                    prepare(operation, snapshot, failure)));
        }
        return operation.future;
    }

    private static void prepare(Operation operation, SlimeMapEdits.RepairSnapshot snapshot, Throwable failure) {
        if (OPERATIONS.get(operation.player.getUuid()) != operation) return;
        if (!valid(operation)) { finish(operation, error("canceled", "The editing membership or revision changed")); return; }
        if (failure != null) {
            Throwable cause = failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
            finish(operation, error("load_failed", cause.getMessage())); return;
        }
        operation.snapshot = snapshot;
        CACHE.remove(operation.request.mapId());
        CACHE.put(operation.request.mapId(), new Cached(operation.world, snapshot));
        while (CACHE.size() > 4) CACHE.remove(CACHE.keySet().iterator().next());
        if (!snapshot.summary().getBoolean("repair")) { finish(operation, error("not_repair", "This map has no repair ledger")); return; }
        if (operation.request.action() == MapEditRepairC2SPacket.QUERY) { finish(operation, null); return; }
        if (operation.request.group() < 0 || operation.request.group() >= snapshot.ledger().getList("groups", NbtElement.COMPOUND_TYPE).size()) {
            finish(operation, error("out_of_range", "Select a current repair group")); return;
        }
        try { operation.positions = SlimeMapRepair.positions(snapshot.ledger(), operation.request.group()); }
        catch (RuntimeException invalid) { finish(operation, error("out_of_range", "Select a current repair group")); return; }
        if (modifies(operation.request) && operation.request.blockId().isBlank()
                && !ignores(operation.request)) {
            finish(operation, error("invalid_target", "Choose an explicit replacement block")); return;
        }
        boolean all = operation.request.action() == MapEditRepairC2SPacket.REPLACE_ALL || operation.request.action() == MapEditRepairC2SPacket.IGNORE_ALL;
        int index = operation.request.index();
        if (all) { operation.cursor = 0; operation.end = operation.positions.length; }
        else if (index >= 0 && index < operation.positions.length) { operation.cursor = index; operation.end = index + 1; }
        else { finish(operation, error("out_of_range", "Select a position from the server repair ledger")); return; }
        operation.total = operation.end - operation.cursor;
    }

    public static void tick(MinecraftServer server) {
        if (owner != server) return;
        CACHE.entrySet().removeIf(entry -> dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.find(entry.getValue().world()) == null);
        for (Operation operation : new ArrayList<>(OPERATIONS.values())) {
            if (!valid(operation)) { finish(operation, error("canceled", "The editing membership, world or revision changed")); continue; }
            if (System.nanoTime() - operation.started > 120_000_000_000L && operation.snapshot == null) {
                finish(operation, error("load_failed", "Repair ledger loading timed out")); continue;
            }
            if (operation.snapshot == null) continue;
            long deadline = System.nanoTime() + 2_000_000L;
            int steps = 0;
            try {
                while (operation.cursor < operation.end && steps++ < 32 && System.nanoTime() < deadline) {
                    BlockPos position = BlockPos.fromLong(operation.positions[operation.cursor]);
                    if (position.getY() < operation.world.getBottomY() || position.getY() >= operation.world.getTopY()
                            || !operation.world.getWorldBorder().contains(position)) {
                        finish(operation, error("out_of_range", "Repair position is outside this world's editable bounds")); break;
                    }
                    if (!operation.ready(position)) break;
                    if (operation.request.action() == MapEditRepairC2SPacket.LOCATE) {
                        if (!locate(operation, position)) finish(operation, error("no_safe_position", "No collision-free nearby viewing position was found"));
                        else finish(operation, null);
                        break;
                    }
                    BlockState before = operation.world.getBlockState(position);
                    if (!Registries.BLOCK.getId(before.getBlock()).toString().equals(SlimeMapRepair.PLACEHOLDER_ID)) {
                        operation.skipped++;
                    } else {
                        try (var ignored = MapEditChangeLedger.begin(operation.player)) {
                            operation.world.removeBlockEntity(position);
                            if (operation.world.setBlockState(position, operation.replacement, Block.NOTIFY_LISTENERS)) operation.changed++;
                            else operation.skipped++;
                        }
                    }
                    operation.cursor++;
                }
                if (OPERATIONS.get(operation.player.getUuid()) != operation) continue;
                if (operation.cursor >= operation.end) finish(operation, null);
                else if (++operation.progressTicks % 10 == 0) send(operation.player, operation.request.mapId(), operation.info("working", null));
            } catch (RuntimeException failure) { finish(operation, error("load_failed", failure.getMessage())); }
        }
    }

    private static boolean locate(Operation operation, BlockPos target) {
        if (!operation.player.getAbilities().allowFlying) return false;
        ChunkPos chunk = new ChunkPos(target);
        for (int dy : new int[]{1, 3, 5, 8}) for (int dx : new int[]{-2, 0, 2}) for (int dz : new int[]{-2, 0, 2}) {
            int x = Math.max(chunk.getStartX() + 1, Math.min(chunk.getEndX() - 1, target.getX() + dx));
            int z = Math.max(chunk.getStartZ() + 1, Math.min(chunk.getEndZ() - 1, target.getZ() + dz));
            int y = target.getY() + dy;
            if (y <= operation.world.getBottomY() || y + operation.player.getHeight() >= operation.world.getTopY()) continue;
            BlockPos feet = new BlockPos(x, y, z);
            if (!operation.world.getWorldBorder().contains(feet) || !operation.world.getFluidState(feet).isEmpty()
                    || !operation.world.getFluidState(feet.up()).isEmpty()) continue;
            double half = operation.player.getWidth() / 2.0;
            Box box = new Box(x + .5 - half, y, z + .5 - half, x + .5 + half, y + operation.player.getHeight(), z + .5 + half);
            if (!operation.world.isSpaceEmpty(operation.player, box)) continue;
            operation.player.teleport(operation.world, x + .5, y, z + .5, operation.player.getYaw(), operation.player.getPitch());
            operation.player.fallDistance = 0;
            operation.player.getAbilities().flying = true;
            operation.player.sendAbilitiesUpdate();
            NbtCompound focus = new NbtCompound();
            focus.putString("world", operation.world.getRegistryKey().getValue().toString());
            focus.putInt("x", target.getX()); focus.putInt("y", target.getY()); focus.putInt("z", target.getZ());
            focus.putInt("group", operation.request.group()); focus.putInt("index", operation.request.index());
            operation.focus = focus;
            return true;
        }
        return false;
    }

    private static boolean valid(Operation operation) {
        SlimeMapEdits.Session current = SlimeMapEdits.current(operation.player);
        return owner == operation.player.getServer() && current == operation.session && current.ready() && !current.closed()
                && current.world() == operation.world && operation.player.getServerWorld() == operation.world
                && current.baseRevision().equals(operation.revision) && MapMaintenanceService.mayMaintain(operation.player)
                && !SlimeMapEdits.publishInFlight(operation.request.mapId()) && !SlimeMapEdits.resetInFlight(operation.request.mapId());
    }

    private static void finish(Operation operation, NbtCompound failure) {
        if (!OPERATIONS.remove(operation.player.getUuid(), operation)) return;
        WRITERS.remove(operation.request.mapId(), operation);
        operation.releaseTicket();
        if (operation.changed > 0) CACHE.remove(operation.request.mapId());
        operation.future.complete(operation.info(failure == null ? "done" : "failed", failure));
    }

    private static void dispose() {
        for (Operation operation : new ArrayList<>(OPERATIONS.values())) finish(operation, error("canceled", "Repair service stopped"));
        OPERATIONS.clear(); WRITERS.clear(); CACHE.clear(); owner = null;
    }

    private static boolean modifies(MapEditRepairC2SPacket request) { return request.action() >= MapEditRepairC2SPacket.REPLACE_ONE; }
    private static boolean ignores(MapEditRepairC2SPacket request) { return request.action() == MapEditRepairC2SPacket.IGNORE_ONE || request.action() == MapEditRepairC2SPacket.IGNORE_ALL; }

    private static NbtCompound error(String key, String message) {
        NbtCompound result = new NbtCompound(); result.putString("error", key);
        if (message != null) result.putString("message", message); return result;
    }

    private static NbtCompound envelope(MapEditRepairC2SPacket request, String state, NbtCompound extra) {
        NbtCompound result = extra == null ? new NbtCompound() : extra.copy();
        result.putString("operation", "repair"); result.putLong("requestId", request.requestId());
        result.putString("baseRevision", request.baseRevision()); result.putString("state", state);
        return result;
    }

    private static void send(ServerPlayerEntity player, Identifier mapId, NbtCompound info) {
        try {
            if (ServerPlayNetworking.canSend(player, MapEditMaintenanceS2CPacket.ID))
                ServerPlayNetworking.send(player, new MapEditMaintenanceS2CPacket(mapId, info));
        } catch (IllegalStateException ignored) { /* Fake-player native tests have no network addon. */ }
    }

    private static final class Operation {
        final ServerPlayerEntity player;
        final SlimeMapEdits.Session session;
        final ServerWorld world;
        final String revision;
        final MapEditRepairC2SPacket request;
        final BlockState replacement;
        final UUID ticketId = UUID.randomUUID();
        final CompletableFuture<NbtCompound> future = new CompletableFuture<>();
        final long started = System.nanoTime();
        SlimeMapEdits.RepairSnapshot snapshot;
        long[] positions;
        int cursor, end, total, changed, skipped, progressTicks;
        ChunkPos ticket;
        Chunk loaded;
        CompletableFuture<OptionalChunk<Chunk>> loading;
        long loadingStarted;
        NbtCompound focus;

        Operation(ServerPlayerEntity player, SlimeMapEdits.Session session, MapEditRepairC2SPacket request, BlockState replacement) {
            this.player = player; this.session = session; this.world = session.world();
            this.revision = session.baseRevision(); this.request = request; this.replacement = replacement;
        }

        boolean ready(BlockPos position) {
            ChunkPos required = new ChunkPos(position);
            if (!required.equals(ticket)) {
                releaseTicket(); ticket = required;
            }
            world.getChunkManager().addTicket(TICKET, required, 0, ticketId);
            if (loaded != null) return true;
            loaded = world.getChunk(required.x, required.z, ChunkStatus.FULL, false);
            if (loaded != null) return true;
            if (loading == null) {
                loadingStarted = System.nanoTime();
                loading = ((SceneryChunkFutureInvoker) world.getChunkManager())
                        .sparkdlc$requestSceneryChunk(required.x, required.z, ChunkStatus.FULL, true);
            }
            if (!loading.isDone()) {
                if (System.nanoTime() - loadingStarted > 60_000_000_000L) throw new IllegalStateException("Repair chunk loading timed out");
                return false;
            }
            loaded = loading.join().orElse(null);
            if (loaded == null) throw new IllegalStateException("Repair chunk could not be loaded");
            loading = null;
            return true;
        }

        void releaseTicket() {
            if (ticket != null) world.getChunkManager().removeTicket(TICKET, ticket, 0, ticketId);
            ticket = null; loaded = null; loading = null;
        }

        NbtCompound info(String state, NbtCompound extra) {
            NbtCompound result = envelope(request, state, extra);
            result.putString("baseRevision", revision);
            if (snapshot != null) result.put("repair", snapshot.summary().copy());
            result.putInt("changed", changed); result.putInt("skipped", skipped); result.putInt("total", total);
            result.putBoolean("saveRequired", changed > 0);
            if (focus != null) result.put("focus", focus.copy());
            return result;
        }
    }
}
