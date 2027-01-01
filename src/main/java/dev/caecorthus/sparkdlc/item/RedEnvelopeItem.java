package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/** The server rolls the gift for whoever opens it, not its first recipient. / 服务端在拆封时才抽取金额，归拆封者所有。 */
public final class RedEnvelopeItem extends Item {
    private static final int MIN_COINS = 15;
    private static final int MAX_COINS = 100;
    private static final RoundParticipants.Profile OPENER = RoundParticipants.LIVING_SURVIVOR.then(
            RoundParticipants.Gate.STATUS_ACTIVE);

    public RedEnvelopeItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient()) {
            return TypedActionResult.success(stack, true);
        }
        if (!(user instanceof ServerPlayerEntity player) || !stack.isOf(this) || !OPENER.test(player)) {
            return TypedActionResult.fail(stack);
        }
        int coins = player.getRandom().nextBetween(MIN_COINS, MAX_COINS);
        stack.decrement(1);
        PlayerShopComponent.KEY.get(player).addToBalance(coins);
        player.playSoundToPlayer(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 1.0F, 1.2F);
        player.sendMessage(Text.translatable("message.sparkdlc.red_envelope.opened", coins).formatted(Formatting.GOLD), true);
        return TypedActionResult.success(stack, false);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.red_envelope.desc", MIN_COINS, MAX_COINS).formatted(Formatting.GRAY));
    }
}
