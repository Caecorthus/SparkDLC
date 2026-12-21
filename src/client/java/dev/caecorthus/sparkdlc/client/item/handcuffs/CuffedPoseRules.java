package dev.caecorthus.sparkdlc.client.item.handcuffs;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * The numbers of the Handcuffs' pose (owner 2026-12-16: "戴上手铐就双手反绑吧"): both arms swung back and turned inward
 * until the wrists meet behind the lower back. Everything is in the body bone's own frame, in model pixels (X to the
 * wearer's left, Y down, Z backwards; the back of the torso is the plane z = 2), so the arms are tied to the torso and
 * lean with it when it leans (sneaking). Pure: no client class, so the test server can load it.
 *
 * <p>Contract with the worn model {@code sparkdlc:item/handcuffs_worn}: the wrists are {@link #WRIST_SPACING} apart
 * and level, the model point (8, 8, 8) goes at {@link #CUFFS_Y} / {@link #CUFFS_Z} on the spine's plane, and its Y axis
 * lies along the forearms ({@link #CUFFS_TILT}). A changed angle here moves the cuffs with the arms; a changed spacing
 * needs a new model.</p>
 *
 * 手铐姿势的数值（所有者 2026-12-16：“戴上手铐就双手反绑吧”）：双臂向后摆并向内转，直到两只手腕在后腰处相遇。全部以身体骨骼
 * 自身的坐标系表示，单位为模型像素（X 指向佩戴者左侧，Y 向下，Z 向后；躯干背面是 z = 2 的平面），因此手臂绑在躯干上，躯干前倾
 * （潜行）时一起倾斜。纯计算：不含客户端类，测试服务端可以加载。
 *
 * <p>与佩戴模型 {@code sparkdlc:item/handcuffs_worn} 的约定：两只手腕相距 {@link #WRIST_SPACING} 且等高，模型点 (8, 8, 8)
 * 放在脊柱平面上的 {@link #CUFFS_Y} / {@link #CUFFS_Z}，模型 Y 轴沿前臂方向（{@link #CUFFS_TILT}）。这里改动角度时手铐随手臂
 * 移动；改动间距则需要新模型。</p>
 */
public final class CuffedPoseRules {
    /**
     * Distance between the two wrist centres, in model pixels: the ring centres of the worn model.
     * 两只手腕中心的距离（模型像素），即佩戴模型两个环的中心距。
     */
    public static final float WRIST_SPACING = 8.0F;
    /**
     * Each arm swings back by 35 degrees: the wrists end 2.7 pixels behind the back, level with the lower back.
     * 每只手臂向后摆 35 度：手腕落在背后 2.7 像素处，与后腰等高。
     */
    public static final float ARM_PITCH = (float) Math.toRadians(35.0D);
    /**
     * The inward turn that goes with {@link #ARM_PITCH}, solved for two conditions: the wide arm's wrists are
     * {@link #WRIST_SPACING} apart, and the arm box is not twisted against the cuffs' X axis (its front and back faces
     * stay square to the line between the wrists, so a ring fits both arms). Right arm: yaw +, roll -; the left arm
     * mirrors both.
     * 与 {@link #ARM_PITCH} 配套的内转角，由两个条件解出：宽手臂的两只手腕相距 {@link #WRIST_SPACING}；手臂方块相对手铐的 X 轴不
     * 扭转（其前后两面始终垂直于两腕连线，同一个环才能套住两只手臂）。右臂：偏航为正、翻滚为负；左臂两者都取反。
     */
    public static final float ARM_YAW = (float) Math.toRadians(8.29D);
    public static final float ARM_ROLL = (float) Math.toRadians(11.63D);

    /** The shoulder joints in the body's frame: vanilla's arm pivots (-5, 2, 0) and (5, 2, 0). / 身体坐标系中的肩关节：原版手臂枢轴。 */
    static final float SHOULDER_X = 5.0F;
    static final float SHOULDER_Y = 2.0F;
    /**
     * The wrist, down the arm from its pivot: 10 pixels below the top of the 12 pixel arm box, which starts 2 above
     * the pivot. / 手腕沿手臂距枢轴的距离：手臂方块高 12 像素、顶端在枢轴上方 2 像素，手腕在顶端下方 10 像素处。
     */
    static final float WRIST_DROP = 8.0F;
    /**
     * The arm's centre line sits outside its pivot: 1 pixel for the wide arm (box x -3..1 / -1..3), half a pixel for
     * the slim one (box x -2..1 / -1..2). / 手臂中线在枢轴外侧：宽手臂 1 像素，纤细手臂半像素。
     */
    static final float WIDE_ARM_CENTRE = 1.0F;
    static final float SLIM_ARM_CENTRE = 0.5F;

    /**
     * Where the worn model's centre goes, in the body's frame (x = 0): the midpoint of the wide wrists.
     * 佩戴模型中心在身体坐标系中的位置（x = 0）：两只宽手腕的中点。
     */
    public static final float CUFFS_Y;
    public static final float CUFFS_Z;
    /** The angle between the body's Y axis and the forearms, turning about X. / 身体 Y 轴与前臂之间绕 X 轴的夹角。 */
    public static final float CUFFS_TILT;

    static {
        Vector3f wrist = wrist(true, false);
        CUFFS_Y = wrist.y;
        CUFFS_Z = wrist.z;
        Vector3f forearm = local(true).transform(new Vector3f(0.0F, 1.0F, 0.0F));
        CUFFS_TILT = (float) Math.atan2(forearm.z, forearm.y);
    }

    private CuffedPoseRules() {
    }

    /** One arm bone as the pose sets it. / 姿势为一只手臂骨骼设定的值。 */
    public record ArmPose(float pivotX, float pivotY, float pivotZ, float pitch, float yaw, float roll) {
    }

    /**
     * The pose of one arm for a body bone at this pivot and rotation: the shoulder and the arm's rotation are carried
     * along by the body's, in the order {@code ModelPart#rotate} applies them (roll after yaw after pitch). With the
     * body upright it is vanilla's own pivot and the three angles above.
     * 身体骨骼处于给定枢轴与旋转时一只手臂的姿势：肩关节与手臂旋转都随身体旋转一起变换，顺序与 {@code ModelPart#rotate} 相同
     * （先俯仰、再偏航、最后翻滚）。身体直立时即原版枢轴与上面三个角度。
     */
    public static ArmPose arm(boolean right, float bodyPivotX, float bodyPivotY, float bodyPivotZ,
                              float bodyPitch, float bodyYaw, float bodyRoll) {
        Matrix3f body = new Matrix3f().rotationZYX(bodyRoll, bodyYaw, bodyPitch);
        Vector3f shoulder = body.transform(new Vector3f(right ? -SHOULDER_X : SHOULDER_X, SHOULDER_Y, 0.0F));
        Matrix3f arm = body.mul(local(right));
        // Roll after yaw after pitch, read back from the matrix (JOML names an element by column, then row); the yaw
        // stays far from a quarter turn. JOML 1.10.5's Quaternionf#getEulerAnglesZYX returns a wrong pitch.
        // 先俯仰、再偏航、最后翻滚，从矩阵读回（JOML 的元素名先列后行）；偏航远小于四分之一圈。JOML 1.10.5 的
        // Quaternionf#getEulerAnglesZYX 返回的俯仰是错的。
        float pitch = (float) Math.atan2(arm.m12, arm.m22);
        float yaw = (float) Math.asin(-arm.m02);
        float roll = (float) Math.atan2(arm.m01, arm.m00);
        return new ArmPose(bodyPivotX + shoulder.x, bodyPivotY + shoulder.y, bodyPivotZ + shoulder.z,
                pitch, yaw, roll);
    }

    /** The centre of one wrist in the body's frame. / 一只手腕的中心在身体坐标系中的位置。 */
    public static Vector3f wrist(boolean right, boolean slim) {
        float centre = slim ? SLIM_ARM_CENTRE : WIDE_ARM_CENTRE;
        Vector3f wrist = local(right).transform(new Vector3f(right ? -centre : centre, WRIST_DROP, 0.0F));
        return wrist.add(right ? -SHOULDER_X : SHOULDER_X, SHOULDER_Y, 0.0F);
    }

    private static Matrix3f local(boolean right) {
        return new Matrix3f().rotationZYX(right ? -ARM_ROLL : ARM_ROLL, right ? ARM_YAW : -ARM_YAW, ARM_PITCH);
    }
}
