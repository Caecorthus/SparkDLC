package dev.caecorthus.sparkdlc.client.block.vending;

import dev.caecorthus.sparkdlc.SparkDlcBlockEntities;
import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlock;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.minecraft.util.math.BlockPos;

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
    /** Extra reach past the block interaction range, the server's own slack. / 方块交互距离之外的额外距离，与服务端的余量相同。 */
    private static final double REACH_SLACK = 1.0;

    private VendingMachineClient() {
    }

    public static void register() {
        BlockRenderLayerMap.INSTANCE.putBlock(SparkDlcBlocks.vendingMachine(), RenderLayer.getTranslucent());
        BlockEntityRendererFactories.register(SparkDlcBlockEntities.vendingMachine(),
                VendingMachineBlockEntityRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(VendingMachineViewS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> receive(context.client(), payload)));
    }

    private static void receive(MinecraftClient client, VendingMachineViewS2CPacket payload) {
        switch (payload.mode()) {
            case OPEN_SHOP -> {
                if (client.currentScreen instanceof VendingShopScreen shop && shop.showsMachine(payload.pos())) {
                    shop.update(payload);
                } else {
                    client.setScreen(new VendingShopScreen(payload));
                }
            }
            case REFRESH_SHOP -> {
                if (client.currentScreen instanceof VendingShopScreen shop && shop.showsMachine(payload.pos())) {
                    shop.update(payload);
                }
            }
            case OPEN_EDITOR -> client.setScreen(new VendingEditorScreen(payload));
        }
    }

    /** The lower half of a vending machine still stands at {@code lower}. / {@code lower} 处仍是售货机的下半部分。 */
    static boolean machineStands(MinecraftClient client, BlockPos lower) {
        if (client.world == null) {
            return false;
        }
        BlockState state = client.world.getBlockState(lower);
        return state.isOf(SparkDlcBlocks.vendingMachine())
                && state.get(VendingMachineBlock.HALF) == DoubleBlockHalf.LOWER;
    }

    /**
     * Within the reach the server checks a purchase or a save against: either half of the machine.
     * 处于服务端校验购买或保存时使用的距离之内：售货机的任意一半均可。
     */
    static boolean inReach(MinecraftClient client, BlockPos lower) {
        ClientPlayerEntity player = client.player;
        return player != null && (player.canInteractWithBlockAt(lower, REACH_SLACK)
                || player.canInteractWithBlockAt(lower.up(), REACH_SLACK));
    }

    /**
     * The shop stays open only while the machine stands, in reach of a living player who is not a spectator: a Wathe
     * kill switches the game mode instead of a vanilla death, so {@code isAlive()} alone would leave the shop over the
     * spectator view. The editor does not ask this (a creative operator; {@code VendingEditorScreen#tick}).
     * 只有售货机仍在、且存活的非旁观玩家在距离之内时，商店才保持打开：Wathe 的击杀是切换游戏模式而不是原版死亡，只看
     * {@code isAlive()} 会让商店留在旁观视角之上。编辑界面不询问这里（创造模式管理员；{@code VendingEditorScreen#tick}）。
     */
    static boolean isUsable(MinecraftClient client, BlockPos lower) {
        return client.player != null && client.player.isAlive() && !client.player.isSpectator()
                && machineStands(client, lower) && inReach(client, lower);
    }
}
