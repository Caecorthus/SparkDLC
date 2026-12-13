package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapContentBlocks;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapSeatEntity;
import dev.caecorthus.sparkdlc.compat.mapcontent.OriginalSceneBlocks;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.EmptyEntityRenderer;

/**
 * Client wiring of the map-content module: the cutout render layer for the multipart panels and
 * the plush family, plus the no-op renderer of the invisible seat entity (vanilla's empty one —
 * the seat must never draw). Frozen wiring: SparkDLCClient calls {@link #register()} beside the
 * SreMapBlocks cutout registration.
 * <p>
 * 地图内容模块的客户端接线：multipart 面板与玩偶家族的镂空渲染层，以及隐形座位实体的空渲染器
 * （原版的 EmptyEntityRenderer——座位永不绘制）。冻结接线：SparkDLCClient 在 SreMapBlocks 镂空注册旁
 * 调用 {@link #register()}。
 */
public final class MapContentClient {
    private static boolean registered;

    private MapContentClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
                dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameStateS2CPacket.ID,
                (packet, context) -> context.client().execute(() -> MapMinigameScreen.accept(packet)));
        // The owner-only scene-task glow: receiver, session lifecycle and the gold outline provider in one.
        // 仅本人的场景任务 glow：接收器、会话生命周期与金色描边 provider 一体注册。
        MapTaskGuidanceGlow.register();
        // The map editor's task-point preview rides the same silhouette pass in cyan; it answers positions only
        // while an editing session previews them, so the glow can never survive the editor. / 地图编辑器的任务点
        // 预览以青色共用同一剪影渲染；它只在编辑会话预览期间回答位置，因此 glow 绝不可能活着离开编辑器。
        dev.caecorthus.sparkdlc.client.navigation.TaskNavigationOutlines.registerExtraTargets(
                "map_task_point_preview", dev.caecorthus.sparkdlc.client.mapedit.MapTaskPointClient::previewTargets,
                0x66D9E8);
        dev.caecorthus.sparkdlc.client.navigation.TaskNavigationOutlines.registerExtraTargets(
                dev.caecorthus.sparkdlc.client.mapedit.MapEditKeyedDoorGlow.PROVIDER_ID,
                dev.caecorthus.sparkdlc.client.mapedit.MapEditKeyedDoorGlow::targets,
                dev.caecorthus.sparkdlc.client.mapedit.MapEditKeyedDoorGlow.KEY_VIOLET);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(), MapContentBlocks.cutoutBlocks());
        // The vending machine's restored original model carries a semi-transparent glass pane
        // (alpha 148–155), exactly why the original registered it translucent.
        // 售货机恢复的原模型带半透玻璃窗（alpha 148–155），原作正是因此把它注册为半透明层。
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getTranslucent(), MapContentBlocks.translucentBlocks());
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(), OriginalSceneBlocks.cutoutBlocks());
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getTranslucent(), OriginalSceneBlocks.translucentBlocks());
        // The scene bush is a leaf block; the folk fixtures draw only through their own renderer, and only while
        // this module owns them. / 场景灌木是树叶方块；民俗任务台只经自己的渲染器绘制，且仅在本模块拥有它们时。
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutoutMipped(),
                dev.caecorthus.sparkdlc.compat.mapcontent.SceneTaskBlocks.cutoutMippedBlocks());
        if (dev.caecorthus.sparkdlc.compat.mapcontent.SceneTaskBlocks.folkEntityType() != null) {
            net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry.register(
                    dev.caecorthus.sparkdlc.compat.mapcontent.SceneTaskBlocks.folkEntityType(), SceneFolkTaskRenderer::new);
        }
        MapZiplineRenderer.register();
        dev.caecorthus.sparkdlc.client.compat.mapcontent.scene.SceneAmbienceClient.register();
        EntityRendererRegistry.register(MapSeatEntity.TYPE, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(dev.caecorthus.sparkdlc.compat.mapcontent.MapCameraViewEntity.TYPE,
                EmptyEntityRenderer::new);
        // Renderers bind by actual ownership: this module's own plush blocks are the ones that
        // made it into the cutout set as MapPlushBlock instances (a same-id block of the original
        // mod never does), and the same identity test decides the fake block. Type existence
        // alone proves nothing — with the original mod installed the shared type is foreign and
        // its own renderer rules. 渲染器按真实所有权绑定：本模块自己的玩偶方块是以 MapPlushBlock
        // 实例进入镂空集合的那些（原模组同 ID 方块绝不会），假方块同理用身份判定。类型存在本身
        // 说明不了什么——装有原模组时共享类型是外来的，其渲染器说了算。
        boolean ownsPlush = false;
        for (net.minecraft.block.Block block : MapContentBlocks.cutoutBlocks()) {
            if (block instanceof dev.caecorthus.sparkdlc.compat.mapcontent.MapPlushBlock) {
                ownsPlush = true;
                break;
            }
        }
        if (ownsPlush && MapContentBlocks.plushEntityType() != null) {
            MapPlushRenderer.registerPlayerPlushItem();
            net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry.register(
                    MapContentBlocks.plushEntityType(), MapPlushRenderer::new);
        }
        if (net.minecraft.registry.Registries.BLOCK.getOrEmpty(
                        net.minecraft.util.Identifier.of("noellesroles", "fake_block"))
                        .orElse(null) instanceof dev.caecorthus.sparkdlc.compat.mapcontent.MapFakeBlock
                && MapContentBlocks.fakeBlockEntityType() != null) {
            net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry.register(
                    MapContentBlocks.fakeBlockEntityType(), MapFakeBlockRenderer::new);
        }
    }
}
