/*
 * Derived from StarRailExpress SackGhostMist at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The black-mist body of a Sack Ghost in its realm or shade form: a silhouette with a steady core whose edges drift,
 * built from six overlapping dark billboard puffs (head, torso, two shoulders, waist, hem), two dim red eye slits that
 * face where the body faces, and a short trail behind a moving ghost. Everything is drawn with one white texel of
 * {@code textures/entity/sack_ghost.png} as translucent entity geometry, so it takes depth, fog and outlines like any
 * entity. The origin is the feet, in the frame {@code EntityRenderDispatcher} hands to the player renderer.
 * <p>The trail needs no tick hook: each player's last positions are sampled once per entity tick from the draw itself
 * (the entity's {@code age} says when a tick passed) and kept in a weak map, so a player that leaves the world takes
 * its trail along and nothing has to be cleared on disconnect. Render thread only.
 * 布袋鬼里世界形态或鬼影形态的黑雾身体：主体稳定、边缘缓慢逸散的剪影，由六片互相衔接的深色公告板雾团（头、躯干、双肩、腰、下摆）、
 * 两道朝向身体正面的暗红细眼，以及移动时身后的短拖尾组成。全部用 {@code textures/entity/sack_ghost.png} 的一个白色纹素作为半透明
 * 实体几何绘制，因此与普通实体一样参与深度、雾与描边。原点在脚下，即 {@code EntityRenderDispatcher} 交给玩家渲染器的坐标系。
 * 拖尾不需要 tick 钩子：每名玩家最近的位置由绘制本身在每个实体刻采样一次（实体的 {@code age} 表明是否过了一刻），保存在弱引用表
 * 中，玩家离开世界时拖尾随之消失，断线时无需清理。仅限渲染线程。
 */
final class SackGhostMist {
    static final Identifier TEXTURE = Identifier.of("sparkdlc", "textures/entity/sack_ghost.png");
    private static final RenderLayer MIST = RenderLayer.getEntityTranslucent(TEXTURE);
    private static final RenderLayer EYES = RenderLayer.getEntityTranslucentEmissive(TEXTURE);
    private static final int TRAIL_LENGTH = 5;
    private static final int SEGMENTS = 16;
    // The centre of the white texel, so filtering never samples a neighbour. / 对准白色纹素中心，过滤时不会采到邻格。
    private static final float WHITE_UV = 63.5F / 64.0F;
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int[] SIDES = {-1, 1};
    // Weak keys; a Trail never refers back to its player. / 弱引用键；Trail 从不反向引用其玩家。
    private static final Map<AbstractClientPlayerEntity, Trail> TRAILS = new WeakHashMap<>();

    private static final class Trail {
        final ArrayDeque<Vec3d> points = new ArrayDeque<>();
        int sampledAge = Integer.MIN_VALUE;
    }

    private SackGhostMist() {
    }

    /**
     * Draws the mist body of {@code player}. {@code detail} is 0..2 ({@link SackGhostFormRules#mistDetail}); the
     * plainest level still shows the whole silhouette.
     * 绘制 {@code player} 的黑雾身体。{@code detail} 为 0..2（{@link SackGhostFormRules#mistDetail}）；最低档仍保留完整剪影。
     */
    static void body(AbstractClientPlayerEntity player, MatrixStack matrices, VertexConsumerProvider consumers,
                     float tickDelta, int detail) {
        // Each ghost breathes on its own phase. / 每个鬼各有自己的呼吸相位。
        float phase = player.age + tickDelta + player.getId() * 0.73F;
        cloud(matrices, consumers, phase, detail);
        eyes(player, matrices, consumers, tickDelta, phase);
        trail(player, matrices, consumers, tickDelta, phase, detail);
    }

    /** Six puffs that join into head, shoulders, torso and a narrowing hem; none of them orbits. / 六片雾团衔接成头、肩、躯干与渐收的下摆，不绕圈公转。 */
    private static void cloud(MatrixStack matrices, VertexConsumerProvider consumers, float time, int detail) {
        float breath = MathHelper.sin(time * 0.025F) * 0.012F;
        float sway = MathHelper.sin(time * 0.018F) * 0.018F;
        puff(matrices, consumers, sway, 1.5F + breath, 0.025F, 0.225F, 0.265F, 0.04F, 0.82F, 0x0B0A0F, MIST, true);
        puff(matrices, consumers, sway * 0.6F, 1.02F + breath, 0.0F, 0.295F, 0.53F, -0.03F, 0.68F, 0x08080B, MIST, true);
        puff(matrices, consumers, -0.18F + sway, 1.21F + breath, 0.015F, 0.21F, 0.32F, -0.12F, 0.4F, 0x100F14, MIST, true);
        puff(matrices, consumers, 0.18F + sway, 1.19F + breath, 0.02F, 0.21F, 0.32F, 0.12F, 0.4F, 0x100F14, MIST, true);
        puff(matrices, consumers, 0.01F - sway * 0.5F, 0.53F + breath, -0.015F, 0.185F, 0.46F, sway, 0.58F, 0x0B0A10, MIST, true);
        puff(matrices, consumers, -sway, 0.26F + breath, -0.025F, 0.095F, 0.22F, -sway, 0.36F, 0x121017, MIST, true);
        // Higher detail adds inner layers and thin wisps, never more big blobs. / 细节档只增加内部层次与细长逸散，不增加大圆团。
        for (int i = 0; i < detail * 2; i++) {
            float drift = time * 0.018F + i * 1.7F;
            puff(matrices, consumers, MathHelper.sin(drift) * 0.035F, 0.55F + i * 0.24F + breath,
                    MathHelper.cos(drift) * 0.025F, 0.13F, 0.36F, drift * 0.05F, 0.12F, 0x17161C, MIST, true);
        }
        int wisps = 2 + detail * 2;
        for (int i = 0; i < wisps; i++) {
            float rise = (time * 0.0035F + i / (float) wisps) % 1.0F;
            float side = i % 2 == 0 ? -1.0F : 1.0F;
            float drift = MathHelper.sin(time * 0.015F + i * 1.7F) * 0.035F;
            puff(matrices, consumers, side * (0.22F + rise * 0.1F) + drift, 0.4F + rise * 1.1F,
                    MathHelper.cos(i * 1.7F) * 0.06F, 0.045F + rise * 0.018F, 0.22F + rise * 0.17F,
                    side * 0.13F, (1.0F - rise) * 0.17F, 0x151419, MIST, true);
        }
    }

    /** Dim slits that face where the body faces, not round eyes that follow the viewer. / 低亮细缝只朝向身体正面，不是总看向观察者的大眼。 */
    private static void eyes(AbstractClientPlayerEntity player, MatrixStack matrices, VertexConsumerProvider consumers,
                             float tickDelta, float time) {
        float yaw = MathHelper.lerpAngleDegrees(tickDelta, player.prevBodyYaw, player.bodyYaw);
        float height = 1.505F + MathHelper.sin(time * 0.025F) * 0.012F;
        float intensity = 0.44F + MathHelper.sin(time * 0.02F) * 0.025F;
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
        for (int side : SIDES) {
            puff(matrices, consumers, side * 0.08F, height, 0.245F, 0.06F, 0.025F, side * 0.1F, 0.1F, 0x5E1621, EYES, false);
            puff(matrices, consumers, side * 0.08F, height, 0.247F, 0.038F, 0.009F, side * 0.1F, intensity, 0x9D2532, EYES, false);
        }
        matrices.pop();
    }

    /** Faint puffs where the ghost was during its last ticks. / 在鬼最近几刻所处的位置留下淡淡的雾团。 */
    private static void trail(AbstractClientPlayerEntity player, MatrixStack matrices,
                              VertexConsumerProvider consumers, float tickDelta, float phase, int detail) {
        Trail trail = TRAILS.computeIfAbsent(player, ignored -> new Trail());
        sample(player, trail);
        double x = MathHelper.lerp(tickDelta, player.prevX, player.getX());
        double y = MathHelper.lerp(tickDelta, player.prevY, player.getY());
        double z = MathHelper.lerp(tickDelta, player.prevZ, player.getZ());
        int layers = detail > 0 ? 2 : 1;
        int step = 0;
        for (Vec3d point : trail.points) {
            step++;
            double dx = point.x - x;
            double dy = point.y - y;
            double dz = point.z - z;
            double distanceSquared = dx * dx + dy * dy + dz * dz;
            if (distanceSquared < 0.02D || distanceSquared > 9.0D || step % 2 == 0) {
                continue;
            }
            float fade = (1.0F - step / (TRAIL_LENGTH + 1.0F)) * 0.18F;
            for (int i = 0; i < layers; i++) {
                float drift = phase * 0.018F + step * 1.7F + i;
                puff(matrices, consumers, (float) dx + MathHelper.sin(drift) * 0.025F, (float) dy + 0.55F + i * 0.42F,
                        (float) dz + MathHelper.cos(drift) * 0.025F, 0.15F + step * 0.012F, 0.36F, drift, fade,
                        0x0D0C11, MIST, true);
            }
        }
    }

    /**
     * One position per entity tick. A gap (the ghost was not drawn for a tick, or left and re-entered the form) or a
     * jump of more than 3 blocks starts the trail anew, so it never streaks across a teleport.
     * 每个实体刻记录一个位置。出现空档（鬼有一刻没被绘制，或离开后重新进入形态）或位移超过 3 格时拖尾重新开始，因此不会横跨一次传送。
     */
    private static void sample(AbstractClientPlayerEntity player, Trail trail) {
        int age = player.age;
        if (age == trail.sampledAge) {
            return;
        }
        Vec3d position = player.getPos();
        if (age != trail.sampledAge + 1
                || !trail.points.isEmpty() && trail.points.getFirst().squaredDistanceTo(position) > 9.0D) {
            trail.points.clear();
        }
        trail.sampledAge = age;
        trail.points.addFirst(position);
        if (trail.points.size() > TRAIL_LENGTH) {
            trail.points.removeLast();
        }
    }

    /**
     * One soft ellipse: a fan of {@link #SEGMENTS} segments whose alpha falls from the centre to 52 % at 0.42 of the
     * radius and to nothing at the rim, which hides the polygon and leaves no hard bright core. A billboard puff faces
     * the camera; the others lie in the current frame's XY plane.
     * 一片柔和的椭圆：{@link #SEGMENTS} 段扇形，透明度从中心降到半径 0.42 处的 52 %，再到边缘归零，看不出多边形，也没有过硬的中心亮斑。
     * 公告板雾团朝向镜头；其余位于当前坐标系的 XY 平面。
     */
    private static void puff(MatrixStack matrices, VertexConsumerProvider consumers, float x, float y, float z,
                             float width, float height, float spin, float alpha, int rgb, RenderLayer layer,
                             boolean billboard) {
        if (alpha <= 0.01F) {
            return;
        }
        matrices.push();
        matrices.translate(x, y, z);
        if (billboard) {
            matrices.multiply(MinecraftClient.getInstance().getEntityRenderDispatcher().getRotation());
        }
        VertexConsumer out = consumers.getBuffer(layer);
        MatrixStack.Entry entry = matrices.peek();
        int centre = MathHelper.clamp((int) (alpha * 255.0F), 0, 255);
        int middle = (int) (centre * 0.52F);
        float cosine = MathHelper.cos(spin);
        float sine = MathHelper.sin(spin);
        for (int i = 0; i < SEGMENTS; i++) {
            float a = i * MathHelper.TAU / SEGMENTS;
            float b = (i + 1) * MathHelper.TAU / SEGMENTS;
            float x1 = MathHelper.cos(a) * width;
            float y1 = MathHelper.sin(a) * height;
            float x2 = MathHelper.cos(b) * width;
            float y2 = MathHelper.sin(b) * height;
            float ax = x1 * cosine - y1 * sine;
            float ay = x1 * sine + y1 * cosine;
            float bx = x2 * cosine - y2 * sine;
            float by = x2 * sine + y2 * cosine;
            vertex(out, entry, 0.0F, 0.0F, rgb, centre);
            vertex(out, entry, ax * 0.42F, ay * 0.42F, rgb, middle);
            vertex(out, entry, bx * 0.42F, by * 0.42F, rgb, middle);
            vertex(out, entry, 0.0F, 0.0F, rgb, centre);
            vertex(out, entry, ax * 0.42F, ay * 0.42F, rgb, middle);
            vertex(out, entry, ax, ay, rgb, 0);
            vertex(out, entry, bx, by, rgb, 0);
            vertex(out, entry, bx * 0.42F, by * 0.42F, rgb, middle);
        }
        matrices.pop();
    }

    private static void vertex(VertexConsumer out, MatrixStack.Entry entry, float x, float y, int rgb, int alpha) {
        out.vertex(entry, x, y, 0.0F).color(alpha << 24 | rgb).texture(WHITE_UV, WHITE_UV)
                .overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(entry, 0.0F, 0.0F, 1.0F);
    }
}
