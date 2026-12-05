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
import net.minecraft.world.World;

import java.util.List;

/**
 * Power ascender (动力爬绳器, owner 2026-12-04), the round-start kit item of every killer and Impostor (not a killer
 * with Conscience): held near a static rope, right-click clips the holder onto it; jump then climbs fast, sneak
 * descends fast, and the holder hangs still otherwise; right-click again lets go. The server owns every decision
 * through {@link StaticRopeService}; the client only swings the hand.
 * 动力爬绳器（所有者 2026-12-04），所有杀手与内鬼（不含带善良的杀手）的开局套件物品：拿着它靠近包芯静力绳时右键，把自己扣在绳上；
 * 之后按跳跃快速上升、按潜行快速下降，否则挂在绳上不动；再次右键松开。所有判断都由服务端通过 {@link StaticRopeService} 做出，
 * 客户端只挥手。
 */
public final class PowerAscenderItem extends Item {
    public PowerAscenderItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        // The trait Last Escape forbids interacting, like the grappling hook. / 词条「脱险」期间禁止交互，与钩爪相同。
        if (SparkTraitsApi.isKillerInteractionBlocked(user)) {
            return TypedActionResult.fail(stack);
        }
        if (world.isClient()) {
            return user.isSpectator() ? TypedActionResult.pass(stack) : TypedActionResult.success(stack, true);
        }
        return user instanceof ServerPlayerEntity player && StaticRopeService.toggle(player, stack)
                ? TypedActionResult.consume(stack)
                : TypedActionResult.pass(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.power_ascender.desc").formatted(Formatting.GRAY));
    }
}
