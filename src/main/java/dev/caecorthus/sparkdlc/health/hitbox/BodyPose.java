package dev.caecorthus.sparkdlc.health.hitbox;

import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Everything the part hitboxes of one player at one moment are built from: a snapshot, never a live view. Pure data,
 * shared by both sides; {@link BodyHitboxRules} turns it into a frame and nine boxes.
 *
 * <p>{@code position} is the entity position (bottom centre of its vanilla box). {@code bodyYaw} is the yaw of the
 * BODY in degrees, not of the head; for {@link BodyStance#SUPINE} it is the yaw the bed's head points to.
 * {@code pitch} only matters to {@link BodyStance#PRONE} in water and {@link BodyStance#GLIDING}. {@code scale} is
 * the entity scale (1 for a normal player). {@code child} selects the big-headed proportions a Childish player is
 * drawn with.</p>
 *
 * <p>{@code whole} is null for every drawn figure. When a feature draws something else in the player's place
 * ({@link BodyHitboxes#registerWholeBody}) it is the one volume the player is hit through instead of the nine parts:
 * an axis-aligned box relative to {@code position} (the player's own vanilla box), counted as
 * {@link BodyHitboxRules#WHOLE_BODY_PART}; stance, yaw, pitch, scale and {@code child} then shape nothing.</p>
 *
 * 构建某一时刻某名玩家部位命中箱所需的全部数据：是快照，而非实时视图。纯数据，两端共用；{@link BodyHitboxRules} 把它转换为
 * 坐标系与九个箱体。
 *
 * <p>{@code position} 为实体位置（原版碰撞箱底面中心）。{@code bodyYaw} 是身体（而非头部）的偏航角，单位为度；
 * {@link BodyStance#SUPINE} 时为床头所指方向的偏航角。{@code pitch} 只对水中的 {@link BodyStance#PRONE} 与
 * {@link BodyStance#GLIDING} 有意义。{@code scale} 为实体缩放（普通玩家为 1）。{@code child} 表示采用幼稚玩家绘制时的
 * 大头比例。</p>
 *
 * <p>对所有按人形绘制的身体，{@code whole} 为 null。当某功能在玩家的位置绘制别的东西时
 * （{@link BodyHitboxes#registerWholeBody}），它就是玩家被命中所依据的唯一体积，取代九个部位：相对于 {@code position} 的轴对齐
 * 箱体（玩家自己的原版碰撞箱），记为 {@link BodyHitboxRules#WHOLE_BODY_PART}；此时姿势、偏航角、俯仰角、缩放与 {@code child}
 * 都不再决定任何形状。</p>
 *
 * <p>{@code depth} scales every part box along the body's front axis (the frame's z), as a renderer that squashes the
 * model front to back draws it ({@link BodyHitboxes#registerDepthScale}, the camouflaged Stowaway); 1 for everyone
 * else. Width and height keep the model's proportions. A whole-body volume ignores it.</p>
 *
 * <p>{@code depth} 沿身体的正面轴（坐标系的 z）缩放每个部位箱体，与把模型前后压扁绘制的渲染一致
 * （{@link BodyHitboxes#registerDepthScale}，已变色的偷渡客）；其他人均为 1。宽度与高度保持模型比例。整体体积忽略它。</p>
 */
public record BodyPose(BodyStance stance, boolean child, Vec3d position, float bodyYaw, float pitch, double scale,
                       @Nullable Box whole, double depth) {
    /** A drawn figure: nine parts, no whole-body volume. / 按人形绘制的身体：九个部位，没有整体体积。 */
    public BodyPose(BodyStance stance, boolean child, Vec3d position, float bodyYaw, float pitch, double scale) {
        this(stance, child, position, bodyYaw, pitch, scale, null, 1.0);
    }

    /** Full depth. / 完整厚度。 */
    public BodyPose(BodyStance stance, boolean child, Vec3d position, float bodyYaw, float pitch, double scale,
                    @Nullable Box whole) {
        this(stance, child, position, bodyYaw, pitch, scale, whole, 1.0);
    }
}
