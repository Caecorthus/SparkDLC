/*
 * Derived from StarRailExpress MaChenXuRoleData (rayTarget, safeLanding, clearPath, collisionFree) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost.art;

import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostTargets;
import dev.caecorthus.sparkdlc.util.LandingSpotChecks;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * The geometry the ghost arts share (spec 4.9): where an art is aimed, whom its ray picks, and whether a body may be
 * moved to a spot. Nothing here reads a role. Every destination must lie inside Wathe's play area when the map has
 * one ({@link LandingSpotChecks}), which StarRailExpress did not need.
 * 诡物共用的几何判断（规格 4.9）：诡物瞄准何处、射线选中谁、身体能否被移到某处。这里不读取任何职业。地图有游戏区域时，每个落点都必须在
 * Wathe 游戏区域内（{@link LandingSpotChecks}）；StarRailExpress 不需要这一条。
 */
public final class GhostArtGeometry {
    /** A ray target's box is grown by this much. / 射线目标的碰撞箱向外扩这么多。 */
    public static final double RAY_MARGIN = 0.2D;
    /** {@link #clearPath} samples per block. / {@link #clearPath} 每格的采样数。 */
    public static final int PATH_SAMPLES_PER_BLOCK = 4;
    private static final double SHRINK = 1.0E-7D;

    private GhostArtGeometry() {
    }

    /** The holder's look, flattened; null when it points straight up or down. / 持有者视线的水平方向；垂直时为 null。 */
    public static @Nullable Vec3d horizontalLook(ServerPlayerEntity holder) {
        Vec3d look = holder.getRotationVec(1.0F);
        Vec3d flat = new Vec3d(look.x, 0.0D, look.z);
        return flat.lengthSquared() < 1.0E-4D ? null : flat.normalize();
    }

    /**
     * The block ray of an aimed art: from the eyes along the look for {@code range} blocks, collision shapes, fluids
     * ignored. / 瞄准型诡物的方块射线：从眼睛沿视线 {@code range} 格，按碰撞形状，忽略流体。
     */
    public static BlockHitResult aim(ServerPlayerEntity holder, double range) {
        Vec3d from = holder.getEyePos();
        Vec3d end = from.add(holder.getRotationVec(1.0F).multiply(range));
        return holder.getServerWorld().raycast(new RaycastContext(from, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, holder));
    }

    /**
     * The nearest player a single-target art picks: an {@code artTarget} whose box, grown by {@link #RAY_MARGIN}, the
     * eye ray of {@code range} blocks crosses, and whom the holder can see. Null when there is none.
     * 单体诡物选中的最近玩家：其碰撞箱外扩 {@link #RAY_MARGIN} 后被 {@code range} 格的视线穿过、且持有者能看到的 {@code artTarget}。
     * 没有则为 null。
     */
    public static @Nullable ServerPlayerEntity rayTarget(ServerPlayerEntity holder, double range,
                                                         GameWorldComponent game, GhostArt art) {
        Vec3d from = holder.getEyePos();
        Vec3d end = from.add(holder.getRotationVec(1.0F).multiply(range));
        ServerPlayerEntity best = null;
        double bestDistance = range * range;
        for (ServerPlayerEntity target : List.copyOf(holder.getServerWorld().getPlayers())) {
            if (!SackGhostTargets.artTarget(holder, target, game, art)) {
                continue;
            }
            Box box = target.getBoundingBox().expand(RAY_MARGIN);
            double distance;
            if (box.contains(from)) {
                distance = 0.0D;
            } else {
                Optional<Vec3d> hit = box.raycast(from, end);
                if (hit.isEmpty()) {
                    continue;
                }
                distance = from.squaredDistanceTo(hit.get());
            }
            if (distance <= bestDistance && holder.canSee(target)) {
                best = target;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** {@code entity}'s box as it would stand at {@code feet}. / {@code entity} 站在 {@code feet} 时的碰撞箱。 */
    public static Box bodyAt(Entity entity, Vec3d feet) {
        return entity.getBoundingBox().offset(feet.subtract(entity.getPos()));
    }

    /**
     * Whether {@code entity}'s box at {@code feet} lies in loaded chunks, inside the world border and the play area.
     * {@code entity} 在 {@code feet} 处的碰撞箱是否位于已加载区块、世界边界与游戏区域之内。
     */
    public static boolean inBounds(ServerWorld world, Entity entity, Vec3d feet) {
        Box body = bodyAt(entity, feet);
        @Nullable Box playArea = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        return LandingSpotChecks.chunksLoaded(world, body)
                && world.getWorldBorder().contains(BlockPos.ofFloored(feet))
                && LandingSpotChecks.insideWorldAndPlayArea(body, world.getBottomY(), world.getTopY(), playArea);
    }

    /**
     * One step of a walked path: in bounds and no block in the way of the box (other entities do not stop a path).
     * 路径上的一步：在界内，且碰撞箱不与任何方块相交（其他实体不会挡住路径）。
     */
    public static boolean collisionFree(ServerWorld world, Entity entity, Vec3d feet) {
        return inBounds(world, entity, feet)
                && !world.getBlockCollisions(entity, bodyAt(entity, feet).contract(SHRINK)).iterator().hasNext();
    }

    /**
     * Whether {@code entity} may be put down at {@code feet}: in bounds, no fluid there, something to stand on (the
     * block the feet are in, or the one below, has a collision shape), and the box fits.
     * {@code entity} 能否被放到 {@code feet}：在界内、该处没有流体、脚下有东西可站（脚所在的方块或其下方的方块有碰撞形状），且碰撞箱
     * 放得下。
     */
    public static boolean safeLanding(ServerWorld world, Entity entity, Vec3d feet) {
        BlockPos pos = BlockPos.ofFloored(feet);
        if (!inBounds(world, entity, feet) || !world.getFluidState(pos).isEmpty()) {
            return false;
        }
        BlockPos below = pos.down();
        boolean ground = !world.getBlockState(below).getCollisionShape(world, below).isEmpty()
                || !world.getBlockState(pos).getCollisionShape(world, pos).isEmpty();
        return ground && world.isSpaceEmpty(entity, bodyAt(entity, feet));
    }

    /**
     * Whether the straight line from where {@code entity} stands to {@code feet} is free of blocks, sampled
     * {@link #PATH_SAMPLES_PER_BLOCK} times per block.
     * 从 {@code entity} 当前位置到 {@code feet} 的直线是否没有方块阻挡，每格采样 {@link #PATH_SAMPLES_PER_BLOCK} 次。
     */
    public static boolean clearPath(ServerWorld world, Entity entity, Vec3d feet) {
        Vec3d delta = feet.subtract(entity.getPos());
        int steps = Math.max(1, (int) Math.ceil(delta.length() * PATH_SAMPLES_PER_BLOCK));
        for (int i = 1; i <= steps; i++) {
            Vec3d offset = delta.multiply(i / (double) steps);
            Box body = entity.getBoundingBox().offset(offset);
            if (!LandingSpotChecks.chunksLoaded(world, body)
                    || world.getBlockCollisions(entity, body.contract(SHRINK)).iterator().hasNext()) {
                return false;
            }
        }
        return true;
    }

    /**
     * The farthest point of a straight walk from {@code entity}'s feet along {@code direction}, in steps of
     * {@code step} up to {@code distance}, that every step before it reached collision-free; the feet themselves when
     * the first step is blocked.
     * 从 {@code entity} 脚下沿 {@code direction} 以 {@code step} 为步长、最远 {@code distance} 的直线行走所能到达的最远点（此前每一步
     * 都无碰撞）；第一步就被挡住时为脚下原位。
     */
    public static Vec3d walk(ServerWorld world, Entity entity, Vec3d direction, double step, double distance) {
        Vec3d start = entity.getPos();
        Vec3d reached = start;
        for (double walked = step; walked <= distance + 1.0E-6D; walked += step) {
            Vec3d candidate = start.add(direction.multiply(walked));
            if (!collisionFree(world, entity, candidate)) {
                break;
            }
            reached = candidate;
        }
        return reached;
    }
}
