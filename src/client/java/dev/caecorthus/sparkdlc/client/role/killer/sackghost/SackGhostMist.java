/*
 * Derived from StarRailExpress SackGhostMist at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx.SackGhostInk;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The black-mist body of a Sack Ghost in its realm or shade form: a silhouette with a steady core whose edges drift,
 * built from six overlapping dark billboard puffs (head, torso, two shoulders, waist, hem), two dim red eye slits that
 * face where the body faces, and a short trail behind a moving ghost. Everything is drawn with the fx brush
 * ({@link SackGhostInk#cloud} for the silhouette, {@link SackGhostInk#puff} for eyes and trail: one white texel of
 * {@code textures/entity/sack_ghost.png} as translucent entity geometry), so it takes depth, fog and outlines like any
 * entity, and the body is the very figure the realm's leaving and returning effects draw. The puffs face the viewer
 * by the entity dispatcher's rotation, so a ghost drawn inside a GUI faces that view too. The origin is the feet, in
 * the frame {@code EntityRenderDispatcher} hands to the player renderer.
 * <p>The trail needs no tick hook: each player's last positions are sampled once per entity tick from the draw itself
 * (the entity's {@code age} says when a tick passed) and kept in a weak map, so a player that leaves the world takes
 * its trail along and nothing has to be cleared on disconnect. Render thread only.
 * 布袋鬼里世界形态或鬼影形态的黑雾身体：主体稳定、边缘缓慢逸散的剪影，由六片互相衔接的深色公告板雾团（头、躯干、双肩、腰、下摆）、
 * 两道朝向身体正面的暗红细眼，以及移动时身后的短拖尾组成。全部用特效画笔绘制（剪影用 {@link SackGhostInk#cloud}，眼睛与拖尾用
 * {@link SackGhostInk#puff}：以 {@code textures/entity/sack_ghost.png} 的一个白色纹素作为半透明实体几何），因此与普通实体一样参与
 * 深度、雾与描边，并且这个身体与里世界离体、回归特效画的是同一个雾形。雾团按实体分发器的旋转朝向观察者，因此在界面中绘制的鬼也朝向
 * 那个视角。原点在脚下，即 {@code EntityRenderDispatcher} 交给玩家渲染器的坐标系。
 * 拖尾不需要 tick 钩子：每名玩家最近的位置由绘制本身在每个实体刻采样一次（实体的 {@code age} 表明是否过了一刻），保存在弱引用表
 * 中，玩家离开世界时拖尾随之消失，断线时无需清理。仅限渲染线程。
 */
final class SackGhostMist {
    private static final int TRAIL_LENGTH = 5;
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
        Quaternionf facing = MinecraftClient.getInstance().getEntityRenderDispatcher().getRotation();
        // Six puffs that join into head, shoulders, torso and a narrowing hem; none of them orbits.
        // 六片雾团衔接成头、肩、躯干与渐收的下摆，不绕圈公转。
        SackGhostInk.cloud(matrices, consumers, facing, phase, 1.0F, 1.0F, detail);
        eyes(player, matrices, consumers, tickDelta, phase);
        trail(player, matrices, consumers, facing, tickDelta, phase, detail);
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
            // Not billboards: they lie in the body's own frame. / 不是公告板：它们位于身体自身的坐标系内。
            SackGhostInk.puff(matrices, consumers, SackGhostInk.EYES, null, side * 0.08F, height, 0.245F, 0.06F,
                    0.025F, side * 0.1F, 0.1F, 0x5E1621);
            SackGhostInk.puff(matrices, consumers, SackGhostInk.EYES, null, side * 0.08F, height, 0.247F, 0.038F,
                    0.009F, side * 0.1F, intensity, 0x9D2532);
        }
        matrices.pop();
    }

    /** Faint puffs where the ghost was during its last ticks. / 在鬼最近几刻所处的位置留下淡淡的雾团。 */
    private static void trail(AbstractClientPlayerEntity player, MatrixStack matrices,
                              VertexConsumerProvider consumers, Quaternionf facing, float tickDelta, float phase,
                              int detail) {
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
                SackGhostInk.puff(matrices, consumers, SackGhostInk.LAYER, facing,
                        (float) dx + MathHelper.sin(drift) * 0.025F, (float) dy + 0.55F + i * 0.42F,
                        (float) dz + MathHelper.cos(drift) * 0.025F, 0.15F + step * 0.012F, 0.36F, drift, fade,
                        0x0D0C11);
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
}
