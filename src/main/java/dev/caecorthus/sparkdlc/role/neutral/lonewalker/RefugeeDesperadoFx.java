package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

/**
 * The Lone Walker's entrance, ported from StarRailExpress's {@code RefugeeDesperadoFx}. Upstream ships a custom spawn
 * particle and a {@code PlaneCrashIntroPayload}; SparkDLC has neither, so the same beat is built out of vanilla
 * particles in three layers — ground shockwave, rising pillar, sky flash — which reads as one burst without any new
 * asset or packet.
 * <p>
 * 孤行者的登场演出，移植自 StarRailExpress 的 {@code RefugeeDesperadoFx}。上游带一个自定义出生粒子与
 * {@code PlaneCrashIntroPayload}；SparkDLC 两者都没有，于是用原版粒子分三层拼出同一记重击——地面冲击环、
 * 向上光柱、天空闪光——不需要任何新素材或新包体，观感仍是「一次爆发」。
 */
public final class RefugeeDesperadoFx {

    /** How long everyone keeps night vision so they can actually see the entrance. / 全员夜视时长，好让人真的看清登场。 */
    private static final int NIGHT_VISION_TICKS = 100;

    /** Darkness on entrance, matching upstream's 40 ticks. / 登场黑暗时长，与上游的 40 tick 一致。 */
    private static final int DARKNESS_TICKS = 40;

    /** Radius of the ground ring, in blocks. / 地面冲击环半径（格）。 */
    private static final double RING_RADIUS = 3.2D;

    /** Number of points sampled around that ring. / 环上取样点数。 */
    private static final int RING_POINTS = 36;

    /** Height of the rising light pillar, in blocks. / 向上光柱高度（格）。 */
    private static final int PILLAR_HEIGHT = 8;

    private RefugeeDesperadoFx() {
    }

    /**
     * Upstream plays three portal sounds and a burst of particles at the spawn point; the camera lock itself is driven by
     * {@link LoneWalkerMomentManager}, which needs a per-tick hook.
     * 上游在出生点点播三记传送门音效并爆一串粒子；镜头锁定本身由 {@link LoneWalkerMomentManager} 驱动，因为需要每 tick 钩子。
     */
    public static void playSpawn(ServerWorld world, ServerPlayerEntity loneWalker) {
        double x = loneWalker.getX();
        double y = loneWalker.getY();
        double z = loneWalker.getZ();

        for (ServerPlayerEntity viewer : world.getPlayers()) {
            viewer.addStatusEffect(new StatusEffectInstance(
                    StatusEffects.NIGHT_VISION, NIGHT_VISION_TICKS, 0, false, false, true));
            // Darkness for the first two seconds: the entrance is meant to be heard before it is seen.
            // 黑暗两秒：这一下是先听到、后看到的。
            viewer.addStatusEffect(new StatusEffectInstance(
                    StatusEffects.DARKNESS, DARKNESS_TICKS, 0, false, false, true));
            // Played per player so it reaches the whole train regardless of distance. / 逐人播放，无论多远全场都听得到。
            viewer.playSoundToPlayer(SparkDlcSounds.LONE_WALKER_MUSIC, SoundCategory.MASTER, 1.0F, 1.0F);
        }

        playSkyFlash(world, x, y, z);
        playRing(world, x, y, z);
        playPillar(world, x, y, z);
        playCoreBurst(world, x, y, z);

        world.playSound(null, x, y, z, SoundEvents.BLOCK_PORTAL_TRAVEL, SoundCategory.AMBIENT, 1.15F, 0.55F);
        world.playSound(null, x, y, z, SoundEvents.PARTICLE_SOUL_ESCAPE, SoundCategory.AMBIENT, 1.4F, 0.65F);
        world.playSound(null, x, y, z, SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.AMBIENT, 0.85F, 0.45F);

        LoneWalkerMomentManager.start(world, loneWalker);
        SparkDLC.LOGGER.debug("Lone Walker spawned at {}, {}, {}", x, y, z);
    }

    /**
     * Layer one: a single flash high above, like lightning behind clouds.
     * 第一层：高处一记闪光，像云后的闪电。
     */
    private static void playSkyFlash(ServerWorld world, double x, double y, double z) {
        world.spawnParticles(ParticleTypes.FLASH, x, y + PILLAR_HEIGHT, z, 1, 0.0, 0.0, 0.0, 0.0);
        world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, x, y + 0.4, z, 1, 0.0, 0.0, 0.0, 0.0);
    }

    /**
     * Layer two: a ring of soul fire crawling outward along the floor — the shockwave.
     * 第二层：沿地面向外扩散的灵魂火环——冲击波。
     */
    private static void playRing(ServerWorld world, double x, double y, double z) {
        for (int i = 0; i < RING_POINTS; i++) {
            double angle = (Math.PI * 2.0D / RING_POINTS) * i;
            double rx = x + Math.cos(angle) * RING_RADIUS;
            double rz = z + Math.sin(angle) * RING_RADIUS;
            world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, rx, y + 0.15, rz, 1, 0.0, 0.02, 0.0, 0.0);
            world.spawnParticles(ParticleTypes.SMOKE, rx, y + 0.1, rz, 1, 0.0, 0.01, 0.0, 0.0);
        }
    }

    /**
     * Layer three: a narrowing column of end rods rising from the spawn point.
     * 第三层：从出生点升起、向上收窄的末地烛光柱。
     */
    private static void playPillar(ServerWorld world, double x, double y, double z) {
        for (int i = 0; i < PILLAR_HEIGHT; i++) {
            double height = y + i;
            double spread = Math.max(0.05D, 0.55D * (1.0D - (double) i / PILLAR_HEIGHT));
            world.spawnParticles(ParticleTypes.END_ROD, x, height, z, 3, spread, 0.1, spread, 0.01);
        }
    }

    /**
     * Layer four: the original portal burst, kept on top so the centre stays the brightest spot.
     * 第四层：原本那记传送门爆发，叠在最上，让中心始终是最亮的地方。
     */
    private static void playCoreBurst(ServerWorld world, double x, double y, double z) {
        world.spawnParticles(ParticleTypes.PORTAL, x, y + 1.0, z, 120, 0.6, 1.0, 0.6, 0.15);
        world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y + 1.0, z, 60, 0.5, 0.9, 0.5, 0.02);
    }
}
