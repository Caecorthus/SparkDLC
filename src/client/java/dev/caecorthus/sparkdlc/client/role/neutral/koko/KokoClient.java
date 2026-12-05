package dev.caecorthus.sparkdlc.client.role.neutral.koko;

import dev.caecorthus.sparkdlc.client.role.neutral.koko.live.KokoLiveClientState;
import dev.caecorthus.sparkdlc.client.role.neutral.koko.live.KokoLiveScreen;
import dev.caecorthus.sparkdlc.client.role.neutral.koko.live.KokoLiveViewerHud;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityHandler;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityRegistry;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveEndS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveFrameS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveOpenS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoSpeedToggleC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.UseKokoStreamC2SPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;

/**
 * Registers only Koko-owned client presentation and sends her requests. Presentation: her corner rows
 * ({@link KokoStreamHud}) and the split-screen viewer window ({@link KokoLiveViewerHud}), from one
 * confirmed-server-gated HUD callback; her keyed instinct outline of split-screen holders, and of everyone for 15 s
 * after a successful stream ({@link KokoInstinctHooks}); her mana is the shared mana row, which the server turns on.
 * Live stream: the three S2C receivers ({@code sparkdlc:koko_live_open} opens her {@link KokoLiveScreen},
 * {@code koko_live_frame} feeds her screen or a viewer's window, {@code koko_live_end} closes her screen without a
 * close request back or removes the window), all through {@link KokoLiveClientState}. Requests: the shared ability key
 * (and the tablet's LIVE section) sends the empty {@code sparkdlc:use_koko_stream}; her Role Skill 2 key (N) sends the
 * empty {@code sparkdlc:koko_speed_toggle}. Server authority: the client never predicts a stream, a game or the speed;
 * the server validates role, round, control states, cooldown, Fear and mana, runs the game, and resyncs
 * {@code sparkdlc:koko_player}. The corpse stream and the split screen's hand-over need no client code here: they are
 * vanilla right-clicks answered on the common side. Never touches the {@code gui.sparkdlc.skills} panel.
 * 只注册可可自有的客户端展示，并发送她的请求。展示：右下角各行（{@link KokoStreamHud}）与分屏观看小窗
 * （{@link KokoLiveViewerHud}），使用一个仅在已确认服务器上生效的 HUD 回调；按本能键对分屏持有者的描边，以及直播成功后 15 秒
 * 内对所有人的描边（{@link KokoInstinctHooks}）；她的魔力使用共享魔力行，由服务端开启。直播：三个 S2C 接收器
 * （{@code sparkdlc:koko_live_open} 打开她的 {@link KokoLiveScreen}，{@code koko_live_frame} 喂给她的界面或观众的小窗，
 * {@code koko_live_end} 关闭她的界面且不回发关闭请求，或移除小窗），统一经由 {@link KokoLiveClientState}。请求：共享技能键
 * （以及平板的直播分区）发送空的 {@code sparkdlc:use_koko_stream}；她的“职业技能 2”键（N）发送空的
 * {@code sparkdlc:koko_speed_toggle}。服务端权威：客户端从不预测直播、游戏或速度；职业、回合、受控状态、冷却、恐惧与魔力全部由
 * 服务端校验，游戏也由服务端运行，再重新同步 {@code sparkdlc:koko_player}。尸体直播与分屏的递交不需要这里的客户端代码：它们是
 * 原版右键，由通用端作答。从不触及 {@code gui.sparkdlc.skills} 面板。
 */
public final class KokoClient {
    private static boolean initialized;

    private KokoClient() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        KokoInstinctHooks.register();
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                KokoStreamHud.render(context);
                KokoLiveViewerHud.render(context, tickCounter);
            }
        });
        registerLiveReceivers();
        ClientTickEvents.END_CLIENT_TICK.register(client -> KokoLiveClientState.tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(KokoLiveClientState::reset));
        // Speed III on/off. The controller dispatches by the real synced role on a confirmed server only.
        // 速度 III 开关。分发器只在已确认的服务器上按同步的真实职业分发。
        SecondaryAbilityRegistry.register(KokoRules.ROLE_ID, new SecondaryAbilityHandler() {
            @Override
            public void onPressed(MinecraftClient client) {
                if (client.player != null && ClientPlayNetworking.canSend(KokoSpeedToggleC2SPayload.ID)) {
                    ClientPlayNetworking.send(new KokoSpeedToggleC2SPayload());
                }
            }
        });
    }

    /**
     * The live stream receivers. Only the server sends these, and only to the streamer (open) or to the streamer and
     * the viewers it chose (frame, end); the client shows what arrives and never sends a frame anywhere.
     * 直播接收器。这些数据包只由服务端发出，打开包只发给主播，画面与结束包只发给主播及服务端选定的观众；客户端只展示收到的
     * 内容，从不转发画面。
     */
    private static void registerLiveReceivers() {
        ClientPlayNetworking.registerGlobalReceiver(KokoLiveOpenS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    MinecraftClient client = context.client();
                    if (client.player == null) {
                        return;
                    }
                    KokoLiveClientState.openOwn(payload.sessionId(), payload.frame().kind());
                    if (client.currentScreen instanceof KokoLiveScreen screen
                            && screen.sessionId() == payload.sessionId()) {
                        screen.acceptFrame(payload.frame());
                        return;
                    }
                    // Replaces whatever is open (the tablet she started from, an inventory).
                    // 替换当前打开的任何界面（她开播所用的平板、背包等）。
                    client.setScreen(new KokoLiveScreen(payload.sessionId(), payload.frame()));
                }));
        ClientPlayNetworking.registerGlobalReceiver(KokoLiveFrameS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    MinecraftClient client = context.client();
                    if (client.player == null) {
                        return;
                    }
                    if (KokoLiveClientState.isOwnSession(payload.sessionId())) {
                        // Her own stream: only the open screen of that session shows it. 她自己的直播：只由该会话的界面显示。
                        if (client.currentScreen instanceof KokoLiveScreen screen
                                && screen.sessionId() == payload.sessionId()) {
                            screen.acceptFrame(payload.frame());
                        }
                        return;
                    }
                    KokoLiveClientState.acceptViewerFrame(payload.sessionId(), payload.frame());
                }));
        ClientPlayNetworking.registerGlobalReceiver(KokoLiveEndS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    MinecraftClient client = context.client();
                    if (client.player == null) {
                        return;
                    }
                    if (KokoLiveClientState.isOwnSession(payload.sessionId())) {
                        KokoLiveClientState.endOwn(payload.sessionId());
                        if (client.currentScreen instanceof KokoLiveScreen screen
                                && screen.sessionId() == payload.sessionId()) {
                            screen.endByServer();
                        }
                        return;
                    }
                    KokoLiveClientState.endViewer(payload.sessionId());
                }));
    }

    /**
     * Called by the shared ability-key dispatcher in {@code SparkDLCClient} when the local player's real role is
     * Koko. Checks nothing locally (no cooldown, mana or liveness test) and skips the send only when the server has no
     * receiver for the request (fail closed). The tablet's LIVE section sends the same request.
     * 当本地玩家的真实职业为可可时，由 {@code SparkDLCClient} 的共享技能键分发调用。本地不做任何检查（不查冷却、魔力或
     * 存活），仅在服务端没有该请求的接收器时跳过发送（失败即关闭）。平板的直播分区发送同一个请求。
     */
    public static void onAbilityKey(MinecraftClient client) {
        if (client != null && client.player != null && ClientPlayNetworking.canSend(UseKokoStreamC2SPayload.ID)) {
            ClientPlayNetworking.send(new UseKokoStreamC2SPayload());
        }
    }
}
