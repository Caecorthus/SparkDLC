/*
 * Derived from StarRailExpress RivalBladesClient (handleCombatFx, spawnSlashArc) at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeAnimations;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesCombatFxS2CPayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;

/**
 * World particles and the near camera shake of {@code sparkdlc:rival_blades_combat_fx} (spec §7.11): slash arcs, the
 * thrust line, the dodge burst, the parry ring and clash sparks, in the packet's colour with white. A shake reaches
 * players within 8 blocks of the effect. The actor's swing and roll animations are the combat client's; this receiver
 * is the payload's only one, so they are started from {@link #apply} too (see its note).
 * {@code sparkdlc:rival_blades_combat_fx} 的世界粒子与近处震屏（规格 §7.11）：刀光弧、突刺线、闪避残影、格挡光环与拼刀火花，
 * 使用数据包颜色与白色。效果 8 格内的玩家会震屏。挥刀与翻滚动画属于战斗客户端；本接收器是该数据包唯一的接收器，因此它们也从
 * {@link #apply} 启动（见其说明）。
 */
public final class RivalBladesCombatFxClient {
    private static final double SHAKE_RANGE_SQ = 8.0 * 8.0;

    private RivalBladesCombatFxClient() {
    }

    /**
     * Handles one combat effect. It first starts the swing / dodge-roll animation of the longblade client.
     * 处理一次战斗特效。先启动长刀客户端的挥刀 / 翻滚动画。
     */
    static void apply(RivalBladesCombatFxS2CPayload payload) {
        RivalLongbladeAnimations.onCombatFx(payload);
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null || client.player == null) {
            return;
        }
        Vec3d origin = payload.origin();
        if (payload.shake() > 0.01F && client.player.squaredDistanceTo(origin) <= SHAKE_RANGE_SQ) {
            RivalBladesFeedback.shake(payload.shake(), 200L, false);
        }
        Vec3d dir = payload.dir().lengthSquared() < 1.0E-5 ? new Vec3d(0.0, 0.0, 1.0) : payload.dir().normalize();
        Vec3d right = dir.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        right = right.lengthSquared() < 1.0E-5 ? new Vec3d(1.0, 0.0, 0.0) : right.normalize();
        Vec3d up = right.crossProduct(dir).normalize();
        int rgb = payload.color();
        DustParticleEffect main = new DustParticleEffect(new Vector3f(((rgb >> 16) & 0xFF) / 255.0F,
                ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F), 1.45F);
        DustParticleEffect white = new DustParticleEffect(new Vector3f(1.0F, 1.0F, 1.0F), 1.20F);
        Random random = world.random;
        switch (payload.fxType()) {
            case RivalBladesCombatFxS2CPayload.FX_SWEEP, RivalBladesCombatFxS2CPayload.FX_UP_SLASH -> {
                double tilt = payload.fxType() == RivalBladesCombatFxS2CPayload.FX_UP_SLASH ? 0.65 : 0.06;
                arc(world, origin, dir, right, up, 1.75, tilt, 28, main, white);
                world.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0, 0, 0);
            }
            case RivalBladesCombatFxS2CPayload.FX_CLEAVE -> {
                arc(world, origin, dir, right, up, 1.95, 1.35, 32, main, white);
                world.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0, 0, 0);
                world.addParticle(ParticleTypes.CRIT, origin.x, origin.y, origin.z, 0, 0.12, 0);
            }
            case RivalBladesCombatFxS2CPayload.FX_HEAVY -> {
                arc(world, origin, dir, right, up, 2.65, 0.25, 36, main, white);
                arc(world, origin, dir, right, up, 2.35, -0.55, 28, main, white);
                world.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0, 0, 0);
                world.addParticle(ParticleTypes.SONIC_BOOM, origin.x, origin.y, origin.z, 0, 0, 0);
            }
            case RivalBladesCombatFxS2CPayload.FX_THRUST -> {
                for (int i = 0; i < 22; i++) {
                    Vec3d p = origin.add(dir.multiply(i * 0.20));
                    world.addParticle(white, p.x, p.y, p.z, 0, 0, 0);
                    double angle = i * 0.75;
                    Vec3d ring = p.add(right.multiply(Math.cos(angle) * 0.28)).add(up.multiply(Math.sin(angle) * 0.28));
                    world.addParticle(main, ring.x, ring.y, ring.z, 0, 0, 0);
                    if (i % 3 == 0) {
                        world.addParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, dir.x * 0.08, dir.y * 0.08,
                                dir.z * 0.08);
                    }
                }
            }
            case RivalBladesCombatFxS2CPayload.FX_DODGE -> {
                for (int i = 0; i < 20; i++) {
                    double ox = (random.nextDouble() - 0.5) * 0.75;
                    double oy = random.nextDouble() * 1.45;
                    double oz = (random.nextDouble() - 0.5) * 0.75;
                    world.addParticle(i % 2 == 0 ? white : main, origin.x + ox, origin.y + oy, origin.z + oz,
                            -dir.x * 0.08, 0.02, -dir.z * 0.08);
                    if (i % 3 == 0) {
                        world.addParticle(ParticleTypes.END_ROD, origin.x + ox, origin.y + oy, origin.z + oz, 0, 0.03,
                                0);
                    }
                }
                world.addParticle(ParticleTypes.CLOUD, origin.x, origin.y + 0.4, origin.z, 0, 0.04, 0);
            }
            case RivalBladesCombatFxS2CPayload.FX_PARRY -> {
                for (int i = 0; i < 14; i++) {
                    double angle = Math.PI * 2.0 * i / 14.0;
                    Vec3d p = origin.add(right.multiply(Math.cos(angle) * 0.50)).add(up.multiply(Math.sin(angle) * 0.50));
                    world.addParticle(white, p.x, p.y, p.z, 0, 0, 0);
                    if (i % 2 == 0) {
                        world.addParticle(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 0, 0, 0);
                    }
                }
                world.addParticle(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 0, 0.02, 0);
            }
            case RivalBladesCombatFxS2CPayload.FX_CLASH_SPARK, RivalBladesCombatFxS2CPayload.FX_CLASH_FINISH -> {
                boolean finish = payload.fxType() == RivalBladesCombatFxS2CPayload.FX_CLASH_FINISH;
                int count = finish ? 36 : 14;
                for (int i = 0; i < count; i++) {
                    double vx = (random.nextDouble() - 0.5) * 0.50;
                    double vy = random.nextDouble() * 0.38;
                    double vz = (random.nextDouble() - 0.5) * 0.50;
                    world.addParticle(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z, vx, vy, vz);
                    world.addParticle(i % 2 == 0 ? white : main, origin.x + vx, origin.y + vy * 0.5, origin.z + vz,
                            0, 0, 0);
                }
                if (finish) {
                    world.addParticle(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 0, 0.08, 0);
                    world.addParticle(ParticleTypes.CRIT, origin.x, origin.y, origin.z, 0, 0.1, 0);
                }
            }
            default -> {
            }
        }
    }

    private static void arc(ClientWorld world, Vec3d origin, Vec3d dir, Vec3d right, Vec3d up, double radius,
                            double tilt, int points, DustParticleEffect main, DustParticleEffect white) {
        for (int i = 0; i < points; i++) {
            double t = -1.25 + 2.50 * ((double) i / Math.max(1, points - 1));
            Vec3d arcRight = right.multiply(Math.sin(t) * radius);
            Vec3d arcForward = dir.multiply(Math.cos(t) * radius * 0.74);
            Vec3d tilted = arcRight.multiply(Math.cos(tilt)).add(up.multiply(Math.sin(t) * radius * Math.sin(tilt)));
            Vec3d outer = origin.add(arcForward).add(tilted);
            Vec3d inner = origin.add(arcForward.multiply(0.84)).add(tilted.multiply(0.84));
            world.addParticle(white, outer.x, outer.y, outer.z, 0, 0, 0);
            world.addParticle(main, inner.x, inner.y, inner.z, 0, 0, 0);
            if (i % 5 == 0) {
                world.addParticle(ParticleTypes.END_ROD, outer.x, outer.y, outer.z, dir.x * 0.04, 0.02, dir.z * 0.04);
            }
        }
    }
}
