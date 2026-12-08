/*
 * Derived from StarRailExpress RivalBladesRole#playOpeningCinematic and net.exmo.sre.camera.client.AdvancedCameraDirector
 * at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.function.BinaryOperator;

/**
 * The opening camera path of the duel, pure maths (spec §1.5): five keyframes over 96 ticks, each reached by a
 * smoothstep blend from the previous one and then held. 红刃 (A) is shown first from in front of its face, then 蓝刃
 * (B), then the camera rises above the receiver and widens. StarRailExpress built these nodes on the server and played
 * them with its camera director; SparkDLC builds the same nodes on the client from the intro cue. The duel happens on
 * the train (owner decision 4), so every camera point is pulled back in front of the first block between the eye it
 * belongs to and it ({@code clamp}): the 7.6-block rise otherwise ends up inside the roof.
 * 决斗开场的镜头路径，纯数学（规格 §1.5）：96 刻内五个关键帧，每帧从上一帧经 smoothstep 过渡到达后停留。先从红刃（A）面前拍它，
 * 再拍蓝刃（B），最后镜头升到接收者上方并拉宽视野。StarRailExpress 在服务端生成这些节点并由其镜头导演播放；SparkDLC 在客户端依据
 * 开场提示生成同样的节点。决斗在列车上进行（所有者决定 4），因此每个镜头点都会被拉回到其所属眼睛与它之间第一块方块之前
 * （{@code clamp}）：否则 7.6 格的升高会落进车顶里。
 */
public final class RivalBladesIntroPath {
    /** Camera pose at one moment; fov in degrees. / 某一时刻的镜头姿态；视场角为度。 */
    public record Pose(Vec3d pos, float yaw, float pitch, float fov) {
    }

    private record Keyframe(Vec3d pos, float yaw, float pitch, float fov, int arrival, int hold) {
    }

    /** Lift of the high shot above the receiver's eye (StarRailExpress, outside its arena). / 高处镜头的升高。 */
    static final double HIGH_LIFT = 7.6;

    private final Keyframe[] frames;
    private final int total;

    private RivalBladesIntroPath(Keyframe[] frames) {
        this.frames = frames;
        Keyframe last = frames[frames.length - 1];
        this.total = last.arrival() + last.hold();
    }

    /**
     * Builds the path. {@code eyeA}/{@code fwdA} belong to 红刃, {@code eyeB}/{@code fwdB} to 蓝刃 (horizontal unit
     * facings), {@code selfEye}/{@code selfFwd} to the receiver; {@code clamp(eye, wanted)} returns the camera point
     * actually used. / 构建路径。{@code eyeA}/{@code fwdA} 属于红刃，{@code eyeB}/{@code fwdB} 属于蓝刃（水平单位朝向），
     * {@code selfEye}/{@code selfFwd} 属于接收者；{@code clamp(eye, wanted)} 返回实际使用的镜头点。
     */
    public static RivalBladesIntroPath build(Vec3d eyeA, Vec3d fwdA, Vec3d eyeB, Vec3d fwdB, Vec3d selfEye,
                                             Vec3d selfFwd, BinaryOperator<Vec3d> clamp) {
        Vec3d sideA = new Vec3d(-fwdA.z, 0.0, fwdA.x);
        Vec3d lookA = eyeA.add(0.0, -0.10, 0.0);
        Vec3d camA = clamp.apply(eyeA, eyeA.add(fwdA.multiply(2.3)).add(sideA.multiply(0.55)).add(0.0, 0.25, 0.0));
        Vec3d camA2 = clamp.apply(eyeA, camA.add(0.0, 0.12, 0.0));

        Vec3d sideB = new Vec3d(-fwdB.z, 0.0, fwdB.x);
        Vec3d lookB = eyeB.add(0.0, -0.10, 0.0);
        Vec3d camB = clamp.apply(eyeB, eyeB.add(fwdB.multiply(2.3)).add(sideB.multiply(-0.55)).add(0.0, 0.25, 0.0));

        Vec3d sideSelf = new Vec3d(-selfFwd.z, 0.0, selfFwd.x);
        Vec3d lookHigh = selfEye.add(0.0, 0.20, 0.0);
        Vec3d camHigh = clamp.apply(selfEye, selfEye.add(sideSelf.multiply(-0.55)).add(0.0, HIGH_LIFT, 0.0));

        // (duration, hold, pos, lookAt, fov): StarRailExpress's five nodes, 96 ticks in all.
        // （过渡、停留、位置、注视点、视场角）：StarRailExpress 的五个节点，共 96 刻。
        Object[][] nodes = {
                {0, 16, camA, lookA, 40.0F},
                {6, 4, camA2, lookA, 32.0F},
                {4, 18, camB, lookB, 36.0F},
                {14, 28, camHigh, lookHigh, 68.0F},
                {0, 6, camHigh, lookHigh, 74.0F}};
        Keyframe[] frames = new Keyframe[nodes.length];
        int arrival = 0;
        for (int i = 0; i < nodes.length; i++) {
            int duration = (int) nodes[i][0];
            int hold = (int) nodes[i][1];
            Vec3d pos = (Vec3d) nodes[i][2];
            Vec3d look = (Vec3d) nodes[i][3];
            Vec3d delta = look.subtract(pos);
            double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
            float yaw = (float) (Math.atan2(delta.z, delta.x) * (180.0 / Math.PI)) - 90.0F;
            float pitch = (float) -(Math.atan2(delta.y, horizontal) * (180.0 / Math.PI));
            arrival += duration;
            frames[i] = new Keyframe(pos, yaw, pitch, (float) nodes[i][4], arrival, hold);
            arrival += hold;
        }
        return new RivalBladesIntroPath(frames);
    }

    /** Length in ticks (96). / 时长（刻）。 */
    public int totalTicks() {
        return total;
    }

    /** The pose at {@code time} ticks (partial ticks allowed), clamped to the path. / {@code time} 刻时的姿态。 */
    public Pose poseAt(float time) {
        float t = MathHelper.clamp(time, 0.0F, total);
        Keyframe first = frames[0];
        if (t <= first.arrival()) {
            return pose(first);
        }
        for (int i = 1; i < frames.length; i++) {
            Keyframe from = frames[i - 1];
            Keyframe to = frames[i];
            int depart = from.arrival() + from.hold();
            if (t <= depart) {
                return pose(from);
            }
            if (t <= to.arrival()) {
                int duration = to.arrival() - depart;
                float alpha = duration <= 0 ? 1.0F : smoothstep((t - depart) / duration);
                return new Pose(from.pos().lerp(to.pos(), alpha),
                        MathHelper.lerpAngleDegrees(alpha, from.yaw(), to.yaw()),
                        MathHelper.lerp(alpha, from.pitch(), to.pitch()),
                        MathHelper.lerp(alpha, from.fov(), to.fov()));
            }
        }
        return pose(frames[frames.length - 1]);
    }

    private static Pose pose(Keyframe frame) {
        return new Pose(frame.pos(), frame.yaw(), frame.pitch(), frame.fov());
    }

    static float smoothstep(float t) {
        float x = MathHelper.clamp(t, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }
}
