package dev.caecorthus.sparkdlc.role.killer.blackraven.disguise;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.net.OpenBlackRavenDisguiseS2CPacket;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenRules;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/**
 * Bound transform item: a server-validated use opens one selection session and the Absent Good Roles tab.
 * It never carries a vanilla item cooldown (that would refuse use); the disguise component is the authority.
 * Opening is allowed while the transform is still locked or cooling down: the screen shows the countdown and the
 * server re-validates on select.
 * 绑定的变身物品：经服务端校验的使用会开启一次选择会话并打开“未登场的善良职业”页。从不设置原版物品冷却（否则会拒绝使用），
 * 伪装组件才是权威。变身尚未解锁或冷却中也允许打开：界面显示倒计时，服务端在选择时重新校验。
 * Owner 2026-12-01 ("凡是单独作为物品永远不绑定角色"): any living participant who holds the mask opens that page. Taking
 * a role from it is the one part that still needs the raw Black Raven: the acting overlay, the per-identity stashes
 * and the wallets are built around the Raven as the single home identity, and another role would keep its own
 * abilities beside the claimed ones. A holder of another role therefore gets the page read-only (session 0) and one
 * line saying so; nothing is refused silently.
 * 所有者 2026-12-01（“凡是单独作为物品永远不绑定角色”）：任何持有假面的存活参与者都能打开该页。从中取用职业是唯一仍需
 * 真实职业为黑羽鸦的部分：扮演覆盖层、各身份存档与钱包都以黑羽鸦作为唯一的原身份构建，而其他职业会在取得的能力之外保留
 * 自己的能力。因此其他职业的持有者得到只读的页面（会话为 0）以及一行说明；不存在无提示的拒绝。
 */
public final class BlackRavenMaskItem extends Item {
    public BlackRavenMaskItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            return TypedActionResult.success(stack);
        }
        if (!(user instanceof ServerPlayerEntity player)
                || !stack.isOf(SparkDlcItems.blackRavenMask())
                || !mayOpen(player)
                || !ServerPlayNetworking.canSend(player, OpenBlackRavenDisguiseS2CPacket.ID)) {
            return TypedActionResult.fail(stack);
        }
        boolean raven = BlackRavenRules.isBlackRaven(GameWorldComponent.KEY.get(world).getRole(player));
        if (!raven) {
            BlackRavenDisguiseService.bindReader(player);
        }
        if (!BlackRavenDisguiseService.isBoundToCurrentMatch(player)) {
            return TypedActionResult.fail(stack);
        }
        if (GrandWitchFearService.denyRoleSkillIfFeared(player)) {
            return TypedActionResult.fail(stack);
        }
        if (SparkTraitsApi.isRoleSkillBlocked(player)) {
            player.sendMessage(Text.translatable(BlackRavenDisguiseRules.messageKey("blocked")), true);
            return TypedActionResult.fail(stack);
        }
        if (!raven) {
            // Read-only page: session 0 makes no row clickable, and no selection session is opened.
            // 只读页面：会话 0 使任何行都不可点击，也不开启选择会话。
            ServerPlayNetworking.send(player, new OpenBlackRavenDisguiseS2CPacket(0));
            player.sendMessage(Text.translatable(BlackRavenDisguiseRules.messageKey("raven_only")), true);
            return TypedActionResult.success(stack);
        }
        int session = BlackRavenDisguiseSessions.open(player.getUuid(), player.getServerWorld().getTime());
        ServerPlayNetworking.send(player, new OpenBlackRavenDisguiseS2CPacket(session));
        return TypedActionResult.success(stack);
    }

    /**
     * Who the server lets open the mask's page: a playing, living participant of a running round. The role is not
     * asked; it only decides whether the page is read-only.
     * 服务端允许谁打开假面的页面：进行中对局里在局存活的参与者。不询问职业；职业只决定该页面是否只读。
     */
    public static boolean mayOpen(ServerPlayerEntity holder) {
        return holder != null && GameWorldComponent.KEY.get(holder.getWorld()).isRunning()
                && GameFunctions.isPlayerPlayingAndAlive(holder);
    }
}
