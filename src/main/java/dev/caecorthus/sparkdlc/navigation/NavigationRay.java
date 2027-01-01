package dev.caecorthus.sparkdlc.navigation;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.HeightLimitView;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/**
 * Vanilla traversal and outline shapes may read a third chunk between loaded endpoints or consult a neighbour.
 * One view per ray: a missing read invalidates even a miss or a hit on the fixture itself.
 * 原版射线可能穿过两端以外的区块，轮廓也可能读取邻格。每条射线独用一个视图；缺失任何读取时，未命中或命中设施自身也不算畅通。
 */
final class NavigationRay implements BlockView {
    enum Result { CLEAR, BLOCKED, MISSING }

    /**
     * Interaction reach left after conservative slack, eye to target centre (vanilla block reach is 4.5).
     * 保留保守余量后的交互距离，眼睛到目标中心（原版方块触及距离为 4.5）。
     */
    private static final double REACH = 4.0;
    private final HeightLimitView limits;
    private final Function<BlockPos, WorldChunk> loadedChunk;
    private boolean missing;

    NavigationRay(HeightLimitView limits, Function<BlockPos, WorldChunk> loadedChunk) {
        this.limits = limits;
        this.loadedChunk = loadedChunk;
    }

    // NaN passes a rejection-only distance check and can leave vanilla ray traversal advancing along Z forever.
    // NaN 会绕过仅排除超距的判断，可能导致原版射线沿 Z 轴无限步进。
    static boolean inReach(Vec3d eye, Vec3d target) {
        double squared = eye.squaredDistanceTo(target);
        return Double.isFinite(squared) && squared <= REACH * REACH;
    }

    Result cast(ServerPlayerEntity player, Vec3d eye, BlockPos point, List<BlockPos> footprint) {
        Vec3d target = Vec3d.ofCenter(point);
        if (!inReach(eye, target)) {
            return Result.BLOCKED;
        }
        BlockHitResult hit = raycast(new RaycastContext(eye, target,
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, ShapeContext.of(player)));
        if (missing) {
            return Result.MISSING;
        }
        return hit.getType() == HitResult.Type.MISS
                || hit.getType() == HitResult.Type.BLOCK && footprint.contains(hit.getBlockPos())
                ? Result.CLEAR : Result.BLOCKED;
    }

    private @Nullable WorldChunk chunk(BlockPos pos) {
        if (isOutOfHeightLimit(pos)) {
            return null;
        }
        WorldChunk chunk = loadedChunk.apply(pos);
        if (chunk == null) {
            missing = true;
        }
        return chunk;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        WorldChunk chunk = chunk(pos);
        return chunk == null ? Blocks.VOID_AIR.getDefaultState() : chunk.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        WorldChunk chunk = chunk(pos);
        return chunk == null ? Fluids.EMPTY.getDefaultState() : chunk.getFluidState(pos);
    }

    @Override
    public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        WorldChunk chunk = chunk(pos);
        return chunk == null ? null : chunk.getBlockEntity(pos, WorldChunk.CreationType.IMMEDIATE);
    }

    @Override
    public int getHeight() {
        return limits.getHeight();
    }

    @Override
    public int getBottomY() {
        return limits.getBottomY();
    }
}
