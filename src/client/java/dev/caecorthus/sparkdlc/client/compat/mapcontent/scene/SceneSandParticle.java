/*
 * Behavioral port of StarRailExpress's SandParticle — licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.client.compat.mapcontent.scene;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

/**
 * The desert sandstorm particle, ported bit for bit from the original: a small sand-colored,
 * slowly tumbling flake that fades in, sways sideways harder than a snowflake and falls faster,
 * dying on the ground or when its horizontal drive dies out. The sprite sheet is the same snow
 * sheet the original sandstorm reuses, tinted into sand yellow-brown; without the tint it would
 * read as snow, not desert. Presentation only — the storm's mechanical harm belongs to the
 * hurricane devices.
 * 沙漠风沙粒子，逐位移植自原作：沙黄色的缓慢翻滚小片，淡入后比雪花摆动更剧烈、下落更快，
 * 落地或水平驱动消失时死亡。贴图沿用原作风沙复用的同一套雪花片，染成沙黄褐色——不染色
 * 看起来是雪而不是沙漠。仅为表现——风暴的机制危害归飓风装置。
 */
public final class SceneSandParticle extends SpriteBillboardParticle {
    private final float yRand;
    private final float zRand;

    private float angleX;
    private float angleY;
    private float angleZ;
    private float prevAngleX;
    private float prevAngleY;
    private float prevAngleZ;
    private final float angleRandX;
    private final float angleRandY;
    private final float angleRandZ;

    private SceneSandParticle(ClientWorld world, double x, double y, double z, double velocityX,
                              double velocityY, double velocityZ, SpriteProvider sprites) {
        super(world, x, y, z, velocityX, velocityY, velocityZ);

        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.velocityZ = velocityZ;

        this.zRand = world.random.nextFloat() * 3 - 1.5f;
        this.yRand = world.random.nextFloat() * 2 - 1;

        this.angleRandX = (world.random.nextFloat() * 2 - 1) * .15f;
        this.angleRandY = (world.random.nextFloat() * 2 - 1) * .15f;
        this.angleRandZ = (world.random.nextFloat() * 2 - 1) * .15f;

        // Sand particles live shorter and fall faster. / 沙尘粒子生命周期更短，下落更快。
        this.maxAge = 30 + world.random.nextInt(20);
        this.scale = .08f + world.random.nextFloat() * .08f;
        this.alpha = 0f;

        // Sand color: sandy yellow / brown. / 沙尘颜色：沙黄色/棕色。
        this.red = 0.76f + world.random.nextFloat() * 0.15f;
        this.green = 0.65f + world.random.nextFloat() * 0.15f;
        this.blue = 0.45f + world.random.nextFloat() * 0.1f;

        this.setSprite(sprites.getSprite(world.random));
        // SpriteProvider#get is unmapped in these yarn names; getSprite is the same draw.
        // SpriteProvider#get 在这套 yarn 名称里未映射；getSprite 是同一次抽取。
    }

    @Override
    public ParticleTextureSheet getType() {
        return ParticleTextureSheet.PARTICLE_SHEET_OPAQUE;
    }

    @Override
    public void tick() {
        super.tick();
        this.alpha += 0.02f;

        // Sand sways horizontally harder, imitating wind-blown sand. / 沙尘水平飘动幅度更大，模拟风沙效果。
        float hSpeed = .35f;
        float time = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
        this.velocityZ = Math.sin(this.zRand + this.age / 3f + time) * hSpeed;
        // Sand falls faster than snowflakes. / 沙尘下落速度比雪花快。
        this.velocityY = -.2f + Math.sin(this.yRand + this.age / 2f + time) * .15f;

        this.prevAngleX = angleX;
        this.prevAngleY = angleY;
        this.prevAngleZ = angleZ;

        this.angleX += angleRandX;
        this.angleY += angleRandY;
        this.angleZ += angleRandZ;

        if (this.onGround || this.velocityX == 0) {
            this.markDead();
        }
    }

    @Override
    public void buildGeometry(VertexConsumer vertexConsumer, Camera camera, float tickDelta) {
        Quaternionf quaternionf = new Quaternionf();
        this.getRotator().setRotation(quaternionf, camera, tickDelta);
        quaternionf.rotateXYZ(
                MathHelper.lerp(tickDelta, this.prevAngleX, this.angleX),
                MathHelper.lerp(tickDelta, this.prevAngleY, this.angleY),
                MathHelper.lerp(tickDelta, this.prevAngleZ, this.angleZ));

        // BillboardParticle#renderRotatedQuad is an unnamed method in these yarn names, so the
        // quad is built here exactly the way vanilla's billboard does: the four corners rotated by
        // the quaternion around the interpolated position, sharing UV and light. / BillboardParticle
        // 的 renderRotatedQuad 在这套 yarn 名称里是未命名方法，因此这里按原版公告牌的方式直接构建
        // 四边形：四个角绕插值位置按四元数旋转，共享 UV 与亮度。
        Vec3d cameraPos = camera.getPos();
        float x = (float) (MathHelper.lerp(tickDelta, this.prevPosX, this.x) - cameraPos.x);
        float y = (float) (MathHelper.lerp(tickDelta, this.prevPosY, this.y) - cameraPos.y);
        float z = (float) (MathHelper.lerp(tickDelta, this.prevPosZ, this.z) - cameraPos.z);
        float size = this.getSize(tickDelta);
        int light = this.getBrightness(tickDelta);

        float minU = this.getMinU();
        float maxU = this.getMaxU();
        float minV = this.getMinV();
        float maxV = this.getMaxV();

        org.joml.Vector3f[] corners = new org.joml.Vector3f[]{
                new org.joml.Vector3f(-1.0F, -1.0F, 0.0F),
                new org.joml.Vector3f(-1.0F, 1.0F, 0.0F),
                new org.joml.Vector3f(1.0F, 1.0F, 0.0F),
                new org.joml.Vector3f(1.0F, -1.0F, 0.0F)};
        for (org.joml.Vector3f corner : corners) {
            corner.rotate(quaternionf);
            corner.mul(size);
            corner.add(x, y, z);
        }

        vertexConsumer.vertex(corners[0].x(), corners[0].y(), corners[0].z()).texture(maxU, maxV)
                .color(this.red, this.green, this.blue, this.alpha).light(light);
        vertexConsumer.vertex(corners[1].x(), corners[1].y(), corners[1].z()).texture(maxU, minV)
                .color(this.red, this.green, this.blue, this.alpha).light(light);
        vertexConsumer.vertex(corners[2].x(), corners[2].y(), corners[2].z()).texture(minU, minV)
                .color(this.red, this.green, this.blue, this.alpha).light(light);
        vertexConsumer.vertex(corners[3].x(), corners[3].y(), corners[3].z()).texture(minU, maxV)
                .color(this.red, this.green, this.blue, this.alpha).light(light);
    }

    /** Factory bound to {@code sparkdlc:scene_sand}. / 绑定到 sparkdlc:scene_sand 的工厂。 */
    public static final class Factory implements ParticleFactory<SimpleParticleType> {
        private final SpriteProvider sprites;

        public Factory(SpriteProvider sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientWorld world, double x, double y, double z,
                                       double velocityX, double velocityY, double velocityZ) {
            return new SceneSandParticle(world, x, y, z, velocityX, velocityY, velocityZ, this.sprites);
        }
    }
}
