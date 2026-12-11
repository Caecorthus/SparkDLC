/*
 * Derived from StarRailExpress RivalBladesFxClient (intro overlay), RivalBladeFx (intro timings) and
 * net.exmo.sre.camera.client.AdvancedCameraDirector at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesFxS2CPayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

/**
 * The client-driven opening cinematic of a duellist, started by {@code EVENT_INTRO_CUE} (see
 * {@code RivalBladesPresentation#introCue} for what the cue carries). For the camera's 96 ticks the view switches to
 * third person, the camera follows {@link RivalBladesIntroPath} ({@code RivalBladesIntroCameraMixin}, FOV by
 * {@code RivalBladesIntroFovMixin}), cinema bars show and the local input is frozen; 战 / 斗 / 开 / 始 pop in at ticks
 * 50–68, tick 74 shakes the screen, from 78 the screen goes black and after 96 (the view back on the player) it clears
 * again; the overlay ends at 110 (spec §7.8). Render / client thread only.
 * 由 {@code EVENT_INTRO_CUE} 启动、由客户端驱动的决斗者开场运镜（提示携带的内容见 {@code RivalBladesPresentation#introCue}）。
 * 在镜头的 96 刻内视角切到第三人称，镜头沿 {@link RivalBladesIntroPath} 移动（{@code RivalBladesIntroCameraMixin}，视场角由
 * {@code RivalBladesIntroFovMixin} 设置），显示电影黑边并冻结本地输入；战 / 斗 / 开 / 始 在第 50–68 刻逐字弹出，第 74 刻震屏，
 * 第 78 刻起画面变黑，96 刻（视角回到玩家）后再亮起；画面在第 110 刻结束（规格 §7.8）。仅客户端 / 渲染线程。
 */
public final class RivalBladesIntro {
    static final int[] GLYPH_TICKS = {50, 56, 62, 68};
    static final int SHAKE_TICK = 74;
    static final int BLACK_START_TICK = SHAKE_TICK + 4;
    static final int AFTER_TICKS = 14;
    private static final float BAR_FADE_RATIO = 0.15F;
    private static final int GLYPH_COLOR = 0xD8001A;
    private static final int SUBTITLE_COLOR = 0xFF5544;

    private static boolean active;
    private static int ticks;
    private static int duration = RivalBladesRules.INTRO_TICKS;
    private static float black;
    private static @Nullable RivalBladesIntroPath path;
    private static @Nullable Perspective previousPerspective;

    private RivalBladesIntro() {
    }

    /** Whether the intro overlay runs. / 开场画面是否在播放。 */
    static boolean active() {
        return active;
    }

    /**
     * Whether the camera is on the cinematic path (the first {@code duration} ticks); read by the camera, FOV and HUD
     * hooks. / 镜头是否在运镜路径上（前 {@code duration} 刻）；镜头、视场角与 HUD 钩子读取它。
     */
    public static boolean cameraActive() {
        return active && path != null && ticks < duration;
    }

    /** The camera pose at this frame, or null. / 本帧的镜头姿态，或 null。 */
    public static @Nullable RivalBladesIntroPath.Pose pose(float tickDelta) {
        RivalBladesIntroPath current = path;
        return cameraActive() && current != null ? current.poseAt(ticks + MathHelper.clamp(tickDelta, 0.0F, 1.0F))
                : null;
    }

    static void begin(RivalBladesFxS2CPayload cue) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity self = client.player;
        if (self == null || client.world == null) {
            return;
        }
        Vec3d selfEye = self.getEyePos();
        Vec3d selfFwd = horizontal(self.getRotationVector());
        boolean solo = cue.actor().equals(self.getUuid());
        Vec3d rivalEye = solo ? selfEye : cue.origin();
        Vec3d rivalFwd = solo ? selfFwd : horizontal(cue.dir());
        boolean selfIsAzure = !solo && RivalDuelWorldComponent.side(self) == RivalBladesRules.SIDE_AZURE;
        path = selfIsAzure
                ? RivalBladesIntroPath.build(rivalEye, rivalFwd, selfEye, selfFwd, selfEye, selfFwd,
                RivalBladesIntro::clampToOpenAir)
                : RivalBladesIntroPath.build(selfEye, selfFwd, rivalEye, rivalFwd, selfEye, selfFwd,
                RivalBladesIntro::clampToOpenAir);
        duration = cue.arg() > 0 ? cue.arg() : RivalBladesRules.INTRO_TICKS;
        ticks = Math.max(0, (int) cue.strength());
        black = 0.0F;
        if (!active || previousPerspective == null) {
            previousPerspective = client.options.getPerspective();
        }
        active = true;
        client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        if (!(self.input instanceof FrozenInput)) {
            self.input = new FrozenInput();
        }
        self.setVelocity(Vec3d.ZERO);
        RivalBladesFxClient.cancelVictory();
    }

    /** Client tick. / 客户端刻。 */
    static void tick(MinecraftClient client) {
        if (!active) {
            return;
        }
        if (client.player == null || client.world == null) {
            reset();
            return;
        }
        ticks++;
        if (ticks == SHAKE_TICK) {
            RivalBladesFeedback.shake(1.15F, 460L, true);
            client.player.playSound(SoundEvents.ENTITY_WITHER_BREAK_BLOCK, 1.4F, 0.72F);
            client.player.playSound(SoundEvents.BLOCK_ANVIL_LAND, 1.2F, 0.9F);
        }
        if (ticks == duration) {
            releaseCamera(client);
        }
        if (ticks >= BLACK_START_TICK && ticks < duration) {
            black = Math.min(1.0F, black + 0.15F);
        } else if (ticks >= duration) {
            black = Math.max(0.0F, black - 0.10F);
        }
        if (ticks >= duration + AFTER_TICKS) {
            active = false;
            path = null;
            black = 0.0F;
        }
    }

    /** Ends at once and gives the view and input back (disconnect, new round). / 立即结束并交还视角与输入。 */
    static void reset() {
        if (active) {
            releaseCamera(MinecraftClient.getInstance());
        }
        active = false;
        path = null;
        ticks = 0;
        black = 0.0F;
    }

    private static void releaseCamera(MinecraftClient client) {
        if (previousPerspective != null) {
            client.options.setPerspective(previousPerspective);
            previousPerspective = null;
        }
        ClientPlayerEntity player = client.player;
        if (player != null && player.input instanceof FrozenInput) {
            player.input = new KeyboardInput(client.options);
        }
    }

    // ---- Overlay / 画面 ----

    /** HUD pass: cinema bars and the four glyphs. / HUD 绘制：电影黑边与四个大字。 */
    static void render(DrawContext context, float tickDelta) {
        if (!active) {
            return;
        }
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float time = ticks + MathHelper.clamp(tickDelta, 0.0F, 1.0F);
        if (cameraActive()) {
            float fade = Math.max(1.0F, duration * BAR_FADE_RATIO);
            float bars = Math.min(MathHelper.clamp(time / fade, 0.0F, 1.0F),
                    MathHelper.clamp((duration - time) / fade, 0.0F, 1.0F));
            if (bars > 0.0F) {
                int bar = Math.max(18, Math.round(height * 0.11F));
                int color = Math.round(bars * 255.0F) << 24;
                context.fill(0, 0, width, bar, color);
                context.fill(0, height - bar, width, height, color);
            }
        }
        renderGlyphs(context, MinecraftClient.getInstance().textRenderer, width, height, time);
    }

    /** The intro's black, for the shared black pass. / 开场的黑幕，供统一的黑幕绘制使用。 */
    static float black() {
        return active ? black * 0.98F : 0.0F;
    }

    private static void renderGlyphs(DrawContext context, TextRenderer font, int width, int height, float time) {
        int spacing = Math.round(width * 0.135F);
        int centerX = width / 2;
        int baseY = height / 2 - 26;
        for (int i = 0; i < GLYPH_TICKS.length; i++) {
            float appear = GLYPH_TICKS[i];
            if (time < appear) {
                continue;
            }
            float p = MathHelper.clamp((time - appear) / 6.0F, 0.0F, 1.0F);
            // Pop in with overshoot: 0 → 1.28 → 1. / 带回弹的弹入：0 → 1.28 → 1。
            float pop = p < 0.6F ? p / 0.6F * 1.28F : 1.28F - (p - 0.6F) / 0.4F * 0.28F;
            float alpha = MathHelper.clamp((time - appear) / 4.0F, 0.0F, 1.0F);
            float jitter = p < 0.35F ? (float) Math.sin((time - appear) * 2.4F) * 3.0F : 0.0F;
            float scale = 3.2F * Math.max(0.2F, pop);
            String glyph = Text.translatable("hud.sparkdlc.rival_blades.intro_" + (i + 1)).getString();
            int cx = centerX + (i - GLYPH_TICKS.length / 2) * spacing + spacing / 2 + Math.round(jitter);
            context.getMatrices().push();
            context.getMatrices().translate(cx, baseY, 0.0F);
            context.getMatrices().scale(scale, scale, 1.0F);
            int color = Math.max(4, Math.round(alpha * 255.0F)) << 24 | GLYPH_COLOR;
            context.drawText(font, glyph, -font.getWidth(glyph) / 2, -font.fontHeight / 2, color, true);
            context.getMatrices().pop();
        }
        float last = GLYPH_TICKS[GLYPH_TICKS.length - 1];
        if (time >= last) {
            float alpha = MathHelper.clamp((time - last) / 6.0F, 0.0F, 1.0F);
            Text subtitle = Text.translatable("hud.sparkdlc.rival_blades.intro_subtitle")
                    .formatted(Formatting.BOLD);
            int color = Math.max(4, Math.round(alpha * 220.0F)) << 24 | SUBTITLE_COLOR;
            context.drawCenteredTextWithShadow(font, subtitle, centerX, baseY + 44, color);
        }
    }

    // ---- Helpers / 辅助 ----

    /**
     * The wanted camera point, or the point 0.25 blocks before the first block between {@code eye} and it.
     * 期望的镜头点；若 {@code eye} 与它之间有方块，则为第一块方块前 0.25 格处。
     */
    private static Vec3d clampToOpenAir(Vec3d eye, Vec3d wanted) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) {
            return wanted;
        }
        BlockHitResult hit = client.world.raycast(new RaycastContext(eye, wanted, RaycastContext.ShapeType.VISUAL,
                RaycastContext.FluidHandling.NONE, client.player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return wanted;
        }
        Vec3d along = wanted.subtract(eye);
        double length = along.length();
        if (length < 1.0E-4) {
            return eye;
        }
        double reach = Math.max(0.0, hit.getPos().distanceTo(eye) - 0.25);
        return eye.add(along.multiply(reach / length));
    }

    private static Vec3d horizontal(Vec3d look) {
        Vec3d flat = new Vec3d(look.x, 0.0, look.z);
        return flat.lengthSquared() < 1.0E-4 ? new Vec3d(0.0, 0.0, 1.0) : flat.normalize();
    }

    /** Input that never moves, jumps or sneaks (the Seeker remote view's pattern). / 不移动、不跳、不潜行的输入。 */
    private static final class FrozenInput extends Input {
        FrozenInput() {
            clear();
        }

        @Override
        public void tick(boolean slowDown, float slowDownFactor) {
            clear();
        }

        private void clear() {
            movementForward = 0.0F;
            movementSideways = 0.0F;
            pressingForward = false;
            pressingBack = false;
            pressingLeft = false;
            pressingRight = false;
            jumping = false;
            sneaking = false;
        }
    }
}
