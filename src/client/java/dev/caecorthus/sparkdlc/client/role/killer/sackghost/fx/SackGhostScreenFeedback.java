/*
 * Derived from StarRailExpress SackGhostEffects (renderFeedback) and DreamClientHandler (the tremble wave) at commit
 * 0b90bbf (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * What the Sack Ghost's powers show on the local player's own screen, apart from the HUD: claw marks at the two lower
 * corners for whoever just cast an effect (the realm hit above all: the swing animation is cancelled there, so this is
 * the caster's confirmation), narrow dark-red bands at the left, right and top edges for the victim of a realm hit,
 * and a slow sway of the view while the local player stands in a realm's pressure. The centre of the screen stays
 * clear, nothing flashes the whole screen, and the sway is a view rotation only: the aim never moves.
 * A realm hit on the local player is noticed twice, by the world effect aimed at it and by a change of
 * {@link SackGhostVictimComponent#realmHitFlash()}; either one starts the bands, so a dropped effect cannot hide a hit.
 * Client thread only.
 * 布袋鬼的能力在本地玩家自己屏幕上（HUD 之外）显示的内容：刚施放特效者屏幕下方两角的爪痕（首先是里世界命中：那里的挥手动画被取消，
 * 这就是施放者的确认），里世界命中的受害者屏幕左、右、上边缘的暗红窄带，以及本地玩家身处里世界压迫范围时画面的缓慢晃动。屏幕中央保持
 * 清晰，没有全屏闪烁；晃动只是视角旋转，准星朝向不变。
 * 本地玩家被里世界命中会被察觉两次：指向它的世界特效，以及 {@link SackGhostVictimComponent#realmHitFlash()} 的变化；任一都会触发色带，
 * 因此被丢弃的特效不会掩盖一次命中。仅限客户端线程。
 */
public final class SackGhostScreenFeedback {
    private static final int UNSEEN = -1;

    private static int lastFlash = UNSEEN;
    /** Ticks since the hit counter last changed; past {@code FEEDBACK_TICKS} when idle. / 命中计数上次变化以来的刻数；空闲时超过 {@code FEEDBACK_TICKS}。 */
    private static int flashAge = Integer.MAX_VALUE;
    private static float shake;
    private static float lastShake;

    private SackGhostScreenFeedback() {
    }

    static void tick(MinecraftClient client) {
        if (client.player == null || !SackGhostFxClock.viewerPlays()) {
            clear();
            return;
        }
        SackGhostVictimComponent victim = SackGhostVictimComponent.KEY.get(client.player);
        int flash = victim.realmHitFlash();
        // The first value seen in a world is only remembered: a late join is not a hit.
        // 进入世界后看到的第一个值只做记录：中途加入不算一次命中。
        if (lastFlash != UNSEEN && SackGhostFxRules.flashTriggers(lastFlash, flash)) {
            flashAge = 0;
        }
        lastFlash = flash;
        if (!SackGhostFxClock.running()) {
            return;
        }
        if (flashAge < Integer.MAX_VALUE) {
            flashAge++;
        }
        lastShake = shake;
        shake = SackGhostFxRules.shakeRamp(shake, victim.pressured());
    }

    static void clear() {
        lastFlash = UNSEEN;
        flashAge = Integer.MAX_VALUE;
        shake = 0.0F;
        lastShake = 0.0F;
    }

    /**
     * The pressured view's sway as yaw / pitch offsets in degrees for this frame, or null when there is none. Read by
     * {@code SackGhostPressureShakeMixin} after the vanilla hurt tilt.
     * 本帧压迫状态下画面晃动的偏航 / 俯仰偏移（度）；没有时为 null。由 {@code SackGhostPressureShakeMixin} 在原版受伤倾斜之后读取。
     */
    public static float[] shakeAngles(float tickDelta) {
        if (shake <= 0.0F && lastShake <= 0.0F) {
            return null;
        }
        float partial = SackGhostFxClock.partial(tickDelta);
        float strength = MathHelper.lerp(partial, lastShake, shake);
        if (strength <= 0.001F) {
            return null;
        }
        float time = SackGhostFxClock.time(tickDelta);
        return new float[]{SackGhostFxRules.shakeYaw(time) * strength, SackGhostFxRules.shakePitch(time) * strength};
    }

    /** HUD pass. / HUD 绘制。 */
    static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !SackGhostFxClock.viewerPlays()) {
            return;
        }
        float partial = SackGhostFxClock.partial(tickDelta);
        int id = client.player.getId();
        float cast = SackGhostWorldEffects.castPulse(id, partial);
        float hurt = Math.max(SackGhostWorldEffects.hurtPulse(id, partial),
                flashAge < SackGhostFxRules.FEEDBACK_TICKS ? SackGhostFxRules.feedbackPulse(flashAge + partial) : 0.0F);
        if (cast <= 0.0F && hurt <= 0.0F) {
            return;
        }
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        int edge = Math.max(3, (int) (width * 0.025F));
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(0.0F, 0.0F, 450.0F);
        // Narrow outermost bands, at most about a quarter opaque. / 最外侧的窄带，峰值约四分之一不透明。
        if (hurt > 0.0F) {
            int color = (Math.min(255, (int) (55.0F * hurt)) << 24) | 0x64152C;
            context.fill(0, 0, edge, height, color);
            context.fill(width - edge, 0, width, height, color);
            context.fillGradient(edge, 0, width - edge, Math.max(2, height / 28), color, 0x0064152C);
        }
        // Three claw strokes in each lower corner, leaning inward. / 两个下角各三道向内倾斜的爪痕。
        float alpha = Math.min(1.0F, Math.max(cast * 0.75F, hurt));
        for (int side = -1; side <= 1; side += 2) {
            matrices.push();
            matrices.translate(side < 0 ? width * 0.07F : width * 0.93F, height * 0.78F, 0.0F);
            matrices.scale(side < 0 ? 1.0F : -1.0F, 1.0F, 1.0F);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-28.0F));
            for (int i = 0; i < 3; i++) {
                int x = i * Math.max(3, width / 110);
                int length = Math.max(7, height / 12) - i * 2;
                context.fill(x - 1, -length, x + 2, 2, ((int) (120.0F * alpha) << 24) | 0x100916);
                context.fill(x, -length + 2, x + 1, -1, ((int) (155.0F * alpha) << 24) | 0x9C2943);
            }
            matrices.pop();
        }
        matrices.pop();
    }
}
