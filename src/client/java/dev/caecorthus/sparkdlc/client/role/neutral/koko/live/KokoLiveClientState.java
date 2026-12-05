package dev.caecorthus.sparkdlc.client.role.neutral.koko.live;

import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveFrame;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveGameKind;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Client-thread state of the live streams this client sees, fed only by the server's {@code koko_live_*} packets (see
 * {@code KokoClient}): the game of the local Koko's own stream (for her HUD row; the frames themselves go to her
 * {@link KokoLiveScreen}) and the latest frame of the one stream this client watches as a split-screen holder or
 * spectator ({@link KokoLiveViewerHud}). The server decides who receives frames; nothing here infers it. A watched
 * stream is dropped on its end packet or {@link #VIEWER_TIMEOUT_TICKS} client ticks without a frame. Also owns the
 * client tick counter the screen and the window extrapolate frames with.
 * 本客户端看到的直播的客户端线程状态，只由服务端的 {@code koko_live_*} 数据包写入（见 {@code KokoClient}）：本地可可自己直播的
 * 游戏（用于她的 HUD 行；画面本身交给她的 {@link KokoLiveScreen}），以及本客户端作为分屏持有者或旁观者观看的那一路直播的最新
 * 画面（{@link KokoLiveViewerHud}）。谁能收到画面由服务端决定，这里从不推断。观看的直播在收到结束包或连续
 * {@link #VIEWER_TIMEOUT_TICKS} 个客户端刻没有画面时移除。同时持有界面与小窗用来外推画面的客户端刻计数。
 */
public final class KokoLiveClientState {
    /** One second of client ticks without a frame hides the window. / 连续一秒客户端刻没有画面时隐藏小窗。 */
    public static final int VIEWER_TIMEOUT_TICKS = 20;
    /** Frames arrive every server tick; never extrapolate further than this. / 画面每个服务端刻到达；外推不超过此值。 */
    public static final float MAX_EXTRAPOLATION_TICKS = 3f;

    private static long clientTicks;

    private static int ownSessionId = -1;
    private static @Nullable KokoLiveGameKind ownKind;

    private static int viewerSessionId;
    private static @Nullable KokoLiveFrame viewerFrame;
    private static long viewerFrameTick;

    private KokoLiveClientState() {
    }

    /** Once per client tick (end of tick). / 每个客户端刻调用一次（刻末）。 */
    public static void tick() {
        clientTicks++;
        if (viewerFrame != null && clientTicks - viewerFrameTick > VIEWER_TIMEOUT_TICKS) {
            clearViewer();
        }
    }

    public static long clientTicks() {
        return clientTicks;
    }

    /**
     * Ticks since a frame that arrived at client tick {@code frameTick}, plus the partial tick, clamped to
     * [0, {@link #MAX_EXTRAPOLATION_TICKS}]; the {@code ticksSinceFrame} of {@code KokoLiveRenderer.render}.
     * 自客户端刻 frameTick 到达的画面以来经过的刻数加上不足一刻的部分，限制在 [0, MAX_EXTRAPOLATION_TICKS]；即
     * KokoLiveRenderer.render 的 ticksSinceFrame。
     */
    public static float ticksSince(long frameTick, float tickDelta) {
        float since = (clientTicks - frameTick) + tickDelta;
        return Math.max(0f, Math.min(MAX_EXTRAPOLATION_TICKS, since));
    }

    // ------------------------------------------------------------------------------------------------ own stream

    /** Her own stream opened (open packet). / 她自己的直播已打开（打开包）。 */
    public static void openOwn(int sessionId, KokoLiveGameKind kind) {
        ownSessionId = sessionId;
        ownKind = kind;
    }

    /** Her own stream ended (end packet); an older session's end changes nothing. / 她自己的直播已结束；旧会话的结束包不改变任何状态。 */
    public static void endOwn(int sessionId) {
        if (sessionId == ownSessionId) {
            ownSessionId = -1;
            ownKind = null;
        }
    }

    /**
     * Whether {@code sessionId} is her own running stream. Frames and end packets carry only the session id, never
     * the streamer, so a living Split Screen holder cannot learn who Koko is from them (session ids are unique per
     * server).
     * {@code sessionId} 是否为她自己正在进行的直播。画面包与结束包只带会话 id、从不带主播，因此持有小分屏的存活玩家
     * 无法从中得知谁是可可（会话 id 在服务器内唯一）。
     */
    public static boolean isOwnSession(int sessionId) {
        return ownSessionId > 0 && sessionId == ownSessionId;
    }

    /** The game of her own running stream, or null. / 她自己正在进行的直播的游戏，没有时为 null。 */
    public static @Nullable KokoLiveGameKind ownKind() {
        return ownKind;
    }

    // ------------------------------------------------------------------------------------------------ watched stream

    /**
     * A frame of someone else's stream. The watched stream is kept while it is fresh: a second stream's frames (two
     * Kokos live at once) wait until the first ends or goes quiet, so the window never flickers between them.
     * 他人直播的一帧画面。正在观看的直播在新鲜时保持不变：第二路直播（两名可可同时直播）的画面要等第一路结束或静默后才会接上，
     * 因此小窗不会在两者之间闪烁。
     */
    public static void acceptViewerFrame(int sessionId, KokoLiveFrame frame) {
        boolean same = sessionId == viewerSessionId;
        if (viewerFrame != null && !same) {
            return;
        }
        viewerSessionId = sessionId;
        viewerFrame = frame;
        viewerFrameTick = clientTicks;
    }

    /** The watched stream ended (end packet). / 正在观看的直播已结束（结束包）。 */
    public static void endViewer(int sessionId) {
        if (viewerFrame != null && sessionId == viewerSessionId) {
            clearViewer();
        }
    }

    public static @Nullable KokoLiveFrame viewerFrame() {
        return viewerFrame;
    }

    public static long viewerFrameTick() {
        return viewerFrameTick;
    }

    private static void clearViewer() {
        viewerSessionId = 0;
        viewerFrame = null;
    }

    /** Drops everything of the previous server; called on disconnect. / 清除上一个服务器的全部状态；断开连接时调用。 */
    public static void reset() {
        ownSessionId = -1;
        ownKind = null;
        clearViewer();
    }
}
