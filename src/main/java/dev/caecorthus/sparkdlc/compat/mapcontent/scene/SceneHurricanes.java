/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles HurricaneDeviceBlockEntity and
 * HurricaneEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * The original spawns a custom entity; this port cannot register entity types, so each vortex is
 * a server-side kinematic column driven here — same roaming, same pull forces, same dust funnel.
 * Non-persistent devices cycle spawn-interval + duration from round start; persistent ones keep
 * exactly one vortex alive.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

/**
 * Hurricane devices. Force model of the original vortex, verbatim: players closer than the visual
 * funnel radius plus two are wound into orbit and lifted (lighter towards the top), and escaping
 * over the rim or exhausting the catch budget flings them outwards. Fall distance is frozen while
 * caught, and the velocity packet accompanies every forced velocity because the server does not
 * always re-send what it set.
 * <p>
 * 飓风装置。力场模型与原版涡流逐字一致：进入可见漏斗半径加二范围内的玩家被卷入轨道并抬升（越往上越轻），
 * 越过顶缘或耗尽捕获时长会被向外甩出。捕获期间摔落距离冻结，且每次强制速度都附带速度包——服务端并不总会重发它设置的速度。
 */
final class SceneHurricanes {
    private static final DustParticleEffect FUNNEL =
            new DustParticleEffect(new Vector3f(0.72F, 0.86F, 0.95F), 1.35F);

    private final ServerWorld world;
    private final List<Device> devices = new ArrayList<>();

    SceneHurricanes(ServerWorld world, List<SceneMarkers.HurricaneConfig> configs) {
        this.world = world;
        for (SceneMarkers.HurricaneConfig config : configs) devices.add(new Device(config));
    }

    boolean empty() {
        return devices.isEmpty();
    }

    void tick(List<ServerPlayerEntity> players) {
        for (Device device : devices) {
            device.tick(players);
        }
    }

    void close() {
        devices.clear();
    }

    private final class Device {
        private final SceneMarkers.HurricaneConfig config;
        private Vortex vortex;
        private long nextSpawnTick;

        Device(SceneMarkers.HurricaneConfig config) {
            this.config = config;
        }

        void tick(List<ServerPlayerEntity> players) {
            long now = world.getTime();
            if (config.persistent()) {
                if (vortex == null) spawn(Integer.MAX_VALUE / 2);
            } else {
                if (vortex == null) {
                    if (nextSpawnTick == 0) {
                        nextSpawnTick = now + config.spawnIntervalSeconds() * 20L;
                    }
                    if (now >= nextSpawnTick) {
                        spawn(config.durationSeconds());
                        nextSpawnTick = now + (config.spawnIntervalSeconds() + config.durationSeconds()) * 20L;
                    }
                }
            }
            if (vortex != null && !vortex.tick(players, now)) {
                vortex = null;
            }
        }

        private void spawn(int durationSeconds) {
            int radius = config.radius();
            double angle = world.random.nextDouble() * Math.PI * 2.0;
            double distance = Math.sqrt(world.random.nextDouble()) * radius;
            double x = config.pos().getX() + 0.5 + Math.cos(angle) * distance;
            double z = config.pos().getZ() + 0.5 + Math.sin(angle) * distance;
            vortex = new Vortex(new Vec3d(config.pos().getX() + 0.5, config.pos().getY() + 1.0, config.pos().getZ() + 0.5),
                    radius, config.height(), x, z, durationSeconds * 20L);
        }
    }

    private final class Vortex {
        private final Vec3d home;
        private final int roamRadius;
        private final double height;
        private final long despawnAt;
        private final Map<UUID, Integer> caught = new HashMap<>();
        private double x;
        private double z;
        private double targetX;
        private double targetZ;
        private int age;

        Vortex(Vec3d home, int roamRadius, double height, double x, double z, long lifetimeTicks) {
            this.home = home;
            this.roamRadius = Math.max(1, roamRadius);
            this.height = height;
            this.x = x;
            this.z = z;
            this.targetX = x;
            this.targetZ = z;
            this.despawnAt = world.getTime() + Math.max(20, lifetimeTicks);
        }

        /** @return false once expired. */
        boolean tick(List<ServerPlayerEntity> players, long now) {
            age++;
            if (now >= despawnAt) return false;
            roam();
            particles();
            pull(players);
            return true;
        }

        private void roam() {
            if (age % 80 == 1 || distanceSq(targetX, targetZ) < 0.5) {
                double angle = world.random.nextDouble() * Math.PI * 2.0;
                double distance = Math.sqrt(world.random.nextDouble()) * roamRadius;
                targetX = home.x + Math.cos(angle) * distance;
                targetZ = home.z + Math.sin(angle) * distance;
            }
            double dx = targetX - x;
            double dz = targetZ - z;
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length > 0.03) {
                double step = Math.min(0.045, length);
                x += dx / length * step;
                z += dz / length * step;
            }
        }

        private double distanceSq(double tx, double tz) {
            double dx = tx - x;
            double dz = tz - z;
            return dx * dx + dz * dz;
        }

        private void particles() {
            if (age % 2 != 0) return;
            int count = (int) MathHelper.clamp(height * 6, 48, 240);
            double maxRadius = 0.25 + height * 0.28;
            world.spawnParticles(FUNNEL, x, home.y + height * 0.5, z, count, maxRadius, height * 0.5, maxRadius, 0.0);
        }

        private void pull(List<ServerPlayerEntity> players) {
            double topSpread = height * 0.28 + 0.5;
            double catchRadius = Math.max(3.2, topSpread + 2.0);
            int maxCaughtTicks = (int) MathHelper.clamp(height * 10, 80, 400);
            for (ServerPlayerEntity player : players) {
                double dx = player.getX() - x;
                double dz = player.getZ() - z;
                double y = Math.max(0.0, player.getY() - home.y);
                if (Math.abs(dx) > catchRadius || Math.abs(dz) > catchRadius || y > height + 1.0) {
                    continue;
                }
                double horizontal = Math.sqrt(dx * dx + dz * dz);
                if (horizontal < 0.01) {
                    dx = 0.01;
                    dz = 0.0;
                    horizontal = 0.01;
                }
                double visualRadius = 0.5 + y * 0.28;
                if (horizontal > visualRadius + 2.0) continue;
                if (player.getY() < home.y - 0.5) continue;

                int caughtTicks = caught.getOrDefault(player.getUuid(), 0) + 1;
                caught.put(player.getUuid(), caughtTicks);

                double rx = dx / horizontal;
                double rz = dz / horizontal;
                double tx = -rz;
                double tz = rx;
                double orbitRadius = Math.max(1.2, visualRadius * 0.9);
                double radialForce = (horizontal - orbitRadius) * 0.4;
                double orbitSpeed = 1.8 + (1.0 - MathHelper.clamp(horizontal / Math.max(orbitRadius, 1.0), 0.0, 1.0)) * 2.0;
                double tangentialForce = orbitRadius * orbitSpeed * 0.15;
                double heightRatio = MathHelper.clamp(y / height, 0.0, 1.0);
                double upward = 0.24 - heightRatio * 0.14 + Math.sin(caughtTicks * 0.2) * 0.05;
                double vx = -rx * radialForce + tx * tangentialForce;
                double vz = -rz * radialForce + tz * tangentialForce;

                if (player.getY() >= home.y + height - 0.35 || caughtTicks >= maxCaughtTicks) {
                    applyVelocity(player, rx * 1.5, 0.7, rz * 1.5);
                    caught.remove(player.getUuid());
                } else {
                    applyVelocity(player, vx, upward, vz);
                    player.fallDistance = 0.0F;
                }
            }
            caught.keySet().removeIf(id -> {
                for (ServerPlayerEntity player : players) {
                    if (player.getUuid().equals(id)) return false;
                }
                return true;
            });
        }

        private void applyVelocity(ServerPlayerEntity player, double vx, double vy, double vz) {
            player.setVelocity(vx, vy, vz);
            player.velocityModified = true;
            player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
        }
    }

}
