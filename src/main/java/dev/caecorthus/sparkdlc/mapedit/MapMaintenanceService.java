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
 * {@code done} a finished scan, inspection or source cleanup, {@code queued} legacy queued work,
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

    public static void handle(ServerPlayerEntity player, MapEditMaintenanceC2SPacket payload) {
        MinecraftServer server = player.getServer();
        if (server == null || !mayMaintain(player)) return;
        Identifier mapId = payload.mapId();
        long requestId = payload.requestId();
        switch (payload.action()) {
            case MapEditMaintenanceC2SPacket.SCAN -> handleScan(player, server, mapId, requestId);
            case MapEditMaintenanceC2SPacket.INSPECT_SOURCE -> handleInspect(player, server, mapId, requestId);
            case MapEditMaintenanceC2SPacket.SCHEDULE_RETIREMENT ->
                    handleRetirement(player, server, mapId, payload.confirmation(), requestId);
            case MapEditMaintenanceC2SPacket.SOURCE_CATALOG -> handleCatalog(player, server, mapId, requestId);
            case MapEditMaintenanceC2SPacket.ADAPT_LEGACY_TMM ->
                    handleLegacyAdaptation(player, server, mapId, payload.confirmation(), requestId);
            case MapEditMaintenanceC2SPacket.CREATE_REPAIR ->
                    handleRepairCopy(player, server, mapId, payload.confirmation(), requestId);
            case MapEditMaintenanceC2SPacket.IMPORT_SOURCE ->
                    handleSourceImport(player, server, mapId, payload.confirmation(), requestId);
            case MapEditMaintenanceC2SPacket.ENABLE_VOTING, MapEditMaintenanceC2SPacket.DISABLE_VOTING -> {
                NbtCompound result = updateVoteAvailability(server, mapId, payload.action() == MapEditMaintenanceC2SPacket.ENABLE_VOTING);
                send(player, mapId, result, requestId, "voteControl");
                MapEditService.broadcastMapList(server);
            }
            default -> { }
        }
    }

    public static void handleInbox(ServerPlayerEntity player, dev.caecorthus.sparkdlc.mapedit.net.MapImportRequestC2SPacket request) {
        var server=player.getServer();if(server==null||!mayMaintain(player)||server.getPlayerManager().getPlayer(player.getUuid())!=player)return;
        boolean recheck=request.action()==dev.caecorthus.sparkdlc.mapedit.net.MapImportRequestC2SPacket.RECHECK;
        String operation=recheck?"recheck":request.action()==dev.caecorthus.sparkdlc.mapedit.net.MapImportRequestC2SPacket.RETRY?"inboxRetry":"inboxImport";
        send(player,request.outputMap(),maintenanceInfo("queued","Map operation queued",0,List.of(),null,false),request.requestId(),operation);
        var future=recheck?SlimeMapImports.requestMapRecheck(server,request.outputMap()):SlimeMapImports.requestInboxImport(server,request.token(),request.outputMap());
        future.whenComplete((result,failure)->server.execute(()->{
            if(server.getPlayerManager().getPlayer(player.getUuid())!=player)return;
            var info=maintenanceInfo(failure==null?"done":"failed",failure==null?result.getString("message"):failureMessage(failure),0,failure==null?List.of():List.of(failureMessage(failure)),null,false);
            if(result!=null){info.putString("importMap",result.getString("importMap"));info.putString("importState",result.getString("importState"));}
            send(player,request.outputMap(),info,request.requestId(),operation);MapEditService.broadcastMapList(server);
        }));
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
        // Not validated under the old rounds: they play a map in its own dimension, so its published template has no
        // say there, and the editing service that reads it is stopped.
        // 旧版开局下不做校验：对局在地图自己的维度里进行，已发布的模板在那里不起作用，读取它的编辑服务也已停止。
        if (!registered && (!enabled || !closed)) problems.add("UNKNOWN_MAP");
        else if (enabled && registered && !dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode.enabled(server)) {
            for (var problem : SlimeMapImports.validateOpen(server, mapId)) problems.add(problem.name());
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

    private static void handleSourceImport(ServerPlayerEntity player, MinecraftServer server,
            Identifier source, String confirmation, long requestId) {
        send(player, source, maintenanceInfo("scanning", "Checking source terrain and preparing a template", 0,
                List.of(), null, retiredState(server, source)), requestId, "importSource");
        SlimeMapImports.requestSourceImport(server, source, confirmation).whenComplete((result, failure) -> server.execute(() -> {
            NbtCompound info = maintenanceInfo(failure == null ? "done" : "failed",
                    failure == null ? "Source template imported; original terrain preserved" : failureMessage(failure),
                    0, failure == null ? List.of() : List.of(failureMessage(failure)), null, retiredState(server, source));
            if (failure == null) {
                info.putString("importMap", result.getString("importMap"));
                info.putString("importState", result.getString("importState"));
                info.put("diagnostics", result.getCompound("diagnostics").copy());
            }
            send(player, source, info, requestId, "importSource");
            MapEditService.broadcastMapList(server);
        }));
    }

    private static void handleRepairCopy(ServerPlayerEntity player, MinecraftServer server,
            Identifier source, String confirmation, long requestId) {
        send(player, source, maintenanceInfo("scanning", "Preparing a preserved-data repair copy", 0, List.of(), null,
                retiredState(server, source)), requestId, "repairCopy");
        SlimeMapImports.requestRepairCopy(server, source, confirmation).whenComplete((result, failure) -> {
            if (failure != null) {
                send(player, source, maintenanceInfo("failed", failureMessage(failure), 0,
                        List.of(failureMessage(failure)), null, retiredState(server, source)), requestId, "repairCopy");
            } else {
                NbtCompound info = maintenanceInfo("done", "Repair copy created; original source preserved", 0,
                        List.of(), null, retiredState(server, source));
                info.putString("repairMap", result.getString("repairMap"));
                info.put("repair", result.getCompound("repair").copy());
                send(player, source, info, requestId, "repairCopy");
                MapEditService.broadcastMapList(server);
            }
        });
    }

    private static void handleLegacyAdaptation(ServerPlayerEntity player, MinecraftServer server,
            Identifier source, String confirmation, long requestId) {
        send(player, source, maintenanceInfo("scanning", "Generating an independent adapted map", 0, List.of(), null,
                retiredState(server, source)), requestId, "adapt");
        SlimeMapImports.requestAdaptation(server, source, confirmation).whenComplete((result, failure) -> {
            if (failure != null) {
                send(player, source, maintenanceInfo("failed", failureMessage(failure), 0,
                        List.of(failureMessage(failure)), null, retiredState(server, source)), requestId, "adapt");
                return;
            }
            NbtCompound info = maintenanceInfo("done", "Adapted copy generated; source preserved", 0,
                    List.of(), null, retiredState(server, source));
            info.putString("adaptedMap", result.getString("adaptedMap"));
            info.put("adaptation", result.getCompound("adaptation").copy());
            send(player, source, info, requestId, "adapt");
            MapEditService.broadcastMapList(server);
        });
    }

    private static void handleScan(ServerPlayerEntity player, MinecraftServer server, Identifier echo, long requestId) {
        send(player, echo, maintenanceInfo("scanning", "import scan requested", 0, List.of(), null,
                retiredState(server, echo)), requestId, "scan");
        SlimeMapImports.requestScan(server).whenComplete((tallies, failure) -> server.execute(() -> {
            if (failure != null) {
                send(player, echo, maintenanceInfo("failed", failureMessage(failure), 0, List.of(), null,
                        retiredState(server, echo)), requestId, "scan");
                return;
            }
            send(player, echo, maintenanceInfo("done", scanMessage(tallies), 0, tallies.failures(), tallies,
                    retiredState(server, echo)), requestId, "scan");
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
    // Inspect / immediate cleanup
    // -----------------------------------------------------------------------------------------

    private static void handleInspect(ServerPlayerEntity player, MinecraftServer server, Identifier mapId, long requestId) {
        send(player, mapId, maintenanceInfo("scanning", "checking source and template", 0, List.of(), null,
                retiredState(server, mapId)), requestId, "inspect");
        SourceMapRetirement.inspect(server, mapId).whenComplete((inspection, failure) -> server.execute(() -> {
            if (failure != null) {
                send(player, mapId, maintenanceInfo("failed", failureMessage(failure), 0, List.of(), null,
                        retiredState(server, mapId)), requestId, "inspect");
                return;
            }
            send(player, mapId, inspectionInfo(inspection, server, false), requestId, "inspect");
        }));
    }

    private static void handleCatalog(ServerPlayerEntity player, MinecraftServer server, Identifier echo, long requestId) {
        SourceMapRetirement.catalog(server).whenComplete((sources, failure) -> server.execute(() -> {
            if (failure != null) {
                send(player, echo, maintenanceInfo("failed", failureMessage(failure), 0, List.of(), null, false), requestId, "catalog");
                return;
            }
            send(player, echo, catalogInfo(sources), requestId, "catalog");
        }));
    }

    static NbtCompound catalogInfo(List<SourceMapRetirement.SourceInfo> sources) {
        NbtCompound info = maintenanceInfo("done", "source directory inventory complete", 0, List.of(), null, false);
        NbtList entries = new NbtList();
        long totalBytes = 0;
        for (var source : sources) {
            NbtCompound entry = new NbtCompound();
            entry.putString("mapId", source.map().toString());
            var registered = dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.entryOf(source.map());
            entry.putString("name", registered == null ? source.map().toString() : registered.displayName());
            entry.putLong("sourceBytes", source.bytes()); entry.putInt("sourceFiles", source.files());
            entry.putBoolean("sourceRetired", source.retired()); entry.putBoolean("sourceTemplate", source.hasTemplate());
            entry.putBoolean("sourceLoaded", source.loaded());
            entry.putBoolean("sourceRegistered", registered != null);
            entry.putBoolean("sourceHasTerrain", source.hasTerrain());
            entry.putBoolean("sourceInternal", SourceMapRetirement.isInternalDimension(source.map()));
            entry.putBoolean("sourceImportable", source.hasTerrain() && !source.hasTemplate() && !source.retired() && !source.loaded()
                    && registered == null && source.problem() == null && !SourceMapRetirement.isInternalDimension(source.map()));
            if (source.problem() != null) entry.putString("sourceProblem", source.problem());
            entries.add(entry); totalBytes += source.bytes();
        }
        info.put("sources", entries); info.putLong("directoryBytes", totalBytes);
        return info;
    }

    private static void handleRetirement(ServerPlayerEntity player, MinecraftServer server, Identifier mapId,
                                       String confirmation, long requestId) {
        send(player, mapId, maintenanceInfo("scanning", "verifying and cleaning source files", 0,
                List.of(), null, retiredState(server, mapId)), requestId, "retire");
        SourceMapRetirement.retireNow(server, mapId, confirmation).whenComplete((inspection, failure) -> server.execute(() -> {
            if (failure != null) {
                send(player, mapId, maintenanceInfo("failed", failureMessage(failure), 0, List.of(), null,
                        retiredState(server, mapId)), requestId, "retire");
                return;
            }
            send(player, mapId, inspectionInfo(inspection, server, true), requestId, "retire");
            MapEditService.broadcastMapList(server);
        }));
    }

    /**
     * The frozen result shape of one inspection: {@code blocked} when blocking reasons exist,
     * {@code failed} when the verification itself broke, {@code done} for a clean read-only
     * inspection or a completed cleanup. A persisted job alone is never reported as completed.
     */
    static NbtCompound inspectionInfo(SourceMapRetirement.Inspection inspection, MinecraftServer server,
                                              boolean scheduled) {
        String state;
        String message;
        if (inspection.failure() != null) {
            state = "failed";
            message = "verification failed: " + inspection.failure();
        } else if (!inspection.blocking().isEmpty()) {
            state = "blocked";
            message = inspection.blocking().size() + " blocking reason(s); retirement refused";
        } else if (scheduled && inspection.alreadyRetired()) {
            state = "done";
            message = "source cleaned: " + inspection.deletableBytes() + " bytes reclaimed in "
                    + inspection.deletableFiles() + " file(s); published template preserved";
        } else if (scheduled) {
            state = "failed";
            message = "source cleanup did not finish; inspect the source before retrying";
        } else {
            state = "done";
            message = "verification clean: " + inspection.deletableFiles() + " file(s), "
                    + inspection.deletableBytes() + " bytes reclaimable across "
                    + inspection.templateEntries() + " verified template entries";
        }
        List<String> reasons = new java.util.ArrayList<>(inspection.blocking());
        reasons.addAll(inspection.notes());
        boolean alreadyCleaned = inspection.notes().stream().anyMatch(note -> note.startsWith("already_retired:"));
        if (alreadyCleaned && "done".equals(state)) message = "already cleaned; no files or bytes reclaimed by this request";
        NbtCompound info = maintenanceInfo(state, message, alreadyCleaned ? 0 : inspection.bytes(), reasons, null,
                inspection.alreadyRetired() || retiredState(server, inspection.map()));
        info.putBoolean("alreadyCleaned", alreadyCleaned);
        info.putInt("files", alreadyCleaned ? 0 : inspection.deletableFiles());
        info.putInt("blockingCount", inspection.blocking().size());
        if (inspection.revision() != null) info.putString("templateRevision", inspection.revision());
        if (inspection.probe() != null) {
            NbtCompound probe = new NbtCompound();
            probe.putBoolean("ok", inspection.probe().ok());
            probe.putInt("chunksVerified", inspection.probe().chunksVerified());
            if (inspection.probe().detail() != null) probe.putString("detail", inspection.probe().detail());
            info.put("runtimeProbe", probe);
        }
        // Whether the files to delete are still what the template was captured from. When they
        // are not (or cannot be compared), "sourceConfirmation" is the confirmation the retire
        // request has to carry instead of the plain map id, and "sourceFiles" the number it names.
        // 待删文件是否仍是模板取材时的样子。不是（或无法比较）时，"sourceConfirmation" 是退役请求必须携带的
        // 确认语（取代纯地图 id），"sourceFiles" 是其中写明的文件数。
        if (inspection.source() != null && !alreadyCleaned && inspection.deletableFiles() > 0) {
            var source = inspection.source();
            info.putString("sourceCheck", source.state().name().toLowerCase(java.util.Locale.ROOT));
            info.putInt("sourceFiles", source.files());
            String required = inspection.requiredConfirmation();
            if (!required.equals(inspection.map().toString())) info.putString("sourceConfirmation", required);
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
            scanTag.putInt("waiting", scan.waiting().size());
            NbtList waitingInputs = new NbtList();
            for (String input : scan.waiting().stream().limit(16).toList()) waitingInputs.add(NbtString.of(input));
            scanTag.put("waitingInputs", waitingInputs);
            NbtList failureLines = new NbtList();
            for (String line : scan.failures()) {
                failureLines.add(NbtString.of(line));
            }
            scanTag.put("failures", failureLines);
            info.put("scan", scanTag);
        }
        info.putBoolean("sourceRetired", sourceRetired);
        info.put("inboxEntries", SlimeMapImports.inboxEntries());
        return info;
    }

    private static void send(ServerPlayerEntity player, Identifier mapId, NbtCompound info, long requestId, String operation) {
        info.putLong("requestId", requestId);
        info.putString("operation", operation);
        try {
            ServerPlayNetworking.send(player, new MapEditMaintenanceS2CPacket(mapId, info));
        } catch (IllegalStateException disconnected) {
            // The operation and its durable result survive the initiating client disconnecting.
        }
    }
}
