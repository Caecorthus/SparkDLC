package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectMenuPath.Shown;
import dev.caecorthus.sparkdlc.client.round.mapreset.SlimeTransitionClient;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectChatS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmoteS2CPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Client half of the self-select opening: puts up the black opening screen after the faction reveal for this
 * player and takes it down when the opening ends. Only this class opens or closes the screen; the screen follows the
 * board by itself (a new pick, the faction's picks, the draw, a re-deal).
 * <p>
 * Everyone stays on this screen through picks and reading (owner 2026-12-14), so unlike dual select this watcher
 * covers again whatever replaces the screen (a container the server opens is closed through the player, so the
 * server learns of it). What it leaves alone:
 * <ul>
 * <li>the vanilla screens that must not be fought: the death screen, terrain loading, a confirmation (the server's
 * resource pack prompt, a link), and a disconnect or progress message;</li>
 * <li>the game menu the player opened with Esc and the screens the player went to from it (the options and what is
 * under them, another mod's settings): {@link SelfSelectMenuPath} lets a screen in only when it is what is on screen
 * right after a click or a key on a screen already in. Esc is the one way out of the server, so it must keep
 * working; the opening is back the moment the menu is left.</li>
 * </ul>
 * A screen that comes over the menu any other way (a sign editor or a book the server opens) is covered like
 * anywhere else, and the menu exemption ends with it.
 * <p>
 * This class also keeps the faction chat of the opening: lines arrive as {@link SelfSelectChatS2CPayload}, are kept
 * only for a seat that talks and only for the group they were sent to (a re-deal into another faction starts an
 * empty log), and are forgotten when the opening ends. The opening's other two signals live here too, as data the
 * screen reads: the emotes of the local player's seat group ({@link #emotes()}, lines arrive as
 * {@link SelfSelectEmoteS2CPayload}; the killers have them too) and who of a talking faction has the microphone open
 * ({@link #talkers()}, fed by Simple Voice Chat's threads). Both are emptied exactly when the faction chat is.
 * <p>
 * 自选开局阶段的客户端部分：向本玩家展示阵营后显示全黑的开局界面，阶段结束时撤下。只有本类打开或关闭该界面；界面自行
 * 跟随告示板（新的选择、阵营成员的选择、抽签、重新发牌）。选择与阅读期间所有人都留在黑色界面里（所有者 2026-12-14），因此与双选
 * 不同：任何替换掉本界面的界面都会被重新盖住（服务端打开的容器经由玩家关闭，让服务端知道）。不去盖的有两类：其一是不能与之争抢的
 * 原版界面——死亡界面、地形加载、确认界面（服务端资源包提示、链接）、断开连接或进度提示；其二是玩家按 Esc 打开的游戏菜单以及玩家
 * 从它进入的界面（选项及其下各界面、其他模组的设置）——{@link SelfSelectMenuPath} 只在“已在路径上的界面处理完一次点击或按键后，
 * 屏幕上换成了它”时才把一个界面算进来。Esc 是离开服务器的唯一途径，必须一直可用；离开菜单后开局界面立即回来。以其他方式出现在菜单
 * 之上的界面（服务端打开的告示牌编辑界面或书本）会像平时一样被盖住，菜单的豁免也随之结束。
 * 本类还保存开局阶段的阵营聊天：各行以 {@link SelfSelectChatS2CPayload} 到达，只为可交流的分组、且只为其
 * 发往的那个分组保存（重新发牌到另一阵营后从空记录开始），阶段结束即清空。开局阶段的另外两种信号也以数据的形式保存在这里供界面读取：
 * 本地玩家所在阵营分组的表情（{@link #emotes()}，各行以 {@link SelfSelectEmoteS2CPayload} 到达；杀手同样拥有），以及可交流阵营中
 * 谁开着麦克风（{@link #talkers()}，由 Simple Voice Chat 的线程写入）。两者都恰好在阵营聊天被清空的时刻清空。
 */
public final class SelfSelectClient {
    /** The faction chat of the opening now on screen. / 当前开局阶段的阵营聊天。 */
    private static final SelfSelectChatLog CHAT = new SelfSelectChatLog();
    /** The emotes of the opening now on screen. / 当前开局阶段的表情。 */
    private static final SelfSelectEmoteLog EMOTES = new SelfSelectEmoteLog();
    /** Who of the local player's talking faction has the microphone open. / 本地玩家所在的可交流阵营中谁开着麦克风。 */
    private static final SelfSelectTalkers TALKERS = new SelfSelectTalkers();
    /**
     * The screen of the opening now running; one instance for the whole opening, so coming back from the game menu
     * keeps the row being read and the typed line. 当前开局阶段的界面；整个阶段共用一个实例，从游戏菜单回来后仍保留正在
     * 阅读的行与已输入的文字。
     */
    private static @Nullable SelfSelectScreen screen;
    /**
     * The game menu the player left the opening for, and the screens the player went to from it.
     * 玩家离开开局界面所进入的游戏菜单，以及玩家从它进入的各个界面。
     */
    private static final SelfSelectMenuPath MENU = new SelfSelectMenuPath();

    private SelfSelectClient() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SelfSelectClient::tick);
        ClientPlayNetworking.registerGlobalReceiver(SelfSelectChatS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> onChat(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(SelfSelectEmoteS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> onEmote(context.client(), payload)));
        // Fabric drops a screen's own listeners every time the screen is laid out again (a resize, coming back to
        // it), so they are put back here for a screen of the menu path.
        // Fabric 在界面每次重新布局（窗口缩放、返回该界面）时都会丢弃它自己的监听器，因此在这里为菜单路径上的界面重新挂上。
        ScreenEvents.AFTER_INIT.register((client, opened, width, height) -> {
            if (MENU.holds(opened)) {
                watch(opened);
            }
        });
    }

    /**
     * The emotes of the opening now on screen, for the screen to list, pop out and send
     * ({@link SelfSelectEmoteLog#send}). Empty outside an opening and for a viewer. Client thread.
     * 当前开局阶段的表情，供界面列出、弹出与发送（{@link SelfSelectEmoteLog#send}）。不在开局阶段以及观看者时为空。客户端线程。
     */
    public static SelfSelectEmoteLog emotes() {
        return EMOTES;
    }

    /**
     * Who of the local player's talking faction has the microphone open ({@link SelfSelectTalkers#talking}); nobody
     * for a killer, a viewer, outside an opening, or without Simple Voice Chat. Read on the client thread.
     * 本地玩家所在的可交流阵营中谁开着麦克风（{@link SelfSelectTalkers#talking}）；杀手、观看者、不在开局阶段或未安装 Simple
     * Voice Chat 时没有人。在客户端线程读取。
     */
    public static SelfSelectTalkers talkers() {
        return TALKERS;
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
        // On the path before it is shown, so its first layout already hooks its inputs. / 显示之前先加入路径，这样首次布局时就挂上了输入监听。
        Screen menu = new GameMenuScreen(true);
        MENU.open(menu);
        client.setScreen(menu);
    }

    /**
     * Hooks the inputs of a screen of the menu path. Fabric calls an after-input listener on the screen that took
     * the input, also when handling it replaced that screen: whatever is on screen then was opened by the player.
     * 监听菜单路径上某个界面的输入。Fabric 在接收输入的那个界面上调用“输入之后”的监听器，即使处理输入时该界面已被替换：此刻屏幕上
     * 的界面就是玩家打开的。
     */
    private static void watch(Screen onPath) {
        ScreenMouseEvents.afterMouseClick(onPath).register((from, mouseX, mouseY, button) -> went(from));
        ScreenMouseEvents.afterMouseRelease(onPath).register((from, mouseX, mouseY, button) -> went(from));
        ScreenKeyboardEvents.afterKeyPress(onPath).register((from, key, scanCode, modifiers) -> went(from));
        ScreenKeyboardEvents.afterKeyRelease(onPath).register((from, key, scanCode, modifiers) -> went(from));
    }

    private static void went(Screen from) {
        Screen now = MinecraftClient.getInstance().currentScreen;
        if (MENU.went(from, now)) {
            // Shown (and so laid out) before it joined the path: hook it now. / 它在加入路径之前就已显示（并完成布局）：现在挂上监听。
            watch(now);
        }
    }

    private static void onChat(MinecraftClient client, SelfSelectChatS2CPayload payload) {
        if (client.world == null || client.player == null) {
            return;
        }
        SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
        View view = board.localView();
        if (!board.showingSheet() || !view.concerns() || !view.seat().talks()) {
            return;
        }
        // The line belongs to the group the board shows now. / 这一行属于告示板当前显示的分组。
        CHAT.enter(SelfSelectChatLog.group(view));
        // Kept as plain text; SelfSelectChatLog drops anything that could be read as formatting.
        // 作为纯文本保存；SelfSelectChatLog 会丢弃一切可能被当作格式的内容。
        CHAT.add(payload.sender(), payload.name(), payload.text(), client.player.getUuid());
    }

    private static void onEmote(MinecraftClient client, SelfSelectEmoteS2CPayload payload) {
        if (client.world == null || client.player == null) {
            return;
        }
        SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
        View view = board.localView();
        if (!board.showingSheet() || !view.concerns() || !view.seat().signals()) {
            return;
        }
        // The emote belongs to the group the board shows now. / 这个表情属于告示板当前显示的分组。
        EMOTES.enter(SelfSelectEmoteLog.group(view));
        // A killer's line carries a number, never a player: "mine" is the local player's own number.
        // 杀手的行只带编号、不带玩家：编号等于本地玩家自己的编号即为“我发的”。
        boolean self = payload.number() > 0 ? payload.number() == view.selfNumber()
                : payload.sender().equals(client.player.getUuid());
        List<SelfSelectChatLog.Message> chat = CHAT.messages();
        EMOTES.add(payload.sender(), payload.name(), payload.number(), payload.emote(), payload.role(), self,
                SelfSelectEmoteLog.now(), chat.isEmpty() ? -1L : chat.getLast().number());
    }

    /**
     * Keeps the two signal logs on the group the board shows: called every tick the opening is open, also while
     * another screen is up, like the faction chat's.
     * 让两份信号数据跟随告示板当前显示的分组：开局阶段开放期间每刻调用，其他界面打开时也一样，与阵营聊天相同。
     */
    private static void follow(View view, UUID self) {
        EMOTES.enter(SelfSelectEmoteLog.group(view));
        List<UUID> mates = new ArrayList<>();
        if (view.seat().talks()) {
            view.mates().forEach(mate -> mates.add(mate.id()));
        }
        TALKERS.enter(self, mates);
    }

    private static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            forget();
            return;
        }
        SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
        View view = board.localView();
        if (board.isOpen() && !view.concerns()) {
            SlimeTransitionClient.clearObserverFade(client.world);
        }
        Screen current = client.currentScreen;
        if (!board.showingSheet() || !view.concerns()) {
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
        follow(view, client.player.getUuid());
        Shown shown = shown(current);
        if (!MENU.covers(current, shown)) {
            return;
        }
        if (shown == Shown.CONTAINER) {
            client.player.closeHandledScreen();
        }
        if (screen == null) {
            screen = new SelfSelectScreen(CHAT);
        }
        client.setScreen(screen);
    }

    private static void forget() {
        screen = null;
        MENU.leave();
        CHAT.clear();
        EMOTES.clear();
        TALKERS.clear();
    }

    /**
     * What {@code current} is to the watcher; {@link SelfSelectMenuPath#covers} decides from it. Protected are the
     * death screen, terrain loading, a confirmation (the server's resource pack prompt, a link the player is asked
     * about) and a disconnect or progress message.
     * {@code current} 对监视逻辑而言是什么；由 {@link SelfSelectMenuPath#covers} 据此判定。受保护的有：死亡界面、地形加载、
     * 确认界面（服务端资源包提示、询问玩家的链接）以及断开连接或进度提示。
     */
    private static Shown shown(@Nullable Screen current) {
        if (current == null) {
            return Shown.NOTHING;
        }
        if (current instanceof SelfSelectScreen) {
            return Shown.OPENING;
        }
        if (current instanceof DeathScreen || current instanceof DownloadingTerrainScreen
                || current instanceof ConfirmScreen || current instanceof DisconnectedScreen
                || current instanceof MessageScreen) {
            return Shown.PROTECTED;
        }
        return current instanceof HandledScreen<?> ? Shown.CONTAINER : Shown.OTHER;
    }
}
