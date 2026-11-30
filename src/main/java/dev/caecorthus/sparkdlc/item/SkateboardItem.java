package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSkateboardService;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Vulture's skateboard: right-click to ride it for a short burst of speed. The Vulture starts with one, but
 * whoever holds a board can ride it (owner 2026-11-30: use never reads the role).
 * 秃鹫的滑板：右键踩上滑板，短时间大幅加速。秃鹫开局自带一块，但谁持有滑板谁能用（所有者 2026-11-30：使用从不读取身份）。
 */
public final class SkateboardItem extends Item {
    public SkateboardItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient()) {
            // Vanilla already skips use() while the item cools down; the server decides the rest (round state, alive,
            // locks), never the role.
            // 物品冷却中时原版不会调用 use()；其余条件（对局状态、存活、封锁）由服务器判定，从不看身份。
            return TypedActionResult.success(stack, true);
        }
        if (user instanceof ServerPlayerEntity player && VultureSkateboardService.tryStartRide(player)) {
            return TypedActionResult.success(stack, false);
        }
        return TypedActionResult.fail(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= 2; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.skateboard.tooltip.line" + line)
                    .styled(style -> style.withColor(0x808080).withItalic(false)));
        }
    }
}
