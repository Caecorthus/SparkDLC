/*
 * Derived from StarRailExpress SackGhostRenderer (replace, drawFirstPerson), SackGhostPlayerRenderMixin and
 * SackGhostHandRenderMixin at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindView;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * How this client shows a player in a Sack Ghost form ({@link SackGhostFormComponent}, synced to everyone and read
 * here for ANY player, whatever their role: the Shroud is an item's effect). The decisions are
 * {@link SackGhostFormRules}'; this class reads the synced flags and draws.
 * <ul>
 *     <li>{@link #replace}: called at HEAD of {@code PlayerEntityRenderer#render}
 *     ({@code SackGhostPlayerRendererMixin}); true = the vanilla player (model, armour, held items, cape, vanilla name
 *     tag) is not drawn, and the mist body was drawn in its place when the form has one;</li>
 *     <li>{@link #hidesLocalHands}: {@code GameRenderer#renderHand} HEAD ({@code SackGhostGameRendererMixin});</li>
 *     <li>{@link #renderEdgeMist}: the light mist at the lower screen edges of the ghost's own first-person view, drawn
 *     under every HUD layer ({@code SackGhostEdgeMistHudMixin}). StarRailExpress drew it as view-space puffs inside
 *     the hand pass it cancelled; here the hand pass is cancelled in {@code GameRenderer} (shader packs run their own
 *     hand pass through it), so the same six puffs are projected with the hand's fixed 70 degree field of view and
 *     drawn on the HUD instead, where no shader pack interferes;</li>
 *     <li>{@link #nameTagPassesThrough}: Wathe's role-name raycast and the labels cast like it skip such a player
 *     ({@code WraithNameTagPassThrough}).</li>
 * </ul>
 * A player without flags costs one component read on each path. Presentation only: nothing here reaches the server.
 * 本客户端如何呈现处于布袋鬼形态的玩家（{@link SackGhostFormComponent}，同步给所有人，这里对任何玩家读取，与其职业无关：隐身是物品的
 * 效果）。判定在 {@link SackGhostFormRules}；本类读取同步的标记并绘制。
 * {@link #replace}：在 {@code PlayerEntityRenderer#render} 的 HEAD 调用（{@code SackGhostPlayerRendererMixin}）；返回 true 表示不绘制
 * 原版玩家（模型、护甲、手持物、披风、原版名牌），形态带有黑雾身体时已在原位绘制。{@link #hidesLocalHands}：
 * {@code GameRenderer#renderHand} 的 HEAD（{@code SackGhostGameRendererMixin}）。{@link #renderEdgeMist}：鬼自己第一人称视角下屏幕下缘的
 * 轻雾，绘制在所有 HUD 层之下（{@code SackGhostEdgeMistHudMixin}）。StarRailExpress 在它取消的手部绘制里以视图空间雾团绘制；这里手部
 * 绘制在 {@code GameRenderer} 被取消（光影包经由它执行自己的手部绘制），因此把同样的六片雾团按手部固定的 70 度视野投影后改画在 HUD 上，
 * 不受光影包影响。{@link #nameTagPassesThrough}：Wathe 的职业名射线及同类标签射线跳过这样的玩家（{@code WraithNameTagPassThrough}）。
 * 没有标记的玩家在每条路径上只花费一次组件读取。仅为表现，不会影响服务端。
 */
public final class SackGhostFormRenderer {
    // The hand pass always uses a 70 degree vertical field of view. / 手部绘制恒用 70 度垂直视野。
    private static final float HAND_HALF_FOV_TAN = (float) Math.tan(Math.toRadians(35.0D));
    private static final int EDGE_MIST_RGB = 0x0E0D12;
    private static final int EDGE_MIST_SEGMENTS = 16;
    private static final int[] SIDES = {-1, 1};

    private SackGhostFormRenderer() {
    }

    /**
     * {@code PlayerEntityRenderer#render} HEAD, in the frame the dispatcher hands over (origin at the feet). Returns
     * true when the vanilla render must be cancelled: the player is hidden, or its mist body has just been drawn.
     * {@code PlayerEntityRenderer#render} 的 HEAD，处于分发器交来的坐标系（原点在脚下）。需要取消原版绘制时返回 true：玩家被隐藏，
     * 或其黑雾身体刚刚绘制完毕。
     */
    public static boolean replace(AbstractClientPlayerEntity player, float tickDelta, MatrixStack matrices,
                                  VertexConsumerProvider consumers) {
        int flags = SackGhostFormComponent.KEY.get(player).flags();
        if (flags == 0) {
            return false;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        Entity camera = client.getCameraEntity();
        double distanceSquared = camera == null ? 0.0D : camera.squaredDistanceTo(player);
        switch (SackGhostFormRules.look(flags, playing(player), distanceSquared)) {
            case VANILLA -> {
                return false;
            }
            case MIST -> SackGhostMist.body(player, matrices, consumers, tickDelta,
                    SackGhostFormRules.mistDetail(distanceSquared, particleDetail(client)));
            case HIDDEN -> {
            }
        }
        return true;
    }

    /** Whether the local player's first-person hands and held items are hidden. / 是否隐藏本地玩家的第一人称手与手持物。 */
    public static boolean hidesLocalHands() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return false;
        }
        int flags = SackGhostFormComponent.KEY.get(player).flags();
        return flags != 0 && SackGhostFormRules.hidesHands(flags, playing(player));
    }

    /**
     * Whether {@code player} is drawn as nothing or as the mist body instead of a player: the skateboard's
     * replaced-body pass ({@code SkateboardRenderer.renderUnderReplacedBody}) then draws no board, as it does for a
     * vanilla-invisible rider. / {@code player} 是否不按玩家绘制（不绘制，或绘制为黑雾身体）：此时滑板的替换身体绘制
     * （{@code SkateboardRenderer.renderUnderReplacedBody}）不画滑板，与原版隐身的骑手相同。
     */
    public static boolean replacesBody(PlayerEntity player) {
        int flags = SackGhostFormComponent.KEY.get(player).flags();
        return flags != 0 && SackGhostFormRules.replacesBody(flags, playing(player));
    }

    /**
     * Whether a name-tag raycast passes through {@code candidate}: a player in any form is never a label target, for
     * any viewer. / 名牌射线是否穿过 {@code candidate}：处于任一形态的玩家对任何观察者都不是标签目标。
     */
    public static boolean nameTagPassesThrough(@Nullable Entity candidate) {
        if (!(candidate instanceof PlayerEntity player)) {
            return false;
        }
        int flags = SackGhostFormComponent.KEY.get(player).flags();
        return flags != 0 && SackGhostFormRules.hidesNameTag(flags, playing(player));
    }

    /**
     * {@code InGameHud#render} HEAD: three faint dark puffs in each lower corner while the local player looks out of
     * its own eyes as the realm ghost or the shade. Shown exactly when vanilla would draw the hands (first person, own
     * camera, HUD not hidden, not asleep), and not in the Blind's view, whose screen is not a camera picture.
     * {@code InGameHud#render} 的 HEAD：本地玩家以里世界鬼形态或鬼影从自己的眼睛向外看时，两侧下角各有三片淡淡的深色雾团。恰好在原版会
     * 绘制手的情况下显示（第一人称、自己的镜头、未隐藏 HUD、未睡觉），盲人视图中不显示（其画面不是镜头画面）。
     */
    public static void renderEdgeMist(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        int flags = SackGhostFormComponent.KEY.get(player).flags();
        if (flags == 0
                || !SackGhostFormRules.showsEdgeMist(flags, playing(player))
                || client.options.hudHidden
                || !client.options.getPerspective().isFirstPerson()
                || client.getCameraEntity() != player
                || player.isSleeping()
                || BlindView.isActive(client)) {
            return;
        }
        float time = player.age + tickDelta;
        float centreX = context.getScaledWindowWidth() / 2.0F;
        float centreY = context.getScaledWindowHeight() / 2.0F;
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        VertexConsumer out = context.getVertexConsumers().getBuffer(RenderLayer.getGui());
        for (int side : SIDES) {
            for (int i = 0; i < 3; i++) {
                // The view-space puff of the hand pass: x right, y up, -z into the screen.
                // 手部绘制中的视图空间雾团：x 向右、y 向上、-z 指向屏幕内。
                float x = side * (0.72F + i * 0.08F);
                float y = -0.62F + i * 0.05F + MathHelper.sin(time * 0.025F + i) * 0.012F;
                float depth = 0.96F + i * 0.08F;
                // Pixels per view unit at that depth. / 该深度下每个视图单位对应的像素数。
                float unit = centreY / (depth * HAND_HALF_FOV_TAN);
                edgePuff(out, matrix, centreX + x * unit, centreY - y * unit,
                        (0.09F + i * 0.015F) * unit, (0.23F - i * 0.02F) * unit,
                        -side * 0.22F, 0.14F * (1.0F - i * 0.1F));
            }
        }
        context.draw();
    }

    /**
     * The mist puff as HUD quads. The y axis grows downwards, so the spin is mirrored, and the quads are wound as
     * {@code DrawContext#fill} winds its own (negative area in screen coordinates), so culling never drops them.
     * 以 HUD 四边形绘制的雾团。y 轴向下，因此旋转取反；四边形的绕序与 {@code DrawContext#fill} 相同（屏幕坐标下面积为负），不会被背面
     * 剔除丢弃。
     */
    private static void edgePuff(VertexConsumer out, Matrix4f matrix, float x, float y, float width, float height,
                                 float spin, float alpha) {
        int centre = MathHelper.clamp((int) (alpha * 255.0F), 0, 255) << 24 | EDGE_MIST_RGB;
        int middle = (int) (MathHelper.clamp((int) (alpha * 255.0F), 0, 255) * 0.52F) << 24 | EDGE_MIST_RGB;
        float cosine = MathHelper.cos(spin);
        float sine = MathHelper.sin(spin);
        for (int i = 0; i < EDGE_MIST_SEGMENTS; i++) {
            float a = i * MathHelper.TAU / EDGE_MIST_SEGMENTS;
            float b = (i + 1) * MathHelper.TAU / EDGE_MIST_SEGMENTS;
            float x1 = MathHelper.cos(a) * width;
            float y1 = MathHelper.sin(a) * height;
            float x2 = MathHelper.cos(b) * width;
            float y2 = MathHelper.sin(b) * height;
            float ax = x1 * cosine - y1 * sine;
            float ay = x1 * sine + y1 * cosine;
            float bx = x2 * cosine - y2 * sine;
            float by = x2 * sine + y2 * cosine;
            out.vertex(matrix, x, y, 0.0F).color(centre);
            out.vertex(matrix, x + bx * 0.42F, y + by * 0.42F, 0.0F).color(middle);
            out.vertex(matrix, x + ax * 0.42F, y + ay * 0.42F, 0.0F).color(middle);
            out.vertex(matrix, x, y, 0.0F).color(centre);
            out.vertex(matrix, x + ax * 0.42F, y + ay * 0.42F, 0.0F).color(middle);
            out.vertex(matrix, x + bx * 0.42F, y + by * 0.42F, 0.0F).color(middle);
            out.vertex(matrix, x + bx, y + by, 0.0F).color(EDGE_MIST_RGB);
            out.vertex(matrix, x + ax, y + ay, 0.0F).color(EDGE_MIST_RGB);
        }
    }

    /** Alive and not a spectator: only such a player's flags count. / 存活且不是旁观者：只有这样的玩家的标记才算数。 */
    private static boolean playing(PlayerEntity player) {
        return player.isAlive() && !player.isSpectator();
    }

    private static int particleDetail(MinecraftClient client) {
        ParticlesMode mode = client.options.getParticles().getValue();
        return mode == ParticlesMode.ALL ? 2 : mode == ParticlesMode.DECREASED ? 1 : 0;
    }
}
