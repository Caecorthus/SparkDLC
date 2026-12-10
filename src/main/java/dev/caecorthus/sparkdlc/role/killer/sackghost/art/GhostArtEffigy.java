/*
 * Derived from StarRailExpress SackGhostEffigyEntity (tick) and MaChenXuRoleData (onEffigyHit) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost.art;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalRules;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.NavBlocks;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.TrainNavGrid;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.TrainPathfinder;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.WorldNavBlocks;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostClock;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffect;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffects;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffigyEntity;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostTargets;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictims;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The brain of one effigy of the Effigy art (替身草人, spec 4.4), ticked by its entity on the server: for 30 s it goes
 * for the nearest player the art may affect within 15 blocks of itself, and pounces at 1.5 blocks with line of sight
 * (35 SAN, a 2 s root, then it is gone, also when the victim was warded). One effigy per owner. The owner is whoever
 * cast the art, of any role: the brain asks only that the owner is still a living participant of the ACTIVE round in
 * this world. It stands still while the owner's clock is paused, and does not tick at all during a time stop (the
 * server tick freeze stops every entity).
 * 替身草人诡物（规格 4.4）单个草人的大脑，由其实体在服务端驱动：30 秒内追向自身 15 格内诡物可作用的最近玩家，在 1.5 格内且有视线时
 * 扑击（35 SAN、定身 2 秒，随后消失，受害者被法器护住时也消失）。每名主人只有一个草人。主人是施放诡物的人，不论职业：大脑只要求主人
 * 仍是本世界 ACTIVE 对局中存活的参与者。主人的时钟暂停时它原地不动，时停期间则完全不运行（服务端刻冻结会停住所有实体）。
 *
 * <p>It walks the Partygoer's navigation ({@link TrainNavGrid}, {@link TrainPathfinder}) on a grid of its own whose
 * doors are what they are in the world: an open door is a way through, a closed one a wall. It never opens a door.
 * The route is replanned every 10 ticks, from the blocks as they are then.
 * 它使用派对客的导航（{@link TrainNavGrid}、{@link TrainPathfinder}），但走在自己的网格上，门按世界中的实际状态处理：开着的门可以
 * 通过，关着的门就是墙。它从不开门。路线每 10 刻按当时的方块重新规划。</p>
 */
public final class GhostArtEffigy {
    /** Enough for a target at most 15 blocks away; a Partygoer's hunt searches the whole train. / 够 15 格内的目标用。 */
    private static final int SEARCH_BUDGET = 6_000;
    /** After a search that did not reach the target (a closed door in the way). / 没能到达目标的搜索之后（被关着的门挡住）。 */
    private static final int REPLAN_FAILED_TICKS = 20;
    private static final double STRAIGHT_RANGE = 2.5D;
    private static final double STRAIGHT_VERTICAL = 1.25D;
    private static final float TURN_DEGREES_PER_TICK = 30.0F;
    /** Without a play area the grid covers this much around the spawn point. / 没有游戏区域时网格覆盖出生点周围这么大。 */
    private static final int FALLBACK_RANGE = 48;

    private static final Map<UUID, SackGhostEffigyEntity> BY_OWNER = new HashMap<>();

    private final SackGhostEffigyEntity body;
    private final ServerWorld world;
    private final UUID owner;
    private final TrainNavGrid grid;
    private int remaining = SackGhostRules.EFFIGY_LIFETIME_TICKS;
    private List<Long> path = List.of();
    private int pathIndex;
    private int replanIn;
    private @Nullable UUID target;

    private GhostArtEffigy(SackGhostEffigyEntity body, ServerWorld world, UUID owner) {
        this.body = body;
        this.world = world;
        this.owner = owner;
        this.grid = newGrid(world, body.getBlockPos());
    }

    /**
     * Puts {@code holder}'s effigy at {@code feet}, replacing the one the holder had; null when the world refused
     * it. / 在 {@code feet} 放下 {@code holder} 的草人，替换其原有的那个；世界拒绝生成时为 null。
     */
    public static @Nullable SackGhostEffigyEntity spawn(ServerWorld world, ServerPlayerEntity holder, Vec3d feet) {
        discardOwnedBy(holder);
        SackGhostEffigyEntity effigy = new SackGhostEffigyEntity(SparkDlcEntities.sackGhostEffigy(), world);
        effigy.refreshPositionAndAngles(feet.x, feet.y, feet.z, holder.getYaw(), 0.0F);
        // It has no gravity: set it down on what is under the point the art picked (at most 1.5 blocks lower).
        // 它没有重力：把它放到诡物所选位置下方的地面上（最多低 1.5 格）。
        for (int step = 1; step <= 30; step++) {
            Vec3d lower = feet.add(0.0D, -0.05D * step, 0.0D);
            if (!GhostArtGeometry.collisionFree(world, effigy, lower)) {
                break;
            }
            effigy.refreshPositionAndAngles(lower.x, lower.y, lower.z, holder.getYaw(), 0.0F);
        }
        effigy.setHeadYaw(holder.getYaw());
        effigy.setBodyYaw(holder.getYaw());
        effigy.setOwner(holder.getUuid(), holder.getGameProfile().getName());
        effigy.setBrain(new GhostArtEffigy(effigy, world, holder.getUuid()));
        if (!world.spawnEntity(effigy)) {
            return null;
        }
        BY_OWNER.put(holder.getUuid(), effigy);
        return effigy;
    }

    /** The live effigy of {@code holder}, or null. / {@code holder} 在场的草人；没有则为 null。 */
    public static @Nullable SackGhostEffigyEntity of(ServerPlayerEntity holder) {
        SackGhostEffigyEntity effigy = BY_OWNER.get(holder.getUuid());
        return effigy == null || effigy.isRemoved() ? null : effigy;
    }

    public static void discardOwnedBy(ServerPlayerEntity holder) {
        SackGhostEffigyEntity effigy = BY_OWNER.remove(holder.getUuid());
        if (effigy != null && !effigy.isRemoved()) {
            effigy.discard();
        }
    }

    static void clearAll() {
        BY_OWNER.clear();
    }

    /** Ticks left of the 30 s. / 30 秒寿命的剩余刻数。 */
    public int remainingTicks() {
        return remaining;
    }

    /** One server tick of the effigy. / 草人的一个服务端刻。 */
    public void tick() {
        ServerPlayerEntity holder = world.getServer().getPlayerManager().getPlayer(owner);
        if (holder == null || holder.getWorld() != world || !GhostArtCasting.CASTER.test(holder)) {
            vanish();
            return;
        }
        if (SackGhostClock.paused(holder)) {
            return;
        }
        if (--remaining <= 0) {
            vanish();
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        ServerPlayerEntity nearest = null;
        double nearestDistance = SackGhostRules.EFFIGY_SIGHT_RANGE * SackGhostRules.EFFIGY_SIGHT_RANGE;
        for (ServerPlayerEntity candidate : world.getPlayers()) {
            if (!SackGhostTargets.artTarget(holder, candidate, game, GhostArt.EFFIGY)) {
                continue;
            }
            double distance = body.squaredDistanceTo(candidate);
            if (distance <= nearestDistance) {
                nearest = candidate;
                nearestDistance = distance;
            }
        }
        if (nearest == null) {
            target = null;
            resetPath();
            return;
        }
        if (!nearest.getUuid().equals(target)) {
            target = nearest.getUuid();
            replanIn = 0;
        }
        chase(nearest);
        if (body.squaredDistanceTo(nearest) <= SackGhostRules.EFFIGY_POUNCE_RANGE * SackGhostRules.EFFIGY_POUNCE_RANGE
                && body.getBoundingBox().expand(0.45D, 0.2D, 0.45D).intersects(nearest.getBoundingBox())
                && body.canSee(nearest)) {
            pounce(holder, nearest);
        }
    }

    private void pounce(ServerPlayerEntity holder, ServerPlayerEntity victim) {
        try {
            GhostArtCasting.drain(holder, victim, GhostArt.EFFIGY.baseSan());
            SackGhostVictims.root(victim, SackGhostRules.ROOT_TICKS);
            SackGhostEffects.send(world, SackGhostEffect.EFFIGY, victim.getPos(), 20, holder.getId(), victim.getId());
            GhostArtCasting.sound(world, victim.getPos(), SoundEvents.ENTITY_WARDEN_ATTACK_IMPACT,
                    SoundCategory.HOSTILE, 0.6F, 0.85F);
        } finally {
            vanish();
        }
    }

    private void vanish() {
        BY_OWNER.remove(owner, body);
        body.discard();
    }

    // ---- Movement (after PartygoerBrain) / 移动（仿 PartygoerBrain） ----

    private void chase(ServerPlayerEntity prey) {
        long goal = grid.snap(prey.getX(), prey.getY(), prey.getZ());
        boolean pathDone = goal != Long.MIN_VALUE && walkTo(goal);
        if ((pathDone || goal == Long.MIN_VALUE) && closeEnough(prey.getPos())) {
            stepToward(prey.getPos());
        } else if (path.isEmpty()) {
            face(prey.getPos().subtract(body.getPos()));
        }
    }

    private boolean closeEnough(Vec3d spot) {
        double dx = spot.x - body.getX();
        double dz = spot.z - body.getZ();
        return dx * dx + dz * dz <= STRAIGHT_RANGE * STRAIGHT_RANGE
                && Math.abs(spot.y - body.getY()) <= STRAIGHT_VERTICAL;
    }

    /** True once at the end of the planned path. / 走到规划路径终点时为 true。 */
    private boolean walkTo(long goal) {
        if (--replanIn <= 0) {
            replan(goal);
        }
        if (path.isEmpty()) {
            return false;
        }
        double time = 1.0D;
        while (time > 1.0E-6D && pathIndex < path.size()) {
            long from = path.get(pathIndex - 1);
            long to = path.get(pathIndex);
            boolean climb = TrainNavGrid.x(from) == TrainNavGrid.x(to) && TrainNavGrid.z(from) == TrainNavGrid.z(to);
            if (!climb && doorShut(from, to)) {
                // A door on the way closed since the route was planned. / 规划之后路上的门关上了。
                resetPath();
                return false;
            }
            double speed = climb ? PartyAnimalRules.CLIMB_BLOCKS_PER_TICK : SackGhostRules.EFFIGY_SPEED;
            Vec3d spot = cellCentre(to);
            Vec3d delta = spot.subtract(body.getPos());
            double distance = delta.length();
            double reach = time * speed;
            if (distance <= reach) {
                moveTo(spot, delta);
                time -= distance / speed;
                pathIndex++;
            } else {
                Vec3d step = delta.multiply(reach / distance);
                moveTo(body.getPos().add(step), step);
                time = 0.0D;
            }
        }
        return pathIndex >= path.size();
    }

    private void replan(long goal) {
        // Doors open and close: plan on the blocks as they are now. / 门会开关：按此刻的方块规划。
        grid.invalidate();
        long start = grid.snap(body.getX(), body.getY(), body.getZ());
        path = TrainPathfinder.path(grid, start, goal, SEARCH_BUDGET);
        replanIn = !path.isEmpty() && path.getLast() == goal ? SackGhostRules.EFFIGY_REPATH_TICKS
                : REPLAN_FAILED_TICKS;
        pathIndex = path.size() > 1 ? 1 : path.size();
    }

    private void resetPath() {
        path = List.of();
        pathIndex = 0;
        replanIn = 0;
    }

    /**
     * Whether a door stands in the step from {@code from} to {@code to} and the body no longer fits through, asked
     * of the grid again from the blocks as they are. / 从 {@code from} 到 {@code to} 的一步上是否有门且体型已过不去，按当前方块
     * 重新询问网格。
     */
    private boolean doorShut(long from, long to) {
        int tx = TrainNavGrid.x(to);
        int ty = TrainNavGrid.y(to);
        int tz = TrainNavGrid.z(to);
        int fx = TrainNavGrid.x(from);
        int fy = TrainNavGrid.y(from);
        int fz = TrainNavGrid.z(from);
        boolean door = false;
        for (int dy = 0; dy <= 1; dy++) {
            if (isDoor(tx, ty + dy, tz)) {
                grid.invalidate(tx, ty + dy, tz);
                door = true;
            }
            if (isDoor(fx, fy + dy, fz)) {
                grid.invalidate(fx, fy + dy, fz);
                door = true;
            }
        }
        return door && !grid.canMove(fx, fy, fz, tx, ty, tz);
    }

    private boolean isDoor(int x, int y, int z) {
        return (grid.flags(x, y, z) & (NavBlocks.FLAG_ROOM_DOOR | NavBlocks.FLAG_TRAIN_DOOR)) != 0;
    }

    private Vec3d cellCentre(long cell) {
        return new Vec3d(TrainNavGrid.x(cell) + 0.5D, grid.floor(cell), TrainNavGrid.z(cell) + 0.5D);
    }

    /** The last stretch, off the grid: straight at the target, never into a block. / 网格之外的最后一段：直线走向目标，绝不进方块。 */
    private void stepToward(Vec3d spot) {
        Vec3d delta = spot.subtract(body.getPos());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        if (horizontal < 0.05D) {
            return;
        }
        face(delta);
        double travel = Math.min(SackGhostRules.EFFIGY_SPEED, Math.max(0.0D, horizontal - 0.4D));
        Vec3d next = body.getPos().add(delta.x / horizontal * travel, 0.0D, delta.z / horizontal * travel);
        if (travel > 0.0D && GhostArtGeometry.collisionFree(world, body, next)) {
            body.setPosition(next.x, next.y, next.z);
        }
    }

    private void moveTo(Vec3d pos, Vec3d heading) {
        body.setPosition(pos.x, pos.y, pos.z);
        face(heading);
    }

    private void face(Vec3d heading) {
        if (heading.x * heading.x + heading.z * heading.z < 1.0E-6D) {
            return;
        }
        float wanted = (float) (MathHelper.atan2(heading.z, heading.x) * (180.0D / Math.PI)) - 90.0F;
        float yaw = MathHelper.stepUnwrappedAngleTowards(body.getYaw(), wanted, TURN_DEGREES_PER_TICK);
        body.setYaw(yaw);
        body.setBodyYaw(yaw);
        body.setHeadYaw(yaw);
    }

    // ---- Grid / 网格 ----

    private static TrainNavGrid newGrid(ServerWorld world, BlockPos around) {
        Box area = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        if (area == null) {
            area = new Box(around).expand(FALLBACK_RANGE, 16.0D, FALLBACK_RANGE);
        }
        return new TrainNavGrid(new Blocks(world),
                (int) Math.floor(area.minX), Math.max(world.getBottomY(), (int) Math.floor(area.minY)),
                (int) Math.floor(area.minZ),
                (int) Math.floor(area.maxX), Math.min(world.getTopY() - 1, (int) Math.floor(area.maxY)),
                (int) Math.floor(area.maxZ));
    }

    /**
     * The Partygoer's view of the blocks, except that a door has the collision it really has: the Partygoer's own
     * view makes every door a way through, because it opens them. / 派对客的方块视图，只是门按真实碰撞处理：派对客自己的视图
     * 把每扇门都当作通路，因为它会开门。
     */
    private static final class Blocks implements NavBlocks {
        private static final double[][] NONE = new double[0][];

        private final ServerWorld world;
        private final WorldNavBlocks plain;
        private final BlockPos.Mutable cursor = new BlockPos.Mutable();

        Blocks(ServerWorld world) {
            this.world = world;
            this.plain = new WorldNavBlocks(world);
        }

        @Override
        public double[][] boxes(int x, int y, int z) {
            if (!plain.isLoaded(x, z)) {
                return plain.boxes(x, y, z);
            }
            BlockState state = world.getBlockState(cursor.set(x, y, z));
            if (!WorldNavBlocks.isDoor(state)) {
                return plain.boxes(x, y, z);
            }
            VoxelShape shape = state.getCollisionShape(world, cursor);
            if (shape.isEmpty()) {
                return NONE;
            }
            List<Box> boxes = shape.getBoundingBoxes();
            double[][] out = new double[boxes.size()][];
            for (int i = 0; i < boxes.size(); i++) {
                Box box = boxes.get(i);
                out[i] = new double[]{box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ};
            }
            return out;
        }

        @Override
        public int flags(int x, int y, int z) {
            return plain.flags(x, y, z);
        }

        @Override
        public boolean isLoaded(int x, int z) {
            return plain.isLoaded(x, z);
        }
    }
}
