/*
 * Derived from StarRailExpress HamoonItem at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.ripple;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Ripple (波纹之力, owner 2026-12-09; StarRailExpress's {@code hamoon}), sold in Jotaro's shop. An item of no role
 * (iron rule): whoever holds it uses it, and nothing in its use, on either side, reads the holder's role. One per
 * stack.
 * 波纹之力（所有者 2026-12-09；残月的 {@code hamoon}），在承太郎的商店出售。不属于任何职业的物品（铁令）：谁拿着谁就能用，
 * 两端的使用逻辑都不读取持有者的职业。每组一个。
 */
public class RippleItem extends Item {
    public RippleItem(Item.Settings settings) {
        super(settings);
    }

    public static Item.Settings createSettings() {
        return new Item.Settings().maxCount(1);
    }

    /**
     * The client only swings; the server decides and uses the item up in {@link RippleService#use}.
     * 客户端只挥手；由服务端在 {@link RippleService#use} 中判定并消耗物品。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user instanceof ServerPlayerEntity serverUser) {
            return RippleService.use(serverUser, stack) ? TypedActionResult.success(stack, false)
                    : TypedActionResult.fail(stack);
        }
        return TypedActionResult.success(stack, true);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.ripple.desc").formatted(Formatting.GRAY));
    }
}
