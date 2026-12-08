/*
 * Derived from StarRailExpress RivalBladeCloakFeatureRenderer at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd
 * (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.client.render.WraithSteveProjection;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

/**
 * The battle cloak (战袍披风, spec §7.4): a procedural two-panel cloak hung from the body, swinging with speed, sprint
 * and falls, with emissive side trims. Crimson / azure by side while DUELING, dark with gold trims after. Drawn for a
 * player whose duel row says {@code cloak}, never for an invisible or spectating one nor under the Wraith's anonymised
 * view; {@code RivalBladesCapeMixin} hides the vanilla skin cape of the same players, so only one cape ever shows.
 * Registered on every player renderer (default and slim), so a Morphling skin swap keeps it. Geometry and colours are
 * StarRailExpress's (texture: vanilla white concrete tinted by vertex colour; body translucent, trims in the eyes
 * layer at full light).
 * 战袍披风（规格 §7.4）：挂在身体上的程序化两段披风，随速度、疾跑与下落摆动，两侧镶边自发光。决斗中按阵营方为红 / 蓝，之后为深色
 * 配金边。只为决斗行标记了 {@code cloak} 的玩家绘制，隐身、旁观或冤魂匿名视角下不绘制；{@code RivalBladesCapeMixin} 隐藏这些玩家的
 * 原版皮肤披风，因此始终只显示一件。注册在每个玩家渲染器上（默认与纤细），化形者切换皮肤后仍在。几何与颜色沿用 StarRailExpress
 * （贴图：原版白色混凝土，以顶点色着色；披风本体半透明，镶边用全亮的 eyes 层）。
 */
public final class RivalBladesCloakFeature
        extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    private static final Identifier WHITE = Identifier.ofVanilla("textures/block/white_concrete.png");
    private static final int FULL_LIGHT = 0x00F000F0;
    private static final int[] BODY = {0xEE35121B, 0xEE14223B};
    private static final int[] TRIM = {0xE6FF3344, 0xE63399FF};
    private static final int AFTER_BODY = 0xEE1E202B;
    private static final int AFTER_TRIM = 0xE6FFD166;

    public RivalBladesCloakFeature(
            FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context) {
        super(context);
    }

    /**
     * Whether {@code player} wears the battle cloak in this view (also hides its vanilla cape).
     * {@code player} 在当前视角下是否穿着战袍披风（同时隐藏其原版披风）。
     */
    public static boolean wears(PlayerEntity player) {
        Duellist row = RivalDuelWorldComponent.entry(player);
        return row != null && row.cloak() && !player.isInvisible() && !player.isSpectator()
                && SparkDlcServerConnection.isConfirmedServer() && !WraithSteveProjection.shouldAnonymizePlayer(player);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw,
                       float headPitch) {
        if (!wears(player)) {
            return;
        }
        Duellist row = RivalDuelWorldComponent.entry(player);
        if (row == null) {
            return;
        }
        int body;
        int trim;
        if (!row.dueling()) {
            body = AFTER_BODY;
            trim = AFTER_TRIM;
        } else {
            int side = row.side() == 1 ? 1 : 0;
            body = BODY[side];
            trim = TRIM[side];
        }
        double speed = player.getVelocity().horizontalLength();
        float swing = MathHelper.sin(animationProgress * 0.18F + limbAngle * 0.45F) * (3.5F + limbDistance * 9.0F);
        float baseTilt = 10.0F + MathHelper.clamp((float) speed * 125.0F + limbDistance * 22.0F, 0.0F, 48.0F);
        if (player.isFallFlying() || player.getVelocity().y < -0.15) {
            baseTilt += 16.0F;
        }
        float lowerTilt = baseTilt * 0.42F + swing * 0.7F;

        matrices.push();
        getContextModel().body.rotate(matrices);
        matrices.translate(0.0F, 0.02F, 0.145F);
        // Collar. / 护领。
        VertexConsumer cloth = buffers.getBuffer(RenderLayer.getEntityTranslucent(WHITE));
        box(cloth, matrices, -0.30F, -0.02F, -0.02F, 0.30F, 0.09F, 0.025F, body, light);
        // Upper panel and its glowing side trims. / 上段披风及其发光侧边。
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(baseTilt + swing * 0.35F));
        box(cloth, matrices, -0.28F, 0.04F, -0.01F, 0.28F, 0.56F, 0.022F, body, light);
        VertexConsumer glow = buffers.getBuffer(RenderLayer.getEyes(WHITE));
        box(glow, matrices, -0.29F, 0.04F, -0.012F, -0.255F, 0.56F, 0.024F, trim, FULL_LIGHT);
        box(glow, matrices, 0.255F, 0.04F, -0.012F, 0.29F, 0.56F, 0.024F, trim, FULL_LIGHT);
        // Lower panel with side and hem trims. / 下段摆尾及其侧边与下摆镶边。
        matrices.translate(0.0F, 0.56F, 0.0F);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(lowerTilt));
        cloth = buffers.getBuffer(RenderLayer.getEntityTranslucent(WHITE));
        box(cloth, matrices, -0.33F, 0.0F, -0.01F, 0.33F, 0.56F, 0.02F, body, light);
        glow = buffers.getBuffer(RenderLayer.getEyes(WHITE));
        box(glow, matrices, -0.34F, 0.0F, -0.012F, -0.305F, 0.56F, 0.022F, trim, FULL_LIGHT);
        box(glow, matrices, 0.305F, 0.0F, -0.012F, 0.34F, 0.56F, 0.022F, trim, FULL_LIGHT);
        box(glow, matrices, -0.34F, 0.52F, -0.014F, 0.34F, 0.57F, 0.024F, trim, FULL_LIGHT);
        matrices.pop();
    }

    private static void box(VertexConsumer buffer, MatrixStack matrices, float x0, float y0, float z0, float x1,
                            float y1, float z1, int argb, int light) {
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f m = entry.getPositionMatrix();
        face(buffer, m, entry, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, argb, light);
        face(buffer, m, entry, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, argb, light);
        face(buffer, m, entry, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, argb, light);
        face(buffer, m, entry, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, argb, light);
        face(buffer, m, entry, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, argb, light);
        face(buffer, m, entry, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, argb, light);
    }

    private static void face(VertexConsumer buffer, Matrix4f m, MatrixStack.Entry entry,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float nx, float ny, float nz, int argb, int light) {
        vertex(buffer, m, entry, x0, y0, z0, 0.0F, 0.0F, nx, ny, nz, argb, light);
        vertex(buffer, m, entry, x1, y1, z1, 1.0F, 0.0F, nx, ny, nz, argb, light);
        vertex(buffer, m, entry, x2, y2, z2, 1.0F, 1.0F, nx, ny, nz, argb, light);
        vertex(buffer, m, entry, x3, y3, z3, 0.0F, 1.0F, nx, ny, nz, argb, light);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f m, MatrixStack.Entry entry, float x, float y, float z,
                               float u, float v, float nx, float ny, float nz, int argb, int light) {
        buffer.vertex(m, x, y, z).color(argb).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(entry, nx, ny, nz);
    }
}
