/*
 * Derived from StarRailExpress DecreeClient (blocksScreen, closeInventory) and DecreeKeysMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.client.item.dissectionbag.DissectionBagScreen;
import dev.caecorthus.sparkdlc.client.block.vending.VendingShopScreen;
import dev.caecorthus.sparkdlc.client.hud.moodle.MoodleEffectsScreen;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.ScreenHandlerProvider;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import org.jetbrains.annotations.Nullable;

/**
 * The local player's input under the decrees of body and hands; the mixins in
 * {@code client.mixin.role.civilian.decreemage} only forward here, and every answer is
 * {@code DecreeHands} / {@code Decrees} on the local player (their domains are synced to them), so the client refuses
 * exactly what the server would.
 * <ul>
 *   <li>Keys ({@link #releasesKey}): under 禁止切换物品 the nine hotbar keys (the hotbar wheel hands its pick to
 *   vanilla as one press of such a key, so it is covered too), pick-item, swap-hands and drop; under 禁止打开背包 the
 *   inventory key; under 禁止疾跑 the sprint key. They read as released and a queued press is consumed, not replayed
 *   when the decree ends. {@code matchesKey} is untouched, so the inventory key still closes a screen.</li>
 *   <li>Screens ({@link #blocksScreen}): under 禁止打开背包 no screen with a screen handler opens (the vanilla
 *   containers and Wathe's {@code LimitedInventoryScreen}, which carries the shop and the skill panels), nor the two
 *   screens that stand for one here: the effects screen opened from the inventory and the vending machine's shop. Chat,
 *   pause, settings, the guidebook and the Decree Mage's own word list are no inventory and stay. One that is open
 *   when the decree begins is closed ({@link #tick}).</li>
 * </ul>
 * 本地玩家在身体与双手类律令下的输入；{@code client.mixin.role.civilian.decreemage} 中的 mixin 只负责转发到这里，所有答案都是对本地
 * 玩家调用 {@code DecreeHands} / {@code Decrees}（其领域已同步给本人），因此客户端拒绝的正是服务端会拒绝的。
 * <ul>
 *   <li>按键（{@link #releasesKey}）：“禁止切换物品”下的九个快捷栏数字键（快捷栏轮盘把选择以按下一次数字键的形式交给原版，因此同样
 *   受约束）、选取物品、换手与丢弃；“禁止打开背包”下的背包键；“禁止疾跑”下的疾跑键。它们读作未按下，排队的按下被消耗，律令结束时
 *   不会补发。{@code matchesKey} 不受影响，因此背包键仍能关闭界面。</li>
 *   <li>界面（{@link #blocksScreen}）：“禁止打开背包”下不能打开任何带界面处理器的界面（原版容器与 Wathe 的
 *   {@code LimitedInventoryScreen}，后者承载商店与技能面板），也不能打开这里相当于背包或容器的两个界面：从背包打开的效果界面与售货机
 *   的商店。聊天、暂停、设置、指南书与律令法师自己的词条列表不是背包，保持可用。律令开始时已打开的此类界面会被关闭（{@link #tick}）。</li>
 * </ul>
 */
public final class DecreeInputClient {
    private DecreeInputClient() {
    }

    /**
     * {@code KeyBinding#isPressed} / {@code wasPressed} RETURN: whether {@code key} must read as released for the
     * local player right now. Key bindings are polled from start-up and many times a frame: a player in no domain
     * leaves after one component read.
     * {@code KeyBinding#isPressed} / {@code wasPressed} 的 RETURN：此刻 {@code key} 对本地玩家是否必须读作未按下。按键从启动起就会
     * 被查询，且每帧多次：不在任何领域内的玩家只读一次组件即返回。
     */
    public static boolean releasesKey(KeyBinding key) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client == null ? null : client.player;
        if (player == null || Decrees.domainsAround(player).isEmpty()) {
            return false;
        }
        GameOptions options = client.options;
        if (key == options.sprintKey) {
            return DecreeHands.refusesSprint(player);
        }
        if (key == options.inventoryKey) {
            return DecreeHands.locksInventory(player);
        }
        if (key == options.pickItemKey || key == options.swapHandsKey || key == options.dropKey) {
            return DecreeHands.locksHands(player);
        }
        for (KeyBinding hotbarKey : options.hotbarKeys) {
            if (key == hotbarKey) {
                return DecreeHands.locksHands(player);
            }
        }
        return false;
    }

    /** Whether {@code screen} is an inventory or a container to 禁止打开背包. / 对“禁止打开背包”而言 {@code screen} 是否属于背包或容器。 */
    public static boolean isInventoryLike(@Nullable Screen screen) {
        return screen instanceof ScreenHandlerProvider<?>
                || screen instanceof MoodleEffectsScreen
                || screen instanceof VendingShopScreen
                // The Dissection Bag's corpse view (2026-12-09): a bag of stacks to take, without a handler.
                // 解剖袋的尸体界面（2026-12-09）：可拿取物品的袋子，没有处理器。
                || screen instanceof DissectionBagScreen;
    }

    /** {@code MinecraftClient#setScreen} HEAD: whether opening {@code screen} is refused. / 是否拒绝打开 {@code screen}。 */
    public static boolean blocksScreen(@Nullable Screen screen) {
        if (!isInventoryLike(screen)) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && DecreeHands.locksInventory(client.player);
    }

    /**
     * After a refused open. When the server had already opened a container for this screen (its handler is not the
     * player's own), the server is told it is closed, the same way Esc does, so no menu is left open behind the hidden
     * screen.
     * 拒绝打开之后调用。若服务端已为该界面打开了容器（其处理器不是玩家自己的），则像 Esc 一样告知服务端已关闭，避免隐藏的界面背后
     * 留着一个打开的菜单。
     */
    public static void afterRefusedOpen(Screen screen) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null && screen instanceof ScreenHandlerProvider<?> provider
                && provider.getScreenHandler() != player.playerScreenHandler
                && player.currentScreenHandler == provider.getScreenHandler()) {
            player.closeHandledScreen();
        }
    }

    /**
     * {@code MinecraftClient#tick} HEAD: closes an inventory or container that was open when 禁止打开背包 began. A
     * screen with a handler closes the way Esc does, not by {@code setScreen(null)}: the server must hear it to put a
     * stack held on the cursor back.
     * {@code MinecraftClient#tick} 的 HEAD：关闭“禁止打开背包”开始时已打开的背包或容器。带处理器的界面与 Esc 走同一关闭路径，而非
     * {@code setScreen(null)}：服务端必须收到关闭才会把光标上的物品放回。
     */
    public static void tick(MinecraftClient client) {
        Screen screen = client.currentScreen;
        ClientPlayerEntity player = client.player;
        if (screen == null || player == null || !isInventoryLike(screen) || !DecreeHands.locksInventory(player)) {
            return;
        }
        if (screen instanceof ScreenHandlerProvider<?>) {
            player.closeHandledScreen();
        } else {
            client.setScreen(null);
        }
    }
}
