package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenReviveService;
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
 * The T-Virus (T病毒), sold in the Pathogen's shop: right-click a corpse to offer its dead player a revival as a
 * converted Pathogen ({@code RevivalOffers}); they come back only if they accept. Whoever holds it can use it; the
 * holder's role is never read. All rules live in {@link PathogenReviveService}; the dose is consumed only when the
 * revive happened, never when the offer is sent.
 * T病毒，由病原体商店出售：右键尸体向其死者发出复活为转化病原体的邀请（{@code RevivalOffers}），对方接受才会复活。谁持有谁能用，
 * 从不读取持有者的身份。规则全部位于 {@link PathogenReviveService}；只有复活成功时才消耗，发出邀请时不消耗。
 */
public final class TVirusItem extends Item {
    public TVirusItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        if (!(entity instanceof PlayerBodyEntity body)) {
            return ActionResult.PASS;
        }
        if (user.getWorld().isClient()) {
            return ActionResult.SUCCESS;
        }
        if (!(user instanceof ServerPlayerEntity serverUser) || !PathogenReviveService.useTVirus(serverUser, body, stack)) {
            return ActionResult.FAIL;
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.t_virus.tooltip.line1")
                .styled(style -> style.withColor(0x808080).withItalic(false)));
        tooltip.add(Text.translatable("item.sparkdlc.t_virus.tooltip.line2")
                .styled(style -> style.withColor(0x808080).withItalic(false)));
        tooltip.add(Text.translatable("item.sparkdlc.t_virus.tooltip.line3")
                .styled(style -> style.withColor(0x808080).withItalic(false)));
    }
}
