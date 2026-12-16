package dev.caecorthus.sparkdlc.client.role.civilian.seeker.render;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.scan.SeekerScanner;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

/**
 * Client only: loads the placed car/camera Blockbench models ({@link SeekerRules#CAR_PLACED_MODEL_ID},
 * {@link SeekerRules#CAMERA_PLACED_MODEL_ID} plus the camera's {@link SeekerRules#CAMERA_HEAD_MODEL_ID} and
 * {@link SeekerRules#CAMERA_LED_MODEL_ID}) through Fabric's ModelLoadingPlugin, as the Hunter trap does, so the
 * entity renderers can draw them with the item renderer, and the scanning gadgets' models with them.
 * 仅客户端：通过 Fabric ModelLoadingPlugin 加载小车与摄像头的放置模型（含摄像头的机头与指示灯模型，与猎人捕兽夹相同），
 * 供实体渲染器用物品渲染器绘制；探测道具的模型也在此加载。
 */
public final class SeekerModels {
    static final Identifier RECON_SCANNER_MODEL_ID = SparkDLC.id("item/recon_scanner_placed");
    static final Identifier RECON_SCANNER_LIGHT_MODEL_ID = SparkDLC.id("item/recon_scanner_placed_led");
    static final Identifier DETECTION_DEVICE_MODEL_ID = SparkDLC.id("item/detection_device_placed");
    static final Identifier DETECTION_DEVICE_LIGHT_MODEL_ID = SparkDLC.id("item/detection_device_placed_led");
    /** Colour multiplier of a light that is off. / 熄灭的指示灯的颜色系数。 */
    private static final float LIGHT_OFF_SHADE = 0.3F;
    private static final Direction[] QUAD_SIDES = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH,
            Direction.WEST, Direction.EAST, null};
    private static final Random RANDOM = Random.create();
    private static boolean registered;

    private SeekerModels() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ModelLoadingPlugin.register(context -> context.addModels(
                SeekerRules.CAR_PLACED_MODEL_ID, SeekerRules.CAMERA_PLACED_MODEL_ID,
                SeekerRules.CAMERA_HEAD_MODEL_ID, SeekerRules.CAMERA_LED_MODEL_ID,
                RECON_SCANNER_MODEL_ID, RECON_SCANNER_LIGHT_MODEL_ID,
                DETECTION_DEVICE_MODEL_ID, DETECTION_DEVICE_LIGHT_MODEL_ID));
    }

    static BakedModel model(Identifier id) {
        return ((FabricBakedModelManager) MinecraftClient.getInstance().getBakedModelManager()).getModel(id);
    }

    /**
     * Draws a device's light (the camera's LED, a scanner's lamp) with a colour multiplier: full-bright while
     * {@code lit}, dimmed under world light otherwise. The item renderer's centring translation is repeated so that it
     * lines up with the device's model.
     * 用颜色系数绘制设备的灯（摄像头指示灯、探测道具的灯）：{@code lit} 时全亮，否则在世界光照下变暗。这里重复物品渲染器的居中平移，
     * 使灯与设备模型对齐。
     */
    static void renderLight(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, Identifier modelId,
                            boolean lit) {
        BakedModel model = model(modelId);
        float shade = lit ? 1.0F : LIGHT_OFF_SHADE;
        int lampLight = lit ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light;
        VertexConsumer consumer = vertexConsumers.getBuffer(TexturedRenderLayers.getEntityCutout());
        matrices.push();
        matrices.translate(-0.5F, -0.5F, -0.5F);
        MatrixStack.Entry entry = matrices.peek();
        for (Direction side : QUAD_SIDES) {
            RANDOM.setSeed(42L);
            for (BakedQuad quad : model.getQuads(null, side, RANDOM)) {
                consumer.quad(entry, quad, shade, shade, shade, 1.0F, lampLight, OverlayTexture.DEFAULT_UV);
            }
        }
        matrices.pop();
    }

    /**
     * Draws a scanning gadget with its underside on the origin, growing along +Y (the model contract: base on y = 0,
     * centred on x = z = 8).
     * 绘制探测道具：底面位于原点，沿 +Y 伸出（模型约定：底面在 y = 0，以 x = z = 8 为中心）。
     */
    static void renderScanner(ItemStack stack, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                              SeekerScanner scanner, boolean scanning) {
        boolean recon = scanner == SeekerScanner.RECON;
        matrices.push();
        matrices.translate(0.0F, 0.5F, 0.0F);
        MinecraftClient.getInstance().getItemRenderer().renderItem(stack, ModelTransformationMode.FIXED, false, matrices,
                vertexConsumers, light, OverlayTexture.DEFAULT_UV,
                model(recon ? RECON_SCANNER_MODEL_ID : DETECTION_DEVICE_MODEL_ID));
        renderLight(matrices, vertexConsumers, light,
                recon ? RECON_SCANNER_LIGHT_MODEL_ID : DETECTION_DEVICE_LIGHT_MODEL_ID, scanning);
        matrices.pop();
    }
}
