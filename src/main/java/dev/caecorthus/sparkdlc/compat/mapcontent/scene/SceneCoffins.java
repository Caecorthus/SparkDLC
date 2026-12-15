/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles CoffinBlockEntity and MummyEntity,
 * licensed GPL-3.0 by their authors; original: https://github.com/catmoon-train/StarRailExpress
 * The original registers its own MummyEntity class; this port cannot add entity types, so the
 * mummy is a vanilla husk animated entirely from here: silent, untargeted by its own AI (its
 * target is managed every tick), burn-immune for its short life, and lethal on touch through the
 * ancient-bite death reason.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Coffins of the desert hotel. A player lingering within 3 blocks for five seconds wakes the
 * mummy once per thirty seconds: a husk stepping out near the coffin that hunts players inside a
 * four-block home radius for at most fifteen seconds; touching it is fatal
 * ({@code sparkdlc:ancient_bite}). It can be cut down like any husk — the original exposes the
 * same weakness by keeping the zombie type — and a destroyed mummy frees the coffin's next cycle.
 * <p>
 * 沙漠旅馆的棺材。玩家在 3 格内逗留 5 秒会唤醒木乃伊（每 30 秒至多一次）：一具在棺材附近现身的尸壳，
 * 以棺材为圆心 4 格范围内追猎玩家至多 15 秒；触碰即死（sparkdlc:ancient_bite）。它可以像普通尸壳一样被击倒——
 * 原版同样保留僵尸弱点——倒下的木乃伊会释放棺材的下一轮周期。
 */
final class SceneCoffins {
    private static final int DWELL_TICKS = 5 * 20;
    private static final int COOLDOWN_TICKS = 30 * 20;
    private static final int MAX_AGE = 15 * 20;
    private static final double PLAYER_RADIUS = 3.0;
    private static final double SPAWN_RADIUS = 4.0;
    private static final double HOME_RADIUS = 4.0;

    private final ServerWorld world;
    private final List<BlockPos> coffins;
    private final Map<BlockPos, Coffin> states = new HashMap<>();

    SceneCoffins(ServerWorld world, List<BlockPos> coffins) {
        this.world = world;
        this.coffins = List.copyOf(coffins);
        for (BlockPos pos : coffins) states.put(pos, new Coffin());
    }

    boolean empty() {
        return coffins.isEmpty();
    }

    void tick(List<ServerPlayerEntity> players) {
        for (BlockPos pos : coffins) {
            tickCoffin(pos, states.get(pos), players);
        }
    }

    private void tickCoffin(BlockPos pos, Coffin coffin, List<ServerPlayerEntity> players) {
        HuskEntity mummy = coffin.mummyUuid == null ? null
                : world.getEntity(coffin.mummyUuid) instanceof HuskEntity husk && husk.isAlive() ? husk : null;
        if (mummy == null) {
            coffin.mummy = null;
            coffin.mummyUuid = null;
        } else {
            coffin.mummy = mummy;
            driveMummy(pos, coffin, mummy, players);
        }
        if (coffin.cooldownUntil > world.getTime() || coffin.mummyUuid != null) {
            coffin.nearbyTicks = 0;
            return;
        }
        Vec3d center = Vec3d.ofCenter(pos);
        boolean nearby = false;
        for (ServerPlayerEntity player : players) {
            if (player.squaredDistanceTo(center) <= PLAYER_RADIUS * PLAYER_RADIUS) {
                nearby = true;
                break;
            }
        }
        coffin.nearbyTicks = nearby ? coffin.nearbyTicks + 1 : 0;
        if (coffin.nearbyTicks >= DWELL_TICKS) {
            coffin.nearbyTicks = 0;
            spawnMummy(pos, coffin);
        }
    }

    private void spawnMummy(BlockPos pos, Coffin coffin) {
        BlockPos spawn = findSpawn(pos);
        if (spawn == null) return;
        HuskEntity mummy = new HuskEntity(EntityType.HUSK, world);
        mummy.setSilent(true);
        mummy.setPersistent();
        mummy.setPosition(spawn.getX() + 0.5, spawn.getY() + 1.0, spawn.getZ() + 0.5);
        mummy.setYaw(world.random.nextFloat() * 360.0F);
        mummy.setNoGravity(false);
        if (!world.spawnEntity(mummy)) {
            mummy.discard();
            return;
        }
        coffin.mummyUuid = mummy.getUuid();
        coffin.mummy = mummy;
        coffin.age = 0;
        coffin.cooldownUntil = world.getTime() + COOLDOWN_TICKS;
        world.spawnParticles(ParticleTypes.SMOKE, spawn.getX() + 0.5, spawn.getY() + 1.2, spawn.getZ() + 0.5,
                20, 0.3, 0.5, 0.3, 0.02);
        world.playSound(null, pos, SoundEvents.ENTITY_HUSK_AMBIENT, SoundCategory.HOSTILE, 1.2F, 0.6F);
    }

    private void driveMummy(BlockPos home, Coffin coffin, HuskEntity mummy, List<ServerPlayerEntity> players) {
        coffin.age++;
        Vec3d center = Vec3d.ofCenter(home);
        if (coffin.age > MAX_AGE || mummy.getPos().squaredDistanceTo(center) > (HOME_RADIUS + 1.0) * (HOME_RADIUS + 1.0)) {
            world.spawnParticles(ParticleTypes.SMOKE, mummy.getX(), mummy.getY() + 1.0, mummy.getZ(), 12, 0.3, 0.4, 0.3, 0.02);
            mummy.discard();
            coffin.mummyUuid = null;
            coffin.mummy = null;
            return;
        }
        mummy.setFireTicks(0);
        ServerPlayerEntity target = null;
        double nearest = Double.MAX_VALUE;
        for (ServerPlayerEntity player : players) {
            if (player.squaredDistanceTo(center) > HOME_RADIUS * HOME_RADIUS) continue;
            double distance = mummy.squaredDistanceTo(player);
            if (distance < nearest) {
                nearest = distance;
                target = player;
            }
        }
        if (target != null) {
            mummy.getNavigation().startMovingTo(target, 1.05);
            mummy.setTarget(target);
        } else {
            mummy.setTarget(null);
            mummy.getNavigation().stop();
        }
        Box touch = mummy.getBoundingBox().expand(0.18);
        for (ServerPlayerEntity player : players) {
            if (touch.contains(player.getPos()) || touch.intersects(player.getBoundingBox())) {
                SceneDeaths.strike(player, true, null, SceneDeaths.ANCIENT_BITE, true);
            }
        }
    }

    private BlockPos findSpawn(BlockPos center) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.iterate(center.add(-4, -4, -4), center.add(4, 4, 4))) {
            if (pos.getSquaredDistance(center) > SPAWN_RADIUS * SPAWN_RADIUS) continue;
            if (!world.getBlockState(pos).isSolidBlock(world, pos)) continue;
            if (!world.getBlockState(pos.up()).getCollisionShape(world, pos.up()).isEmpty()) continue;
            if (!world.getBlockState(pos.up(2)).getCollisionShape(world, pos.up(2)).isEmpty()) continue;
            double distance = pos.getSquaredDistance(center);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pos.toImmutable();
            }
        }
        return best;
    }

    void close() {
        for (Coffin coffin : states.values()) {
            if (coffin.mummy != null && coffin.mummy.isAlive()) coffin.mummy.discard();
        }
        states.clear();
    }

    private static final class Coffin {
        UUID mummyUuid;
        HuskEntity mummy;
        int nearbyTicks;
        int age;
        long cooldownUntil;
    }
}
