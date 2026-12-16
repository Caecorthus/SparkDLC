package dev.caecorthus.sparkdlc.role.civilian.seeker.scan;

import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerCarEntity;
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
 * The detection device (探测装置): right-click throws it and it sticks to the first block it meets; sneak + right-click on
 * a Search Car mounts it there instead ({@link SeekerCarEntity#interact}, which answers before the throw). The server
 * decides both ({@link SeekerScanService}).
 * 探测装置：右键投出，吸附在碰到的第一个方块上；潜行右键搜寻小车则把它装在车上（{@link SeekerCarEntity#interact}，先于投掷应答）。
 * 两者都由服务端决定（{@link SeekerScanService}）。
 */
public final class DetectionDeviceItem extends Item {
    private static final int TOOLTIP_LINES = 3;
    private static final int MAX_STACK = 16;

    public DetectionDeviceItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(MAX_STACK);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient()) {
            return TypedActionResult.success(stack);
        }
        return user instanceof ServerPlayerEntity holder && SeekerScanService.throwDevice(holder, stack)
                ? TypedActionResult.consume(stack) : TypedActionResult.fail(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= TOOLTIP_LINES; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.detection_device.tooltip.line" + line)
                    .formatted(Formatting.GRAY));
        }
        super.appendTooltip(stack, context, tooltip, type);
    }
}
