package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import wathe_blood.WatheBloodClient;
import wathe_blood.particle.BloodParticle;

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
 *
 * <p>The stains are cleared with the round. Blood - Wathe keeps a corpse's blood only while the corpse is in the
 * client world, and Wathe discards every corpse when a round ends, but a drip has no corpse: on its own it would stay
 * for the particle's whole life (24000 ticks, 20 minutes) and carry over into the next round. So the drips are filed
 * under {@link #STAIN_OWNER_ID} in Blood - Wathe's per-body particle index, and that id is cleared whenever the round
 * starts or stops running ({@code GameWorldComponent#isRunning}: ACTIVE or STOPPING).
 * 血迹随回合清除。Blood - Wathe 只在尸体仍在客户端世界中时保留其血迹，而 Wathe 在回合结束时会移除所有尸体；但血滴没有所属
 * 尸体：放任不管的话它会存活粒子的整个寿命（24000 刻，20 分钟），并带进下一回合。因此血滴登记在 Blood - Wathe 按尸体索引
 * 粒子的表中、编号为 {@link #STAIN_OWNER_ID}，每当回合开始或停止运行（{@code GameWorldComponent#isRunning}：ACTIVE 或
 * STOPPING）时清除该编号。</p>
 */
public final class BleedingDrips {
    private static final Random RANDOM = Random.create();
    /**
     * The body id the drips are filed under in Blood - Wathe's particle index ({@code BloodParticle#setPendingBodyId}).
     * Entity ids are positive and -1 means "no body", so no corpse ever has this one.
     * 血滴在 Blood - Wathe 粒子索引（{@code BloodParticle#setPendingBodyId}）中登记所用的尸体编号。实体编号均为正数，-1 表示
     * “无尸体”，因此不会有尸体用到这个编号。
     */
    static final int STAIN_OWNER_ID = Integer.MIN_VALUE;
    private static long clock;
    /** Whether the round was running at the last tick; null until the first one of a connection. / 上一刻回合是否在运行；每次连接的第一刻之前为 null。 */
    private static Boolean roundRunning;

    private BleedingDrips() {
    }

    /** End of client tick. / 客户端 tick 末。 */
    public static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null) {
            return;
        }
        watchRound(world);
        if (client.isPaused()) {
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
        // Every particle built until the finally is filed under STAIN_OWNER_ID; addParticle builds it at once.
        // 到 finally 之前构建的每个粒子都登记在 STAIN_OWNER_ID 下；addParticle 会当场构建粒子。
        BloodParticle.setPendingBodyId(STAIN_OWNER_ID);
        try {
            spawnDrips(client, world, camera, eye, firstPerson, rangeSquared);
        } finally {
            BloodParticle.clearPendingBodyId();
        }
    }

    private static void spawnDrips(MinecraftClient client, ClientWorld world, Entity camera, Vec3d eye,
            boolean firstPerson, double rangeSquared) {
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

    /**
     * Clears the drip stains when the round starts or stops running. The first tick of a connection only records the
     * state.
     * 回合开始或停止运行时清除血滴血迹。每次连接的第一刻只记录状态。
     */
    private static void watchRound(ClientWorld world) {
        boolean running = GameWorldComponent.KEY.get(world).isRunning();
        if (roundRunning != null && roundRunning != running) {
            clearStains();
        }
        roundRunning = running;
    }

    private static void clearStains() {
        BloodParticle.clearParticlesForBody(STAIN_OWNER_ID);
    }

    /**
     * Disconnect: the clock restarts (phases stay per player), and the stain index lets go of this connection's drips.
     * 断开连接：时钟重新开始（相位仍按玩家），血迹索引放开本次连接的血滴。
     */
    public static void reset() {
        clock = 0L;
        roundRunning = null;
        clearStains();
    }
}
