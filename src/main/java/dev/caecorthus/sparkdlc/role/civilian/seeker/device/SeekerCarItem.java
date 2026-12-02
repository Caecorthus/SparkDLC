package dev.caecorthus.sparkdlc.role.civilian.seeker.device;

import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerCarState;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerStatusComponent;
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
 * The Search Car item: the "garage". It stays in its slot while deployed and carries every car cooldown (vanilla
 * {@code interactItem} already refuses use while it cools down). Server authority: READY → {@code deployCar}, and
 * so does NONE (a holder who never got the Seeker's loadout adopts the car on the first use; owner 2026-12-01, the item
 * works for whoever holds it); DEPLOYED → the tablet hint.
 * The client only reports CONSUME so the use packet goes out without a swing or an off-hand fallthrough.
 * 搜寻小车物品即“车库”：部署后仍留在槽位中，并承载所有小车冷却（原版 {@code interactItem} 在冷却中已拒绝使用）。
 * 服务端权威：READY → {@code deployCar}，NONE 同样如此（从未获得搜寻者开局装备的持有者在第一次使用时接管小车；
 * 所有者 2026-12-01，该物品谁持有谁能用）；DEPLOYED → 提示改用平板。
 * 客户端只返回 CONSUME，使用数据包照常发出，但不挥手、也不落到副手。
 */
public class SeekerCarItem extends Item {
    /** Tooltip lines {@code item.sparkdlc.seeker_car.tooltip.line1..N}. / 物品提示行数。 */
    public static final int TOOLTIP_LINES = 4;

    public SeekerCarItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Item.Settings().maxCount(1);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient()) {
            return TypedActionResult.consume(stack);
        }
        if (!(user instanceof ServerPlayerEntity owner)) {
            return TypedActionResult.fail(stack);
        }
        SeekerCarState state = SeekerStatusComponent.KEY.get(owner).carState();
        return switch (state) {
            case READY, NONE -> SeekerDeviceService.deployCar(owner, hand);
            case DEPLOYED -> SeekerDeviceService.useDeployedCarItem(owner, hand);
            case SWALLOWED -> TypedActionResult.fail(stack);
        };
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= TOOLTIP_LINES; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.seeker_car.tooltip.line" + line).formatted(Formatting.GRAY));
        }
        super.appendTooltip(stack, context, tooltip, type);
    }
}
