package dev.caecorthus.sparkdlc.client.hud.rolecard;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

/** The player's own boot at the vent, without spawning an entity. / 风口处只画本人伸出的腿，不生成实体。 */
final class DuctKick {
    private static final PlayerEntityModel<LivingEntity> CLASSIC = model(false);
    private static final PlayerEntityModel<LivingEntity> SLIM = model(true);

    private DuctKick() {
    }

    static void draw(Matrix4f view, Matrix4f projection, ShaderProgram shader, float extension) {
        SkinTextures skin = MinecraftClient.getInstance().player.getSkinTextures();
        PlayerEntityModel<LivingEntity> model = skin.model() == SkinTextures.Model.SLIM ? SLIM : CLASSIC;
        MatrixStack pose = new MatrixStack();
        pose.translate(7.65F, 1.16F, 14.78F);
        pose.multiply(RotationAxis.POSITIVE_Y.rotation(0.17F));
        pose.multiply(RotationAxis.POSITIVE_X.rotation(-1.05F - 1.1F * extension));
        pose.scale(-1.55F, -1.55F, 1.55F);
        pose.translate(-model.rightLeg.pivotX / 16, -model.rightLeg.pivotY / 16, 0);
        BufferBuilder vertices = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_TEXTURE_COLOR);
        SkinLight lit = new SkinLight(vertices);
        model.rightLeg.render(pose, lit, 0, 0);
        model.rightPants.render(pose, lit, 0, 0);
        VertexBuffer buffer = VertexFormats.POSITION_TEXTURE_COLOR.getBuffer();
        buffer.bind();
        buffer.upload(vertices.end());
        RenderSystem.setShaderTexture(0, skin.texture());
        buffer.draw(view, projection, shader);
    }

    private static PlayerEntityModel<LivingEntity> model(boolean slim) {
        PlayerEntityModel<LivingEntity> model = new PlayerEntityModel<>(TexturedModelData.of(
                PlayerEntityModel.getTexturedModelData(Dilation.NONE, slim), 64, 64).createModel(), slim);
        model.child = false;
        return model;
    }

    /** Bake the overhead and track-side light into the colour, without a world lightmap.
     * 把顶灯与轨道侧的光照写入顶点颜色，不使用世界光照图。 */
    private record SkinLight(BufferBuilder vertices) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            vertices.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            vertices.texture(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            int value = (int) (157.0F + 47.0F * y - 28.0F * x - 12.0F * z);
            vertices.color(value + 6, value + 2, value, 255);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            return this;
        }
    }
}
