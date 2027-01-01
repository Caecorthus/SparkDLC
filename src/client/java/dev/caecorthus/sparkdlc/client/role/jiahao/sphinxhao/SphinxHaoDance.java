package dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao;

import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoRules;
import java.util.function.ToDoubleFunction;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One breakdance phrase, sampled directly from the shared roar clock. No per-player start time or render history.
 * 豪气冲天的一整段地板舞。直接采样同步的技能时钟，中途进入视野的玩家也落在同一拍。
 */
final class SphinxHaoDance {
    private static final float RAD = (float) (Math.PI / 180.0);

    // Model space: +X is the dancer's left, +Y points down. Limb pairs are forward pitch and lateral roll in degrees.
    // 模型坐标：+X 朝舞者左侧，+Y 向下。四肢每对数值为前后摆角、侧摆角，单位为度；重心横移用模型像素。
    private static final Pose[] STEPS = {
        // Toprock: open, cross, rebound onto the other foot, then drop. / 交叉步，换重心，沉肩下地。
        //       tick   x  yaw bank lean nod    left arm  right arm  left leg  right leg
        new Pose(  0,   0,   0,   0,   0,  0,      0, -3,     0,  3,     0,  0,     0,  0),
        new Pose(  4,   1,  -9,   6,  14,  8,    -46, 26,   -56,-25,   -18,-18,   -12, 14),
        new Pose(  9,   3,  26,  11,  -5, -8,     18,-95,   -30, 67,     7, -7,   -39,-38),
        new Pose( 14,   0,   0,   0,  16, 10,    -64, 38,   -51,-29,   -20,-23,   -15, 24),
        new Pose( 19,  -3, -26, -11,  -5, -8,    -30,-67,    18, 95,   -39, 38,     7,  7),
        new Pose( 24,   0,  16,  -3,  12,-14,    -90,-24,    30, 38,   -12,-31,   -26, 18),
        new Pose( 29,   2, -18,  16,  51,-32,    -50,-16,     8,112,    -9,-32,   -85, 52),

        // Kick-throughs: trade the supporting hand and sweep the free leg underneath. / 左右换手支撑，穿腿、扫腿。
        new Pose( 34,   2, -38,  25,  80,-48,    -67,  6,    20,124,    14,-41,   -39,-32),
        new Pose( 39,   0,   0,   0,  70,-41,    -66,-26,   -66, 26,   -11,-55,   -11, 55),
        new Pose( 44,  -2,  38, -25,  80,-48,     20,-124,  -67, -6,   -39, 32,    14, 41),
        // Keep angles unwrapped so each sweep leads into the next turn. / 保留转过的整圈，让扫腿直接带入风车。
        new Pose( 49,   0,  60,  -3,  83,-30,    -51,-20,   -58, 16,    12,-65,   -30, 58),
        new Pose( 55,   2, 122,  31,  94,-49,    -59, 14,    32,132,    22,-68,    25,-12),
        new Pose( 60,   0, 204,   0,  98,-36,    -54,-14,   -54, 14,   -14,-75,    44, 50),
        new Pose( 66,  -2, 284, -32,  88,-43,     12,-131,  -58,-15,    47,-48,     7, 67),

        // Two windmills. The bank rolls around the chest while yaw carries the hips around the floor.
        // 两圈风车：肩、背、另一侧肩依次着地，髋部沿竖轴持续旋转。
        // Transfer weight with the hands drawn in under the chest. / 双掌提前内收承重，换手时避免重心突然下坠。
        new Pose( 72,   0, 370,   0,  99,-28,    -59, 39,   -58,-39,    30,-60,    -8, 72),
        new Pose( 78,   0, 460,  86,  97,-20,    -74, 27,   -26, 89,    16,  2,   -20, 73),
        new Pose( 84,   0, 550, 180,  76, 29,    -22,-51,   -12, 65,   -48,-57,   -12, 66),
        new Pose( 90,   0, 640, 274,  94, -6,    -20,-112,  -73,-26,   -26,-72,    16, -2),
        new Pose( 96,   0, 730, 360, 103,-28,    -48, 35,   -47,-36,    -6,-70,    42, 51),
        new Pose(102,   0, 820, 446,  95,-22,    -70, 27,   -47, 97,    12,  4,   -15, 70),
        new Pose(108,   0, 910, 540,  74, 30,    -13,-67,   -28, 54,   -18,-71,   -57, 42),
        new Pose(114,   0,1000, 634,  99, -5,    -41,-114,  -77,-23,   -15,-74,    10, -3),
        new Pose(120,   0,1090, 720,  98,-21,    -41, 26,   -40,-32,    20,-72,     6, 63),

        // Roll onto the back; close the scissors to accelerate, fan open to brake. / 收腿加速背旋，开叉刹停。
        new Pose(126,   0,1186, 810,  93,  0,    -70, 23,   -39,106,    -8,  2,   -38, 56),
        new Pose(132,   0,1304, 900,  86, 28,    -10,-77,   -10, 77,   -65,-41,   -19, 63),
        new Pose(140,   0,1512, 900,  82, 33,    -55, 23,   -61,-21,   -88, 10,   -68,-10),
        new Pose(148,   0,1772, 900,  79, 24,    -49, 28,   -52,-25,   -64, -9,   -95, 12),
        new Pose(156,   0,1992, 900,  73, 30,    -14,-74,    -7, 82,   -21,-68,   -63, 53),

        // Catch on the right hand, kick up and hold the silhouette, then snap back onto the beat.
        // 右手接地，剪刀腿单手定格，回落起身，锁拍收势。
        new Pose(162,  -1,2098, 991,  90,-12,     22,-95,   -67,-36,   -14,-73,    -6, -4),
        new Pose(168,  -2,2136,1049, 105,-48,     12,-128,  -83,-25,    29,-54,    30, 12),
        new Pose(172,  -2,2140,1054, 117,-57,     -5,-151, -109,-16,    12,-66,    49,  8),
        new Pose(180,  -2,2140,1054, 117,-57,     -5,-151, -109,-16,    12,-66,    49,  8),
        new Pose(185,   0,2150,1080,  84,-35,    -66,-22,   -60, 17,   -27,-54,   -34, 61),
        new Pose(190,   0,2170,1080,  34,-21,     35,-57,    24, 57,   -36,-31,   -38, 27),
        new Pose(194,   1,2146,1087,  -7,  9,     -9,-134,  -54,-33,     6,-25,    -5, 10),
        new Pose(197,   1,2146,1087,  -7,  9,     -9,-134,  -54,-33,     6,-25,    -5, 10),
        new Pose(200,   0,2160,1080,   0,  0,      0, -3,     0,  3,     0,  0,     0,  0)
    };

    private SphinxHaoDance() {
    }

    static Pose sample(int remaining, float tickDelta) {
        return sample(STEPS, remaining, tickDelta);
    }

    static Pose sample(Pose[] steps, int remaining, float tickDelta) {
        float time = Math.clamp(SphinxHaoRules.ROAR_TICKS - remaining + tickDelta, 0, SphinxHaoRules.ROAR_TICKS);
        float t = time * 200 / SphinxHaoRules.ROAR_TICKS;
        int i = 1;
        while (steps[i].tick < t) {
            i++;
        }
        Segment s = new Segment(steps[Math.max(0, i - 2)], steps[i - 1], steps[i],
                steps[Math.min(i + 1, steps.length - 1)], t);
        return new Pose(t, s.at(Pose::shift), s.at(Pose::yaw), s.at(Pose::bank), s.at(Pose::lean), s.at(Pose::nod),
                s.at(Pose::leftArm), s.at(Pose::leftReach), s.at(Pose::rightArm), s.at(Pose::rightReach),
                s.at(Pose::leftLeg), s.at(Pose::leftSplit), s.at(Pose::rightLeg), s.at(Pose::rightSplit));
    }

    // Cubic Hermite, in ticks. Each joint carries velocity through a key unless it stops or changes direction.
    // 每个关节按实际拍长独立做三次插值。同向时共享切线，仅在换向或定格时收速，避免超出原动作幅度。
    private record Segment(Pose previous, Pose from, Pose to, Pose next, float tick) {
        float at(ToDoubleFunction<Pose> channel) {
            float a = (float) channel.applyAsDouble(from);
            float b = (float) channel.applyAsDouble(to);
            if (a == b) {
                return a;
            }
            float duration = to.tick - from.tick;
            float u = (tick - from.tick) / duration;
            float speed = (b - a) / duration;
            float in = previous == from ? 0 : tangent((a - (float) channel.applyAsDouble(previous))
                    / (from.tick - previous.tick), speed);
            float out = next == to ? 0 : tangent(speed, ((float) channel.applyAsDouble(next) - b)
                    / (next.tick - to.tick));
            return a + (b - a) * u * u * (3 - 2 * u) + duration * u * (1 - u) * ((1 - u) * in - u * out);
        }

        private static float tangent(float before, float after) {
            return before * after <= 0 ? 0 : 2 * before * after / (before + after);
        }
    }

    record Pose(float tick, float shift, float yaw, float bank, float lean, float nod,
                float leftArm, float leftReach, float rightArm, float rightReach,
                float leftLeg, float leftSplit, float rightLeg, float rightSplit) {
        Quaternionf rotation() {
            return new Quaternionf().rotationY(yaw * RAD).rotateZ(bank * RAD).rotateX(lean * RAD);
        }

        Quaternionf handRotation(int side) {
            float pitch = side > 0 ? rightArm : leftArm;
            float roll = side > 0 ? rightReach : leftReach;
            return new Quaternionf().rotationZ(roll * RAD).rotateX(pitch * RAD);
        }

        // Project the six boxes onto gravity about the hips. Solve contact after interpolation, including mid-spin.
        // 以髋为原点，把六个方块投影到竖直方向。插值后逐帧找最低点，转体中途也能从脚换到手、肩和背。
        float hipHeight(Quaternionf rotation, boolean child, boolean slim) {
            Vector3f down = rotation.transformInverse(new Vector3f(0, 1, 0));
            float torso = Math.max(0, -12 * down.y) + 4 * Math.abs(down.x) + 2 * Math.abs(down.z);
            Vector3f head = new Vector3f(down).rotateX(-nod * RAD);
            float skull = 4 * (Math.abs(head.x) + Math.abs(head.y) + Math.abs(head.z) - head.y);
            float height = Math.max(torso, -12 * down.y + (child ? 1.5F : 1) * skull);
            float armRadius = slim ? 1.5F : 2;
            float shoulder = -10 * down.y;
            height = Math.max(height, shoulder + limb(down, 5, leftArm, leftReach, armRadius, armRadius - 1, 4));
            height = Math.max(height, shoulder + limb(down, -5, rightArm, rightReach, armRadius, 1 - armRadius, 4));
            height = Math.max(height, limb(down, 1.9F, leftLeg, leftSplit, 2, 0, 6));
            height = Math.max(height, limb(down, -1.9F, rightLeg, rightSplit, 2, 0, 6));
            return child ? height * 0.5F : height;
        }

        private static float limb(Vector3f down, float pivotX, float pitch, float roll,
                                  float radius, float centerX, float centerY) {
            Vector3f local = new Vector3f(down).rotateZ(-roll * RAD).rotateX(-pitch * RAD);
            float center = pivotX * down.x + centerX * local.x + centerY * local.y;
            return center + radius * Math.abs(local.x) + 6 * Math.abs(local.y) + 2 * Math.abs(local.z);
        }
    }
}
