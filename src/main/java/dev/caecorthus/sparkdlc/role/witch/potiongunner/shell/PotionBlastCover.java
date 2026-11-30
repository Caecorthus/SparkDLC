package dev.caecorthus.sparkdlc.role.witch.potiongunner.shell;

import dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastService;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionShellType;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * What stands between one shell blast and a target in its cube: the grenades' hardness rays in cube form (owner
 * 2026-11-30, first for TR, "炸的范围…奇小无比", then "剩下三种弹也改成手雷一样的射线"). The reach is half the cube
 * edge, a target has used up its {@link PotionBlastRings#cubeDistance}, and it is caught when the straight ray to one
 * of its sight points adds, inside the blocks it crosses, at most the reach left
 * ({@code GrenadeBlastService.targetCover}). In open air that is the plain cube; furniture and other soft blocks only
 * shorten the reach; unbreakable blocks (the train's walls, doors and windows) and blocks of hardness 5 or more still
 * stop it. Until then every shell needed a clear COLLIDER segment to one sight point, so any block with a collision
 * box protected whoever stood behind it. The walk has no shape context, so player-only door passing never opens a
 * door to a blast.
 * 一次炮弹爆炸与其立方体内目标之间的遮挡：以立方体形式沿用手雷的硬度射线（所有者 2026-11-30，先是 TR 弹“炸的范围…奇小
 * 无比”，随后“剩下三种弹也改成手雷一样的射线”）。射程为立方体边长的一半，目标已用去其
 * {@link PotionBlastRings#cubeDistance}，爆心到其任一视线采样点的直线射线在途经方块内的额外消耗不超过剩余射程时被波及
 * （{@code GrenadeBlastService.targetCover}）。空旷处即普通立方体；家具等软方块只缩短射程；不可破坏的方块（列车的墙、门、
 * 窗）与硬度 ≥ 5 的方块照样挡住。此前所有炮弹都要求到任一采样点有一条无遮挡的 COLLIDER 线段，任何带碰撞箱的方块都能护住
 * 其后的人。遍历不带形状上下文，因此仅玩家可用的穿门能力不会为爆炸打开门。
 */
public final class PotionBlastCover {
    private final Vec3d center;
    private final int size;
    private final GrenadeBlastService.TargetCover rays;

    private PotionBlastCover(ServerWorld world, Vec3d center, PotionShellType type) {
        this.center = center;
        this.size = type.size();
        this.rays = GrenadeBlastService.targetCover(world, center, PotionBlastRings.half(size), null);
    }

    /** The cover of one blast of {@code type} centred on {@code center}. / 以 {@code center} 为爆心的一次 {@code type} 爆炸的遮挡。 */
    public static PotionBlastCover of(ServerWorld world, Vec3d center, PotionShellType type) {
        return new PotionBlastCover(world, center, type);
    }

    /**
     * The player rule, measured at {@code target}: its box overlaps the cube and the blast reaches its feet, body
     * centre or eye ({@link PotionBlastGeometry#sightPoints}). Raven Form crows and Magician puppets are measured the
     * same way.
     * 在 {@code target} 处量取的玩家规则：其碰撞箱与立方体重叠，且爆炸能到达其脚部、身体中心或眼睛。化鸦乌鸦与魔术师皮套
     * 以同样方式量取。
     */
    public boolean catches(Entity target) {
        Box box = target.getBoundingBox();
        return PotionBlastResolver.inCube(size, box, center)
                && reaches(PotionBlastRings.cubeDistance(box.minX - center.x, box.maxX - center.x,
                        box.minZ - center.z, box.maxZ - center.z, box.minY - center.y, box.maxY - center.y),
                PotionBlastGeometry.sightPoints(target.getPos(), box, target.getEyeY()));
    }

    /**
     * Whether the blast gets to one of {@code samples} of a target that is {@code cubeDistance} from the centre and
     * already known to be inside the cube. A target with its own measure of the cube (a Partygoer) asks this directly.
     * 对于离爆心 {@code cubeDistance}、且已确认位于立方体内的目标，爆炸能否到达其 {@code samples} 之一。对立方体有自己量法的
     * 目标（派对客）直接调用本方法。
     */
    public boolean reaches(double cubeDistance, List<Vec3d> samples) {
        return rays.reaches(cubeDistance, samples);
    }
}
