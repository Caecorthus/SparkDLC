package dev.caecorthus.sparkdlc.item.staticrope;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * Static rope deployer (包芯静力绳放置器, owner 2026-12-04), sold in the killer shop for 25 coins. Right-click throws it;
 * where it lands a steel core grows out of the block and a static rope of up to 30 blocks hangs from the core's end.
 * Sneak + right-click on a block plants the core in that block, and the rope hangs one block forward along the user's
 * facing. Either rope lasts 30 s and then breaks. The server owns every decision through {@link StaticRopeService}.
 * 包芯静力绳放置器（所有者 2026-12-04），杀手商店 25 金币。右键直接投出；落点处的方块伸出一根钢芯，钢芯末端垂下最长 30 格的
 * 静力绳。潜行 + 右键对准方块时把钢芯插进该方块，绳索按使用者朝向向前一格垂下。两种绳索都持续 30 秒后损坏消失。所有判断都由
 * 服务端通过 {@link StaticRopeService} 做出。
 */
public final class StaticRopeDeployerItem extends Item {
    public StaticRopeDeployerItem(Settings settings) {
        super(settings);
    }

    /**
     * Not sneaking: throws the deployer. Sneaking: plants the core in the block under the crosshair, within the
     * player's block reach; sneaking with no block there plants nothing and throws nothing (only a block takes the
     * core). Planting goes through the item's right click and its own ray, not through {@code useOnBlock}: Wathe plays
     * rounds in adventure mode, where vanilla {@code ItemStack#useOnBlock} refuses an item without a "can place on"
     * list before the item is ever asked. The server's ray uses the rotation the use packet carries.
     * 未潜行：投出放置器。潜行：把钢芯插进准星所指、玩家方块交互距离内的方块；潜行但准星处没有方块时既不插下也不投出（只有方块
     * 能插入钢芯）。插下走物品右键与其自身的射线，而不是 {@code useOnBlock}：Wathe 的对局处于冒险模式，原版
     * {@code ItemStack#useOnBlock} 会在询问物品之前就拒绝没有「可放置于」列表的物品。服务端射线使用使用数据包携带的朝向。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (SparkTraitsApi.isKillerInteractionBlocked(user)) {
            return TypedActionResult.fail(stack);
        }
        if (user.isSneaking()) {
            HitResult target = user.raycast(user.getBlockInteractionRange(), 1.0F, false);
            if (!(target instanceof BlockHitResult block) || block.getType() != HitResult.Type.BLOCK) {
                if (!world.isClient()) {
                    user.sendMessage(Text.translatable("message.sparkdlc.static_rope.plant_needs_block"), true);
                }
                return TypedActionResult.pass(stack);
            }
            if (world.isClient()) {
                return user.isSpectator() ? TypedActionResult.pass(stack) : TypedActionResult.success(stack, true);
            }
            return user instanceof ServerPlayerEntity player && StaticRopeService.plant(player, stack,
                    block.getBlockPos(), block.getSide(), block.getPos())
                    ? TypedActionResult.consume(stack)
                    : TypedActionResult.fail(stack);
        }
        if (world.isClient()) {
            return user.isSpectator() ? TypedActionResult.pass(stack) : TypedActionResult.success(stack, true);
        }
        return user instanceof ServerPlayerEntity player && StaticRopeService.throwRope(player, stack)
                ? TypedActionResult.consume(stack)
                : TypedActionResult.pass(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.static_rope_deployer.desc").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.sparkdlc.static_rope_deployer.desc_plant").formatted(Formatting.GRAY));
    }
}
