package dev.caecorthus.sparkdlc.health.hitbox;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * The body-part hitboxes of a player: reads a player into a {@link BodyPose} (both sides) and, on the server, tells
 * which {@link dev.caecorthus.sparkdlc.health.BodyPart} a hit landed on.
 *
 * <p>Contract of {@link #resolve}: call it AFTER a weapon's own targeting has established that {@code target} is
 * hit, with the ray of that hit. It never says "missed" and changes nothing: no health is touched, no kill is
 * prevented, and whether {@link dev.caecorthus.sparkdlc.health.HealthModeComponent} is on is the caller's question.
 * It names no weapon and no role; a weapon calls it.</p>
 *
 * 玩家的部位命中箱：把玩家读取为 {@link BodyPose}（两端通用），并在服务端给出命中落在哪个
 * {@link dev.caecorthus.sparkdlc.health.BodyPart}。
 *
 * <p>{@link #resolve} 的契约：在武器自身的瞄准逻辑已确认命中 {@code target} 之后调用，并传入该次命中的射线。它从不回答
 * “未命中”，也不改变任何状态：不动血量，不阻止击杀；{@link dev.caecorthus.sparkdlc.health.HealthModeComponent} 是否开启由
 * 调用方自行判断。它不涉及任何武器或职业；由武器来调用它。</p>
 */
public final class BodyHitboxes {
    /** Registered whole-body rules by id, in registration order. / 按 id 登记的整体体积规则，保持登记顺序。 */
    private static final Map<Identifier, Predicate<PlayerEntity>> WHOLE_BODIES = new LinkedHashMap<>();
    /** Registered depth factors by id. / 按 id 登记的压扁系数。 */
    private static final Map<Identifier, ToDoubleFunction<PlayerEntity>> DEPTH_SCALES = new LinkedHashMap<>();

    private BodyHitboxes() {
    }

    /**
     * Both sides, at start-up: a feature whose state draws something else in a player's place, filling the player's
     * own (resized) vanilla box (the Tomato Head's tomato form, 2026-12-09), registers when that holds. Such a player
     * is hit through ONE volume, its vanilla box, counted as {@link BodyHitboxRules#WHOLE_BODY_PART}, instead of the
     * nine part boxes of a figure nobody sees: a figure merely scaled into a 0.25 box would leave a target a tenth of
     * a block wide. {@code whole} answers false for a player it does not concern and reads synced state only, since
     * the server and every client build the same pose; the answer is part of {@link #poseOf}, and with it reaches
     * every pick, the pose history, blasts and the debug boxes. One cheap call per rule and pose for everyone else.
     * This class names no feature: the feature registers.
     * 两端，启动时调用：某功能的状态会在玩家的位置绘制别的东西、并填满玩家自己（已改变尺寸）的原版碰撞箱时（特码头的西红柿形态，
     * 2026-12-09），在此登记该状态何时成立。这样的玩家只通过一个体积被命中，即其原版碰撞箱，记为
     * {@link BodyHitboxRules#WHOLE_BODY_PART}，而不是没有人看得见的人形的九个部位箱：仅把人形缩进 0.25 的碰撞箱只会留下十分之一格
     * 宽的目标。{@code whole} 对与己无关的玩家返回 false，且只读取同步状态，因为服务端与所有客户端构建的是同一姿态；其结果是
     * {@link #poseOf} 的一部分，并由此作用于每次选取、姿态历史、爆炸与调试箱。对其他所有人而言，每条规则每次构建姿态只多一次廉价
     * 调用。本类不提及任何功能：由功能自行登记。
     */
    public static synchronized void registerWholeBody(Identifier id, Predicate<PlayerEntity> whole) {
        if (WHOLE_BODIES.putIfAbsent(id, whole) != null) {
            throw new IllegalStateException("Whole-body rule " + id + " is registered twice");
        }
    }

    /**
     * Both sides, at start-up: a feature whose state draws a player's model squashed front to back registers the
     * factor here (the camouflaged Stowaway, owner 2026-12-12: "受击判定也减少一半"; its renderer scales the model's
     * local z by the same factor). {@code depth} answers 1 for a player it does not concern and reads synced state
     * only, as {@link #registerWholeBody}; the product of every answer becomes {@link BodyPose#depth}, so the part
     * boxes shrink along the body's front axis exactly as drawn, in every pick, the recorded pose history, blasts and
     * the debug boxes. Width and height are untouched: the drawn arms keep their reach. This class names no feature.
     * 两端，启动时调用：某功能的状态会把玩家模型前后压扁绘制时，在此登记压扁系数（已变色的偷渡客，所有者 2026-12-12：
     * “受击判定也减少一半”；其渲染器按同一系数缩放模型本地 z 轴）。{@code depth} 对与己无关的玩家返回 1，且只读取同步状态，
     * 与 {@link #registerWholeBody} 相同；所有回答的乘积即 {@link BodyPose#depth}，因此部位箱体沿身体正面轴按绘制效果缩小，
     * 作用于每次选取、记录的姿态历史、爆炸与调试箱。宽度与高度不变：绘制出的手臂仍伸到原处。本类不提及任何功能。
     */
    public static synchronized void registerDepthScale(Identifier id, ToDoubleFunction<PlayerEntity> depth) {
        if (DEPTH_SCALES.putIfAbsent(id, depth) != null) {
            throw new IllegalStateException("Depth scale " + id + " is registered twice");
        }
    }

    /** The product of every registered depth factor for {@code player}. / {@code player} 所有已登记压扁系数的乘积。 */
    private static double depthScale(PlayerEntity player) {
        double depth = 1.0;
        for (ToDoubleFunction<PlayerEntity> rule : DEPTH_SCALES.values()) {
            depth *= rule.applyAsDouble(player);
        }
        return Double.isFinite(depth) && depth > 0.0 ? depth : 1.0;
    }

    /**
     * The one volume of {@code player} relative to its position when a registered rule holds, else null: the box of
     * its current dimensions, computed fresh so a cached size that lags the state cannot matter.
     * 已登记的规则成立时 {@code player} 相对于其位置的唯一体积，否则为 null：按其当前尺寸得到的箱体，每次重新计算，因此滞后于状态的
     * 缓存尺寸不会造成影响。
     */
    private static @Nullable Box wholeBody(PlayerEntity player) {
        for (Predicate<PlayerEntity> rule : WHOLE_BODIES.values()) {
            if (rule.test(player)) {
                return player.getDimensions(player.getPose()).getBoxAt(Vec3d.ZERO);
            }
        }
        return null;
    }

    /**
     * Server only. The part of {@code target} struck by the ray {@code start → end} (world space; a point attack
     * passes the same point twice and gets the nearest part). The ray is tested against the target's current pose and
     * the poses inside the rewind window of {@code shooter}, the window its hitscan targeting uses; without a shooter
     * (a projectile, a trap) only the ping-independent view delay is rewound. A part the ray really enters beats a
     * near miss, then the earliest entry wins.
     * 仅服务端。射线 {@code start → end}（世界坐标；点状攻击可把同一点传两次，得到最近的部位）击中 {@code target} 的部位。
     * 射线会与目标的当前姿态以及 {@code shooter} 回溯窗口内的姿态逐一检测，该窗口即其即时射线瞄准所用的窗口；没有射手
     * （投射物、陷阱）时只回溯与延迟无关的视图滞后。真正进入的部位优先于擦边，其次取最早进入者。
     */
    public static BodyPartHit resolve(@Nullable ServerPlayerEntity shooter, PlayerEntity target, Vec3d start,
                                      Vec3d end) {
        BodyHitboxRules.Hit best = null;
        for (BodyPose pose : BodyPoseHistory.recentPoses(shooter, target)) {
            BodyHitboxRules.Hit hit = BodyHitboxRules.resolve(pose, start, end);
            if (best == null || hit.beats(best)) {
                best = hit;
            }
        }
        // recentPoses always starts with the current pose. / recentPoses 总以当前姿态开头。
        return new BodyPartHit(best.part(), best.point(), best.direct());
    }

    /**
     * Server only. {@link #resolve} for something that flies its path one piece per tick and tests each piece by
     * itself (a bullet that is its own entity): the part the piece {@code start → end} enters from outside, in the
     * same poses, or null when it enters none. Null too when the piece begins inside the body in any of those poses:
     * it continues a path whose earlier piece has already been tested against this body, and counting it would let
     * one piercing projectile hit the same player on two ticks.
     * 仅服务端。供“每刻飞行一段路径并逐段自行检测”之物（自身即实体的子弹）使用的 {@link #resolve}：在同样的姿态中，
     * {@code start → end} 这一段从外部进入的部位；没有进入任何部位时为 null。这一段的起点在其中任一姿态下位于身体内部时同样为
     * null：它延续的路径的前一段已经对这具身体检测过，若计入会让一发穿透的投射物在两个刻里命中同一名玩家。
     */
    public static @Nullable BodyPartHit enter(@Nullable ServerPlayerEntity shooter, PlayerEntity target, Vec3d start,
                                              Vec3d end) {
        BodyHitboxRules.Hit best = null;
        for (BodyPose pose : BodyPoseHistory.recentPoses(shooter, target)) {
            BodyHitboxRules.Frame frame = BodyHitboxRules.frame(pose);
            List<BodyHitboxRules.PartBox> boxes = BodyHitboxRules.boxes(pose);
            if (BodyHitboxRules.contains(frame, boxes, start, 0.0)) {
                return null;
            }
            BodyHitboxRules.Hit hit = BodyHitboxRules.resolve(frame, boxes, start, end);
            if (hit.direct() && (best == null || hit.beats(best))) {
                best = hit;
            }
        }
        return best == null ? null : new BodyPartHit(best.part(), best.point(), true);
    }

    /**
     * Server only. The pose of {@code target} right now, with the body yaw the server tracks and nothing rewound:
     * what an effect with no aiming client behind it (a blast) meets. {@link BodyHitboxRules#frame},
     * {@link BodyHitboxRules#boxes(BodyPose)} and {@link BodyHitboxRules#strike} turn it into the nine boxes and
     * answer whether a ray strikes one.
     * 仅服务端。{@code target} 此刻的姿态，采用服务端推算的身体偏航角，不做任何回溯：背后没有瞄准客户端的效果（爆炸）所面对的
     * 正是它。{@link BodyHitboxRules#frame}、{@link BodyHitboxRules#boxes(BodyPose)} 与 {@link BodyHitboxRules#strike}
     * 把它转换为九个箱体，并回答射线是否击中其中之一。
     */
    public static BodyPose currentPose(PlayerEntity target) {
        return BodyPoseHistory.currentPose(target);
    }

    /**
     * Both sides: the pose of {@code player} at its current position with the given body yaw. The server passes the
     * yaw it tracks ({@link BodyPoseHistory}); a client passes the yaw it draws.
     * 两端通用：{@code player} 在当前位置、采用给定身体偏航角时的姿态。服务端传入其推算的偏航角
     * （{@link BodyPoseHistory}）；客户端传入其绘制所用的偏航角。
     */
    public static BodyPose poseOf(PlayerEntity player, float bodyYaw) {
        return poseOf(player, player.getPos(), bodyYaw, player.getPitch());
    }

    /**
     * Both sides: the pose of {@code player} as if it stood at {@code position} with that body yaw and pitch, for a
     * caller that interpolates them itself (a renderer). Stance, proportions, scale, a whole-body volume
     * ({@link #registerWholeBody}) and the depth ({@link #registerDepthScale}) are read from the player.
     * 两端通用：假设 {@code player} 位于 {@code position}、采用该身体偏航角与俯仰角时的姿态，供自行插值的调用方（渲染器）
     * 使用。姿势、比例、缩放、整体体积（{@link #registerWholeBody}）与厚度（{@link #registerDepthScale}）读自玩家。
     */
    public static BodyPose poseOf(PlayerEntity player, Vec3d position, float bodyYaw, float pitch) {
        BodyStance stance = stanceOf(player);
        float yaw = bodyYaw;
        float bodyPitch = 0.0F;
        switch (stance) {
            case SUPINE -> {
                Direction bed = player.getSleepingDirection();
                if (bed != null) {
                    yaw = bed.asRotation();
                }
            }
            // On land a crawling body lies level; in water it follows the look. / 陆地上爬行的身体保持水平；水中则跟随视线。
            case PRONE -> bodyPitch = player.isTouchingWater() ? pitch : 0.0F;
            case GLIDING -> bodyPitch = pitch;
            default -> {
            }
        }
        return new BodyPose(stance, SparkTraitsApi.hasChildishBody(player), position, yaw, bodyPitch,
                player.getScale(), wholeBody(player), depthScale(player));
    }

    /**
     * How the body of {@code player} is drawn right now. A pig is a pig in every pose. A rider sits only on a seat:
     * a living carrier holds its passenger upright.
     * {@code player} 的身体此刻的绘制方式。猪在任何姿态下都是猪。只有坐在座位上的乘客才是坐姿：被生物携带的乘客保持直立。
     */
    static BodyStance stanceOf(PlayerEntity player) {
        if (SparkTraitsApi.hasPigBody(player)) {
            return BodyStance.ALL_FOURS;
        }
        EntityPose pose = player.getPose();
        if (pose == EntityPose.SLEEPING) {
            return BodyStance.SUPINE;
        }
        if (pose == EntityPose.SWIMMING) {
            return BodyStance.PRONE;
        }
        if (pose == EntityPose.FALL_FLYING || pose == EntityPose.SPIN_ATTACK) {
            return BodyStance.GLIDING;
        }
        if (player.hasVehicle() && !(player.getVehicle() instanceof LivingEntity)) {
            return BodyStance.SEATED;
        }
        return pose == EntityPose.CROUCHING ? BodyStance.CROUCHING : BodyStance.STANDING;
    }
}
