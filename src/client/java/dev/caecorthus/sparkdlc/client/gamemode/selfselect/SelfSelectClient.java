package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectChatS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.jetbrains.annotations.Nullable;

/**
 * Client half of the self-select opening: puts up the black opening screen while the synced board is open for this
 * player and takes it down when the opening ends. Only this class opens or closes the screen; the screen itself
 * ignores Esc and follows the board by itself (a new pick, the faction's picks, the draw, a re-deal).
 * <p>
 * As in dual select, the first sight of an opening covers whatever is open except the death screen and the terrain
 * loading screen (the round is still behind Wathe's black fade; an open container is closed through the player so the
 * server learns of it); after that the screen is never forced over another one and comes back as soon as nothing is
 * open.
 * <p>
 * This class also keeps the faction chat of the opening: lines arrive as {@link SelfSelectChatS2CPayload}, are kept
 * only for a seat that talks and only while the opening is on screen, and are forgotten when it ends.
 * <p>
 * 自选开局阶段的客户端部分：同步告示板对本玩家开放期间显示全黑的开局界面，阶段结束时撤下。只有本类打开或关闭该界面；界面本身
 * 忽略 Esc，并自行跟随告示板（新的选择、阵营成员的选择、抽签、重新发牌）。与双选相同：首次看到开局阶段时覆盖当前界面（死亡界面
 * 与地形加载界面除外；此时对局仍在 Wathe 的黑屏之后，打开的容器经由玩家关闭，让服务端知道），此后绝不强行盖住其他界面，等没有
 * 任何界面打开时再回来。本类还保存开局阶段的阵营聊天：各行以 {@link SelfSelectChatS2CPayload} 到达，只为可交流的分组、且只在
 * 开局阶段展示期间保存，阶段结束即清空。
 */
public final class SelfSelectClient {
    /** The faction chat of the opening now on screen. / 当前开局阶段的阵营聊天。 */
    private static final SelfSelectChatLog CHAT = new SelfSelectChatLog();
    /** Whether the screen was already put up for the opening now running. / 当前这次开局阶段是否已经显示过界面。 */
    private static boolean shown;

    private SelfSelectClient() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SelfSelectClient::tick);
        ClientPlayNetworking.registerGlobalReceiver(SelfSelectChatS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> onChat(context.client(), payload)));
    }

    private static void onChat(MinecraftClient client, SelfSelectChatS2CPayload payload) {
        if (client.world == null || client.player == null) {
            return;
        }
        SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
        if (!board.isOpen() || !board.localView().concerns() || !board.localView().seat().talks()) {
            return;
        }
        // Kept as plain text; SelfSelectChatLog drops anything that could be read as formatting.
        // 作为纯文本保存；SelfSelectChatLog 会丢弃一切可能被当作格式的内容。
        CHAT.add(payload.sender(), payload.name(), payload.text(), client.player.getUuid());
    }

    private static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            shown = false;
            CHAT.clear();
            return;
        }
        SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
        boolean open = board.isOpen() && board.localView().concerns();
        Screen current = client.currentScreen;
        if (!open) {
            shown = false;
            CHAT.clear();
            if (current instanceof SelfSelectScreen) {
                // A dead player gets the death screen back from setScreen(null). / 死亡的玩家会经由 setScreen(null) 回到死亡界面。
                client.setScreen(null);
            }
            return;
        }
        if (current instanceof SelfSelectScreen) {
            return;
        }
        if (shown ? current != null : !mayCover(current)) {
            return;
        }
        if (current instanceof HandledScreen<?>) {
            client.player.closeHandledScreen();
        }
        client.setScreen(new SelfSelectScreen(CHAT));
        shown = true;
    }

    /** Screens the first sight of an opening may replace. / 首次看到开局阶段时可以替换的界面。 */
    private static boolean mayCover(@Nullable Screen screen) {
        return !(screen instanceof DeathScreen) && !(screen instanceof DownloadingTerrainScreen);
    }
}
