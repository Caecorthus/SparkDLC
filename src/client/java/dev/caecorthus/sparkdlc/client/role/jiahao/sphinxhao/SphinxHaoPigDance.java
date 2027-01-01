package dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao;

import dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao.SphinxHaoDance.Pose;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Same beats as the biped; arm channels drive the front hooves. / 与人形同拍，手臂通道改驱动前蹄。 */
public final class SphinxHaoPigDance {
    private static final float RAD = (float) (Math.PI / 180);
    private static final Pose[] STEPS = {
        // Cross-step, toss the head and rock the hips. / 对角交叉踏步，摇头摆臀。
        //       tick   x  yaw bank lean nod      front L/R             hind L/R
        new Pose(  0,   0,   0,   0,   0,  0,      0,  0,     0,  0,     0,  0,     0,  0),
        new Pose(  4,   1, -12,   5,   6, 11,    -27,-13,   -30, 12,    19,-16,    20, 16),
        new Pose(  9,   3,  27,  12,  -6,-17,      5, -6,   -49,-48,    39, 39,    -8,  8),
        new Pose( 14,   0,   0,   0,   4, 13,    -33,-16,   -33, 16,    27,-21,    27, 21),
        new Pose( 19,  -3, -27, -12,  -6,-17,    -49, 48,     5,  6,    -8, -8,    39,-39),
        new Pose( 24,   0,  16,   0,   6,  9,    -23,-17,   -19, 17,    23,-23,    28, 24),
        // Rock over the front feet, sweeping the rear pair from side to side. / 前蹄撑地，交替甩后腿。
        new Pose( 34,   2, -38,  23,  32,-25,    -31, -9,   -61, 57,    43,-62,   -18,-32),
        new Pose( 39,   0,   0,   0,  17,-11,    -15,-20,   -15, 20,   -24,-17,   -24, 17),
        new Pose( 44,  -2,  38, -23,  32,-25,    -61,-57,   -31,  9,   -18, 32,    43, 62),
        new Pose( 49,   0,  60,   0,  16, -7,    -15,-28,   -15, 28,   -30,-52,    34, 52),
        new Pose( 55,   2, 122,  32,  27,-20,    -31, -4,    -5, 76,    27,-63,   -29,-27),
        new Pose( 60,   0, 204,   0,  13, -4,    -19,-29,   -17, 29,    24,-48,    34, 54),
        new Pose( 66,  -2, 284, -32,  27,-20,     -5,-76,   -31,  4,   -29, 27,    27, 63),
        // Fold the feet on each side roll; pedal on the backspin. / 侧翻时收蹄，背旋时蹬腿。
        new Pose( 72,   0, 370,   0,  10, -6,    -41,-33,   -41, 33,    36,-38,    36, 38),
        new Pose( 78,   0, 460,  90,  14,  6,    -36, 25,   -12, 54,    48, 28,    -4, 63),
        new Pose( 84,   0, 550, 180,  19,  9,    -23,-36,    33, 26,    56,-25,   -35, 19),
        new Pose( 90,   0, 640, 270,  14,  6,     13,-44,   -50,-26,    12,-53,    36,-28),
        new Pose( 96,   0, 730, 360,  10, -6,    -49,-32,   -49, 32,    44,-37,    44, 37),
        new Pose(102,   0, 820, 450,  14,  6,    -38, 25,    10, 53,    45, 28,    -6, 62),
        new Pose(108,   0, 910, 540,  19,  9,     33,-26,   -23, 36,   -35,-19,    56, 25),
        new Pose(114,   0,1000, 630,  14,  6,    -10,-53,   -39,-25,    -6,-62,    45,-28),
        new Pose(120,   0,1090, 720,  10, -6,    -47,-32,   -47, 32,    43,-37,    43, 37),
        new Pose(126,   0,1186, 810,  14,  6,    -36, 25,   -12, 54,    48, 28,    -4, 63),
        new Pose(132,   0,1304, 900,  20, 10,    -55,-45,    36, 21,    56,-21,   -36, 45),
        new Pose(140,   0,1512, 900,  20, 10,     45,  9,   -31, -7,   -37,  5,    44, -7),
        new Pose(148,   0,1772, 900,  20, 10,    -31,  7,    45, -9,    44,  7,   -37, -5),
        new Pose(156,   0,1992, 900,  20, 10,     36,-21,   -55, 45,   -36,-45,    56, 21),
        // Catch on the right forefoot, freeze, then land. / 右前蹄刹停，单蹄倒立定格，四蹄落地。
        new Pose(162,  -1,2098, 990,  17,  4,     -5,-58,   -46,-21,    -4,-54,    43,-25),
        new Pose(168,  -2,2136,1050,  32,-17,    -60,-62,   -38,-12,    57,-50,   -12, 32),
        new Pose(172,  -2,2140,1056,  61,-45,      9,-77,   -60, -9,    32,-63,   -29, 28),
        new Pose(180,  -2,2140,1056,  61,-45,      9,-77,   -60, -9,    32,-63,   -29, 28),
        new Pose(185,   0,2150,1080,  25,-17,    -25,-20,   -25, 20,    33,-38,    31, 43),
        new Pose(190,   0,2170,1080,   3, 13,    -41,-26,   -41, 26,    41,-29,    41, 29),
        new Pose(194,   1,2146,1088, -11,-17,    -53,-57,   -19, 12,     8, -7,    34, 18),
        new Pose(197,   1,2146,1088, -11,-17,    -53,-57,   -19, 12,     8, -7,    34, 18),
        new Pose(200,   0,2160,1080,   0,  0,      0,  0,     0,  0,     0,  0,     0,  0)
    };

    private SphinxHaoPigDance() {
    }

    static Pose sample(int ticks, float tickDelta) {
        return SphinxHaoDance.sample(STEPS, ticks, tickDelta);
    }

    public static void apply(ModelPart root, MatrixStack matrices, int ticks, float tickDelta) {
        Pose p = sample(ticks, tickDelta);
        ModelPart head = root.getChild("head");
        head.pitch += p.nod() * RAD;
        Quaternionf rotation = p.rotation();
        float support = height(p, rotation, head.yaw, head.pitch);
        matrices.translate(p.shift() / 16, (24 - support) / 16, 0);
        matrices.multiply(rotation);
        matrices.translate(0, -14F / 16, 0);
        root.getChild("left_front_leg").setAngles(p.leftArm() * RAD, 0, p.leftReach() * RAD);
        root.getChild("right_front_leg").setAngles(p.rightArm() * RAD, 0, p.rightReach() * RAD);
        root.getChild("left_hind_leg").setAngles(p.leftLeg() * RAD, 0, p.leftSplit() * RAD);
        root.getChild("right_hind_leg").setAngles(p.rightLeg() * RAD, 0, p.rightSplit() * RAD);
    }

    public static void reset(ModelPart root) {
        root.getChild("head").resetTransform();
        root.getChild("left_front_leg").resetTransform();
        root.getChild("right_front_leg").resetTransform();
        root.getChild("left_hind_leg").resetTransform();
        root.getChild("right_hind_leg").resetTransform();
    }

    // Adult pig torso centre (0,14,0); project the actual player head, not the hidden snout.
    // 以成年猪躯干中心为轴，贴地计算用实际玩家头，排除隐藏的猪鼻。
    static float height(Pose p, Quaternionf rotation, float yaw, float pitch) {
        Vector3f down = rotation.transformInverse(new Vector3f(0, 1, 0));
        float body = 5 * Math.abs(down.x) + 4 * Math.abs(down.y) + 8 * Math.abs(down.z);
        Vector3f local = new Vector3f(down).rotateY(-yaw).rotateX(-pitch);
        float head = -2 * down.y - 6 * down.z + 4 * (Math.abs(local.x) + Math.abs(local.y) + Math.abs(local.z) - local.y);
        float front = -5 * down.z + Math.max(hoof(down, 3, p.leftArm(), p.leftReach()), hoof(down, -3, p.rightArm(), p.rightReach()));
        float hind = 7 * down.z + Math.max(hoof(down, 3, p.leftLeg(), p.leftSplit()), hoof(down, -3, p.rightLeg(), p.rightSplit()));
        return Math.max(Math.max(body, head), 4 * down.y + Math.max(front, hind));
    }

    private static float hoof(Vector3f down, float x, float pitch, float roll) {
        Vector3f local = new Vector3f(down).rotateZ(-roll * RAD).rotateX(-pitch * RAD);
        return x * down.x + 6 * Math.max(0, local.y) + 2 * (Math.abs(local.x) + Math.abs(local.z));
    }
}
