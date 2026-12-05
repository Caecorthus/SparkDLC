package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Server side of the 小分屏 Split Screen ({@code sparkdlc:koko_split_screen}): who counts as a holder, and the
 * hand-over of {@link KokoSplitScreenItem}.
 * <ul>
 *   <li>A holder is a living participant other than a Koko with the item anywhere in their inventory. Holders are
 *   her audience: they multiply her stream's traffic ({@link KokoRules#trafficFor}, counted at settlement), they watch
 *   her stream in a small window ({@link KokoLiveService}), and her held instinct key outlines them (the client reads
 *   {@link KokoComponent#splitScreenHolders}, which the world tick refreshes about twice a second).</li>
 *   <li>Any holder may slip theirs to another player ({@link KokoRules#giveVerdict}): the stack moves to a free hotbar
 *   slot of the target, the giver hears a soft cue and reads the target's name, the target only reads that someone
 *   slipped one into their pocket. Nothing is broadcast and nobody's arm swings.</li>
 * </ul>
 * 小分屏（{@code sparkdlc:koko_split_screen}）的服务端部分：谁算持有者，以及 {@link KokoSplitScreenItem} 的转交。
 * 持有者是背包任意位置持有该物品、且不是可可的存活参与者。持有者就是她的观众：结算时按人数放大直播流量
 * （{@link KokoRules#trafficFor}），可在小窗口里观看她的直播（{@link KokoLiveService}），她按住本能键时会描边显示他们（客户端
 * 读取 {@link KokoComponent#splitScreenHolders}，世界刻约每秒刷新两次）。任何持有者都能把自己的小分屏塞给另一名玩家
 * （{@link KokoRules#giveVerdict}）：物品移入对方快捷栏的空位，赠送者听到一声轻响并看到对方名字，对方只会看到“有人往你口袋里
 * 塞了一个小分屏”。不广播任何内容，也没有人挥手。
 */
final class KokoSplitScreenService {
    private static final int HOTBAR_SLOTS = 9;

    private KokoSplitScreenService() {
    }

    /** {@code item} anywhere in the inventory (main, armour, off hand). / 背包任意位置（主背包、盔甲、副手）持有 {@code item}。 */
    static boolean holds(PlayerEntity player, Item item) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (inventory.getStack(slot).isOf(item)) {
                return true;
            }
        }
        return false;
    }

    /** Wathe's shop insert and the hand-over both need an empty hotbar slot. / Wathe 的商店放入与转交都需要快捷栏空位。 */
    static boolean hasFreeHotbarSlot(PlayerEntity player) {
        for (int slot = 0; slot < HOTBAR_SLOTS; slot++) {
            if (player.getInventory().getStack(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** A living participant other than a Koko who holds a Split Screen. / 持有小分屏、且不是可可的存活参与者。 */
    static boolean isHolder(PlayerEntity player, GameWorldComponent game) {
        return SparkPlayers.isLivingParticipant(player)
                && !KokoRules.isKoko(game.getRole(player))
                && holds(player, SparkDlcItems.kokoSplitScreen());
    }

    /** Every holder in {@code world}. / {@code world} 中的全部持有者。 */
    static List<ServerPlayerEntity> holders(ServerWorld world, GameWorldComponent game) {
        List<ServerPlayerEntity> holders = new ArrayList<>();
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (isHolder(player, game)) {
                holders.add(player);
            }
        }
        return holders;
    }

    static Set<UUID> holderIds(List<ServerPlayerEntity> holders) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (ServerPlayerEntity holder : holders) {
            ids.add(holder.getUuid());
        }
        return ids;
    }

    /**
     * Server thread: tries to move {@code stack} (the giver's Split Screen) to {@code target}. True when it moved; a
     * refusal tells the giver with one line whatever the reason, so it never tells which reason it was.
     * 服务端线程：尝试把 {@code stack}（赠送者的小分屏）转给 {@code target}。转交成功返回 true；无论原因如何，拒绝都只向赠送者
     * 显示同一句话，因此不会透露具体原因。
     */
    static boolean give(ServerPlayerEntity giver, ServerPlayerEntity target, ItemStack stack) {
        GameWorldComponent game = GameWorldComponent.KEY.get(giver.getServerWorld());
        boolean roundActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        KokoRules.GiveVerdict verdict = KokoRules.giveVerdict(
                roundActive && SparkPlayers.isLivingParticipant(giver) && !NoellesTaotieSeekerBridge.isSwallowed(giver),
                target != giver && SparkPlayers.isLivingParticipant(target) && !NoellesTaotieSeekerBridge.isSwallowed(target),
                KokoRules.isKoko(game.getRole(target)),
                holds(target, SparkDlcItems.kokoSplitScreen()),
                hasFreeHotbarSlot(target));
        switch (verdict) {
            case REFUSE -> {
                return false;
            }
            case INVALID_TARGET, KOKO, ALREADY_HOLDS, NO_ROOM -> {
                giver.sendMessage(Text.translatable("message.sparkdlc.koko.split_screen.refused")
                        .formatted(Formatting.RED), true);
                return false;
            }
            case GIVE -> {
            }
        }
        if (stack.isEmpty() || !ShopEntry.insertStackInFreeSlot(target, stack.copyWithCount(1))) {
            return false;
        }
        stack.decrement(1);
        // Only the giver hears it; the target must not know who. / 只有赠送者听到；对方不能知道是谁。
        giver.playSoundToPlayer(SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.4F, 1.4F);
        giver.sendMessage(Text.translatable("message.sparkdlc.koko.split_screen.given", target.getDisplayName()),
                true);
        target.sendMessage(Text.translatable("message.sparkdlc.koko.split_screen.received")
                .withColor(KokoRules.COLOR), true);
        KokoReplay.recordSplitScreen(giver, target);
        return true;
    }
}
