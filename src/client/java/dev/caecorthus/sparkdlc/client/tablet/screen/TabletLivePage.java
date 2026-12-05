package dev.caecorthus.sparkdlc.client.tablet.screen;

import dev.caecorthus.sparkdlc.client.tablet.screen.TabletLivePainter.StartState;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletLivePainter.Status;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoComponent;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.UseKokoStreamC2SPayload;
import dev.caecorthus.sparkdlc.tablet.TabletFeature;
import dev.caecorthus.sparkdlc.tablet.TabletLayout.Rect;
import dev.caecorthus.sparkdlc.tablet.TabletUiSession.Section;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.KEY;

/**
 * 泽渡可可's live section (owner spec 2026-12-04), for a living real Koko ({@link TabletFeature#LIVE}): her stream state
 * from her owner-synced {@code KokoComponent} and shared mana, the three minigames and the payout rule
 * ({@link TabletLivePainter}), and a start button. The button only sends the empty {@link UseKokoStreamC2SPayload},
 * the request her ability key sends; it looks disabled (and sends nothing) while she is live, cooling down or short of
 * mana, and the server re-validates every gate anyway. On success the server's open packet replaces this screen with
 * her live screen; reopening the tablet afterwards lands back here. Nothing here comes from the tablet snapshot but the
 * feature bit, so the page never rebuilds on a snapshot: the button reads her state every tick and frame.
 * 泽渡可可的直播分区（所有者规格 2026-12-04），面向存活的真实可可（{@link TabletFeature#LIVE}）：来自她只同步给本人的
 * KokoComponent 与共享魔力的直播状态、三个小游戏与流量结算规则（{@link TabletLivePainter}），以及开播按钮。按钮只发送空的
 * {@link UseKokoStreamC2SPayload}，即她的技能键发送的请求；她直播中、冷却中或魔力不足时按钮显示为不可用（且不发送任何内容），
 * 服务端仍会重新校验每一道门槛。开播成功时服务端的打开包会用她的直播界面替换本界面；之后再打开平板时回到这里。除功能位外，
 * 这里没有任何内容来自平板快照，因此本页不会因快照重建：按钮每个 tick 与每帧读取她的状态。
 */
final class TabletLivePage implements TabletPage {
    // How long a sent start request keeps the button waiting (double clicks send once). 开播请求发出后按钮等待的时长（双击只发送一次）。
    private static final int PENDING_START_TICKS = 20;

    private final TabletScreen screen;
    private @Nullable TabletPressable startButton;
    private int pendingTicks;

    TabletLivePage(TabletScreen screen) {
        this.screen = screen;
    }

    @Override
    public void tick(boolean open) {
        if (pendingTicks > 0) {
            pendingTicks--;
        }
        if (open && startButton != null) {
            startButton.active = mayStart();
        }
    }

    @Override
    public void init(TabletSnapshot snapshot) {
        Rect rect = TabletLivePainter.startButtonRect(screen.textRenderer(), area());
        TabletPressable button = new TabletPressable(rect.x(), rect.y(), rect.width(), rect.height(),
                Text.translatable(KEY + "live.start", KokoRules.STREAM_MANA),
                this::start, (context, widget, hovered, delta) -> {
                    Status status = status();
                    boolean pending = pendingTicks > 0;
                    TabletSectionPainter.button(screen.canvas(), screen.textRenderer(), widget,
                            TabletLivePainter.startStyle(status, pending), TabletLivePainter.startIcon(status, pending),
                            TabletLivePainter.startLabel(status, pending), hovered, TabletTheme.LIVE);
                });
        button.active = mayStart();
        startButton = screen.keyed("live:start", screen.addChild(button));
    }

    private boolean mayStart() {
        return pendingTicks == 0 && status().start() == StartState.READY;
    }

    private void start() {
        // No-op when not ready (the look already says why) or the server has no receiver. 未就绪（外观已说明原因）或服务端无接收器时不发送。
        if (!mayStart() || !ClientPlayNetworking.canSend(UseKokoStreamC2SPayload.ID)) {
            return;
        }
        ClientPlayNetworking.send(new UseKokoStreamC2SPayload());
        pendingTicks = PENDING_START_TICKS;
        if (startButton != null) {
            startButton.active = false;
        }
        // Her live screen replaces the tablet; reopening it lands back on this page. 直播界面会替换平板；之后再打开时回到本页。
        TabletClientState.resumeOnNextOpen(Section.LIVE);
    }

    /** Live: a pulsing "live" pill; otherwise her split-screen viewers. 直播中：脉冲“直播中”胶囊；否则显示分屏观众数。 */
    @Override
    public int paintHeaderChip(TabletSnapshot snapshot, int right, int centerY, int maxWidth, long now) {
        Status status = status();
        if (status.live()) {
            return screen.chrome().paintPill(right, centerY, maxWidth,
                    Text.translatable(KEY + "live.state.live").getString(), TabletTheme.KILLER.pale(),
                    TabletTheme.withAlpha(TabletTheme.DANGER, 0x33), 0,
                    (canvas, x, y, size, color) -> screen.chrome().paintPulseDot(x + size / 2f, y + size / 2f, 3f,
                            color, now),
                    TabletTheme.DANGER);
        }
        return screen.chrome().paintPill(right, centerY, maxWidth,
                Text.translatable(KEY + "live.viewers_value", status.viewers()).getString(), TabletTheme.TEXT_2,
                TabletTheme.SURFACE, 0, TabletIcons::eye, TabletTheme.TEXT_2);
    }

    /** Ready to stream: a breathing dot on the rail tab. 可以开播时：侧栏标签上的呼吸圆点。 */
    @Override
    public void paintBadge(TabletSnapshot snapshot, Rect icon, long now) {
        if (snapshot.hasFeature(TabletFeature.LIVE) && status().start() == StartState.READY) {
            screen.chrome().paintBadgePulse(icon, TabletTheme.LIVE.base(), now);
        }
    }

    @Override
    public void paintBody(TabletSnapshot snapshot, int hoverX, int hoverY, long now) {
        TabletLivePainter.paint(screen.canvas(), screen.textRenderer(), area(), status());
    }

    private Rect area() {
        return screen.layout().bodyNoFooter();
    }

    /**
     * Her state, read from the local player's owner-synced components against the client world clock.
     * 她的状态：依据客户端世界时钟读取本地玩家只同步给本人的组件。
     */
    private static Status status() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return Status.NONE;
        }
        KokoComponent koko = KokoComponent.KEY.get(player);
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        long now = client.world.getTime();
        return new Status(koko.isLive(), koko.cooldownRemaining(now), witch.hasManaSystem(), witch.getMana(),
                koko.cheered(), koko.splitScreenHolders().size());
    }
}
