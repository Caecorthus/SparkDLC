/*
 * Derived from StarRailExpress KatanaAnim and SpearAnim at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.rivallongblade;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Quaternionf;

/**
 * The blade curves the Rival Longblade's moves are built from: StarRailExpress's katana sweep, thrust, slash and block
 * and the spear stab the katana thrust reuses, translated to Yarn with the numbers unchanged. Pure math on a matrix
 * stack or returning arm angles; every {@code progress} runs 0..1 over the move.
 * 对立长刀各招式所用的刀势曲线：StarRailExpress 武士刀的横扫、突刺、劈砍、格挡，以及武士刀突刺所复用的矛直刺，改写为 Yarn 名称，
 * 数值不变。纯数学：作用于矩阵栈或返回手臂角度；所有 {@code progress} 都是招式进度 0..1。
 */
public final class RivalLongbladeKatanaCurves {
    private RivalLongbladeKatanaCurves() {
    }

    // ---- Easing / 缓动 ----

    public static float easeOut(float p) {
        p = MathHelper.clamp(p, 0.0F, 1.0F);
        return 1.0F - (1.0F - p) * (1.0F - p);
    }

    public static float easeInOut(float p) {
        p = MathHelper.clamp(p, 0.0F, 1.0F);
        return p * p * (3.0F - 2.0F * p);
    }

    /**
     * Splits {@code progress} into eased windup / strike / recover sub-progresses (each 0..1).
     * 把进度拆成经缓动的前摇 / 出招 / 收招三个子进度（各 0..1）。
     */
    public static float[] phases(float progress, float windupEnd, float strikeEnd) {
        float windup = MathHelper.clamp(MathHelper.getLerpProgress(progress, 0.0F, windupEnd), 0.0F, 1.0F);
        float strike = MathHelper.clamp(MathHelper.getLerpProgress(progress, windupEnd, strikeEnd), 0.0F, 1.0F);
        float recover = MathHelper.clamp(MathHelper.getLerpProgress(progress, strikeEnd, 1.0F), 0.0F, 1.0F);
        return new float[]{easeInOut(windup), easeInOut(strike), easeInOut(recover)};
    }

    // ---- First person / 第一人称 ----

    /** Sweep: wind to the left, a wide flat arc to the right, recover. / 横扫：左侧就位，水平大弧扫到右侧，收招。 */
    public static void applyFirstPersonSweep(MatrixStack matrices, float progress) {
        float[] ph = phases(progress, 0.20F, 0.55F);
        float wind = ph[0], strike = ph[1], recover = ph[2];
        float x = -0.35F * wind + 0.70F * strike - 0.35F * recover;
        float yaw = -80.0F * wind + 160.0F * strike - 80.0F * recover;
        float y = -0.06F * wind + 0.10F * strike - 0.04F * recover;
        float roll = -70.0F * wind + 95.0F * strike - 25.0F * recover;
        matrices.translate(x, y, 0.0F);
        multiplyAround(matrices, RotationAxis.POSITIVE_Y.rotationDegrees(yaw), 0.0F, 0.1F, 0.0F);
        multiplyAround(matrices, RotationAxis.POSITIVE_Z.rotationDegrees(roll), 0.0F, 0.0F, 0.0F);
    }

    /** Thrust: the spear stab (push forward, recover). / 突刺：矛的直刺（前推、收回）。 */
    public static void applyFirstPersonThrust(MatrixStack matrices, float progress) {
        float g = stabPullBack(progress);
        float h = stabForward(progress);
        float j = stabRecover(progress);
        matrices.translate(j * 0.1F * (g - h), -0.075F * (g - j), 0.65F * (g - h));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-70.0F * (g - j)));
        matrices.translate(0.0F, 0.0F, -0.25F * (j - h));
    }

    /** Slash: raise over the head, cut down, recover. / 劈砍：举刀过顶，向下劈落，收招。 */
    public static void applyFirstPersonSlash(MatrixStack matrices, float progress) {
        float[] ph = phases(progress, 0.25F, 0.60F);
        float wind = ph[0], strike = ph[1], recover = ph[2];
        float y = 0.30F * wind - 0.55F * strike + 0.25F * recover;
        float pitch = -110.0F * wind + 170.0F * strike - 60.0F * recover;
        float z = -0.12F * wind + 0.18F * strike - 0.06F * recover;
        matrices.translate(0.0F, y, z);
        multiplyAround(matrices, RotationAxis.POSITIVE_X.rotationDegrees(pitch), 0.0F, 0.05F, 0.0F);
    }

    /**
     * Block: the blade held upright before the body, point to the lower left. {@code raise} 0..1, {@code side} 1 right
     * hand / -1 left hand.
     * 格挡：刀竖在身前，刀尖指向左下。{@code raise} 0..1，{@code side} 右手 1 / 左手 -1。
     */
    public static void applyFirstPersonBlock(MatrixStack matrices, float raise, int side) {
        raise = easeOut(MathHelper.clamp(raise, 0.0F, 1.0F));
        matrices.translate(side * -0.10F * raise, 0.18F * raise, -0.08F * raise);
        multiplyAround(matrices, RotationAxis.POSITIVE_Z.rotationDegrees(-40.0F * raise), 0.0F, 0.0F, 0.0F);
        multiplyAround(matrices, RotationAxis.POSITIVE_Y.rotationDegrees(side * -55.0F * raise), 0.0F, 0.0F, 0.0F);
        multiplyAround(matrices, RotationAxis.POSITIVE_X.rotationDegrees(-20.0F * raise), 0.0F, 0.0F, 0.0F);
    }

    // ---- Third person arm angles (radians, {pitch, yaw, roll}) / 第三人称手臂角度（弧度） ----

    public static float[] thirdPersonSweep(float progress, int side) {
        float[] ph = phases(progress, 0.20F, 0.55F);
        float wind = ph[0], strike = ph[1], recover = ph[2];
        float yaw = (-0.9F * wind + 1.8F * strike - 0.9F * recover) * side;
        return new float[]{-1.45F, yaw, 0.0F};
    }

    public static float[] thirdPersonThrust(float progress, float headPitch) {
        float[] ph = phases(progress, 0.05F, 0.35F);
        float strike = ph[1], recover = ph[2];
        float pitch = -(float) Math.PI / 2.0F + headPitch + 0.4F * strike - 0.4F * recover;
        return new float[]{pitch, -0.1F, 0.0F};
    }

    public static float[] thirdPersonSlash(float progress) {
        float[] ph = phases(progress, 0.25F, 0.60F);
        float wind = ph[0], strike = ph[1], recover = ph[2];
        return new float[]{-2.9F * wind + 2.2F * strike + 0.7F * recover, 0.0F, 0.0F};
    }

    /** Right-arm block angles; the caller mirrors yaw and roll for the left arm. / 右臂格挡角度；左臂由调用方镜像。 */
    public static float[] thirdPersonBlock(float raise) {
        raise = easeOut(MathHelper.clamp(raise, 0.0F, 1.0F));
        return new float[]{-0.4F * raise - 1.5F * raise, -0.55F * raise, -0.30F * raise};
    }

    // ---- Third person item model (in the hand's frame) / 第三人称物品朝向（手部坐标系） ----

    public static void applyThirdPersonThrustItem(MatrixStack matrices, float progress) {
        float[] ph = phases(progress, 0.05F, 0.35F);
        float strike = ph[1], recover = ph[2];
        multiplyAround(matrices, RotationAxis.NEGATIVE_X.rotationDegrees(80.0F * (strike - recover)),
                0.0F, -0.125F, 0.125F);
    }

    public static void applyThirdPersonSweepItem(MatrixStack matrices, float progress, int side) {
        float[] ph = phases(progress, 0.20F, 0.55F);
        float wind = ph[0], strike = ph[1], recover = ph[2];
        multiplyAround(matrices, RotationAxis.NEGATIVE_X.rotationDegrees(65.0F * strike - 15.0F * recover),
                0.0F, -0.125F, 0.125F);
        multiplyAround(matrices, RotationAxis.POSITIVE_Y.rotationDegrees(
                side * (-50.0F * wind + 100.0F * strike - 50.0F * recover)), 0.0F, 0.0F, 0.125F);
        multiplyAround(matrices, RotationAxis.POSITIVE_Z.rotationDegrees(side * -35.0F * strike), 0.0F, 0.0F, 0.0F);
    }

    public static void applyThirdPersonSlashItem(MatrixStack matrices, float progress) {
        float[] ph = phases(progress, 0.25F, 0.60F);
        float wind = ph[0], strike = ph[1], recover = ph[2];
        multiplyAround(matrices, RotationAxis.NEGATIVE_X.rotationDegrees(
                -110.0F * wind + 160.0F * strike - 50.0F * recover), 0.0F, -0.125F, 0.125F);
        multiplyAround(matrices, RotationAxis.POSITIVE_Z.rotationDegrees(-25.0F * strike), 0.0F, 0.0F, 0.0F);
    }

    public static void applyThirdPersonBlockItem(MatrixStack matrices, float raise, int side) {
        raise = easeOut(MathHelper.clamp(raise, 0.0F, 1.0F));
        multiplyAround(matrices, RotationAxis.POSITIVE_Z.rotationDegrees(-45.0F * raise), 0.0F, 0.0F, 0.0F);
        multiplyAround(matrices, RotationAxis.POSITIVE_Y.rotationDegrees(side * -60.0F * raise), 0.0F, 0.0F, 0.0F);
        multiplyAround(matrices, RotationAxis.NEGATIVE_X.rotationDegrees(25.0F * raise), 0.0F, -0.125F, 0.125F);
    }

    /** Rotates about a pivot. / 绕枢轴旋转。 */
    public static void multiplyAround(MatrixStack matrices, Quaternionf rotation, float x, float y, float z) {
        matrices.translate(x, y, z);
        matrices.multiply(rotation);
        matrices.translate(-x, -y, -z);
    }

    // ---- Spear stab phases / 矛直刺的分段 ----

    private static float stabPullBack(float progress) {
        return -(MathHelper.cos((float) Math.PI
                * MathHelper.clamp(MathHelper.getLerpProgress(progress, 0.0F, 0.05F), 0.0F, 1.0F)) - 1.0F) / 2.0F;
    }

    private static float stabForward(float progress) {
        float h = MathHelper.clamp(MathHelper.getLerpProgress(progress, 0.05F, 0.2F), 0.0F, 1.0F);
        return h * h;
    }

    private static float stabRecover(float progress) {
        float j = MathHelper.clamp(MathHelper.getLerpProgress(progress, 0.4F, 1.0F), 0.0F, 1.0F);
        if (j < 0.5F) {
            return j == 0.0F ? 0.0F : (float) (Math.pow(2.0F, 20.0F * j - 10.0F) / 2.0F);
        }
        return j == 1.0F ? 1.0F : (float) ((2.0F - Math.pow(2.0F, -20.0F * j + 10.0F)) / 2.0F);
    }
}
