/*
 * Derived from StarRailExpress OtherworldSceneManager at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindView;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The realm's local scene (StarRailExpress {@code OtherworldSceneManager}): twelve glyph slots orbiting 7–16 blocks
 * around the local player, each a billboard of ten dark-red strokes over one faint fog quad (vanilla
 * {@code textures/misc/shadow.png}); one slot is moved every 8 ticks, so a glyph lives 96 ticks and fades over its
 * first and last 16. 12 / 6 / 0 of them are drawn by the particle setting; none within 4 or beyond 24 blocks or
 * outside the frustum. It also starts and stops the block retexturing ({@link SackGhostBlockChanges}), which spreads
 * on the same tick. Drawn on {@code WorldRenderEvents.AFTER_ENTITIES} through the frame's vertex consumers with
 * vanilla depth testing, so it needs no mixin and works with Sodium and Iris. Nothing is drawn for the Blind.
 * {@link SackGhostRealmFx} drives it; it never changes the server's world.
 * 里世界的本地场景（StarRailExpress {@code OtherworldSceneManager}）：十二个符纹槽位在本地玩家周围 7–16 格处环绕，每个都是由十条
 * 暗红线段加一张淡雾片（原版 {@code textures/misc/shadow.png}）组成的公告板；每 8 刻移动一个槽位，因此一个符纹存活 96 刻，并在最初
 * 与最后 16 刻渐变。按粒子设置绘制 12 / 6 / 0 个；4 格以内、24 格以外或视锥之外的不绘制。它还负责启动与停止方块换肤
 * （{@link SackGhostBlockChanges}），后者在同一刻蔓延。在 {@code WorldRenderEvents.AFTER_ENTITIES} 上通过本帧的顶点消费者绘制，
 * 保留原版深度测试，因此不需要 mixin，并兼容 Sodium 与 Iris。盲人不绘制。由 {@link SackGhostRealmFx} 驱动；从不改动服务端世界。
 */
public final class SackGhostRealmGlyphs {
    private static final int MAX_GLYPHS = 12;
    private static final int RELOCATE_INTERVAL = 8;
    private static final double MAX_DISTANCE_SQUARED = 24.0D * 24.0D;
    private static final RenderLayer FOG = RenderLayer.getEntityTranslucent(
            Identifier.ofVanilla("textures/misc/shadow.png"));
    /** At most 10 thin strokes and one faint fog quad per glyph. / 每个符纹最多 10 条细线和 1 张低透明度雾片。 */
    private static final float[][] STROKES = {
            {-0.04F, -0.60F, 0.06F, 0.55F},
            {0.06F, 0.55F, -0.20F, 0.30F},
            {-0.20F, 0.30F, 0.02F, 0.16F},
            {0.02F, 0.16F, 0.24F, 0.34F},
            {0.24F, 0.34F, 0.06F, 0.55F},
            {0.01F, 0.07F, -0.22F, -0.12F},
            {-0.22F, -0.12F, -0.02F, -0.30F},
            {-0.02F, -0.30F, 0.22F, -0.10F},
            {0.22F, -0.10F, 0.01F, 0.07F},
            {-0.05F, -0.49F, 0.20F, -0.38F}
    };

    private static final Glyph[] GLYPHS = new Glyph[MAX_GLYPHS];
    private static boolean registered;
    private static @Nullable ClientWorld world;
    private static boolean active;
    private static int ticks;
    private static int nextGlyph;

    static {
        for (int i = 0; i < GLYPHS.length; i++) {
            GLYPHS[i] = new Glyph();
        }
    }

    private SackGhostRealmGlyphs() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        WorldRenderEvents.AFTER_ENTITIES.register(SackGhostRealmGlyphs::render);
    }

    /** A realm opened for the local player: place every glyph, start the block spread. / 里世界对本地玩家开启。 */
    static void activate(MinecraftClient client) {
        if (active && world == client.world) {
            return;
        }
        reset();
        if (client.world == null || client.player == null) {
            return;
        }
        world = client.world;
        active = true;
        SackGhostBlockChanges.activate(client.world);
        for (int i = 0; i < GLYPHS.length; i++) {
            relocate(client, i);
        }
    }

    /**
     * The realm ended normally: the glyphs go at once, the blocks are put back in batches by their own cleanup tick,
     * which a pause or a time stop does not hold up.
     * 里世界正常结束：符纹立即消失，方块由其独立的清理刻分批还原，暂停或时停都不会耽搁它。
     */
    static void deactivate() {
        SackGhostBlockChanges.deactivate();
        clearGlyphs();
    }

    /** Once per client tick while the realm is open for the local player. / 里世界对本地玩家开启期间每客户端刻一次。 */
    static void tick(MinecraftClient client) {
        if (world != client.world || client.player == null) {
            deactivate();
            return;
        }
        if (!active) {
            // Recover in the same tick if something cleared the scene. / 若场景被清理，在同一刻恢复。
            activate(client);
            return;
        }
        if (!SackGhostRealmFx.clockRunning(client)) {
            return;
        }
        ticks++;
        SackGhostBlockChanges.tick(client);
        for (Glyph glyph : GLYPHS) {
            glyph.age++;
        }
        if (ticks % RELOCATE_INTERVAL == 0) {
            relocate(client, nextGlyph);
            nextGlyph = (nextGlyph + 1) % GLYPHS.length;
        }
    }

    /** The only place that allocates a cull box; a frame creates no positions or boxes. / 只在重定位时创建一个裁剪盒。 */
    private static void relocate(MinecraftClient client, int index) {
        Glyph glyph = GLYPHS[index];
        double angle = index * (Math.PI * 2.0D / MAX_GLYPHS) + ticks * 0.006D;
        double radius = 7.0D + (index * 7 % 10);
        glyph.x = client.player.getX() + Math.cos(angle) * radius;
        glyph.y = client.player.getY() + 0.65D + (index % 3) * 0.65D;
        glyph.z = client.player.getZ() + Math.sin(angle) * radius;
        glyph.age = 0;
        glyph.bounds = new Box(glyph.x - 1.5D, glyph.y - 1.5D, glyph.z - 1.5D,
                glyph.x + 1.5D, glyph.y + 1.5D, glyph.z + 1.5D);
    }

    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!active || world != client.world || !SackGhostRealmFx.hasVisuals() || BlindView.isActive(client)
                || context.matrixStack() == null || context.consumers() == null || context.frustum() == null) {
            return;
        }
        // Decorative geometry follows the particle setting; at the minimum it is off, the warning HUD is not.
        // 装饰性几何同样尊重粒子设置；设为最少时完全关闭，警示 HUD 不受影响。
        int limit = switch (client.options.getParticles().getValue()) {
            case ALL -> MAX_GLYPHS;
            case DECREASED -> MAX_GLYPHS / 2;
            case MINIMAL -> 0;
        };
        if (limit == 0) {
            return;
        }
        float partial = SackGhostRealmFx.clockRunning(client)
                ? MathHelper.clamp(context.tickCounter().getTickDelta(false), 0.0F, 1.0F) : 0.0F;
        float pressure = SackGhostRealmFx.pressure(partial);
        float strength = SackGhostRealmFx.strength(partial);
        Vec3d camera = context.camera().getPos();
        MatrixStack matrices = context.matrixStack();
        VertexConsumer mist = null;
        for (int i = 0; i < limit; i++) {
            Glyph glyph = GLYPHS[i];
            glyph.fade = 0.0F;
            double dx = glyph.x - camera.x;
            double dy = glyph.y - camera.y;
            double dz = glyph.z - camera.z;
            double distanceSquared = dx * dx + dy * dy + dz * dz;
            if (distanceSquared < 16.0D || distanceSquared > MAX_DISTANCE_SQUARED
                    || glyph.bounds == null || !context.frustum().isVisible(glyph.bounds)) {
                continue;
            }
            float lifetime = MathHelper.clamp((glyph.age + partial) / 16.0F, 0.0F, 1.0F)
                    * MathHelper.clamp((MAX_GLYPHS * RELOCATE_INTERVAL - glyph.age - partial) / 16.0F, 0.0F, 1.0F);
            float fade = lifetime * strength
                    * MathHelper.clamp((24.0F - (float) Math.sqrt(distanceSquared)) / 6.0F, 0.0F, 1.0F);
            if (fade <= 0.01F) {
                continue;
            }
            glyph.fade = fade;
            if (mist == null) {
                mist = context.consumers().getBuffer(FOG);
            }
            matrices.push();
            matrices.translate(dx, dy + Math.sin((ticks + partial) * 0.025D + i) * 0.10D, dz);
            matrices.multiply(context.camera().getRotation());
            MatrixStack.Entry entry = matrices.peek();
            int fogAlpha = (int) (fade * (10.0F + pressure * 7.0F));
            fogVertex(mist, entry, -0.75F, -0.9F, 0.0F, 1.0F, fogAlpha);
            fogVertex(mist, entry, 0.75F, -0.9F, 1.0F, 1.0F, fogAlpha);
            fogVertex(mist, entry, 0.75F, 0.9F, 1.0F, 0.0F, fogAlpha);
            fogVertex(mist, entry, -0.75F, 0.9F, 0.0F, 0.0F, fogAlpha);
            matrices.pop();
        }
        if (mist == null) {
            return;
        }
        // Finish every fog quad before asking for the line buffer: a consumer provider without fixed buffers ends
        // the previous layer when another is requested. / 先完成所有雾片，再请求线段缓冲；兼容不提供固定缓冲的渲染实现。
        VertexConsumer lines = context.consumers().getBuffer(RenderLayer.getLines());
        for (int i = 0; i < limit; i++) {
            Glyph glyph = GLYPHS[i];
            if (glyph.fade <= 0.01F) {
                continue;
            }
            matrices.push();
            matrices.translate(glyph.x - camera.x,
                    glyph.y - camera.y + Math.sin((ticks + partial) * 0.025D + i) * 0.10D, glyph.z - camera.z);
            matrices.multiply(context.camera().getRotation());
            MatrixStack.Entry entry = matrices.peek();
            int alpha = (int) (glyph.fade * (48.0F + pressure * 30.0F));
            for (float[] stroke : STROKES) {
                float nx = stroke[2] - stroke[0];
                float ny = stroke[3] - stroke[1];
                float length = MathHelper.sqrt(nx * nx + ny * ny);
                lines.vertex(entry, stroke[0], stroke[1], 0.015F).color(150, 24, 32, alpha)
                        .normal(entry, nx / length, ny / length, 0.0F);
                lines.vertex(entry, stroke[2], stroke[3], 0.015F).color(150, 24, 32, alpha)
                        .normal(entry, nx / length, ny / length, 0.0F);
            }
            matrices.pop();
        }
    }

    private static void fogVertex(VertexConsumer out, MatrixStack.Entry entry, float x, float y,
                                  float u, float v, int alpha) {
        out.vertex(entry, x, y, 0.0F).color(48, 8, 15, alpha).texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(entry, 0.0F, 0.0F, 1.0F);
    }

    /**
     * Forced end (death, round end, world change, disconnect, resource reload): the glyphs go and every block still
     * owned by the local retexturing is put back in this call.
     * 强制结束（死亡、对局结束、换世界、断线、资源重载）：符纹消失，仍归本地换肤持有的每个方块在本次调用中还原。
     */
    static void reset() {
        SackGhostBlockChanges.forceRestore();
        clearGlyphs();
    }

    private static void clearGlyphs() {
        active = false;
        world = null;
        ticks = 0;
        nextGlyph = 0;
        for (Glyph glyph : GLYPHS) {
            glyph.bounds = null;
            glyph.age = 0;
            glyph.fade = 0.0F;
        }
    }

    private static final class Glyph {
        private double x;
        private double y;
        private double z;
        private int age;
        private float fade;
        private @Nullable Box bounds;
    }
}
