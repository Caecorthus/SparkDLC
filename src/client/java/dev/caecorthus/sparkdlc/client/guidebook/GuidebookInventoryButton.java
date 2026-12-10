package dev.caecorthus.sparkdlc.client.guidebook;

import dev.caecorthus.sparkdlc.guidebook.GuidebookEntryPoint;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.client.gui.screen.MapVotingScreen;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ClickableWidget;

/**
 * Puts the guide book in the top-right corner of the inventory the inventory key opens, for everyone who does not get
 * Wathe's limited inventory with the guide built in: lobby players, players outside a round, dead spectators and
 * creative players. One key, one place, whatever the player's state.
 * Wathe's map vote screen gets the same book and the same guide key: Wathe opens it over everything when a vote
 * starts, and it is no inventory, so without them the guide could not be read until the player closed the vote.
 * 在背包键打开的背包界面右上角放置指南书，供拿不到内嵌指南的 Wathe 受限背包的玩家使用：大厅玩家、对局外的玩家、
 * 死亡旁观者和创造模式玩家。无论处于什么状态，都是同一个按键、同一个位置。
 * Wathe 的地图投票界面也有同一本书和同一个指南键：投票开始时 Wathe 会把它盖在所有界面之上，而它不是背包，
 * 没有这两个入口，玩家不先关掉投票就看不了指南。
 */
public final class GuidebookInventoryButton {
    private static final int EDGE = 8;

    private GuidebookInventoryButton() {
    }

    /** Registers the screen hook and, through it, the rebindable guide key. 注册界面挂接，并一并注册可重绑的指南按键。 */
    public static void register() {
        ScreenEvents.AFTER_INIT.register(GuidebookInventoryButton::afterInit);
        GuidebookKeybind.register();
    }

    private static void afterInit(MinecraftClient client, Screen screen, int width, int height) {
        if (screen instanceof MapVotingScreen) {
            addToMapVote(client, screen, width);
            return;
        }
        if (screen instanceof dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen) {
            GuidebookKeybind.hook(screen);
            return;
        }
        if (screen instanceof InventoryScreen || screen instanceof CreativeInventoryScreen) {
            GuidebookKeybind.hook(screen);
        } else {
            return;
        }
        if (GuidebookClientState.entryPoint(client) != GuidebookEntryPoint.INVENTORY_BUTTON) {
            return;
        }
        GuidebookOpenButton book = new GuidebookOpenButton(width - EDGE - GuidebookOpenButton.SIZE, EDGE, screen);
        Screens.getButtons(screen).add(book);
        // Drawn after the inventory so it sits above slots and item tooltips; Fabric re-registers on every init.
        // 在背包绘制完成后再画，位于格子与物品提示之上；Fabric 每次初始化都会重新注册。
        ScreenEvents.afterRender(screen).register((current, context, mouseX, mouseY, delta) ->
                book.renderTooltip(context, client.textRenderer));
    }

    /**
     * The book and the guide key on Wathe's map vote screen, the vote screen as the guide's parent so closing the
     * guide returns to the vote. Only while votes are taken: during the roulette Wathe puts its vote screen back
     * every tick, and once the vote is over its screen draws nothing and Wathe closes it on the next tick.
     * Wathe 地图投票界面上的书本按钮与指南键，以投票界面作为指南的 parent，关闭指南即回到投票。仅在投票进行时有效：
     * 轮盘阶段 Wathe 每 tick 都会把投票界面放回来；投票结束后该界面不再绘制内容，Wathe 会在下一 tick 关闭它。
     */
    private static void addToMapVote(MinecraftClient client, Screen screen, int width) {
        ScreenKeyboardEvents.allowKeyPress(screen).register((current, key, scanCode, modifiers) ->
                !(guideOnMapVote(client) && GuidebookKeybind.onScreenKeyPress(current, key, scanCode)));

        List<ClickableWidget> buttons = Screens.getButtons(screen);
        // Wathe's re-init clears children today; stay idempotent in case that changes.
        // 目前 Wathe 重新 init 会清空子元素；这里保持幂等以防将来变化。
        buttons.removeIf(button -> button instanceof GuidebookOpenButton);
        // Top-right, above Wathe's upper brass bars (y 45..49) and right of its centred title and countdown: the same
        // corner as in an inventory. The replay button is at the bottom-right.
        // 右上角：位于 Wathe 顶部黄铜装饰线（y 45..49）上方、居中标题与倒计时的右侧，与背包界面中的位置相同。
        // 回放按钮在右下角。
        GuidebookOpenButton book = new GuidebookOpenButton(width - EDGE - GuidebookOpenButton.SIZE, EDGE, screen);
        book.visible = guideOnMapVote(client);
        buttons.add(book);
        ScreenEvents.afterTick(screen).register(current -> book.visible = guideOnMapVote(client));
        ScreenEvents.afterRender(screen).register((current, context, mouseX, mouseY, delta) ->
                book.renderTooltip(context, client.textRenderer));
    }

    private static boolean guideOnMapVote(MinecraftClient client) {
        MapVotingComponent voting = client.world == null
                ? null : MapVotingComponent.KEY.getNullable(client.world.getScoreboard());
        return voting != null && GuidebookEntryPoint.onMapVote(voting.isVotingActive(), voting.isRoulettePhase());
    }
}
