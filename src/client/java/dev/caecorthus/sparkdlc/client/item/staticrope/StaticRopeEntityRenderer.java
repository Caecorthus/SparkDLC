package dev.caecorthus.sparkdlc.client.item.staticrope;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.entity.StaticRopeEntity;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeRules;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws the static rope (包芯静力绳). FLYING: the deployer item as a billboard, like vanilla thrown items. DEPLOYED: the
 * deployer device planted at the anchor (two crossed half-size copies of the item, so it reads from every side), the
 * steel core from the anchor to the rope top, and the rope hanging straight down from the top. Core and rope are thin
 * square prisms on a cutout no-cull entity layer; the rope texture repeats every {@link #ROPE_TILE_LENGTH} blocks and
 * the light is sampled along the rope, so a long rope through dark and bright areas is lit per block. The matrices are
 * relative to the entity, which sits at the rope top.
 * 绘制包芯静力绳。FLYING：与原版投掷物一样，把放置器物品画成始终朝向镜头的公告板。DEPLOYED：插在锚点处的放置器装置
 * （两个十字交叉的半尺寸物品，使其从任何方向看都可见）、从锚点到绳顶的钢芯，以及从绳顶垂直下垂的绳索。钢芯与绳索都是
 * 画在 cutout、不剔除背面的实体渲染层上的细方柱；绳索贴图每 {@link #ROPE_TILE_LENGTH} 格重复一次，并沿绳索逐段取样光照，
 * 穿过明暗区域的长绳会逐格正确受光。矩阵以实体为原点，实体位于绳顶。
 */
public final class StaticRopeEntityRenderer extends EntityRenderer<StaticRopeEntity> {
    private static final Identifier ROPE_TEXTURE = SparkDLC.id("textures/entity/static_rope.png");
    private static final Identifier CORE_TEXTURE = SparkDLC.id("textures/entity/static_rope_core.png");
    private static final RenderLayer ROPE_LAYER = RenderLayer.getEntityCutoutNoCull(ROPE_TEXTURE);
    private static final RenderLayer CORE_LAYER = RenderLayer.getEntityCutoutNoCull(CORE_TEXTURE);
    /** A 0.09 wide steel core. / 钢芯宽 0.09。 */
    private static final float CORE_HALF_WIDTH = 0.045F;
    /** A 0.07 wide rope. / 绳索宽 0.07。 */
    private static final float ROPE_HALF_WIDTH = 0.035F;
    /** One 16 px tile of the rope weave per half block. / 每半格绳长对应一块 16 像素的编织纹理。 */
    private static final float ROPE_TILE_LENGTH = 0.5F;
    /** Rope length between two light samples. / 两次光照取样之间的绳长。 */
    private static final double LIGHT_STEP = 1.0D;
    /** The planted device is drawn at half the item's size. / 插下的装置按物品一半大小绘制。 */
    private static final float DEVICE_SCALE = 0.5F;
    /**
     * The device's centre sits this far out of the face along the core, so its lower part looks driven into the block.
     * 装置中心沿钢芯离开插入面的距离，使其下半部分看起来钉进了方块里。
     */
    private static final double DEVICE_CENTER_OUT = 0.15D;
    /** Light of the device is probed this far out of the face. / 装置的光照在离开插入面这么远处取样。 */
    private static final double DEVICE_LIGHT_PROBE = 0.3D;
    /** Like vanilla thrown items: the first ticks right in front of the camera are not drawn. / 同原版投掷物：刚出手且紧贴镜头时不绘制。 */
    private static final int FLYING_HIDDEN_AGE = 2;
    private static final double FLYING_HIDDEN_DISTANCE_SQ = 3.5D * 3.5D;
    private static final int WHITE = 0xFFFFFFFF;

    private final ItemRenderer itemRenderer;
    /** One stack for every rope and every frame; it is only ever read. / 所有绳索、每一帧共用的同一个物品堆；只读不改。 */
    private final ItemStack deployerStack;

    public StaticRopeEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
        this.deployerStack = SparkDlcItems.staticRopeDeployer().getDefaultStack();
    }

    @Override
    public void render(StaticRopeEntity rope, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        if (rope.isDeployed()) {
            renderDeployed(rope, matrices, vertexConsumers);
        } else {
            renderFlying(rope, matrices, vertexConsumers, light);
        }
        super.render(rope, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    /** The rope texture; the device itself is drawn from the item atlas. / 绳索贴图；装置本身从物品图集绘制。 */
    @Override
    public Identifier getTexture(StaticRopeEntity rope) {
        return ROPE_TEXTURE;
    }

    private void renderFlying(StaticRopeEntity rope, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                              int light) {
        Entity focused = this.dispatcher.camera.getFocusedEntity();
        if (rope.age < FLYING_HIDDEN_AGE && focused != null
                && focused.squaredDistanceTo(rope) < FLYING_HIDDEN_DISTANCE_SQ) {
            return;
        }
        matrices.push();
        matrices.multiply(this.dispatcher.getRotation());
        this.itemRenderer.renderItem(this.deployerStack, ModelTransformationMode.GROUND, light,
                OverlayTexture.DEFAULT_UV, matrices, vertexConsumers, rope.getWorld(), rope.getId());
        matrices.pop();
    }

    private void renderDeployed(StaticRopeEntity rope, MatrixStack matrices, VertexConsumerProvider vertexConsumers) {
        World world = rope.getWorld();
        Vec3d top = rope.getPos();
        Vec3d anchor = rope.getAnchor();
        // Core from the anchor (relative to the top, the matrix origin) to the origin.
        // 钢芯从锚点（相对绳顶，即矩阵原点）到原点。
        Vec3d core = top.subtract(anchor);
        double coreLength = core.length();
        int topLight = sampleLight(world, top);
        if (coreLength > 1.0E-3D) {
            Vec3d direction = core.multiply(1.0D / coreLength);
            int anchorLight = sampleLight(world, anchor);
            // Upright on the face the core went into, its spike (the model's -Y) driven into the block.
            // 立在钢芯插入的方块面上，尖刺（模型的 -Y）扎进方块。
            Vec3d face = Vec3d.of(rope.getAnchorFace().getVector());
            renderDevice(rope, matrices, vertexConsumers, anchor.subtract(top), face,
                    sampleLight(world, anchor.add(face.multiply(DEVICE_LIGHT_PROBE))));
            Vector3f[] axes = crossAxes(direction);
            Vec3d start = anchor.subtract(top);
            // V runs 0..1 over a full-length core, so a core stopped short by a block is not squeezed.
            // V 在完整长度的钢芯上为 0..1，被方块挡短的钢芯不会把贴图挤压变形。
            prism(vertexConsumers.getBuffer(CORE_LAYER), matrices.peek(),
                    (float) start.x, (float) start.y, (float) start.z, 0.0F, 0.0F, 0.0F,
                    axes[0], axes[1], CORE_HALF_WIDTH,
                    0.0F, (float) (coreLength / StaticRopeRules.CORE_LENGTH), anchorLight, topLight);
        }
        renderRope(rope, world, top, matrices, vertexConsumers, topLight);
    }

    /**
     * The deployer device at the anchor, standing on the face the core went into: the item model's up axis turned to
     * the face's normal, so its spike (the model's -Y) is driven into the block. One copy: the model is a 3D element
     * model that reads from every side.
     * 锚点处的放置器装置，立在钢芯插入的方块面上：把物品模型的向上轴转到该面的法线，使其尖刺（模型的 -Y）扎进方块。只画一份：
     * 该模型是三维元素模型，从各个方向看都可见。
     */
    private void renderDevice(StaticRopeEntity rope, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                              Vec3d anchorOffset, Vec3d up, int light) {
        Vec3d center = anchorOffset.add(up.multiply(DEVICE_CENTER_OUT));
        matrices.push();
        matrices.translate(center.x, center.y, center.z);
        matrices.multiply(new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, (float) up.x, (float) up.y, (float) up.z));
        matrices.scale(DEVICE_SCALE, DEVICE_SCALE, DEVICE_SCALE);
        this.itemRenderer.renderItem(this.deployerStack, ModelTransformationMode.FIXED, light,
                OverlayTexture.DEFAULT_UV, matrices, vertexConsumers, rope.getWorld(), rope.getId());
        matrices.pop();
    }

    private static void renderRope(StaticRopeEntity rope, World world, Vec3d top, MatrixStack matrices,
                                   VertexConsumerProvider vertexConsumers, int topLight) {
        double length = rope.getRopeLength();
        if (!(length > 1.0E-3D)) {
            return;
        }
        int pieces = Math.max(1, (int) Math.ceil(length / LIGHT_STEP));
        VertexConsumer consumer = vertexConsumers.getBuffer(ROPE_LAYER);
        MatrixStack.Entry entry = matrices.peek();
        Vector3f axisX = new Vector3f(1.0F, 0.0F, 0.0F);
        Vector3f axisZ = new Vector3f(0.0F, 0.0F, 1.0F);
        float upperY = 0.0F;
        int upperLight = topLight;
        for (int piece = 1; piece <= pieces; piece++) {
            float lowerY = (float) (-length * piece / pieces);
            int lowerLight = sampleLight(world, top.add(0.0D, lowerY, 0.0D));
            prism(consumer, entry, 0.0F, upperY, 0.0F, 0.0F, lowerY, 0.0F, axisX, axisZ, ROPE_HALF_WIDTH,
                    -upperY / ROPE_TILE_LENGTH, -lowerY / ROPE_TILE_LENGTH, upperLight, lowerLight);
            upperY = lowerY;
            upperLight = lowerLight;
        }
    }

    /**
     * Two unit axes at right angles to each other and to {@code direction} (a unit vector), the sides of a prism along it.
     * 与 {@code direction}（单位向量）及彼此都垂直的两条单位轴，即沿该方向的方柱的两个侧向。
     */
    private static Vector3f[] crossAxes(Vec3d direction) {
        Vector3f along = direction.toVector3f();
        Vector3f reference = Math.abs(along.y) > 0.99F ? new Vector3f(1.0F, 0.0F, 0.0F) : new Vector3f(0.0F, 1.0F, 0.0F);
        Vector3f first = along.cross(reference, new Vector3f()).normalize();
        Vector3f second = along.cross(first, new Vector3f()).normalize();
        return new Vector3f[]{first, second};
    }

    /**
     * A square prism from start to end without end caps: four quads whose U spans one face and whose V runs from
     * {@code v0} at the start to {@code v1} at the end; the light blends from {@code light0} to {@code light1}.
     * 从起点到终点、不带端面的方柱：四个四边形，U 横跨一个面，V 从起点的 {@code v0} 变到终点的 {@code v1}；光照从
     * {@code light0} 渐变到 {@code light1}。
     */
    private static void prism(VertexConsumer consumer, MatrixStack.Entry entry,
                              float startX, float startY, float startZ, float endX, float endY, float endZ,
                              Vector3f sideA, Vector3f sideB, float halfWidth,
                              float v0, float v1, int light0, int light1) {
        // Cross-section corners in order: +A+B, +A-B, -A-B, -A+B; face k joins corner k and corner k+1.
        // 截面角点依次为 +A+B、+A-B、-A-B、-A+B；第 k 个面连接第 k 与第 k+1 个角点。
        float[] signA = {1.0F, 1.0F, -1.0F, -1.0F};
        float[] signB = {1.0F, -1.0F, -1.0F, 1.0F};
        for (int face = 0; face < 4; face++) {
            int next = (face + 1) & 3;
            float px = (sideA.x * signA[face] + sideB.x * signB[face]) * halfWidth;
            float py = (sideA.y * signA[face] + sideB.y * signB[face]) * halfWidth;
            float pz = (sideA.z * signA[face] + sideB.z * signB[face]) * halfWidth;
            float qx = (sideA.x * signA[next] + sideB.x * signB[next]) * halfWidth;
            float qy = (sideA.y * signA[next] + sideB.y * signB[next]) * halfWidth;
            float qz = (sideA.z * signA[next] + sideB.z * signB[next]) * halfWidth;
            // Outward normal: the side axis both corners of this face share. / 外法线：该面两个角点共有的侧向轴。
            Vector3f normal = switch (face) {
                case 0 -> new Vector3f(sideA);
                case 1 -> new Vector3f(sideB).negate();
                case 2 -> new Vector3f(sideA).negate();
                default -> new Vector3f(sideB);
            };
            vertex(consumer, entry, startX + px, startY + py, startZ + pz, 0.0F, v0, light0, normal);
            vertex(consumer, entry, startX + qx, startY + qy, startZ + qz, 1.0F, v0, light0, normal);
            vertex(consumer, entry, endX + qx, endY + qy, endZ + qz, 1.0F, v1, light1, normal);
            vertex(consumer, entry, endX + px, endY + py, endZ + pz, 0.0F, v1, light1, normal);
        }
    }

    private static void vertex(VertexConsumer consumer, MatrixStack.Entry entry, float x, float y, float z,
                               float u, float v, int light, Vector3f normal) {
        consumer.vertex(entry, x, y, z)
                .color(WHITE)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, normal.x, normal.y, normal.z);
    }

    private static int sampleLight(World world, Vec3d pos) {
        return WorldRenderer.getLightmapCoordinates(world, BlockPos.ofFloored(pos));
    }
}
