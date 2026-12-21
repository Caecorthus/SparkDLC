package dev.caecorthus.sparkdlc.item.handcuffs;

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
 * 手铐 Handcuffs (owner 2026-12-16): right-click a player within 3 blocks to cuff them. Sold in the shops of Team
 * Jiahao and the police roles, but an item of no role: its use never reads the holder's role, on either side. The
 * rules are in {@link HandcuffsService#cuff}; one pair is spent only when it went on. The client predicts nothing.
 * 手铐（所有者 2026-12-16）：右键 3 格内的玩家给他戴上。在嘉豪阵营与警职的商店出售，但不属于任何职业：两端的使用都从不读取持有者
 * 的职业。规则在 {@link HandcuffsService#cuff}；只有真正戴上时才消耗一副。客户端不做任何预测。
 */
public final class HandcuffsItem extends Item {
    public HandcuffsItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        if (!(entity instanceof PlayerEntity)) {
            return ActionResult.PASS;
        }
        if (user.getWorld().isClient()) {
            return ActionResult.SUCCESS;
        }
        if (!(user instanceof ServerPlayerEntity serverUser) || !(entity instanceof ServerPlayerEntity target)) {
            return ActionResult.PASS;
        }
        if (!HandcuffsService.cuff(serverUser, target)) {
            return ActionResult.FAIL;
        }
        stack.decrementUnlessCreative(1, serverUser);
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.handcuffs.tooltip")
                .styled(style -> style.withColor(0x808080).withItalic(false)));
    }
}
