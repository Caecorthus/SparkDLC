package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** Each attempt resets the timer even when nobody has room. / 即使无人能收下红包，每次尝试后也重新计时。 */
final class NewYearPigGifts {
    private static final int MIN_DELAY_TICKS = 30 * 20;
    private static final int MAX_DELAY_TICKS = 60 * 20;
    private static final int RANGE_BLOCKS = 8;
    private static final RoundParticipants.Profile RECIPIENT = RoundParticipants.LIVING_SURVIVOR.then(
            RoundParticipants.Gate.STATUS_ACTIVE, RoundParticipants.Gate.NOT_ACTIVE_WRAITH);
    private int remainingTicks;

    NewYearPigGifts(ServerPlayerEntity pig) {
        remainingTicks = pig.getRandom().nextBetween(MIN_DELAY_TICKS, MAX_DELAY_TICKS);
    }

    void tick(ServerPlayerEntity pig) {
        if (--remainingTicks > 0) {
            return;
        }
        remainingTicks = pig.getRandom().nextBetween(MIN_DELAY_TICKS, MAX_DELAY_TICKS);
        List<ServerPlayerEntity> candidates = pig.getServerWorld().getPlayers(player -> player != pig
                && pig.squaredDistanceTo(player) <= RANGE_BLOCKS * RANGE_BLOCKS
                && RECIPIENT.test(player) && LimitedInventoryDelivery.hasFreeShownSlot(player));
        if (candidates.isEmpty()) {
            return;
        }
        ServerPlayerEntity player = candidates.get(pig.getRandom().nextInt(candidates.size()));
        if (LimitedInventoryDelivery.insertInShownSlot(player, SparkDlcItems.redEnvelope().getDefaultStack())) {
            player.playSoundToPlayer(SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 1.0F, 1.0F);
            player.sendMessage(Text.translatable("message.sparkdlc.red_envelope.received").formatted(Formatting.GOLD), true);
        }
    }
}
