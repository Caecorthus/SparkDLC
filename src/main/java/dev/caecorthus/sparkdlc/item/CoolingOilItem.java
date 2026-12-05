package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.role.civilian.perfumer.CoolingOilService;
import dev.caecorthus.sparkdlc.role.civilian.perfumer.PerfumerKitService;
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
 * Perfumer's Cooling Oil: instant splash throw, logic in {@link CoolingOilService}.
 * 调香师的风油精：即时投掷溅射，逻辑在 {@link CoolingOilService}。
 */
public final class CoolingOilItem extends Item {
    public CoolingOilItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        // Holder gate only: alive, in the round, survival. The role is never read (owner 2026-11-30).
        // 只判断持有者：存活、在局内、生存模式。从不读取身份（owner 2026-11-30）。
        if (!PerfumerKitService.canUse(user)) {
            return TypedActionResult.fail(stack);
        }
        if (world.isClient()) {
            return TypedActionResult.success(stack, true);
        }
        return user instanceof ServerPlayerEntity player && CoolingOilService.throwFrom(player, stack)
                ? TypedActionResult.success(stack, false) : TypedActionResult.fail(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= 2; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.cooling_oil.tooltip.line" + line)
                    .styled(style -> style.withColor(0x808080).withItalic(false)));
        }
    }
}
