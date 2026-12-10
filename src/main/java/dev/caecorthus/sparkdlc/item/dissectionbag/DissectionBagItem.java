package dev.caecorthus.sparkdlc.item.dissectionbag;

import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

import java.util.List;

/**
 * 解剖袋 Dissection Bag (owner 2026-12-09): held in the main hand, a right-click on a corpse opens the corpse's
 * inventory and the holder takes one stack; that spends one bag. Sold in the Ragpicker's shop, but an item of no role:
 * its use never reads the holder's role, on either side. Rules and the pick are in {@link DissectionBagService}.
 * 解剖袋（所有者 2026-12-09）：主手持有，对尸体右键打开尸体的背包，持有者拿走一组物品；这会消耗一个袋子。在拾荒者商店
 * 出售，但不属于任何职业：两端的使用都从不读取持有者的职业。规则与拿取在 {@link DissectionBagService}。
 */
public final class DissectionBagItem extends Item {
    public DissectionBagItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        if (hand != Hand.MAIN_HAND || !(entity instanceof PlayerBodyEntity body)) {
            return ActionResult.PASS;
        }
        if (user.getWorld().isClient()) {
            return ActionResult.SUCCESS;
        }
        // Nothing is spent here: the bag goes when a stack is really taken. / 此处不消耗任何东西：真正拿到物品时才消耗袋子。
        return user instanceof ServerPlayerEntity serverPlayer && DissectionBagService.open(serverPlayer, body)
                ? ActionResult.SUCCESS : ActionResult.PASS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.dissection_bag.tooltip")
                .styled(style -> style.withColor(0x808080).withItalic(false)));
    }
}
