package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import wathe_blood.WatheBloodClient;

/**
 * Blood drips from bleeding players ({@link BleedingDripRules}), with the particle of Blood - Wathe
 * ({@code wathe_blood:blood_particle}, {@link WatheBloodClient#BLOOD_PARTICLE}), a mod required on the client
 * ({@link WatheBloodRequirement}). Once per client tick, every player of the client world within range of the camera
 * who is alive, not a spectator and not invisible to the local player drips from each of their bleeding parts (the
 * per-part tiers are synced to every client by {@code BodyConditionComponent}): each part is its own source, at that
 * part's place on the body, at that part's tier's rate, on its own phase. The drops are spawned like Blood - Wathe spawns
 * its own ({@code ClientWorld#addParticle} with {@code alwaysSpawn = true}, so the trail every client sees does not
 * depend on the Particles option), and the particle falls and leaves a stain like the mod's own; the player's Blood
 * colour / hidden setting ({@code client.mixin.blood.BloodParticleMixin}) applies to them too. The camera player in
 * first person drips only from parts at tier 3 or more, low and to the side, so no drop is spawned at the camera.
 * 流血玩家滴落血滴（{@link BleedingDripRules}），使用 Blood - Wathe 的粒子（{@code wathe_blood:blood_particle}，
 * {@link WatheBloodClient#BLOOD_PARTICLE}），该模组在客户端为必需（{@link WatheBloodRequirement}）。每个客户端 tick 一次：客户端
 * 世界中位于镜头范围内、存活、不是旁观者且对本地玩家不隐身的每名玩家，从其每个出血部位滴血（各部位等级由
 * {@code BodyConditionComponent} 同步给所有客户端）：每个部位都是独立的滴血源，从该部位在身体上的位置、按该部位等级的频率、
 * 以各自的相位滴落。血滴的生成方式与 Blood - Wathe 自己的一致（{@code ClientWorld#addParticle}，
 * {@code alwaysSpawn = true}，因此每个客户端看到的血迹不受“粒子”选项影响），粒子会像该模组自己的一样下落并留下血迹；玩家的血液
 * 颜色 / 隐藏设置（{@code client.mixin.blood.BloodParticleMixin}）同样作用于它们。第一人称下的镜头玩家只从等级 3 及以上的部位滴血，
 * 位置低且偏向一侧，因此不会在镜头处生成血滴。
 */
public final class BleedingDrips {
    private static final Random RANDOM = Random.create();
    private static long clock;

    private BleedingDrips() {
    }

    /** End of client tick. / 客户端 tick 末。 */
    public static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null || client.isPaused()) {
            return;
        }
        clock++;
        Entity camera = client.getCameraEntity();
        if (camera == null) {
            return;
        }
        Vec3d eye = camera.getCameraPosVec(1.0F);
        boolean firstPerson = client.options.getPerspective().isFirstPerson();
        double rangeSquared = BleedingDripRules.RANGE_BLOCKS * BleedingDripRules.RANGE_BLOCKS;
        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            if (!player.isAlive() || player.isSpectator()
                    || (client.player != null && player.isInvisibleTo(client.player))
                    || player.squaredDistanceTo(eye) > rangeSquared) {
                continue;
            }
            boolean firstPersonCamera = firstPerson && player == camera;
            int phase = BleedingDripRules.phase(player.getUuid().getMostSignificantBits(),
                    player.getUuid().getLeastSignificantBits());
            for (BodyPart part : BodyPart.values()) {
                int tier = BodyConditions.bleedingTier(player, part);
                if (!BleedingDripRules.drips(tier, firstPersonCamera)
                        || !BleedingDripRules.dueThisTick(tier, clock, BleedingDripRules.partPhase(phase, part))) {
                    continue;
                }
                int drops = BleedingDripRules.dropsPerDrip(tier, RANDOM.nextInt(100));
                for (int i = 0; i < drops; i++) {
                    spawnDrop(world, player, part, firstPersonCamera);
                }
            }
        }
    }

    private static void spawnDrop(ClientWorld world, AbstractClientPlayerEntity player, BodyPart part,
            boolean firstPersonCamera) {
        double[] offset = BleedingDripRules.horizontalOffset(part, firstPersonCamera, player.getBodyYaw(),
                RANDOM.nextDouble(), RANDOM.nextDouble());
        double y = player.getY() + BleedingDripRules.startHeight(part, player.getHeight(), firstPersonCamera,
                RANDOM.nextDouble());
        double sideways = BleedingDripRules.SIDEWAYS_SPEED;
        world.addParticle(WatheBloodClient.BLOOD_PARTICLE, true,
                player.getX() + offset[0], y, player.getZ() + offset[1],
                (RANDOM.nextDouble() * 2.0 - 1.0) * sideways, -BleedingDripRules.DOWNWARD_SPEED,
                (RANDOM.nextDouble() * 2.0 - 1.0) * sideways);
    }

    /** Disconnect: the clock restarts (phases stay per player). / 断开连接：时钟重新开始（相位仍按玩家）。 */
    public static void reset() {
        clock = 0L;
    }
}
