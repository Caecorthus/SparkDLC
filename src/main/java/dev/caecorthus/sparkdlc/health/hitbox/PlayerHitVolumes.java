package dev.caecorthus.sparkdlc.health.hitbox;

import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * What a player is hit through, in one place. With health mode on ({@link HealthModeComponent}) it is the nine
 * body-part boxes ({@link BodyHitboxRules}), not the vanilla collision box (owner 2026-12-03: "在 healthMode 下就不要使用
 * 原版 Hitbox 了，不然会导致打不到的问题" — an arm outside the 0.6-wide box, a sneaking, crawling or sleeping body did not
 * take the shots it visibly took); with it off it is the vanilla box, so every method here answers exactly what the
 * vanilla box answered before. The collision box itself never changes: movement, collisions and areas keep it.
 * A player a feature draws as something else ({@link BodyHitboxes#registerWholeBody}, the tomato form) has one volume
 * with health mode on as well: its vanilla box, counted as the chest.
 *
 * <p>Both sides. On the server the pose is the one {@link BodyPoseHistory} tracks (the body yaw the clients draw); on a
 * client it is the body yaw that client draws. Everything that picks a player by a ray asks here: vanilla's own ray
 * picks ({@code ProjectileUtil}, which carries Wathe's guns and knife, the crosshair, melee and projectiles), the
 * mod's lag-compensated hitscan ({@code util.hitscan.PlayerHitboxHistory}) and the weapons and skills that test a
 * player's box themselves.</p>
 *
 * 玩家被命中所依据的体积，集中于一处。健康模式（{@link HealthModeComponent}）开启时，它是九个身体部位箱体
 * （{@link BodyHitboxRules}），而非原版碰撞箱（所有者 2026-12-03：“在 healthMode 下就不要使用原版 Hitbox 了，不然会导致打不到
 * 的问题”——伸出 0.6 宽碰撞箱的手臂、潜行、爬行或睡觉的身体，明明看着被打中却没有受击）；关闭时它就是原版碰撞箱，因此这里的
 * 每个方法都与此前原版碰撞箱的回答完全一致。碰撞箱本身从不改变：移动、碰撞与区域判定仍使用它。被某功能绘制成别的东西的玩家
 * （{@link BodyHitboxes#registerWholeBody}，西红柿形态）在健康模式开启时同样只有一个体积：其原版碰撞箱，记为胸部。
 *
 * <p>两端通用。服务端的姿态取 {@link BodyPoseHistory} 推算的姿态（客户端所绘制的身体偏航角）；客户端取它自己绘制的身体
 * 偏航角。凡是用射线选取玩家之处都询问这里：原版自身的射线选取（{@code ProjectileUtil}，承载 Wathe 的枪与刀、准星、近战与
 * 投射物）、本模组的延迟补偿即时射线（{@code util.hitscan.PlayerHitboxHistory}），以及自行检测玩家箱体的武器与技能。</p>
 */
public final class PlayerHitVolumes {
    private PlayerHitVolumes() {
    }

    /**
     * Both sides: whether players in {@code world} are hit through their part boxes (health mode on).
     * 两端通用：{@code world} 中的玩家是否按部位箱体被命中（健康模式开启）。
     */
    public static boolean usesBodyParts(World world) {
        return HealthModeComponent.isEnabled(world);
    }

    /**
     * Both sides: the hit volumes of {@code target} right now, as axis-aligned boxes: its vanilla box, or with health
     * mode on the box around each of its nine parts ({@link BodyHitboxRules#worldBoxes}, a little larger than a part
     * turned at an angle). For a caller that works on boxes; {@link #raycast} and {@link #contains} are exact.
     * 两端通用：{@code target} 此刻的命中体积，以轴对齐箱体表示：其原版碰撞箱；健康模式开启时为其九个部位各自的外接箱体
     * （{@link BodyHitboxRules#worldBoxes}，部位斜转时略大于部位本身）。供以箱体工作的调用方使用；{@link #raycast} 与
     * {@link #contains} 是精确的。
     */
    public static List<Box> current(PlayerEntity target) {
        if (!usesBodyParts(target.getWorld())) {
            return List.of(target.getBoundingBox());
        }
        return partBoxes(pose(target));
    }

    /**
     * Both sides: the smallest axis-aligned box holding every volume of {@link #current}: the vanilla box, or with
     * health mode on the box around the whole drawn body (for reach checks and a broad first pass).
     * 两端通用：容纳 {@link #current} 全部体积的最小轴对齐箱体：原版碰撞箱；健康模式开启时为包住整个绘制身体的箱体
     * （用于距离检查与粗筛）。
     */
    public static Box envelope(PlayerEntity target) {
        if (!usesBodyParts(target.getWorld())) {
            return target.getBoundingBox();
        }
        Box envelope = null;
        for (Box box : partBoxes(pose(target))) {
            envelope = envelope == null ? box : envelope.union(box);
        }
        return envelope;
    }

    /**
     * Both sides: where the ray {@code start → end} enters {@code target}, its volumes grown by {@code margin}, or
     * empty; as vanilla {@link Box#raycast} on {@code target.getBoundingBox().expand(margin)}, which it is with health
     * mode off. With it on the part boxes are tested exactly, turned and lying with the body.
     * 两端通用：射线 {@code start → end} 进入 {@code target}（其体积扩大 {@code margin}）的位置，没有则为空；与原版对
     * {@code target.getBoundingBox().expand(margin)} 调用 {@link Box#raycast} 一致，健康模式关闭时正是如此。开启时对部位
     * 箱体做精确检测，随身体转动与躺倒。
     */
    public static Optional<Vec3d> raycast(PlayerEntity target, Vec3d start, Vec3d end, double margin) {
        if (!usesBodyParts(target.getWorld())) {
            return target.getBoundingBox().expand(margin).raycast(start, end);
        }
        BodyPose pose = pose(target);
        return BodyHitboxRules.raycast(BodyHitboxRules.frame(pose), BodyHitboxRules.boxes(pose), start, end, margin);
    }

    /**
     * Both sides: whether {@code point} lies inside {@code target}'s volumes grown by {@code margin}; vanilla
     * {@link Box#contains} on the grown box with health mode off, the part boxes exactly with it on.
     * 两端通用：{@code point} 是否位于 {@code target} 扩大 {@code margin} 后的体积内；健康模式关闭时即原版对扩大后箱体的
     * {@link Box#contains}，开启时对部位箱体做精确检测。
     */
    public static boolean contains(PlayerEntity target, Vec3d point, double margin) {
        if (!usesBodyParts(target.getWorld())) {
            return target.getBoundingBox().expand(margin).contains(point);
        }
        BodyPose pose = pose(target);
        return BodyHitboxRules.contains(BodyHitboxRules.frame(pose), BodyHitboxRules.boxes(pose), point, margin);
    }

    /**
     * Both sides: the squared distance from {@code start} to where {@code start → end} enters {@code target}'s volumes
     * grown by {@code margin}, 0 when {@code start} is inside them, -1 on a miss; with health mode off exactly
     * {@code box.contains(start) ? 0 : box.raycast(start, end)} on {@code getBoundingBox().expand(margin)}.
     * 两端通用：{@code start} 到 {@code start → end} 进入 {@code target} 按 {@code margin} 扩大的体积处的平方距离；
     * {@code start} 位于其内部时为 0，未命中为 -1；健康模式关闭时即对 {@code getBoundingBox().expand(margin)} 做
     * {@code box.contains(start) ? 0 : box.raycast(start, end)}。
     */
    public static double entrySquared(PlayerEntity target, Vec3d start, Vec3d end, double margin) {
        if (contains(target, start, margin)) {
            return 0.0;
        }
        return raycast(target, start, end, margin).map(start::squaredDistanceTo).orElse(-1.0);
    }

    /**
     * Both sides: the squared distance from {@code point} to the nearest of {@code target}'s volumes
     * ({@link #current}) grown by {@code margin}, 0 inside one; with health mode off the distance to
     * {@code getBoundingBox().expand(margin)}. For a pick that may accept a near miss and then measures how far it was.
     * 两端通用：{@code point} 到 {@code target} 按 {@code margin} 扩大的最近体积（{@link #current}）的平方距离，在其内部为 0；
     * 健康模式关闭时为到 {@code getBoundingBox().expand(margin)} 的距离。供可能接受擦边、随后需量出距离的选取使用。
     */
    public static double squaredDistanceTo(PlayerEntity target, Vec3d point, double margin) {
        double grow = Math.max(0.0, margin);
        double nearest = Double.POSITIVE_INFINITY;
        for (Box volume : current(target)) {
            Box grown = volume.expand(grow);
            double dx = Math.max(Math.max(grown.minX - point.x, 0.0), point.x - grown.maxX);
            double dy = Math.max(Math.max(grown.minY - point.y, 0.0), point.y - grown.maxY);
            double dz = Math.max(Math.max(grown.minZ - point.z, 0.0), point.z - grown.maxZ);
            nearest = Math.min(nearest, dx * dx + dy * dy + dz * dz);
        }
        return nearest;
    }

    /**
     * Both sides: whether {@code box} meets {@code target}'s volumes ({@link #current}): vanilla
     * {@link Box#intersects} on its box with health mode off; with it on, on the box around each part, for something
     * that hits by touching a player (a thrown or flying thing's own box) rather than by a ray.
     * 两端通用：{@code box} 是否与 {@code target} 的体积（{@link #current}）相交：健康模式关闭时即原版对其碰撞箱的
     * {@link Box#intersects}；开启时对每个部位的外接箱体检测，供以接触而非射线命中玩家之物（投掷或飞行物自身的箱体）使用。
     */
    public static boolean intersects(PlayerEntity target, Box box) {
        if (!usesBodyParts(target.getWorld())) {
            return target.getBoundingBox().intersects(box);
        }
        for (Box part : partBoxes(pose(target))) {
            if (part.intersects(box)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Server only: the part volumes ({@link #current} with health mode on) of the pose {@link BodyPoseHistory} kept for
     * {@code target} at the end of server tick {@code tick}, or null when it kept none. For the lag-compensated
     * history, which pairs its own samples with these by tick.
     * 仅服务端：{@link BodyPoseHistory} 在服务端刻 {@code tick} 结束时为 {@code target} 记录的姿态所对应的部位体积（即健康模式
     * 开启时的 {@link #current}）；没有记录时为 null。供延迟补偿历史使用，它按刻把自己的样本与这些配对。
     */
    public static @Nullable List<Box> recordedParts(PlayerEntity target, int tick) {
        BodyPose pose = BodyPoseHistory.poseAt(target, tick);
        return pose == null ? null : partBoxes(pose);
    }

    /**
     * The pose {@code target} is hit in right now: on the server the tracked one ({@link BodyHitboxes#currentPose}),
     * on a client the body yaw it draws. / {@code target} 此刻被命中所依据的姿态：服务端取推算的姿态
     * （{@link BodyHitboxes#currentPose}），客户端取它绘制的身体偏航角。
     */
    static BodyPose pose(PlayerEntity target) {
        return target.getWorld().isClient()
                ? BodyHitboxes.poseOf(target, target.bodyYaw)
                : BodyHitboxes.currentPose(target);
    }

    private static List<Box> partBoxes(BodyPose pose) {
        return BodyHitboxRules.worldBoxes(BodyHitboxRules.frame(pose), BodyHitboxRules.boxes(pose));
    }
}
