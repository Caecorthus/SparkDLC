package dev.caecorthus.sparkdlc.client.render.entity;

import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesCloakFeature;
import net.minecraft.client.render.entity.feature.CapeFeatureRenderer;
import net.minecraft.client.util.math.MatrixStack;

/** Player layer geometry shared by renderers. / 各渲染器共用的玩家模型图层几何。 */
public final class PlayerModelLayers {
    // Vanilla AnimalModel: the head is drawn at 3/4 size and the rest of the body at 1/2 size.
    // 原版幼体双足模型：头部按 3/4 绘制，其余身体按 1/2 绘制。
    private static final float BABY_BODY_SCALE = 0.5F;
    private static final float BABY_BODY_Y_OFFSET_PX = 24.0F;
    private static final float BABY_MODEL_HEIGHT_PX = 8.0F * 0.75F + 24.0F * BABY_BODY_SCALE;
    public static final float BABY_MODEL_FILL_SCALE = 32.0F / BABY_MODEL_HEIGHT_PX;

    // Rival Blades replaces the skin cape. Keep the name fallback for mods such as WaveyCapes.
    // 对立双刃用战袍替换皮肤披风；保留类名匹配以兼容 WaveyCapes 等模组。
    private static final ClassValue<Boolean> CAPE_FEATURES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return CapeFeatureRenderer.class.isAssignableFrom(type)
                    || type == RivalBladesCloakFeature.class
                    || type.getSimpleName().contains("Cape")
                    || type.getSimpleName().contains("Cloak");
        }
    };

    private PlayerModelLayers() {
    }

    public static boolean isCapeLayer(Class<?> featureType) {
        return CAPE_FEATURES.get(featureType);
    }

    public static void applyBabyBodyTransform(MatrixStack matrices) {
        matrices.scale(BABY_BODY_SCALE, BABY_BODY_SCALE, BABY_BODY_SCALE);
        matrices.translate(0.0F, BABY_BODY_Y_OFFSET_PX / 16.0F, 0.0F);
    }
}
