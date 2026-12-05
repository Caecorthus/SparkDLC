package dev.caecorthus.sparkdlc.client.economy;

import dev.doctor4t.wathe.client.gui.StoreRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

/**
 * Holds the server-authorized team-wallet snapshot and its independent HUD animation.
 * 保存服务端授权的团队钱包快照，并维护独立的 HUD 动画状态。
 */
public final class KillerTeamEconomyClientHooks {
    // Mirrors the y anchor hard-coded in Wathe StoreRenderer.renderHud. / 对应 Wathe StoreRenderer.renderHud 中写死的 y 锚点。
    private static final int PERSONAL_ROW_Y = 6;
    private static StoreRenderer.MoneyNumberRenderer view = createRenderer();
    private static float offsetDelta;
    private static boolean visible;
    private static int balance;
    @Nullable
    private static ClientWorld snapshotWorld;

    private KillerTeamEconomyClientHooks() {
    }

    /**
     * Binds each authorized snapshot to the world active when it is handled on the client thread.
     * 每个授权快照绑定到客户端主线程处理时的世界，避免跨世界沿用旧余额。
     */
    public static void applySnapshot(@Nullable ClientWorld world, boolean canView, int serverBalance) {
        if (!canView || world == null) {
            reset();
            return;
        }

        if (snapshotWorld != world) {
            resetVisualState();
        }
        snapshotWorld = world;
        visible = true;
        setBalance(serverBalance);
    }

    public static void tick(@Nullable ClientWorld currentWorld) {
        if (!visible) {
            return;
        }
        if (snapshotWorld != currentWorld) {
            reset();
            return;
        }
        view.update();
    }

    public static void render(
            TextRenderer renderer,
            ClientPlayerEntity player,
            DrawContext context,
            float delta
    ) {
        if (!isShowing(player)) {
            if (visible) {
                reset();
            }
            return;
        }

        float pulse = 1.0f - Math.abs(offsetDelta) * 0.25f;
        int colour = MathHelper.packRgb(pulse, pulse / 3.0f, pulse / 3.0f) | 0xFF000000;
        int rowY = teamRowY(renderer.fontHeight);
        context.getMatrices().push();
        context.getMatrices().translate(context.getScaledWindowWidth() - 12, rowY, 0);
        withRowClip(context, rowY, renderer.fontHeight,
                () -> view.render(renderer, context, 0, 0, colour, delta));
        context.getMatrices().pop();
        offsetDelta = MathHelper.lerp(delta / 16.0f, offsetDelta, 0.0f);
    }

    /**
     * Wathe's personal odometer is clipped only while the team row is stacked directly beneath it.
     * 仅在团队行紧贴其下时裁剪 Wathe 个人余额的滚动数字，其它情况保持 Wathe 原样渲染。
     */
    public static void renderPersonalRow(ClientPlayerEntity player, DrawContext context, int fontHeight, Runnable draw) {
        if (isShowing(player)) {
            withRowClip(context, PERSONAL_ROW_Y, fontHeight, draw);
        } else {
            draw.run();
        }
    }

    /**
     * Asked by everything that stacks under Wathe's money (the inventory info cards, the mana row, the Tarot table):
     * the exclusive bottom y of the team wallet row drawn there, or 0 when none is showing; never negative (0, or a sum
     * of positive paddings and the font height). Client render thread only.
     * 供所有叠在 Wathe 金币下方的界面（背包信息卡、魔力行、塔罗表）查询：返回此处绘制的团队余额行的底边 y（不含），
     * 未显示时为 0；永不为负（要么是 0，要么是正的边距与字体高度之和）。仅限客户端渲染线程。
     */
    public static int topRightHudBottom() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !isShowing(client.player)) {
            return 0;
        }
        int fontHeight = client.textRenderer.fontHeight;
        return teamRowY(fontHeight) - 1 + rollingStep(fontHeight);
    }

    /**
     * The team wallet balance shown to {@code player}, or 0 when no team row is showing. The tablet's medical shop
     * adds it to the personal balance to tell whether a price can be paid (a purchase may draw its shortfall from the
     * purse; the server decides). Client render thread only.
     * 向 {@code player} 显示的团队钱包余额；未显示团队行时为 0。平板医疗商城把它加到个人余额上判断价格是否付得起（购买可从团队
     * 钱包补足差额；以服务端为准）。仅限客户端渲染线程。
     */
    public static int shownTeamBalance(ClientPlayerEntity player) {
        return isShowing(player) ? balance : 0;
    }

    private static boolean isShowing(ClientPlayerEntity player) {
        return visible && snapshotWorld == player.getWorld();
    }

    /**
     * Revocation, round cleanup, disconnect, and world replacement all discard the cached snapshot.
     * 权限撤销、回合清理、断线和世界切换都会丢弃缓存快照。
     */
    public static void reset() {
        visible = false;
        balance = 0;
        snapshotWorld = null;
        resetVisualState();
    }

    private static void setBalance(int newBalance) {
        if (balance != newBalance || view.getTarget() != newBalance) {
            offsetDelta = newBalance >= balance ? 0.6f : -0.6f;
            balance = newBalance;
            view.setTarget(newBalance);
        }
    }

    private static void resetVisualState() {
        view = createRenderer();
        offsetDelta = 0.0f;
        balance = 0;
    }

    private static StoreRenderer.MoneyNumberRenderer createRenderer() {
        StoreRenderer.MoneyNumberRenderer renderer = new StoreRenderer.MoneyNumberRenderer();
        renderer.setTarget(0.0f);
        return renderer;
    }

    static int teamRowY(int fontHeight) {
        return PERSONAL_ROW_Y + rollingStep(fontHeight);
    }

    /**
     * Wathe digits roll a full step above and below their anchor, so stacked rows are scissored to
     * their own step-high band instead of being spaced apart by the whole animation range.
     * Wathe 数字会滚出锚点上下各一格；紧贴的两行各自裁剪在一格高的带内，而不是靠空行避让动画。
     */
    static void withRowClip(DrawContext context, int rowY, int fontHeight, Runnable draw) {
        // One pixel of headroom keeps Wathe's 8px-ascent coin glyph; the band ends where the next row begins.
        // 上沿多留 1 像素容纳 Wathe 金币字形（ascent 8），下沿恰好止于下一行起点。
        int top = rowY - 1;
        context.enableScissor(0, top, context.getScaledWindowWidth(), top + rollingStep(fontHeight));
        try {
            draw.run();
        } finally {
            context.disableScissor();
        }
    }

    private static int rollingStep(int fontHeight) {
        return fontHeight + 2;
    }
}
