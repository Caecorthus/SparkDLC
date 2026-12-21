package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Start-up and server listeners of the Apprentice Wand: its replay lines, its fields, the spell switch payload's
 * handler and the wand's end with its holder. None of them reads the holder's role (items are never bound to a role).
 * 见习法杖的启动步骤与服务端监听器：回放文本、领域、法术切换数据包的处理，以及法杖随持有者一同结束。它们都不读取持有者的职业
 * （物品永远不绑定角色）。
 */
public final class ApprenticeWandService {
    private static boolean registered;

    private ApprenticeWandService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ApprenticeWandReplay.register();
        ApprenticeWandFields.register();
        ApprenticeWandFriendlyFire.register();
        KillPlayer.AFTER.register((victim, killer, deathReason) -> {
            if (victim != null) {
                afterKill(victim);
            }
        });
        // A disconnect from a live round is a death: Wathe's ESCAPED kill comes after the player has left and been
        // saved, so the wands turn into revolvers here, before the save (the Savior / USEC precedent).
        // 在进行中的对局里断线即死亡：Wathe 的 ESCAPED 击杀发生在玩家离开并保存之后，因此法杖在此处、保存之前变成左轮（沿用
        // 救世主 / USEC 先例）。
        ServerDisconnectCleanup.register((player, server) -> {
            if (GameFunctions.isPlayerPlayingAndAlive(player)) {
                convertWands(player);
            }
        });
    }

    /**
     * {@code KillPlayer.AFTER} for every victim: a death the Last Stand trait intercepted keeps everything (the USEC /
     * Savior precedent). Otherwise every wand the victim carries turns into one Wathe revolver dropped at the victim, as
     * Wathe's own death loop drops ({@code dropItem(stack, true, false)}), whoever held the wand (owner 2026-12-08).
     * 对每名受害者执行的 {@code KillPlayer.AFTER}：被背水一战词条拦截的死亡保留一切（沿用 USEC / 救世主先例）。否则受害者身上的每根
     * 法杖都变成一把在其身边掉落的 Wathe 左轮，掉落方式与 Wathe 自身的死亡循环相同（{@code dropItem(stack, true, false)}），无论持有者
     * 是谁（所有者 2026-12-08）。
     */
    static void afterKill(ServerPlayerEntity victim) {
        if (SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
            return;
        }
        convertWands(victim);
    }

    /** Removes every wand and drops one revolver per wand. / 移除所有法杖，每根法杖掉落一把左轮。 */
    static void convertWands(ServerPlayerEntity player) {
        int wands = removeAll(player);
        for (int i = 0; i < wands; i++) {
            player.dropItem(new ItemStack(WatheItems.REVOLVER), true, false);
        }
    }

    /**
     * Removes every wand from inventory 0..40, the cursor and the open handler's foreign slots, and returns how many
     * were removed (the Serial Killer pistol sweep's shape).
     * 从背包 0..40、光标及已打开界面的外部栏位中移除所有法杖，返回移除的数量（与连环杀手手枪清理的结构相同）。
     */
    static int removeAll(PlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        int removed = 0;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (ApprenticeWands.isWand(stack)) {
                removed += stack.getCount();
                inventory.setStack(slot, ItemStack.EMPTY);
            }
        }
        removed += removeFromHandler(player.playerScreenHandler, inventory);
        // With no screen open both are the same handler: scan it once. / 没开界面时两者是同一个界面：只扫一次。
        if (player.currentScreenHandler != player.playerScreenHandler) {
            removed += removeFromHandler(player.currentScreenHandler, inventory);
        }
        if (removed > 0) {
            inventory.markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
        return removed;
    }

    private static int removeFromHandler(ScreenHandler handler, PlayerInventory inventory) {
        int removed = 0;
        ItemStack cursor = handler.getCursorStack();
        if (ApprenticeWands.isWand(cursor)) {
            removed += cursor.getCount();
            handler.setCursorStack(ItemStack.EMPTY);
        }
        for (Slot slot : handler.slots) {
            ItemStack stack = slot.getStack();
            if (slot.inventory != inventory && ApprenticeWands.isWand(stack)) {
                removed += stack.getCount();
                slot.setStack(ItemStack.EMPTY);
            }
        }
        return removed;
    }

    /**
     * Server half of {@link ApprenticeWandSwitchC2SPayload}: a main-hand wand of a living caster moves to its next
     * unlocked spell; with only the Fireball unlocked the holder is told so. A refused switch re-sends the holder's
     * slots, because the client has already predicted the switch on its own copy.
     * {@link ApprenticeWandSwitchC2SPayload} 的服务端部分：存活施法者主手的法杖切换到下一个已解锁法术；只解锁了火球术时告知持有者。
     * 被拒绝的切换会重发持有者的栏位，因为客户端已经在自己的副本上预测了这次切换。
     */
    public static void switchSpell(ServerPlayerEntity player) {
        ItemStack wand = player.getMainHandStack();
        // Cuffed hands switch nothing. / 被铐住的手切换不了法术。
        if (!ApprenticeWands.isWand(wand) || !ApprenticeWandCasting.CASTER.test(player)
                || HandcuffsService.refusesHands(player)) {
            player.currentScreenHandler.syncState();
            return;
        }
        ApprenticeWandState state = ApprenticeWands.state(wand);
        ApprenticeWandState next = state.cycle();
        if (next.selected() == state.selected()) {
            player.currentScreenHandler.syncState();
            player.sendMessage(Text.translatable("message.sparkdlc.apprentice_wand.only_one")
                    .formatted(Formatting.GRAY), true);
            return;
        }
        ApprenticeWands.setState(wand, next);
        player.sendMessage(Text.translatable("message.sparkdlc.apprentice_wand.switched",
                Text.translatable(ApprenticeWandSpellRules.spellNameKey(next.selectedSpell())))
                .formatted(Formatting.AQUA), true);
    }
}
