package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/** Escape interrupts work; wandering fills only the gaps between jobs. / 逃跑打断任务，只在任务空档闲逛。 */
final class NewYearPigBrain {
    private static final int TASK_CHECK_TICKS = 10;
    private static final int IDLE_TICKS = 2 * 20;
    private static final int ESCAPE_LEG_TICKS = 20;
    private static final int DIRECTIONS = 16;
    private final NewYearPigPath path = new NewYearPigPath();
    private final NewYearPigGifts gifts;
    private NewYearPigTasks tasks;
    private @Nullable BlockPos task;
    private @Nullable BlockPos destination;
    private @Nullable Vec3d threat;
    private int fleeTicks;
    private int nextTaskCheck;
    private int nextWalk;

    NewYearPigBrain(NewYearPigPlayer pig) {
        gifts = new NewYearPigGifts(pig);
    }

    void prepare(NewYearPigPlayer pig) {
        tasks = new NewYearPigTasks(pig);
    }

    void flee(NewYearPigPlayer pig, @Nullable Entity attacker) {
        threat = attacker == null ? pig.getPos() : attacker.getPos();
        fleeTicks = NewYearPigRules.FLEE_TICKS;
        destination = null;
        task = null;
        nextWalk = 0;
        nextTaskCheck = 0;
        pig.stopUsingItem();
        path.stop(pig);
    }

    void tick(NewYearPigPlayer pig) {
        gifts.tick(pig);
        if (fleeTicks > 0) {
            walk(pig, true);
            if (--fleeTicks == 0) {
                path.stop(pig);
                destination = null;
                threat = null;
                nextWalk = IDLE_TICKS;
            }
            return;
        }
        if (--nextTaskCheck <= 0) {
            nextTaskCheck = TASK_CHECK_TICKS;
            task = tasks.nearest(pig);
        }
        if (task == null) {
            walk(pig, false);
        } else {
            destination = null;
            if (tasks.work(pig, task)) {
                path.stop(pig);
            } else if (!path.move(pig, task, false)) {
                tasks.unreachable(task);
                task = null;
                nextTaskCheck = 1;
                path.stop(pig);
            }
        }
    }

    private void walk(NewYearPigPlayer pig, boolean fleeing) {
        if (--nextWalk <= 0) {
            nextWalk = fleeing ? ESCAPE_LEG_TICKS : IDLE_TICKS + pig.getRandom().nextInt(3 * 20);
            destination = fleeing || pig.getRandom().nextBoolean() ? chooseDestination(pig) : null;
        }
        if (destination == null || pig.squaredDistanceTo(destination.toBottomCenterPos()) < 0.6D) {
            path.stop(pig);
            destination = null;
            if (fleeing) {
                nextWalk = Math.min(nextWalk, 4);
            }
        } else if (!path.move(pig, destination, fleeing)) {
            path.stop(pig);
            destination = null;
            nextWalk = fleeing ? 3 : IDLE_TICKS;
        }
    }

    /** Probe a ring rather than running a path search for every exit. / 先在周围一圈探落脚点，避免对每个出口都寻路。 */
    private @Nullable BlockPos chooseDestination(NewYearPigPlayer pig) {
        ServerWorld world = pig.getServerWorld();
        Box area = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        BlockPos best = null;
        double bestScore = -1.0D;
        double start = pig.getRandom().nextDouble() * Math.TAU;
        for (int i = 0; i < DIRECTIONS; i++) {
            double angle = start + i * Math.TAU / DIRECTIONS;
            int radius = 3 + pig.getRandom().nextInt(threat == null ? 4 : 7);
            BlockPos point = BlockPos.ofFloored(pig.getX() + radius * Math.cos(angle), pig.getY(),
                    pig.getZ() + radius * Math.sin(angle));
            if (!area.contains(point.toCenterPos()) || !world.isChunkLoaded(point)
                    || world.getBlockState(point.down()).getCollisionShape(world, point.down()).isEmpty()
                    || !world.isSpaceEmpty(pig, pig.getDimensions(pig.getPose()).getBoxAt(point.toBottomCenterPos()))) {
                continue;
            }
            if (threat == null) {
                return point;
            }
            double score = point.toBottomCenterPos().squaredDistanceTo(threat);
            if (score > bestScore) {
                bestScore = score;
                best = point;
            }
        }
        return best;
    }
}
