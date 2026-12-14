package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectChatS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.jetbrains.annotations.Nullable;

/**
 * Client half of the self-select opening: puts up the black opening screen while the synced board is open for this
 * player and takes it down when the opening ends. Only this class opens or closes the screen; the screen follows the
 * board by itself (a new pick, the faction's picks, the draw, a re-deal).
 * <p>
 * Everyone stays inside the black screen for the whole opening (owner 2026-12-14), so unlike dual select this watcher
 * covers again whatever replaces the screen (a container the server opens is closed through the player, so the
 * server learns of it). What it leaves alone: the death screen, terrain loading, a confirmation or disconnect
 * screen, and the game menu the player opened with Esc together with everything reached from it. Esc is the one way
 * out of the server, so it must keep working; the opening is back the moment the menu is left.
 * <p>
 * This class also keeps the faction chat of the opening: lines arrive as {@link SelfSelectChatS2CPayload}, are kept
 * only for a seat that talks and only for the group they were sent to (a re-deal into another faction starts an
 * empty log), and are forgotten when the opening ends.
 * <p>
 * 自选开局阶段的客户端部分：同步告示板对本玩家开放期间显示全黑的开局界面，阶段结束时撤下。只有本类打开或关闭该界面；界面自行
 * 跟随告示板（新的选择、阵营成员的选择、抽签、重新发牌）。整个开局阶段所有人都留在黑色界面里（所有者 2026-12-14），因此与双选
 * 不同：任何替换掉本界面的界面都会被重新盖住（服务端打开的容器经由玩家关闭，让服务端知道）。不去盖的有：死亡界面、地形加载、
 * 确认或断开连接界面，以及玩家按 Esc 打开的游戏菜单和由它进入的所有界面——Esc 是离开服务器的唯一途径，必须一直可用；离开菜单后
 * 开局界面立即回来。本类还保存开局阶段的阵营聊天：各行以 {@link SelfSelectChatS2CPayload} 到达，只为可交流的分组、且只为其
 * 发往的那个分组保存（重新发牌到另一阵营后从空记录开始），阶段结束即清空。
 */
public final class SelfSelectClient {
    /** The faction chat of the opening now on screen. / 当前开局阶段的阵营聊天。 */
    private static final SelfSelectChatLog CHAT = new SelfSelectChatLog();
    /**
     * The screen of the opening now running; one instance for the whole opening, so coming back from the game menu
     * keeps the row being read and the typed line. 当前开局阶段的界面；整个阶段共用一个实例，从游戏菜单回来后仍保留正在
     * 阅读的行与已输入的文字。
     */
    private static @Nullable SelfSelectScreen screen;
    /** The player left the opening screen for the game menu and is still in it. / 玩家从开局界面进了游戏菜单，且尚未离开。 */
    private static boolean inGameMenu;

    private SelfSelectClient() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SelfSelectClient::tick);
        ClientPlayNetworking.registerGlobalReceiver(SelfSelectChatS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> onChat(context.client(), payload)));
    }

    /**
     * Esc on the opening screen: the vanilla game menu, so the player can always leave the server. The watcher lets
     * it and what is opened from it stay, and covers again once the player is back in the game.
     * 开局界面上的 Esc：打开原版游戏菜单，玩家随时可以离开服务器。监视逻辑不去盖它以及由它进入的界面，玩家回到游戏后再重新盖住。
     */
    static void openGameMenu(@Nullable MinecraftClient client) {
        if (client == null || client.world == null) {
            return;
        }
        inGameMenu = true;
        client.setScreen(new GameMenuScreen(true));
    }

    private static void onChat(MinecraftClient client, SelfSelectChatS2CPayload payload) {
        if (client.world == null || client.player == null) {
            return;
        }
        SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
        View view = board.localView();
        if (!board.isOpen() || !view.concerns() || !view.seat().talks()) {
            return;
        }
        // The line belongs to the group the board shows now. / 这一行属于告示板当前显示的分组。
        CHAT.enter(SelfSelectChatLog.group(view));
        // Kept as plain text; SelfSelectChatLog drops anything that could be read as formatting.
        // 作为纯文本保存；SelfSelectChatLog 会丢弃一切可能被当作格式的内容。
        CHAT.add(payload.sender(), payload.name(), payload.text(), client.player.getUuid());
    }

    private static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            forget();
            return;
        }
        SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
        View view = board.localView();
        Screen current = client.currentScreen;
        if (!board.isOpen() || !view.concerns()) {
            forget();
            if (current instanceof SelfSelectScreen) {
                // A dead player gets the death screen back from setScreen(null). / 死亡的玩家会经由 setScreen(null) 回到死亡界面。
                client.setScreen(null);
            }
            return;
        }
        // Also while another screen is up: a re-deal into another faction must not keep the old faction's lines.
        // 其他界面打开时也照做：重新发牌到另一阵营后不能留着旧阵营的聊天。
        CHAT.enter(SelfSelectChatLog.group(view));
        if (current == null || current instanceof SelfSelectScreen) {
            inGameMenu = false;
        }
        if (current instanceof SelfSelectScreen || !mayCover(current, inGameMenu)) {
            return;
        }
        if (current instanceof HandledScreen<?>) {
            client.player.closeHandledScreen();
        }
        if (screen == null) {
            screen = new SelfSelectScreen(CHAT);
        }
        client.setScreen(screen);
    }

    private static void forget() {
        screen = null;
        inGameMenu = false;
        CHAT.clear();
    }

    /**
     * Whether the opening screen may replace {@code current}. Never the death screen, terrain loading, a confirmation
     * (the server's resource pack prompt) or a disconnect / progress message; and not the game menu path the player
     * chose with Esc, except a container the server opened over it.
     * 开局界面是否可以替换 {@code current}。死亡界面、地形加载、确认界面（服务端资源包提示）与断开连接 / 进度提示绝不替换；玩家按
     * Esc 进入的游戏菜单及其后续界面也不替换，但服务端在其上打开的容器除外。
     */
    private static boolean mayCover(@Nullable Screen current, boolean inGameMenu) {
        if (current instanceof DeathScreen || current instanceof DownloadingTerrainScreen
                || current instanceof ConfirmScreen || current instanceof DisconnectedScreen
                || current instanceof MessageScreen) {
            return false;
        }
        return !inGameMenu || current instanceof HandledScreen<?>;
    }
}
