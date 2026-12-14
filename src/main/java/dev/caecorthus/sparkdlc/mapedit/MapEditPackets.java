package dev.caecorthus.sparkdlc.mapedit;

import dev.caecorthus.sparkdlc.mapedit.net.MapEditApplyC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditCloseC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditDiscardMineC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditDiscardResultS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditLobbyS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditOpenC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditPublishC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditRefreshC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditRoomDoorC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditSimulationC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceActionC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/**
 * The map editor's payloads, registered from {@code net.SparkDlcPackets}: the editor authorization, the map list
 * and the editing state downstream, and the open/apply/publish/close/refresh requests upstream. One listener comes
 * along: a dropped connection ends the session, because the draft must never wait on a clean exit.
 * 地图编辑器的数据包，由 {@code net.SparkDlcPackets} 调用注册：下行的编辑器授权、地图列表与编辑状态，以及上行的
 * 打开/应用/发布/关闭/刷新请求。随带一个监听器：掉线即结束会话，因为草稿绝不能等待干净的退出。
 */
public final class MapEditPackets {
    private MapEditPackets() {
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(OpenMapEditorS2CPacket.ID, OpenMapEditorS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MapEditMapListS2CPacket.ID, MapEditMapListS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MapEditStateS2CPacket.ID, MapEditStateS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MapEditLobbyS2CPacket.ID, MapEditLobbyS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MapEditClosedS2CPacket.ID, MapEditClosedS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MapEditDiscardResultS2CPacket.ID, MapEditDiscardResultS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MapEditWorkspaceS2CPacket.ID, MapEditWorkspaceS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MapEditMaintenanceS2CPacket.ID, MapEditMaintenanceS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(dev.caecorthus.sparkdlc.mapedit.net.MapScenerySectionS2CPacket.ID,
                dev.caecorthus.sparkdlc.mapedit.net.MapScenerySectionS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(dev.caecorthus.sparkdlc.mapedit.net.MapSceneryViewS2CPacket.ID,
                dev.caecorthus.sparkdlc.mapedit.net.MapSceneryViewS2CPacket.CODEC);

        PayloadTypeRegistry.playC2S().register(MapEditOpenC2SPacket.ID, MapEditOpenC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditNavigateC2SPacket.ID, MapEditNavigateC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditRoomDoorC2SPacket.ID, MapEditRoomDoorC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(dev.caecorthus.sparkdlc.mapedit.net.MapEditRepairC2SPacket.ID,
                dev.caecorthus.sparkdlc.mapedit.net.MapEditRepairC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditMaintenanceC2SPacket.ID, MapEditMaintenanceC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(dev.caecorthus.sparkdlc.mapedit.net.MapImportRequestC2SPacket.ID,
                dev.caecorthus.sparkdlc.mapedit.net.MapImportRequestC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditApplyC2SPacket.ID, MapEditApplyC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditPublishC2SPacket.ID, MapEditPublishC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditCloseC2SPacket.ID, MapEditCloseC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditRefreshC2SPacket.ID, MapEditRefreshC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditSimulationC2SPacket.ID, MapEditSimulationC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditDiscardMineC2SPacket.ID, MapEditDiscardMineC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditWorkspaceActionC2SPacket.ID, MapEditWorkspaceActionC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(dev.caecorthus.sparkdlc.mapedit.net.MapSceneryRequestC2SPacket.ID,
                dev.caecorthus.sparkdlc.mapedit.net.MapSceneryRequestC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(dev.caecorthus.sparkdlc.mapedit.net.MapSceneryNavigateC2SPacket.ID,
                dev.caecorthus.sparkdlc.mapedit.net.MapSceneryNavigateC2SPacket.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(MapEditOpenC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handleOpen(context.player(), payload.mapId())));
        ServerPlayNetworking.registerGlobalReceiver(MapEditApplyC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handleApply(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(MapEditPublishC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handlePublish(context.player(), payload.mapId())));
        ServerPlayNetworking.registerGlobalReceiver(MapEditCloseC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handleClose(context.player())));
        ServerPlayNetworking.registerGlobalReceiver(dev.caecorthus.sparkdlc.mapedit.net.MapEditRepairC2SPacket.ID,
                (payload, context) -> context.server().execute(() -> MapRepairService.handle(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(MapEditNavigateC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handleNavigate(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(MapEditRoomDoorC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handleRoomDoor(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(MapEditMaintenanceC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapMaintenanceService.handle(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(dev.caecorthus.sparkdlc.mapedit.net.MapImportRequestC2SPacket.ID,
                (payload, context) -> context.server().execute(() -> MapMaintenanceService.handleInbox(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(MapEditRefreshC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handleRefresh(context.player())));
        ServerPlayNetworking.registerGlobalReceiver(MapEditSimulationC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handleSimulation(context.player(), payload.simulating())));
        ServerPlayNetworking.registerGlobalReceiver(MapEditDiscardMineC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handleDiscardMine(context.player(), payload.mapId())));
        ServerPlayNetworking.registerGlobalReceiver(MapEditWorkspaceActionC2SPacket.ID, (payload, context) ->
                context.server().execute(() -> MapEditService.handleWorkspaceAction(context.player(), payload.mapId(), payload.action())));
        ServerPlayNetworking.registerGlobalReceiver(dev.caecorthus.sparkdlc.mapedit.net.MapSceneryRequestC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        MapSceneryService.handleRequest(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(dev.caecorthus.sparkdlc.mapedit.net.MapSceneryNavigateC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        MapSceneryService.handleNavigate(context.player(), payload)));

        // The extraction pump and the cleanup listeners ride the same registration as their receivers.
        // 提取泵与清理监听器随其接收器的同一注册启动。
        MapSceneryService.register();
        MapRepairService.register();

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                server.execute(() -> MapEditService.handleDisconnect(handler.player)));
        ServerTickEvents.END_SERVER_TICK.register(MapEditService::tick);
    }
}
