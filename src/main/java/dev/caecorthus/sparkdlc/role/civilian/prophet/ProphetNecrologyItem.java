package dev.caecorthus.sparkdlc.role.civilian.prophet;

import dev.caecorthus.sparkdlc.net.OpenProphetNecrologyS2CPacket;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/**
 * The Prophet's bound Necrology ({@code sparkdlc:prophet_necrology}). The stack is secret-free (no components);
 * using it only asks the server, which alone decides, to authorize the client book built from the owner component.
 * 先知的绑定物品「亡者名录」（{@code sparkdlc:prophet_necrology}）。物品堆不含任何秘密（无组件数据）；使用时只请求服务端
 * 授权，由服务端独自判定后，客户端再根据所有者组件构建书页。
 * Owner 2026-12-01 ("凡是单独作为物品永远不绑定角色"): whoever holds the book opens it, a living participant of any role;
 * the pages are the reader's own component. A Prophet's are written by his Death Sense; any other reader's are
 * written by the use itself ({@link ProphetRuntime#recordForReader}).
 * 所有者 2026-12-01（“凡是单独作为物品永远不绑定角色”）：谁持有这本书谁就能打开，任何职业的存活参与者皆可；书页来自
 * 阅读者自己的组件。先知的书页由其死亡感知写入；其他阅读者的书页由使用本身写入（{@link ProphetRuntime#recordForReader}）。
 */
public final class ProphetNecrologyItem extends Item {
    public ProphetNecrologyItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            return TypedActionResult.success(stack);
        }
        if (!(user instanceof ServerPlayerEntity serverUser)
                || !ProphetNecrologyRules.isNecrology(stack)
                || !mayOpen(serverUser)
                || !ServerPlayNetworking.canSend(serverUser, OpenProphetNecrologyS2CPacket.ID)) {
            return TypedActionResult.fail(stack);
        }
        // The component sync goes out before the open packet, so the book opens on the fresh pages.
        // 组件同步先于打开数据包发出，因此书本打开时已是最新的书页。
        ProphetRuntime.recordForReader(serverUser);
        ServerPlayNetworking.send(serverUser, new OpenProphetNecrologyS2CPacket());
        return TypedActionResult.success(stack);
    }

    /**
     * Who the server lets open the Necrology: a playing, living participant. The role is not asked.
     * 服务端允许谁打开亡者名录：在局存活的参与者。不询问职业。
     */
    public static boolean mayOpen(ServerPlayerEntity holder) {
        return holder != null && GameFunctions.isPlayerPlayingAndAlive(holder);
    }
}
