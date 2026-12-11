/*
 * Derived from StarRailExpress YouluSmokeBallRenderer (the Barbarian's smoke) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianSmokeEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/**
 * Renderer of the Barbarian's smoke ball: two translucent dark spheres, one inside the other
 * ({@link BarbarianSmokeRenderRules}), without the solid core StarRailExpress draws for another role's smoke. The
 * translucent entity layer does not cull back faces, so a viewer inside the ball sees it from within. Drawn for
 * everyone alike; what a player inside cannot see is the server's Blindness. Registered by
 * {@link BarbarianClientModule}.
 * 野人烟雾球的渲染器：一内一外两个半透明深色球体（{@link BarbarianSmokeRenderRules}），没有 StarRailExpress 为另一职业的烟雾绘制
 * 的实心内核。半透明实体渲染层不剔除背面，因此身处烟雾球内的观察者能从内部看到它。对所有人同样绘制；烟雾内的玩家看不见东西是
 * 服务端的失明效果所致。由 {@link BarbarianClientModule} 注册。
 */
public final class BarbarianSmokeRenderer extends EntityRenderer<BarbarianSmokeEntity> {
    private static final Identifier TEXTURE = Identifier.ofVanilla("textures/block/white_concrete.png");

    public BarbarianSmokeRenderer(EntityRendererFactory.Context context) {
        super(context);
        shadowRadius = 0.0F;
    }

    @Override
    public void render(BarbarianSmokeEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        float age = entity.livedTicks() + tickDelta;
        float radius = entity.radius();
        float appear = BarbarianSmokeRenderRules.appearAlpha(age);
        float dissipation = BarbarianSmokeRenderRules.dissipation(age, entity.maxLifetime());
        float outerFade = BarbarianSmokeRenderRules.smoothstep(dissipation);
        float innerFade = BarbarianSmokeRenderRules.innerFade(dissipation);
        float drawn = radius * BarbarianSmokeRenderRules.pulse(age)
                * BarbarianSmokeRenderRules.radiusMultiplier(dissipation);

        matrices.push();
        matrices.translate(0.0F, BarbarianSmokeRenderRules.rise(dissipation), 0.0F);
        VertexConsumer consumer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(TEXTURE));
        sphere(matrices, consumer, drawn, 14, 28, BarbarianSmokeRenderRules.OUTER_COLOR, outerFade,
                BarbarianSmokeRenderRules.alpha(BarbarianSmokeRenderRules.OUTER_ALPHA, outerFade, appear), light);
        sphere(matrices, consumer, drawn * BarbarianSmokeRenderRules.INNER_RADIUS_FACTOR, 12, 24,
                BarbarianSmokeRenderRules.INNER_COLOR, innerFade,
                BarbarianSmokeRenderRules.alpha(BarbarianSmokeRenderRules.INNER_ALPHA, innerFade, appear), light);
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private static void sphere(MatrixStack matrices, VertexConsumer consumer, float radius, int latSegments,
                               int lonSegments, int[] rest, float fade, int alpha, int light) {
        if (alpha <= 0) {
            return;
        }
        int[] target = BarbarianSmokeRenderRules.FADE_COLOR;
        SmokeSphereMesh.render(matrices, consumer, radius, latSegments, lonSegments,
                BarbarianSmokeRenderRules.lerpChannel(rest[0], target[0], fade),
                BarbarianSmokeRenderRules.lerpChannel(rest[1], target[1], fade),
                BarbarianSmokeRenderRules.lerpChannel(rest[2], target[2], fade), alpha, light);
    }

    @Override
    public Identifier getTexture(BarbarianSmokeEntity entity) {
        return TEXTURE;
    }
}
