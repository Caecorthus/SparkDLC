/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.client.renderer.SREPlushBlockEntityRenderer,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC on the shared single plush block class: the
 * custom-player branch is keyed on the block's registry id (noellesroles:custom_player_plush)
 * because every plush shares one implementation here, where the original had its own subclass.
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapPlushBlockEntity;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * The plush renderer with the original's animation and skinning contract. Ordinary plushies draw
 * their baked block model through the squish deformation — vertical compression first, then the
 * horizontal bulge about the block's center-bottom, exactly the original's matrix chain over its
 * interpolated squash. The custom player plush skips the baked model entirely and drapes the
 * resolved skin (custom texture, profile-bound live skin, or the fallback figure) onto the
 * hardcoded plush-figure geometry of {@link MapCustomPlushModel}, rotated by the block's facing.
 * <p>
 * 玩偶渲染器，带原作的动画与皮肤契约。普通玩偶经挤压形变绘制烘焙方块模型——先竖直压缩、再绕方块
 * 底面中心水平鼓起，精确沿用原作对插值 squash 的矩阵链。自定义玩家玩偶完全跳过烘焙模型，把解析出的
 * 皮肤（自定义纹理、档案绑定的在线皮肤或兜底人偶）披上 {@link MapCustomPlushModel} 的硬编码人形
 * 几何，并随方块 facing 旋转。
 */
public final class MapPlushRenderer implements BlockEntityRenderer<MapPlushBlockEntity> {
    private static final Identifier CUSTOM_PLAYER_PLUSH = Identifier.of("noellesroles", "custom_player_plush");

    private final BlockRenderManager blocks;

    static void registerPlayerPlushItem() {
        var block = Registries.BLOCK.getOrEmpty(CUSTOM_PLAYER_PLUSH).orElse(null);
        if (!(block instanceof dev.caecorthus.sparkdlc.compat.mapcontent.MapPlushBlock)) return;
        BuiltinItemRendererRegistry.INSTANCE.register(block.asItem(), (stack, mode, matrices, consumers, light, overlay) -> {
            var data = stack.get(DataComponentTypes.BLOCK_ENTITY_DATA);
            NbtCompound tag = data == null ? null : data.copyNbt();
            RenderLayer layer = null;
            if (tag != null && tag.contains("custom_texture", 8)) {
                layer = MapCustomPlushSkins.renderLayer(Identifier.tryParse(tag.getString("custom_texture")));
            }
            if (layer == null) layer = MapCustomPlushSkins.profileLayer(stack.get(DataComponentTypes.PROFILE));
            if (layer == null && tag != null && tag.contains("profile", 10)) {
                layer = MapCustomPlushSkins.renderLayer(tag.getCompound("profile"));
            }
            if (layer == null) layer = MapCustomPlushSkins.fallbackLayer();
            MapCustomPlushModel.render(matrices, consumers.getBuffer(layer), light, MapCustomPlushModel.noOverlay());
        });
    }

    public MapPlushRenderer(BlockEntityRendererFactory.Context context) {
        blocks = context.getRenderManager();
    }

    @Override
    public void render(MapPlushBlockEntity plush, float tickDelta, MatrixStack matrices,
            VertexConsumerProvider consumers, int light, int overlay) {
        BlockState state = plush.getCachedState();
        float squash = computeSquash(plush, tickDelta);
        if (isCustomPlayerPlush(state)) {
            renderCustomPlayerPlush(plush, state, squash, matrices, consumers, light, overlay);
            return;
        }
        renderBakedPlush(state, squash, matrices, consumers, light, overlay);
    }

    private static boolean isCustomPlayerPlush(BlockState state) {
        Identifier id = Registries.BLOCK.getId(state.getBlock());
        return CUSTOM_PLAYER_PLUSH.equals(id);
    }

    /** Ordinary plushies: the baked block model under the squish deformation. / 普通玩偶：挤压形变下的烘焙方块模型。 */
    private void renderBakedPlush(BlockState state, float squash, MatrixStack matrices,
            VertexConsumerProvider consumers, int light, int overlay) {
        matrices.push();
        applySquish(matrices, squash);
        blocks.getModelRenderer().render(matrices.peek(), consumers.getBuffer(RenderLayers.getBlockLayer(state)),
                state, blocks.getModel(state), 1, 1, 1, light, overlay);
        matrices.pop();
    }

    /**
     * The custom player plush: the bound player's skin over the plush-figure geometry. When no
     * texture resolves at all the fallback figure shows, never a null buffer.
     * 自定义玩家玩偶：绑定玩家的皮肤披上人形几何。完全解析不出纹理时显示兜底人偶，绝不取空缓冲。
     */
    private void renderCustomPlayerPlush(MapPlushBlockEntity plush, BlockState state, float squash,
            MatrixStack matrices, VertexConsumerProvider consumers, int light, int overlay) {
        RenderLayer renderLayer = null;
        if (plush.customTexture() != null) {
            renderLayer = MapCustomPlushSkins.renderLayer(plush.customTexture());
        }
        if (renderLayer == null) {
            NbtCompound profile = plush.profile();
            renderLayer = MapCustomPlushSkins.renderLayer(profile);
        }
        if (renderLayer == null) {
            renderLayer = MapCustomPlushSkins.fallbackLayer();
        }

        Direction facing = state.contains(Properties.HORIZONTAL_FACING)
                ? state.get(Properties.HORIZONTAL_FACING)
                : Direction.NORTH;
        facing = facing.getOpposite();

        matrices.push();
        // The squish deformation first — compression around the base, bulge around the middle.
        // 先施加挤压形变——绕底面压缩、绕中部鼓起。
        applySquish(matrices, squash);
        // Then the figure's yaw: the geometry is authored in block space, so the facing rotation
        // pivots about the block center exactly as the original rotates it.
        // 再施加人偶朝向：几何按方块空间构建，facing 旋转与原作一致绕方块中心进行。
        matrices.translate(0.5, 0, 0.5);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-facing.asRotation()));
        matrices.translate(-0.5, 0, -0.5);

        MapCustomPlushModel.render(matrices, consumers.getBuffer(renderLayer), light, overlay);
        matrices.pop();
    }

    /**
     * The original's matrix chain verbatim: vertical compression everywhere, then horizontal
     * bulge around the block center-bottom. 原作的矩阵链逐字照搬：整体竖直压缩，再绕方块底面中心水平鼓起。
     */
    private static void applySquish(MatrixStack matrices, float squash) {
        matrices.scale(1, 1F - squash, 1);
        matrices.translate(0.5, 0, 0.5);
        matrices.scale(1F + squash / 2F, 1, 1F + squash / 2F);
        matrices.translate(-0.5, 0, -0.5);
    }

    /**
     * The original's squash curve: the decayed value interpolates against its pre-tick triple,
     * then bends through the 1 − 1/(1+x) curve squared. 原作的挤压曲线：衰减值与其 tick 前三倍量插值，
     * 再经 1 − 1/(1+x) 曲线平方弯曲。
     */
    private static float computeSquash(MapPlushBlockEntity plush, float tickDelta) {
        double squish = Double.isFinite(plush.squash) ? plush.squash : 0;
        double lastSquish = squish * 3;
        return (float) Math.pow(1.0 - 1.0 / (1.0 + MathHelper.lerp(tickDelta, lastSquish, squish)), 2.0);
    }
}
