/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles PoisonZoneBlockEntity and
 * FogZoneBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Poison and fog marker zones. Both share the original region shape — a 4×6×4 box starting one
 * block north-west of the marker and reaching five blocks up — and the original timing:
 * <p>
 * 毒区与雾区标记。两者共用原版区域形状——标记西北偏一格起、向上五格的 4×6×4 盒——以及原版时序：
 * <ul>
 * <li>毒区：连续停留 400 tick 获得 30 秒原版中毒；原作独立的毒药组件在这里没有对应物，加速衰减与假人逻辑不移植。</li>
 * <li>雾区：杀手/中立可进入，进入后持续致盲，15/25 秒红色警告、32 秒迷失死亡；离开雾区后 90 秒内无法再次进入。其余玩家被水平推出并减速。</li>
 * </ul>
 * Zone dwell is continuous across disjoint markers, exactly like the original channels: leaving the
 * volume for one tick resets the dwell, so walking between adjacent zone blocks keeps accumulating.
 * 驻留计时与原版通道语义一致：离开体积一拍即重置，而在相邻区域块之间穿行持续累计。
 */
final class SceneZones {
    private static final int POISON_DWELL_TICKS = 400;
    private static final int POISON_EFFECT_TICKS = 600;
    private static final long FOG_WARNING_1 = 15 * 20L;
    private static final long FOG_WARNING_2 = 25 * 20L;
    private static final long FOG_DEATH = 32 * 20L;
    private static final long FOG_REENTRY_COOLDOWN = 90 * 20L;

    private final ServerWorld world;
    private final List<BlockPos> poison;
    final Set<BlockPos> fog;
    private final Map<UUID, Integer> poisonDwell = new HashMap<>();
    private final Map<UUID, Long> poisonSeen = new HashMap<>();
    private final Map<UUID, Long> fogSince = new HashMap<>();
    private final Map<UUID, Long> fogSeen = new HashMap<>();
    private final Map<UUID, Long> fogCooldownUntil = new HashMap<>();

    SceneZones(ServerWorld world, List<BlockPos> poison, List<BlockPos> fog) {
        this.world = world;
        this.poison = List.copyOf(poison);
        this.fog = new LinkedHashSet<>(fog);
    }

    boolean empty() {
        return poison.isEmpty() && fog.isEmpty();
    }

    /** The original scene region of one marker: x-1..x+3, y..y+5, z-1..z+3. / 原版单标记区域。 */
    static Box region(BlockPos pos) {
        return new Box(pos.getX() - 1, pos.getY(), pos.getZ() - 1, pos.getX() + 3, pos.getY() + 5, pos.getZ() + 3);
    }

    private static boolean inside(Vec3d point, BlockPos pos) {
        return point.x >= pos.getX() - 1 && point.x < pos.getX() + 3
                && point.y >= pos.getY() && point.y < pos.getY() + 5
                && point.z >= pos.getZ() - 1 && point.z < pos.getZ() + 3;
    }

    private boolean inAny(Vec3d point, Collection<BlockPos> positions) {
        for (BlockPos pos : positions) {
            if (inside(point, pos)) return true;
        }
        return false;
    }

    void tick(List<ServerPlayerEntity> players) {
        long now = world.getTime();
        // Ambient particles, throttled per zone marker. / 区域氛围粒子，按标记节流。
        if (now % 2 == 0) {
            scatter(poison, ParticleTypes.SNEEZE, 3);
            scatter(fog, ParticleTypes.CLOUD, 4);
        }
        for (ServerPlayerEntity player : players) {
            Vec3d point = player.getPos().add(0, player.getHeight() * 0.5, 0);
            UUID id = player.getUuid();
            if (!poison.isEmpty()) {
                if (inAny(point, poison)) tickPoison(player, id, now);
                else poisonSeen.remove(id);
            }
            if (!fog.isEmpty()) {
                if (inAny(point, fog)) tickFog(player, id, now);
                else leaveFog(id, now);
            }
        }
        if (now % 100 == 0) {
            poisonSeen.entrySet().removeIf(e -> now - e.getValue() > 200);
            fogSeen.entrySet().removeIf(e -> now - e.getValue() > 200);
            fogCooldownUntil.entrySet().removeIf(e -> now > e.getValue() + 400);
        }
    }

    // ------------------------------------------------------------------------------------------------------------
    // Poison / 毒区
    // ------------------------------------------------------------------------------------------------------------

    private void tickPoison(ServerPlayerEntity player, UUID id, long now) {
        Long previous = poisonSeen.put(id, now);
        if (previous == null || previous != now - 1) {
            poisonDwell.put(id, 1);
        } else {
            poisonDwell.merge(id, 1, Integer::sum);
        }
        int dwell = poisonDwell.getOrDefault(id, 1);
        if (dwell >= POISON_DWELL_TICKS) {
            poisonDwell.remove(id);
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, POISON_EFFECT_TICKS, 0, false, false, true));
            burst(player, ParticleTypes.SNEEZE, 24, 0.5, 0.05);
        } else if (dwell % 20 == 0) {
            burst(player, ParticleTypes.SNEEZE, 4, 0.3, 0.02);
        }
    }

    // ------------------------------------------------------------------------------------------------------------
    // Fog / 雾区
    // ------------------------------------------------------------------------------------------------------------

    private void tickFog(ServerPlayerEntity player, UUID id, long now) {
        Long cooldown = fogCooldownUntil.get(id);
        if (cooldown != null && now < cooldown) {
            // Still in the re-entry cooldown: pushed out like a disallowed role. / 仍在再入冷却：与无权限职业一样被推出。
            pushOut(player, nearest(fog, player.getPos()));
            return;
        }
        if (!mayEnter(player)) {
            pushOut(player, nearest(fog, player.getPos()));
            return;
        }
        Long since = fogSince.get(id);
        Long seen = fogSeen.get(id);
        if (since == null || seen == null || seen.longValue() < now - 1) {
            since = now;
        }
        fogSince.put(id, since);
        fogSeen.put(id, now);
        long elapsed = now - since;
        if (elapsed >= FOG_DEATH) {
            fogSince.remove(id);
            fogSeen.remove(id);
            SceneDeaths.strike(player, true, null, SceneDeaths.LOST_IN_FOG, true);
            return;
        }
        if (elapsed >= FOG_WARNING_2 && player.age % 20 == 0) {
            warn(player, 32 - (int) (elapsed / 20));
        } else if (elapsed >= FOG_WARNING_1 && player.age % 20 == 0) {
            warn(player, 32 - (int) (elapsed / 20));
        }
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 30, 0, false, false, false));
    }

    private void warn(ServerPlayerEntity player, int secondsLeft) {
        player.sendMessage(Text.translatable("message.sparkdlc.scene.fog.warning", secondsLeft).formatted(Formatting.RED), true);
    }

    private void leaveFog(UUID id, long now) {
        if (fogSince.remove(id) != null) {
            fogCooldownUntil.put(id, now + FOG_REENTRY_COOLDOWN);
        }
        fogSeen.remove(id);
    }

    private boolean mayEnter(ServerPlayerEntity player) {
        Role role = GameWorldComponent.KEY.get(world).getRole(player);
        return role != null && (role.canUseKiller() || role.isNeutral());
    }

    private void pushOut(ServerPlayerEntity player, BlockPos center) {
        Vec3d away = player.getPos().subtract(Vec3d.ofCenter(center));
        Vec3d flat = new Vec3d(away.x, 0, away.z);
        if (flat.lengthSquared() < 1.0e-3) {
            flat = new Vec3d(world.random.nextDouble() - 0.5, 0, world.random.nextDouble() - 0.5);
        }
        flat = flat.normalize().multiply(0.55);
        player.setVelocity(flat.x, 0.18, flat.z);
        player.velocityModified = true;
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 20, 1, false, false, false));
        if (player.age % 20 == 0) {
            player.sendMessage(Text.translatable("message.sparkdlc.scene.fog.denied"), true);
        }
    }

    private BlockPos nearest(Collection<BlockPos> positions, Vec3d point) {
        BlockPos best = positions.iterator().next();
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : positions) {
            double distance = pos.getSquaredDistance(point.x, point.y, point.z);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pos;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------------------------------------------------
    // Particles / 粒子
    // ------------------------------------------------------------------------------------------------------------

    private void scatter(Collection<BlockPos> positions, net.minecraft.particle.ParticleEffect effect, int count) {
        var random = world.random;
        for (BlockPos pos : positions) {
            double x = pos.getX() - 1 + random.nextDouble() * 4.0;
            double y = pos.getY() + random.nextDouble() * 5.0;
            double z = pos.getZ() - 1 + random.nextDouble() * 4.0;
            world.spawnParticles(effect, x, y, z, count, 0.5, 0.5, 0.5, 0.0);
        }
    }

    private void burst(ServerPlayerEntity player, net.minecraft.particle.ParticleEffect effect, int count, double spread, double speed) {
        world.spawnParticles(effect, player.getX(), player.getY() + 1.0, player.getZ(), count, spread, spread, spread, speed);
    }

    void close() {
        poisonDwell.clear();
        poisonSeen.clear();
        fogSince.clear();
        fogSeen.clear();
        fogCooldownUntil.clear();
    }
}
