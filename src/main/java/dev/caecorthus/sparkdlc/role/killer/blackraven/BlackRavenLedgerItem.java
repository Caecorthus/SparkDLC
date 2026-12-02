package dev.caecorthus.sparkdlc.role.killer.blackraven;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.net.OpenBlackRavenLedgerS2CPacket;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseService;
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
 * Secret-free bound stack; pages are built client-side from the holder's own components. Owner 2026-12-01
 * ("凡是单独作为物品永远不绑定角色"): whoever holds the ledger opens it, a living participant of any role. Its pages are the
 * reader's own: the players he perceived as a Black Raven this round (kept across a role change; another role has no
 * way to add to them) and the round's Absent Good Roles list.
 * 不含秘密的绑定物品；页面由客户端依据持有者自己的组件构建。所有者 2026-12-01（“凡是单独作为物品永远不绑定角色”）：
 * 谁持有感知册谁就能打开，任何职业的存活参与者皆可。册页属于阅读者自己：他本局作为黑羽鸦感知过的玩家（换职业后保留；
 * 其他职业无法再新增）以及本局“未登场的善良职业”名单。
 */
public final class BlackRavenLedgerItem extends Item {
    public BlackRavenLedgerItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            return TypedActionResult.success(stack);
        }
        if (!(user instanceof ServerPlayerEntity serverUser)
                || !stack.isOf(SparkDlcItems.blackRavenLedger())
                || !mayOpen(serverUser)
                || !ServerPlayNetworking.canSend(serverUser, OpenBlackRavenLedgerS2CPacket.ID)) {
            return TypedActionResult.fail(stack);
        }
        // Gives a holder who is not a bound Black Raven the list for the second tab; a no-op for a Raven.
        // 为不是已绑定黑羽鸦的持有者准备第二页的名单；对黑羽鸦无操作。
        BlackRavenDisguiseService.bindReader(serverUser);
        ServerPlayNetworking.send(serverUser, new OpenBlackRavenLedgerS2CPacket());
        return TypedActionResult.success(stack);
    }

    /**
     * Who the server lets open the ledger: a playing, living participant. The role is not asked.
     * 服务端允许谁打开感知册：在局存活的参与者。不询问职业。
     */
    public static boolean mayOpen(ServerPlayerEntity holder) {
        return holder != null && GameFunctions.isPlayerPlayingAndAlive(holder);
    }
}
