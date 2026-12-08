/*
 * Derived from StarRailExpress RivalBladeAnim and RivalBladeRollAnim at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.rivallongblade;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * The Rival Longblade's moves on the katana curves: the four combo steps (sweep, up-slash, thrust, cleave), the heavy
 * strike (drawn as the cleave), the clash lock and the dodge roll. Move codes equal the {@code FX_*} codes 0..4 of
 * {@code RivalBladesCombatFxS2CPayload}. Pure math, the numbers of StarRailExpress.
 * 对立长刀在武士刀曲线上的招式：四段连招（横斩、逆撩、突刺、终结劈）、破阵重击（按终结劈绘制）、拼刀锁刃与闪避翻滚。招式编码等于
 * {@code RivalBladesCombatFxS2CPayload} 的 {@code FX_*} 编码 0..4。纯数学，数值沿用 StarRailExpress。
 */
public final class RivalLongbladeMoves {
    public static final int MOVE_SWEEP = 0;
    public static final int MOVE_UP_SLASH = 1;
    public static final int MOVE_THRUST = 2;
    public static final int MOVE_CLEAVE = 3;
    public static final int MOVE_HEAVY = 4;

    private RivalLongbladeMoves() {
    }

    // ---- Swing moves / 挥刀招式 ----

    public static void applyFirstPersonMove(MatrixStack matrices, int move, float progress) {
        switch (move) {
            case MOVE_UP_SLASH -> applyFirstPersonUpSlash(matrices, progress);
            case MOVE_THRUST -> RivalLongbladeKatanaCurves.applyFirstPersonThrust(matrices, progress);
            case MOVE_CLEAVE, MOVE_HEAVY -> RivalLongbladeKatanaCurves.applyFirstPersonSlash(matrices, progress);
            default -> RivalLongbladeKatanaCurves.applyFirstPersonSweep(matrices, progress);
        }
    }

    private static void applyFirstPersonUpSlash(MatrixStack matrices, float progress) {
        float[] ph = RivalLongbladeKatanaCurves.phases(progress, 0.20F, 0.56F);
        float wind = ph[0], strike = ph[1], recover = ph[2];
        float x = 0.28F * wind - 0.56F * strike + 0.28F * recover;
        float y = -0.22F * wind + 0.44F * strike - 0.22F * recover;
        float yaw = 65.0F * wind - 140.0F * strike + 75.0F * recover;
        float roll = 50.0F * wind - 85.0F * strike + 35.0F * recover;
        matrices.translate(x, y, 0.0F);
        RivalLongbladeKatanaCurves.multiplyAround(matrices, RotationAxis.POSITIVE_Y.rotationDegrees(yaw),
                0.0F, 0.05F, 0.0F);
        RivalLongbladeKatanaCurves.multiplyAround(matrices, RotationAxis.POSITIVE_Z.rotationDegrees(roll),
                0.0F, 0.0F, 0.0F);
    }

    /** Third-person arm angles {pitch, yaw, roll} of a move; {@code side} 1 right arm / -1 left arm. */
    public static float[] thirdPersonMoveArm(int move, float progress, int side, float headPitch) {
        return switch (move) {
            case MOVE_UP_SLASH -> RivalLongbladeKatanaCurves.thirdPersonSweep(progress, -side);
            case MOVE_THRUST -> RivalLongbladeKatanaCurves.thirdPersonThrust(progress, headPitch);
            case MOVE_CLEAVE, MOVE_HEAVY -> RivalLongbladeKatanaCurves.thirdPersonSlash(progress);
            default -> RivalLongbladeKatanaCurves.thirdPersonSweep(progress, side);
        };
    }

    public static void applyThirdPersonMoveItem(MatrixStack matrices, int move, float progress, int side) {
        switch (move) {
            case MOVE_UP_SLASH -> RivalLongbladeKatanaCurves.applyThirdPersonSweepItem(matrices, progress, -side);
            case MOVE_THRUST -> RivalLongbladeKatanaCurves.applyThirdPersonThrustItem(matrices, progress);
            case MOVE_CLEAVE, MOVE_HEAVY -> RivalLongbladeKatanaCurves.applyThirdPersonSlashItem(matrices, progress);
            default -> RivalLongbladeKatanaCurves.applyThirdPersonSweepItem(matrices, progress, side);
        }
    }

    // ---- Clash lock / 拼刀锁刃 ----

    /** First-person blade lock with a tremor; {@code ageTicks} is a running clock. / 第一人称锁刃震颤。 */
    public static void applyFirstPersonClash(MatrixStack matrices, int side, float ageTicks) {
        float jitterX = MathHelper.sin(ageTicks * 1.9F) * 0.018F;
        float jitterY = MathHelper.cos(ageTicks * 2.3F) * 0.015F;
        matrices.translate(side * -0.14F + jitterX, 0.14F + jitterY, -0.12F);
        RivalLongbladeKatanaCurves.multiplyAround(matrices, RotationAxis.POSITIVE_Z.rotationDegrees(-42.0F),
                0.0F, 0.0F, 0.0F);
        RivalLongbladeKatanaCurves.multiplyAround(matrices, RotationAxis.POSITIVE_Y.rotationDegrees(side * -52.0F),
                0.0F, 0.0F, 0.0F);
        RivalLongbladeKatanaCurves.multiplyAround(matrices, RotationAxis.POSITIVE_X.rotationDegrees(-24.0F),
                0.0F, 0.0F, 0.0F);
    }

    /**
     * Third-person clash: the full block pose plus a small arm tremor at the first-person jitter's frequencies (SparkDLC
     * addition; StarRailExpress held the block pose still). Returns right-arm {pitch, yaw, roll}.
     * 第三人称拼刀：完整格挡姿势加上与第一人称震颤同频的轻微手臂抖动（SparkDLC 新增；StarRailExpress 保持格挡姿势不动）。
     */
    public static float[] thirdPersonClashArm(float ageTicks) {
        float[] block = RivalLongbladeKatanaCurves.thirdPersonBlock(1.0F);
        block[0] += MathHelper.sin(ageTicks * 1.9F) * 0.06F;
        block[1] += MathHelper.cos(ageTicks * 2.3F) * 0.05F;
        return block;
    }

    // ---- Dodge roll / 闪避翻滚 ----

    /** Tuck amount 0..1, zero at both ends. / 收身强度 0..1，两端为 0。 */
    public static float rollCurl(float progress) {
        return MathHelper.sin((float) (Math.PI * clamp01(progress)));
    }

    /** Body turn 0..360 degrees, smoothstepped. / 绕体旋转 0..360 度（smoothstep）。 */
    public static float rollTurn(float progress) {
        float p = clamp01(progress);
        return 360.0F * p * p * (3.0F - 2.0F * p);
    }

    /** Local camera drop in blocks. / 本机镜头下沉（格）。 */
    public static float rollCameraDrop(float progress) {
        return -0.35F * rollCurl(progress);
    }

    /** Local camera swing toward the roll, in degrees before the lateral scale. / 本机镜头朝翻滚方向的甩动量。 */
    public static float rollCameraTilt(float progress) {
        return 8.0F * rollCurl(progress);
    }

    private static float clamp01(float value) {
        return Float.isFinite(value) ? MathHelper.clamp(value, 0.0F, 1.0F) : 0.0F;
    }
}
