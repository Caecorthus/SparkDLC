package dev.caecorthus.sparkdlc.client.gamemode.dualselect;

import dev.caecorthus.sparkdlc.client.round.mapreset.SlimeTransitionClient;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualRoleSelectionComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.jetbrains.annotations.Nullable;

/**
 * Puts up the dual-select sheet after the faction display for players with an offer, and takes it down when the
 * offer ends. Only this class opens or closes the sheet; the sheet itself ignores Esc.
 * <p>
 * The first sight of an offer covers whatever is open except the death screen and the terrain loading screen: the
 * round is still behind Wathe's black fade, so chat or the pause menu may give way, and an open container is closed
 * through the player so the server learns of it. After that the sheet is never forced over another screen; when
 * something else replaced it, it comes back as soon as nothing is open.
 * <p>
 * 双选局开局抉择页的开关：阵营展示结束后为有选项的玩家显示，选项结束时撤下。只有本类打开或关闭该页；页面本身忽略 Esc。
 * 首次看到选项时覆盖当前界面（死亡界面与地形加载界面除外）：此时对局仍在 Wathe 的黑屏之后，聊天或暂停菜单可以让位，打开的
 * 容器经由玩家关闭，让服务端知道。此后绝不强行盖住其他界面；若被别的界面顶掉，等没有任何界面打开时再回来。
 */
public final class DualSelectClient {
    /** Whether the sheet was already put up for the offer now running. / 当前这次选项是否已经显示过抉择页。 */
    private static boolean shown;

    private DualSelectClient() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(DualSelectClient::tick);
    }

    private static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            shown = false;
            return;
        }
        DualRoleSelectionComponent pick = DualRoleSelectionComponent.KEY.get(client.world.getScoreboard());
        if (pick.phase() == DualRoleSelectionComponent.Phase.BOARDING && pick.localBoardingFaction() == null
                || pick.phase() == DualRoleSelectionComponent.Phase.CHOOSING && pick.localOptions().isEmpty()) {
            SlimeTransitionClient.clearObserverFade(client.world);
        }
        boolean offered = pick.phase() == DualRoleSelectionComponent.Phase.CHOOSING
                && !pick.showingFaction() && !pick.localOptions().isEmpty();
        Screen current = client.currentScreen;
        if (!offered) {
            shown = false;
            if (current instanceof DualRoleSelectionScreen) {
                // A dead player gets the death screen back from setScreen(null). / 死亡的玩家会经由 setScreen(null) 回到死亡界面。
                client.setScreen(null);
            }
            return;
        }
        if (current instanceof DualRoleSelectionScreen sheet) {
            if (!sheet.options().equals(pick.localOptions())) {
                // Dealt again while the sheet is up: show the new offer. / 页面打开期间重新发牌：换成新的选项。
                client.setScreen(new DualRoleSelectionScreen(pick));
            }
            return;
        }
        if (shown ? current != null : !mayCover(current)) {
            return;
        }
        if (current instanceof HandledScreen<?>) {
            client.player.closeHandledScreen();
        }
        client.setScreen(new DualRoleSelectionScreen(pick));
        shown = true;
    }

    /** Screens the first sight of an offer may replace. / 首次看到选项时可以替换的界面。 */
    private static boolean mayCover(@Nullable Screen screen) {
        return !(screen instanceof DeathScreen) && !(screen instanceof DownloadingTerrainScreen);
    }
}
