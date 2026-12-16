package dev.caecorthus.sparkdlc.client.block.vending;

import dev.caecorthus.sparkdlc.SparkDlcBlockEntities;
import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.block.vending.VendingView;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;

/**
 * Client half of the vending machine: the translucent render layer of its glass, the renderer of the goods behind the
 * glass, and the receiver of its views. A view opens the shop or the editor; a refresh after a purchase only updates a
 * shop that is still open on the same machine and never reopens a closed one. Receivers are kept per payload id and the
 * renderer per block entity type, so where the start-up calls this has no order to keep.
 * <p>
 * 售货机的客户端部分：玻璃所需的半透明渲染层、玻璃后货品的渲染器，以及视图数据包的接收器。视图会打开商店或编辑界面；购买后的
 * 刷新只更新仍在同一台售货机上打开的商店，绝不重新打开已关闭的商店。接收器按数据包 id 保存，渲染器按方块实体类型保存，因此
 * 启动流程在何处调用它没有需要保持的顺序。
 */
public final class VendingMachineClient {
    private VendingMachineClient() {
    }

    public static void register() {
        BlockRenderLayerMap.INSTANCE.putBlock(SparkDlcBlocks.vendingMachine(), RenderLayer.getTranslucent());
        BlockEntityRendererFactories.register(SparkDlcBlockEntities.vendingMachine(),
                VendingMachineBlockEntityRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(VendingMachineViewS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        receive(context.client(), payload, new VendingMachineTarget(payload.pos()))));
    }

    /**
     * Shows {@code view} as the shop or the editor of {@code target}; also called for a merchant's views.
     * 把 {@code view} 显示为 {@code target} 的商店或编辑界面；商人的视图同样由此显示。
     */
    public static void receive(MinecraftClient client, VendingView view, VendingTarget target) {
        switch (view.mode()) {
            case OPEN_SHOP -> {
                if (client.currentScreen instanceof VendingShopScreen shop && shop.shows(target)) {
                    shop.update(view);
                } else {
                    client.setScreen(new VendingShopScreen(client, target, view));
                }
            }
            case REFRESH_SHOP -> {
                if (client.currentScreen instanceof VendingShopScreen shop && shop.shows(target)) {
                    shop.update(view);
                }
            }
            case OPEN_EDITOR -> client.setScreen(new VendingEditorScreen(target, view));
        }
    }
}
