package dev.caecorthus.sparkdlc.client.item.noose;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.item.noose.NooseEntity;
import dev.caecorthus.sparkdlc.item.noose.NooseRules;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Draws the Noose procedurally on one cutout, no-cull entity layer (so the instinct outline follows the rope): a small
 * knot against the block's underside, a hemp rope (a square prism 1.5 px wide) and its loop (a ring of
 * {@link #LOOP_SEGMENTS} short prisms). Idle: the rope hangs {@link NooseRules#IDLE_ROPE_LENGTH} with a vertical loop of
 * {@link NooseRules#LOOP_RADIUS} below it, swaying a little. Occupied: the rope runs from the knot to a hangman's knot
 * behind the victim's head and the loop is drawn tight under the head, tilted with its fixed droop and turned with the
 * victim's body ({@link NooseEntity#victimFeetY}, interpolated); it hugs the outside of the player model's head (half
 * width 0.234), so the rope never disappears inside it. A strangled victim's corpse left hanging (owner 2026-12-05) is
 * drawn the same way, with the corpse's deeper droop and slow twist ({@link NooseClientRules#corpseTwist}), which
 * {@code NooseHangedBodyPoseMixin} gives the corpse model too. The rope texture wraps once around the
 * four faces and repeats every {@link #TILE_LENGTH} along the rope, so the twist reads as a helix; light is sampled
 * every {@link #LIGHT_STEP} along the rope. The matrices are relative to the entity, whose box top touches the block's
 * underside. Frustum culling uses the entity's own visibility box, which covers the rope and loop.
 * 在一个 cutout、不剔除背面的实体渲染层上程序化绘制套绳（因此本能描边沿绳子走）：贴住方块底面的小绳结、麻绳（1.5 像素宽的
 * 方柱）及其绳圈（{@link #LOOP_SEGMENTS} 段短方柱组成的环）。空闲：绳子下垂 {@link NooseRules#IDLE_ROPE_LENGTH}，下方挂着
 * 半径 {@link NooseRules#LOOP_RADIUS} 的竖直绳圈，轻微摆动。被占用：绳子从绳结连到受害者颈后的绞刑结（{@link NooseEntity#victimFeetY}，
 * 插值），绳圈紧贴在头部下方，随头部的固定前倾倾斜、随受害者身体转向；它贴在玩家模型头部（半宽 0.234）外侧，
 * 绳子不会没入头部。被勒死后仍挂着的尸体（所有者 2026-12-05）以同样方式绘制，只是换成尸体更深的前倾与缓慢扭转
 * （{@link NooseClientRules#corpseTwist}），{@code NooseHangedBodyPoseMixin} 也让尸体模型摆出同样姿态。绳索贴图绕四个面一周、沿绳长每 {@link #TILE_LENGTH} 重复一次，扭纹呈螺旋状；沿绳每 {@link #LIGHT_STEP}
 * 取样一次光照。矩阵以实体为原点，实体碰撞箱顶面贴住方块底面。视锥剔除使用实体自身覆盖绳子与绳圈的可见范围箱。
 */
public final class NooseEntityRenderer extends EntityRenderer<NooseEntity> {
    private static final Identifier TEXTURE = SparkDLC.id("textures/entity/noose_rope.png");
    private static final RenderLayer LAYER = RenderLayer.getEntityCutoutNoCull(TEXTURE);
    private static final float PIXEL = 1.0F / 16.0F;
    private static final float ROPE_HALF_WIDTH = 0.75F * PIXEL;
    private static final float KNOT_HALF_WIDTH = 1.5F * PIXEL;
    private static final float KNOT_HEIGHT = 2.0F * PIXEL;
    private static final float SLIP_KNOT_HALF_WIDTH = 1.0F * PIXEL;
    private static final float SLIP_KNOT_HEIGHT = 2.5F * PIXEL;
    static final int LOOP_SEGMENTS = 12;
    /**
     * Half extent of the neck loop, a rounded square just outside the player head (half width 0.234) plus the rope.
     * 颈部绳圈的半边长：圆角方形，恰好位于玩家头部（半宽 0.234）加绳宽之外。
     */
    private static final float NECK_LOOP_HALF_EXTENT = 0.285F;
    /**
     * Height of the player model's head pivot above the feet: the head meets the body 24 px up, and the model is drawn
     * at 15/16 scale. / 玩家模型头部枢轴距脚底的高度：头与身体在 24 像素处相接，模型按 15/16 绘制。
     */
    private static final float HEAD_PIVOT_HEIGHT = 24.0F * PIXEL * 15.0F / 16.0F;
    /**
     * The loop's centre line runs this far under the head's bottom face: about the rope's half width, so the rope's
     * upper edge meets the jaw instead of covering the chin. / 绳圈中心线位于头部底面下方这么远：约为绳子半宽，使绳子上沿贴住下颌而
     * 不盖住下巴。
     */
    private static final float LOOP_DROP = 0.045F;
    /** Height of the hangman's knot centre above the loop. / 绞刑结中心高出绳圈的距离。 */
    private static final float HANGMAN_KNOT_RISE = 0.06F;
    /** Drop of the short slanted piece from the top knot to the vertical rope. / 顶部绳结到竖直绳段之间斜段的落差。 */
    private static final float SHOULDER_DROP = 0.06F;
    /** One 16 px tile of the weave per this much rope (6 px, the rope's circumference). / 每这么长的绳对应一块 16 像素纹理（6 像素，即绳的周长）。 */
    static final float TILE_LENGTH = 0.375F;
    static final double LIGHT_STEP = 0.5D;
    private static final float SWAY_DEGREES = 2.0F;
    private static final float SWAY_RATE = 0.06F;
    private static final int WHITE = 0xFFFFFFFF;

    public NooseEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(NooseEntity noose, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        VertexConsumer consumer = vertexConsumers.getBuffer(LAYER);
        Vec3d origin = noose.getLerpedPos(tickDelta);
        float top = NooseRules.BOX_SIZE;
        float knotBottom = top - KNOT_HEIGHT;
        cuboid(consumer, matrices.peek(), 0.0F, knotBottom, 0.0F, top, KNOT_HALF_WIDTH, light);
        if (noose.isOccupied()) {
            renderHanging(noose, tickDelta, origin, matrices.peek(), consumer, knotBottom, light);
        } else {
            renderIdle(noose, tickDelta, origin, matrices, consumer, top, knotBottom, light);
        }
        super.render(noose, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(NooseEntity noose) {
        return TEXTURE;
    }

    /** Idle rope and its hanging loop, swaying around the knot. / 空闲时的绳子与下垂绳圈，绕绳结轻微摆动。 */
    private static void renderIdle(NooseEntity noose, float tickDelta, Vec3d origin, MatrixStack matrices,
                                   VertexConsumer consumer, float top, float knotBottom, int knotLight) {
        World world = noose.getWorld();
        // Per-entity phase, so neighbouring nooses do not swing in step. / 每个实体相位不同，相邻套绳不会同步摆动。
        float phase = (noose.age + tickDelta) * SWAY_RATE + noose.getId();
        matrices.push();
        matrices.translate(0.0F, top, 0.0F);
        matrices.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(noose.getYaw()));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(SWAY_DEGREES * MathHelper.sin(phase)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(0.6F * SWAY_DEGREES * MathHelper.cos(0.83F * phase)));
        matrices.translate(0.0F, -top, 0.0F);
        MatrixStack.Entry entry = matrices.peek();

        float loopTop = (float) (top - NooseRules.IDLE_ROPE_LENGTH);
        float v = strand(consumer, entry, world, origin, 0.0F, knotBottom, 0.0F, 0.0F, loopTop, 0.0F, 0.0F,
                knotLight);
        int loopLight = sampleLight(world, origin, 0.0F, loopTop - (float) NooseRules.LOOP_RADIUS, 0.0F);
        cuboid(consumer, entry, 0.0F, loopTop - SLIP_KNOT_HEIGHT * 0.5F, 0.0F, loopTop + SLIP_KNOT_HEIGHT * 0.5F,
                SLIP_KNOT_HALF_WIDTH, loopLight);
        // A vertical circle hanging from the slip knot. / 挂在活结下的竖直圆环。
        float radius = (float) NooseRules.LOOP_RADIUS;
        float centerY = loopTop - radius;
        float previousX = 0.0F;
        float previousY = loopTop;
        for (int i = 1; i <= LOOP_SEGMENTS; i++) {
            float angle = MathHelper.TAU * i / LOOP_SEGMENTS;
            float x = radius * MathHelper.sin(angle);
            float y = centerY + radius * MathHelper.cos(angle);
            float next = v + segmentLength(previousX, previousY, 0.0F, x, y, 0.0F) / TILE_LENGTH;
            prism(consumer, entry, previousX, previousY, 0.0F, x, y, 0.0F, v, next, loopLight, loopLight);
            v = next;
            previousX = x;
            previousY = y;
        }
        matrices.pop();
    }

    /**
     * Occupied: knot, a short slant back, the rope down behind the head, the hangman's knot and the neck loop. The
     * loop is drawn in the head's frame ({@link #HEAD_PIVOT_HEIGHT}, the body's yaw, the fixed
     * {@link NooseClientRules#HANGED_HEAD_PITCH} droop that {@code NooseHangedPoseMixin} gives the model), just under
     * the head: tilted with the drooping head, its front runs under the jaw and its back rises behind the head to the
     * knot. A level loop at one height cut across the mouth, because the drooping chin drops below it. A hanging
     * corpse uses {@link NooseClientRules#CORPSE_HEAD_PITCH} and its twist instead, matching
     * {@code NooseHangedBodyPoseMixin}.
     * 被占用：绳结、向后的短斜段、头后垂下的绳子、绞刑结与颈部绳圈。绳圈按头部坐标系绘制（{@link #HEAD_PIVOT_HEIGHT}、身体偏航、
     * {@code NooseHangedPoseMixin} 给模型的固定前倾 {@link NooseClientRules#HANGED_HEAD_PITCH}），紧贴头部下方：随低垂的头倾斜，
     * 前端兜在下颌下，后端在头后升到绞刑结。水平且固定高度的绳圈会横穿嘴部，因为低垂的下巴会落到它下面。吊着的尸体改用
     * {@link NooseClientRules#CORPSE_HEAD_PITCH} 及其扭转，与 {@code NooseHangedBodyPoseMixin} 一致。
     */
    private static void renderHanging(NooseEntity noose, float tickDelta, Vec3d origin, MatrixStack.Entry entry,
                                      VertexConsumer consumer, float knotBottom, int knotLight) {
        World world = noose.getWorld();
        LivingEntity victim = noose.hanged();
        boolean corpse = noose.holdsCorpse();
        float scale = victim == null ? 1.0F : victim.getScale();
        float bodyYaw = victim == null ? noose.getYaw()
                : MathHelper.lerpAngleDegrees(tickDelta, victim.prevBodyYaw, victim.bodyYaw);
        if (corpse) {
            bodyYaw += NooseClientRules.corpseTwist(noose.age + tickDelta, noose.getId());
        }
        float yawRadians = bodyYaw * MathHelper.RADIANS_PER_DEGREE;
        // Minecraft yaw: facing is (-sin, cos); "back" is its opposite, "side" is at right angles to both.
        // Minecraft 偏航：朝向为 (-sin, cos)；“后”与之相反，“侧”与二者垂直。
        float backX = MathHelper.sin(yawRadians);
        float backZ = -MathHelper.cos(yawRadians);
        float sideX = MathHelper.cos(yawRadians);
        float sideZ = MathHelper.sin(yawRadians);
        float pitchRadians = NooseClientRules.headPitch(corpse) * MathHelper.RADIANS_PER_DEGREE;
        float cosPitch = MathHelper.cos(pitchRadians);
        float sinPitch = MathHelper.sin(pitchRadians);

        // The model is drawn scaled by the player's scale about its feet, the head pivot with it.
        // 模型以脚底为原点按玩家缩放绘制，头部枢轴随之缩放。
        float pivotY = (float) (noose.victimFeetY(tickDelta) + HEAD_PIVOT_HEIGHT * scale - origin.y);
        float extent = NECK_LOOP_HALF_EXTENT * scale;
        float drop = LOOP_DROP * scale;
        // Back point of the loop in the tilted head frame: the hangman's knot sits just above it.
        // 倾斜头部坐标系中绳圈的最后方一点：绞刑结就在它上方。
        float knotBack = extent * cosPitch + drop * sinPitch;
        float knotX = backX * knotBack;
        float knotZ = backZ * knotBack;
        float loopBackY = pivotY - drop * cosPitch + extent * sinPitch;
        float hangmanY = loopBackY + HANGMAN_KNOT_RISE * scale;
        float shoulderY = Math.max(hangmanY + SLIP_KNOT_HEIGHT, knotBottom - SHOULDER_DROP);

        float v = strand(consumer, entry, world, origin, 0.0F, knotBottom, 0.0F, knotX, shoulderY, knotZ, 0.0F,
                knotLight);
        v = strand(consumer, entry, world, origin, knotX, shoulderY, knotZ, knotX, hangmanY + SLIP_KNOT_HEIGHT * 0.5F,
                knotZ, v, sampleLight(world, origin, knotX, shoulderY, knotZ));
        int neckLight = sampleLight(world, origin, 0.0F, pivotY, 0.0F);
        cuboid(consumer, entry, knotX, hangmanY - SLIP_KNOT_HEIGHT * 0.5F, knotZ, hangmanY + SLIP_KNOT_HEIGHT * 0.5F,
                SLIP_KNOT_HALF_WIDTH, neckLight);

        // Rounded square (superellipse of exponent 4) just under the head, from the back point all the way round, then
        // pitched forward with the head: y' = y cos p + b sin p, b' = b cos p - y sin p (b = towards the back).
        // 头部正下方的圆角方形（指数为 4 的超椭圆），从后方一点绕一整圈，再随头部前倾：
        // y' = y cos p + b sin p，b' = b cos p - y sin p（b 指向后方）。
        float previousX = knotX;
        float previousY = loopBackY;
        float previousZ = knotZ;
        prism(consumer, entry, knotX, hangmanY, knotZ, previousX, previousY, previousZ, v,
                v + HANGMAN_KNOT_RISE * scale / TILE_LENGTH, neckLight, neckLight);
        v += HANGMAN_KNOT_RISE * scale / TILE_LENGTH;
        for (int i = 1; i <= LOOP_SEGMENTS; i++) {
            float angle = MathHelper.HALF_PI + MathHelper.TAU * i / LOOP_SEGMENTS;
            float side = extent * superellipse(MathHelper.cos(angle));
            float back = extent * superellipse(MathHelper.sin(angle));
            float tiltedBack = back * cosPitch + drop * sinPitch;
            float y = pivotY - drop * cosPitch + back * sinPitch;
            float x = sideX * side + backX * tiltedBack;
            float z = sideZ * side + backZ * tiltedBack;
            float next = v + segmentLength(previousX, previousY, previousZ, x, y, z) / TILE_LENGTH;
            prism(consumer, entry, previousX, previousY, previousZ, x, y, z, v, next, neckLight, neckLight);
            v = next;
            previousX = x;
            previousY = y;
            previousZ = z;
        }
    }

    /** sign(c) * sqrt(|c|): the coordinate of a superellipse of exponent 4. / 指数为 4 的超椭圆坐标。 */
    private static float superellipse(float c) {
        return Math.copySign(MathHelper.sqrt(Math.abs(c)), c);
    }

    /**
     * A straight run of rope cut into pieces of at most {@link #LIGHT_STEP}, each lit by the light sampled at its ends;
     * returns the texture V where it ends.
     * 一段直绳，切成不超过 {@link #LIGHT_STEP} 的小段，每段按两端取样的光照受光；返回结束处的贴图 V。
     */
    private static float strand(VertexConsumer consumer, MatrixStack.Entry entry, World world, Vec3d origin,
                                float x0, float y0, float z0, float x1, float y1, float z1, float v0, int light0) {
        float length = segmentLength(x0, y0, z0, x1, y1, z1);
        int pieces = Math.max(1, MathHelper.ceil(length / LIGHT_STEP));
        float previousX = x0;
        float previousY = y0;
        float previousZ = z0;
        float v = v0;
        int previousLight = light0;
        for (int piece = 1; piece <= pieces; piece++) {
            float t = (float) piece / pieces;
            float x = MathHelper.lerp(t, x0, x1);
            float y = MathHelper.lerp(t, y0, y1);
            float z = MathHelper.lerp(t, z0, z1);
            int light = sampleLight(world, origin, x, y, z);
            float next = v + length / pieces / TILE_LENGTH;
            prism(consumer, entry, previousX, previousY, previousZ, x, y, z, v, next, previousLight, light);
            previousX = x;
            previousY = y;
            previousZ = z;
            previousLight = light;
            v = next;
        }
        return v;
    }

    /**
     * A square prism without end caps from one point to another. The first side axis is horizontal (vertical runs use
     * X), the second completes the frame; each of the four faces takes a quarter of the texture's width, so the weave
     * wraps once around the rope. V runs from {@code v0} to {@code v1}, the light from {@code light0} to {@code light1}.
     * 从一点到另一点、不带端面的方柱。第一条侧轴为水平方向（竖直段取 X），第二条补全坐标系；四个面各占贴图宽度的四分之一，
     * 编织纹理恰好绕绳一周。V 从 {@code v0} 到 {@code v1}，光照从 {@code light0} 到 {@code light1}。
     */
    static void prism(VertexConsumer consumer, MatrixStack.Entry entry, float x0, float y0, float z0,
                      float x1, float y1, float z1, float v0, float v1, int light0, int light1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        float length = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-4F) {
            return;
        }
        dx /= length;
        dy /= length;
        dz /= length;
        float ax;
        float az;
        float horizontal = MathHelper.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-3F) {
            ax = 1.0F;
            az = 0.0F;
        } else {
            // direction x up, normalised: horizontal and at right angles to the run. / 方向叉乘向上并归一化：水平且垂直于绳段。
            ax = -dz / horizontal;
            az = dx / horizontal;
        }
        // direction x a (a has no Y component). / 方向叉乘 a（a 没有 Y 分量）。
        float bx = dy * az;
        float by = dz * ax - dx * az;
        float bz = -dy * ax;
        // Corners +a+b, -a+b, -a-b, +a-b; face k joins corner k and k + 1, its normal is +b, -a, -b, +a.
        // 角点依次为 +a+b、-a+b、-a-b、+a-b；第 k 个面连接角点 k 与 k + 1，法线依次为 +b、-a、-b、+a。
        float[] signA = {1.0F, -1.0F, -1.0F, 1.0F};
        float[] signB = {1.0F, 1.0F, -1.0F, -1.0F};
        float[] normalA = {0.0F, -1.0F, 0.0F, 1.0F};
        float[] normalB = {1.0F, 0.0F, -1.0F, 0.0F};
        for (int face = 0; face < 4; face++) {
            int next = (face + 1) & 3;
            float px = (ax * signA[face] + bx * signB[face]) * ROPE_HALF_WIDTH;
            float py = (by * signB[face]) * ROPE_HALF_WIDTH;
            float pz = (az * signA[face] + bz * signB[face]) * ROPE_HALF_WIDTH;
            float qx = (ax * signA[next] + bx * signB[next]) * ROPE_HALF_WIDTH;
            float qy = (by * signB[next]) * ROPE_HALF_WIDTH;
            float qz = (az * signA[next] + bz * signB[next]) * ROPE_HALF_WIDTH;
            float nx = ax * normalA[face] + bx * normalB[face];
            float ny = by * normalB[face];
            float nz = az * normalA[face] + bz * normalB[face];
            float u0 = face * 0.25F;
            float u1 = u0 + 0.25F;
            vertex(consumer, entry, x0 + px, y0 + py, z0 + pz, u0, v0, light0, nx, ny, nz);
            vertex(consumer, entry, x0 + qx, y0 + qy, z0 + qz, u1, v0, light0, nx, ny, nz);
            vertex(consumer, entry, x1 + qx, y1 + qy, z1 + qz, u1, v1, light1, nx, ny, nz);
            vertex(consumer, entry, x1 + px, y1 + py, z1 + pz, u0, v1, light1, nx, ny, nz);
        }
    }

    /**
     * An axis-aligned knot: a square column of half width {@code half} from {@code bottom} to {@code top}, all six faces.
     * 轴对齐的绳结：半宽 {@code half}、从 {@code bottom} 到 {@code top} 的方柱，六个面都画。
     */
    static void cuboid(VertexConsumer consumer, MatrixStack.Entry entry, float x, float bottom, float z, float top,
                       float half, int light) {
        float x0 = x - half;
        float x1 = x + half;
        float z0 = z - half;
        float z1 = z + half;
        // Sides: north, south, west, east. / 侧面：北、南、西、东。
        quad(consumer, entry, x1, bottom, z0, x0, bottom, z0, x0, top, z0, x1, top, z0, light, 0.0F, 0.0F, -1.0F);
        quad(consumer, entry, x0, bottom, z1, x1, bottom, z1, x1, top, z1, x0, top, z1, light, 0.0F, 0.0F, 1.0F);
        quad(consumer, entry, x0, bottom, z0, x0, bottom, z1, x0, top, z1, x0, top, z0, light, -1.0F, 0.0F, 0.0F);
        quad(consumer, entry, x1, bottom, z1, x1, bottom, z0, x1, top, z0, x1, top, z1, light, 1.0F, 0.0F, 0.0F);
        // Bottom and top. / 底面与顶面。
        quad(consumer, entry, x0, bottom, z0, x1, bottom, z0, x1, bottom, z1, x0, bottom, z1, light, 0.0F, -1.0F, 0.0F);
        quad(consumer, entry, x0, top, z1, x1, top, z1, x1, top, z0, x0, top, z0, light, 0.0F, 1.0F, 0.0F);
    }

    private static void quad(VertexConsumer consumer, MatrixStack.Entry entry,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int light, float nx, float ny, float nz) {
        vertex(consumer, entry, x0, y0, z0, 0.0F, 1.0F, light, nx, ny, nz);
        vertex(consumer, entry, x1, y1, z1, 1.0F, 1.0F, light, nx, ny, nz);
        vertex(consumer, entry, x2, y2, z2, 1.0F, 0.0F, light, nx, ny, nz);
        vertex(consumer, entry, x3, y3, z3, 0.0F, 0.0F, light, nx, ny, nz);
    }

    private static void vertex(VertexConsumer consumer, MatrixStack.Entry entry, float x, float y, float z,
                               float u, float v, int light, float nx, float ny, float nz) {
        consumer.vertex(entry, x, y, z)
                .color(WHITE)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, nx, ny, nz);
    }

    private static float segmentLength(float x0, float y0, float z0, float x1, float y1, float z1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        return MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Light at a point given relative to the entity. / 相对实体给出的某点处的光照。 */
    private static int sampleLight(World world, Vec3d origin, float x, float y, float z) {
        return WorldRenderer.getLightmapCoordinates(world, BlockPos.ofFloored(origin.x + x, origin.y + y, origin.z + z));
    }
}
