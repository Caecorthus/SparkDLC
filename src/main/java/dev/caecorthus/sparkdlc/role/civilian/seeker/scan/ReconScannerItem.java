package dev.caecorthus.sparkdlc.role.civilian.seeker.scan;

import dev.doctor4t.wathe.util.AdventureUsable;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * The recon scanner (侦查器): right-click any block face to set it there; it is never used up. The server decides
 * ({@link SeekerScanService#place}); the client only reports CONSUME. Usable in adventure mode
 * ({@link AdventureUsable}), which is how rounds run.
 * 侦查器：右键任意方块面把它放在那里；不会用完。由服务端决定（{@link SeekerScanService#place}）；客户端只返回 CONSUME。
 * 冒险模式下可用（{@link AdventureUsable}），对局内正是冒险模式。
 */
public final class ReconScannerItem extends Item implements AdventureUsable {
    private static final int TOOLTIP_LINES = 2;

    public ReconScannerItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        if (context.getWorld().isClient()) {
            return ActionResult.CONSUME;
        }
        return context.getPlayer() instanceof ServerPlayerEntity holder && SeekerScanService.place(holder, context)
                ? ActionResult.CONSUME : ActionResult.FAIL;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= TOOLTIP_LINES; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.recon_scanner.tooltip.line" + line)
                    .formatted(Formatting.GRAY));
        }
        super.appendTooltip(stack, context, tooltip, type);
    }
}
