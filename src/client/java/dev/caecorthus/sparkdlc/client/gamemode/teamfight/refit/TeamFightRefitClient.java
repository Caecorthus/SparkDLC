package dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit;

import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.EndRefitC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenRefitS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.StartRefitC2SPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Client half of the team fight refit (owner 2026-12-05: a loadout gun is refitted in TACZ's own refit screen). The
 * loadout screen's refit button sends {@link StartRefitC2SPayload}; the server lends a preview gun
 * ({@link TaczGuns#isRefitPreview}) into the selected hotbar slot and answers with {@link OpenRefitS2CPayload}. From
 * then on a client tick watcher runs the refit:
 *
 * <ul>
 * <li><b>Waiting.</b> The preview gun travels in vanilla inventory packets sent just before the payload. As soon as
 * the main hand holds it, TACZ's refit screen is opened on it ({@link TaczRefitScreen#create}); if it has not come
 * within {@value #OPEN_WAIT_TICKS} ticks, or the screen cannot be made, the refit is ended.</li>
 * <li><b>Open.</b> The first tick on which TACZ's refit screen is no longer the current screen (closed with Esc or
 * TACZ's refit key, replaced by another screen, the death screen) ends the refit. A refit screen left without its
 * preview gun for {@value #GUN_GONE_TICKS} ticks (the server took the gun back by itself) is closed and the refit
 * ended.</li>
 * </ul>
 *
 * <p>Ending is {@link EndRefitC2SPayload}, sent exactly once per refit; the server then stores the gun's attachments
 * and opens the loadout screen again by itself. The screen is watched by its class name each tick, not through a
 * mixin into its close path: every way out of it is covered alike. What the screen lists for the preview gun is
 * {@link RefitAttachmentList}, read from the catalog of the last loadout screen ({@link #rememberCatalog}).
 * The presets and refit codes at the top centre of the screen are {@link RefitPresetPanel}. Everything is reset on
 * disconnect. Client thread.</p>
 *
 * 团队战改装的客户端部分（所有者 2026-12-05：配装枪械在 TACZ 自己的改枪界面中改装）。配装界面的改装按钮发送
 * {@link StartRefitC2SPayload}；服务端把一把预览枪（{@link TaczGuns#isRefitPreview}）借到选中的快捷栏位，并以
 * {@link OpenRefitS2CPayload} 作答。此后由客户端刻监视推进改装：
 *
 * <ul>
 * <li><b>等待。</b>预览枪随原版物品栏数据包到达，这些数据包恰在该负载之前发送。主手一旦持有预览枪，就对它打开 TACZ 的改枪界面
 * （{@link TaczRefitScreen#create}）；若 {@value #OPEN_WAIT_TICKS} 刻内仍未到达，或界面无法创建，则结束改装。</li>
 * <li><b>已打开。</b>TACZ 的改枪界面不再是当前界面的第一刻（用 Esc 或 TACZ 的改枪键关闭、被其他界面替换、死亡界面）即结束改装。
 * 改枪界面连续 {@value #GUN_GONE_TICKS} 刻没有预览枪（服务端自行收回了枪）时，关闭界面并结束改装。</li>
 * </ul>
 *
 * <p>结束即发送 {@link EndRefitC2SPayload}，每次改装恰好发送一次；随后服务端保存枪上的配件，并自行重新打开配装界面。这里每刻按类名
 * 监视该界面，而不是向它的关闭流程注入 mixin：离开界面的每种方式都同样被覆盖。界面为预览枪列出的内容见
 * {@link RefitAttachmentList}，取自最近一次配装界面的目录（{@link #rememberCatalog}）。界面顶部中间的改枪方案与改枪码见
 * {@link RefitPresetPanel}。断开连接时全部重置。客户端线程。</p>
 */
public final class TeamFightRefitClient {
    /** How long the preview gun may take to arrive after {@link OpenRefitS2CPayload}. / 预览枪在该负载之后最多可迟到的刻数。 */
    private static final int OPEN_WAIT_TICKS = 40;
    /**
     * Ticks an open refit screen may be without its preview gun before it is closed. A slot update replaces the
     * stack in one step, so in a running refit the gun is never missing; the margin is only caution.
     * 已打开的改枪界面在被关闭前可以没有预览枪的刻数。栏位更新是一步替换物品，因此进行中的改装里枪不会缺失；这段余量只是出于谨慎。
     */
    private static final int GUN_GONE_TICKS = 10;

    private static GunCatalog catalog = GunCatalog.EMPTY;
    // > 0: the server announced a preview gun and the refit screen is not open on it yet.
    // > 0：服务端已告知预览枪，但尚未对它打开改枪界面。
    private static int waitTicks;
    // The refit screen was opened here and the end has not been sent yet.
    // 改枪界面已由这里打开，且尚未发送结束。
    private static boolean open;
    private static int gunGoneTicks;

    private TeamFightRefitClient() {
    }

    /**
     * Receivers and the client tick; called once from {@code TeamFightClient.register}.
     * 注册接收器与客户端刻；由 {@code TeamFightClient.register} 调用一次。
     */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(OpenRefitS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    waitTicks = OPEN_WAIT_TICKS;
                    gunGoneTicks = 0;
                }));
        ClientTickEvents.END_CLIENT_TICK.register(TeamFightRefitClient::tick);
        RefitPresetPanel.register();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    /**
     * The catalog of the last loadout screen the server opened; the refit screen lists what it offers.
     * 服务端最近一次打开的配装界面的目录；改枪界面列出的正是它提供的配件。
     */
    public static void rememberCatalog(GunCatalog catalog) {
        TeamFightRefitClient.catalog = catalog == null ? GunCatalog.EMPTY : catalog;
    }

    static GunCatalog catalog() {
        return catalog;
    }

    /**
     * Whether the loadout screen may offer its refit button: TACZ and its refit screen are there, and the server
     * takes the request.
     * 配装界面是否可以提供改装按钮：TACZ 及其改枪界面可用，且服务端接受该请求。
     */
    public static boolean canRefit() {
        return TaczGuns.isLoaded() && TaczRefitScreen.isAvailable()
                && ClientPlayNetworking.canSend(StartRefitC2SPayload.ID);
    }

    /**
     * The loadout screen's refit button: asks the server to store {@code loadout} and to lend the preview gun of its
     * primary or {@code secondary} gun. Does nothing where {@link #canRefit} is false.
     * 配装界面的改装按钮：请求服务端保存 {@code loadout}，并借出其主武器或副武器（{@code secondary}）的预览枪。
     * {@link #canRefit} 为 false 时什么都不做。
     */
    public static void request(Loadout loadout, boolean secondary) {
        if (loadout != null && canRefit()) {
            ClientPlayNetworking.send(new StartRefitC2SPayload(loadout, secondary));
        }
    }

    /**
     * Whether the refit screen opened here is the current screen and the main hand holds its preview gun. The gun
     * that screen works on is the first-person held item, which vanilla and Iris do not draw for a spectator; the
     * two hand mixins ({@code TaczRefitSpectatorHandMixin}, {@code TaczRefitSpectatorIrisHandMixin}) ask this to
     * draw it for one all the same (owner 2026-12-06: spectators refit too). False for TACZ's screen opened by its
     * own refit key and for any other gun.
     * 由这里打开的改枪界面是否为当前界面，且主手持有它的预览枪。该界面操作的枪就是第一人称手持物品，而原版与 Iris 都不为旁观者
     * 绘制它；两个手部 mixin（{@code TaczRefitSpectatorHandMixin}、{@code TaczRefitSpectatorIrisHandMixin}）据此仍为旁观者
     * 绘制（所有者 2026-12-06：旁观者也可以改装）。由 TACZ 自己的改枪键打开的界面以及其他任何枪都为 false。
     */
    public static boolean isShowingPreviewGun() {
        if (!open) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        return TaczRefitScreen.isShown(client.currentScreen) && holdsPreviewGun(client.player);
    }

    private static void tick(MinecraftClient client) {
        if (waitTicks > 0) {
            awaitPreviewGun(client);
        } else if (open) {
            watchOpenScreen(client);
        }
    }

    private static void awaitPreviewGun(MinecraftClient client) {
        if (!holdsPreviewGun(client.player)) {
            if (--waitTicks == 0) {
                // Also when a refit screen of an earlier request is still open. / 即使更早一次请求的改枪界面仍开着，也同样结束。
                end();
            }
            return;
        }
        waitTicks = 0;
        Screen screen = TaczRefitScreen.create();
        if (screen == null) {
            end();
            return;
        }
        // Set before the screen: setScreen runs the old screen's removal and the new screen's init at once.
        // 先置位再换界面：setScreen 会立即执行旧界面的移除与新界面的 init。
        open = true;
        gunGoneTicks = 0;
        client.setScreen(screen);
    }

    private static void watchOpenScreen(MinecraftClient client) {
        if (!TaczRefitScreen.isShown(client.currentScreen)) {
            end();
            return;
        }
        if (holdsPreviewGun(client.player)) {
            gunGoneTicks = 0;
        } else if (++gunGoneTicks >= GUN_GONE_TICKS) {
            // Not close(): TACZ's close path uploads the laser colour of the gun in hand, and this one is not ours.
            // 不走 close()：TACZ 的关闭流程会上传手中枪的镭射颜色，而此时手中的并不是预览枪。
            client.setScreen(null);
            end();
        }
    }

    private static boolean holdsPreviewGun(ClientPlayerEntity player) {
        return player != null && TaczGuns.isRefitPreview(player.getMainHandStack());
    }

    /**
     * Ends the refit towards the server, once: the state is cleared first, so nothing here can send it again.
     * 向服务端结束改装，仅一次：先清除状态，因此这里不会再次发送。
     */
    private static void end() {
        waitTicks = 0;
        open = false;
        gunGoneTicks = 0;
        if (ClientPlayNetworking.canSend(EndRefitC2SPayload.ID)) {
            ClientPlayNetworking.send(EndRefitC2SPayload.INSTANCE);
        }
    }

    private static void reset() {
        waitTicks = 0;
        open = false;
        gunGoneTicks = 0;
        catalog = GunCatalog.EMPTY;
        RefitAttachmentList.reset();
        RefitPresetPanel.reset();
    }
}
