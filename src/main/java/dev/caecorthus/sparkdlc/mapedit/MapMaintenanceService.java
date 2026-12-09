package dev.caecorthus.sparkdlc.mapedit;

import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceS2CPacket;
import dev.caecorthus.sparkdlc.round.mapreset.slime.MapImportScanStatus;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SourceMapRetirement;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side backend of the map maintenance protocol. The wiring (payload registration, the
 * receiver and the permission policy) is owned outside this class; the handler here re-validates
 * the administrator permission for every single packet, runs maintenance decisions on the server
 * thread and pushes every expensive verification onto the retirement worker — the server thread
 * only ever schedules futures and sends results.
 *
 * <p>Protocol states: {@code scanning} is the immediate acknowledgement of a scan request,
 * {@code done} a finished scan or inspection, {@code queued} a persisted retirement job,
 * {@code blocked} a verification with blocking reasons, {@code failed} an operational failure,
 * {@code idle} the absence of work. Results always return on the server thread.
 * 地图维护协议的服务端后端。接线（payload 注册、接收器、权限策略）在本类之外；此处的处理器逐包重新校验
 * 管理员权限，维护决策在服务器线程进行，一切昂贵核验推入退役 worker——服务器线程只挂接 future 与发送结果。
 */
public final class MapMaintenanceService {

    private MapMaintenanceService() {
    }

    /** The one permission check of the maintenance protocol: the shared admin node with its op fallback. */
    public static boolean mayMaintain(ServerPlayerEntity player) {
        return SparkDlcPermissions.admin().test(player.getCommandSource());
    }

    /**
     * Handles one maintenance request. Must run on the server thread (the receiver wiring
     * re-dispatches through {@code server.execute}, exactly like the map editor's packets).
     * Unauthorized packets are dropped silently, mirroring the editor's own hardening.
     */
    public static void handle(ServerPlayerEntity player, MapEditMaintenanceC2SPacket payload) {
        MinecraftServer server = player.getServer();
        if (server == null || !mayMaintain(player)) {
            return;
        }
        Identifier mapId = payload.mapId();
        switch (payload.action()) {
            case MapEditMaintenanceC2SPacket.SCAN -> handleScan(player, server, mapId);
            case MapEditMaintenanceC2SPacket.INSPECT_SOURCE -> handleInspect(player, server, mapId);
            case MapEditMaintenanceC2SPacket.SCHEDULE_RETIREMENT ->
                    handleSchedule(player, server, mapId, payload.confirmation());
            case MapEditMaintenanceC2SPacket.ENABLE_VOTING, MapEditMaintenanceC2SPacket.DISABLE_VOTING -> {
                NbtCompound result = updateVoteAvailability(server, mapId, payload.action() == MapEditMaintenanceC2SPacket.ENABLE_VOTING);
                send(player, mapId, result);
                MapEditService.broadcastMapList(server);
            }
            default -> {
                // The bounded codec rejects unknown actions before this point; stay inert regardless.
            }
        }
    }

    // -----------------------------------------------------------------------------------------
    // Scan
    // -----------------------------------------------------------------------------------------

    /** Trusted server-thread entry; the packet handler checks administrator permission before calling. */
    public static NbtCompound updateVoteAvailability(MinecraftServer server, Identifier mapId, boolean enabled) {
        if (!server.isOnThread()) throw new IllegalStateException("Map availability must change on the server thread");
        boolean registered = dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.entryOf(mapId) != null;
        boolean closed = dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.isClosed(server, mapId);
        List<String> problems = new java.util.ArrayList<>();
        if (!registered && (!enabled || !closed)) problems.add("UNKNOWN_MAP");
        else if (enabled && registered) {
            for (var problem : SlimeMapImports.validateOpen(server, mapId)) problems.add(problem.name());
            if (!problems.isEmpty()) SlimeMapImports.requestRecheck();
        }
        if (problems.isEmpty()) {
            if (enabled) dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.open(server, mapId);
            else dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.close(server, mapId);
        }
        NbtCompound info = maintenanceInfo(problems.isEmpty() ? "done" : "blocked", "", 0, problems, null, false);
        info.putString("operation", "voteControl");
        info.putBoolean("voteClosed", dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.isClosed(server, mapId));
        return info;
    }

    private static void handleScan(ServerPlayerEntity player, MinecraftServer server, Identifier echo) {
        send(player, echo, maintenanceInfo("scanning", "import scan requested", 0, List.of(), null,
                retiredState(server, echo)));
        SlimeMapImports.requestScan(server).whenComplete((tallies, failure) -> server.execute(() -> {
            if (failure != null) {
                send(player, echo, maintenanceInfo("failed",
                        failureMessage(failure), 0, List.of(), null, retiredState(server, echo)));
                return;
            }
            send(player, echo, maintenanceInfo("done", scanMessage(tallies), 0, tallies.failures(), tallies,
                    retiredState(server, echo)));
            MapEditService.broadcastMapList(server);
        }));
    }

    private static boolean retiredState(MinecraftServer server, Identifier map) {
        try {
            return SourceMapRetirement.isRetired(server, map);
        } catch (RuntimeException unknown) {
            return false;
        }
    }

    private static String scanMessage(MapImportScanStatus tallies) {
        return "scan batch complete: " + tallies.scanned() + " committed input(s), " + tallies.queued()
                + " newly queued, " + tallies.imported() + " imported, " + tallies.failed() + " failed";
    }

    // -----------------------------------------------------------------------------------------
    // Inspect / schedule
    // -----------------------------------------------------------------------------------------

    private static void handleInspect(ServerPlayerEntity player, MinecraftServer server, Identifier mapId) {
        SourceMapRetirement.inspect(server, mapId).whenComplete((inspection, failure) -> server.execute(() -> {
            if (failure != null) {
                send(player, mapId, maintenanceInfo("failed", failureMessage(failure), 0, List.of(), null,
                        retiredState(server, mapId)));
                return;
            }
            send(player, mapId, inspectionInfo(inspection, server, false));
        }));
    }

    private static void handleSchedule(ServerPlayerEntity player, MinecraftServer server, Identifier mapId,
                                       String confirmation) {
        SourceMapRetirement.schedule(server, mapId, confirmation).whenComplete((inspection, failure) -> server.execute(() -> {
            if (failure != null) {
                send(player, mapId, maintenanceInfo("failed", failureMessage(failure), 0, List.of(), null,
                        retiredState(server, mapId)));
                return;
            }
            send(player, mapId, inspectionInfo(inspection, server, true));
        }));
    }

    /**
     * The frozen result shape of one inspection: {@code blocked} when blocking reasons exist,
     * {@code failed} when the verification itself broke, {@code done} for a clean read-only
     * inspection and {@code queued} once the retirement is persisted (or was already pending).
     */
    private static NbtCompound inspectionInfo(SourceMapRetirement.Inspection inspection, MinecraftServer server,
                                              boolean scheduled) {
        String state;
        String message;
        if (inspection.failure() != null) {
            state = "failed";
            message = "verification failed: " + inspection.failure();
        } else if (!inspection.blocking().isEmpty()) {
            state = "blocked";
            message = inspection.blocking().size() + " blocking reason(s); retirement refused";
        } else if (scheduled) {
            state = "queued";
            message = "retirement scheduled: " + inspection.deletableBytes()
                    + " bytes reclaimable in " + inspection.deletableFiles()
                    + " file(s); deletion happens at the next shutdown or startup";
        } else {
            state = "done";
            message = "verification clean: " + inspection.deletableFiles() + " file(s), "
                    + inspection.deletableBytes() + " bytes reclaimable across "
                    + inspection.templateEntries() + " verified template entries";
        }
        List<String> reasons = new java.util.ArrayList<>(inspection.blocking());
        reasons.addAll(inspection.notes());
        NbtCompound info = maintenanceInfo(state, message, inspection.bytes(), reasons, null,
                retiredState(server, inspection.map()));
        if (inspection.revision() != null) info.putString("templateRevision", inspection.revision());
        if (inspection.probe() != null) {
            NbtCompound probe = new NbtCompound();
            probe.putBoolean("ok", inspection.probe().ok());
            probe.putInt("chunksVerified", inspection.probe().chunksVerified());
            if (inspection.probe().detail() != null) probe.putString("detail", inspection.probe().detail());
            info.put("runtimeProbe", probe);
        }
        return info;
    }

    private static String failureMessage(Throwable failure) {
        Throwable cause = failure instanceof java.util.concurrent.CompletionException && failure.getCause() != null
                ? failure.getCause() : failure;
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    // -----------------------------------------------------------------------------------------
    // Result shape (frozen protocol)
    // -----------------------------------------------------------------------------------------

    /**
     * Builds the maintenance info compound in exactly the frozen protocol shape:
     * {@code state}/{@code message}/{@code bytes}/{@code reasons} always present, the optional
     * {@code scan} compound with its four tallies only when a scan completed, and
     * {@code sourceRetired} mirroring the durable flag. Package-visible for the protocol tests.
     */
    public static NbtCompound maintenanceInfo(String state, String message, long bytes, List<String> reasons,
                                              @Nullable MapImportScanStatus scan, boolean sourceRetired) {
        NbtCompound info = new NbtCompound();
        info.putString("state", state);
        info.putString("message", message);
        info.putLong("bytes", bytes);
        NbtList list = new NbtList();
        for (String reason : reasons) {
            list.add(NbtString.of(reason));
        }
        info.put("reasons", list);
        if (scan != null) {
            NbtCompound scanTag = new NbtCompound();
            scanTag.putInt("scanned", scan.scanned());
            scanTag.putInt("imported", scan.imported());
            scanTag.putInt("failed", scan.failed());
            scanTag.putInt("queued", scan.queued());
            NbtList failureLines = new NbtList();
            for (String line : scan.failures()) {
                failureLines.add(NbtString.of(line));
            }
            scanTag.put("failures", failureLines);
            info.put("scan", scanTag);
        }
        info.putBoolean("sourceRetired", sourceRetired);
        return info;
    }

    private static void send(ServerPlayerEntity player, Identifier mapId, NbtCompound info) {
        try {
            ServerPlayNetworking.send(player, new MapEditMaintenanceS2CPacket(mapId, info));
        } catch (IllegalStateException disconnected) {
            // A player who dropped mid-verification has no use for the answer; the editor's own
            // workspace sender swallows the same exception for the same reason.
        }
    }
}
