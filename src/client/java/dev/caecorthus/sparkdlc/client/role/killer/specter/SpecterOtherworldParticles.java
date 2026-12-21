package dev.caecorthus.sparkdlc.client.role.killer.specter;

import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterParticles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

/**
 * Yin-realm particles around every living player during the Otherworld, spawned client-side near the local player
 * only: a few sparse soul-fire flames around eye height and slowly falling joss paper
 * ({@code sparkdlc:joss_paper}) just overhead. For a kind Specter, white sparks rise through falling gold flecks.
 * Both looks spawn only in air blocks, with a hard per-tick cap and a bounded number of position attempts,
 * so cramped rooms get fewer particles instead of more work.
 * 里世界期间每个存活玩家周围的「阴间」粒子，仅在本地玩家附近由客户端生成：眼睛高度附近稀疏的几点灵魂火，以及头顶缓缓飘落的纸钱
 * （{@code sparkdlc:joss_paper}）。善良幽魂则是白色星火从金色落屑中升起。
 * 两种效果都只在空气方块中生成，每 tick 有硬上限且位置尝试次数有界，因此狭窄房间只会少生成，不会多做工。
 */
public final class SpecterOtherworldParticles {
    private static final int SOUL_FIRE_PER_TICK = 3;
    private static final int SOUL_FIRE_ATTEMPTS = 8;
    private static final double SOUL_FIRE_RADIUS = 12.0D;
    /** Vertical spread above and below the eye height. / 眼睛高度上下的垂直范围。 */
    private static final double SOUL_FIRE_EYE_SPREAD = 3.0D;
    private static final int JOSS_PAPER_PER_TICK = 2;
    private static final int JOSS_PAPER_ATTEMPTS = 6;
    private static final double JOSS_PAPER_RADIUS = 9.0D;
    /** Spawn height range above the player's feet. / 相对玩家脚部的生成高度范围。 */
    private static final double JOSS_PAPER_MIN_HEIGHT = 0.5D;
    private static final double JOSS_PAPER_MAX_HEIGHT = 3.5D;
    /** Largest horizontal drift per axis, in blocks per tick. / 每轴最大水平漂移（格/刻）。 */
    private static final double JOSS_PAPER_DRIFT = 0.006D;
    /** Keep bright motes clear of the camera. / 避免亮点贴脸生成。 */
    private static final double KIND_MIN_RADIUS = 1.5D;
    /** Vanilla WaxOnFactory scales vertical speed by 0.01 and drift by 0.005. / 原版涂蜡粒子将垂直速度乘 0.01，水平乘 0.005。 */
    private static final double GOLD_FALL = -0.025D / 0.01D;
    private static final double GOLD_DRIFT = JOSS_PAPER_DRIFT / 0.005D;
    private static boolean registered;

    private SpecterOtherworldParticles() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(SpecterOtherworldParticles::tick);
    }

    private static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null) {
            return;
        }
        SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(world);
        if (!GameWorldComponent.KEY.get(world).isRunning()
                || !otherworld.isActive()
                || !GameFunctions.isPlayerPlayingAndAlive(player)
                || player.isSpectator()) {
            return;
        }
        boolean kind = otherworld.isKind();
        Random random = world.random;
        BlockPos.Mutable probe = new BlockPos.Mutable();
        int spawned = 0;
        for (int attempt = 0; attempt < SOUL_FIRE_ATTEMPTS && spawned < SOUL_FIRE_PER_TICK; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double distance = Math.sqrt(random.nextDouble()) * SOUL_FIRE_RADIUS;
            double x = player.getX() + Math.cos(angle) * distance;
            double z = player.getZ() + Math.sin(angle) * distance;
            double y = player.getEyeY() + (random.nextDouble() * 2.0D - 1.0D) * SOUL_FIRE_EYE_SPREAD;
            if ((kind && distance < KIND_MIN_RADIUS) || !isAir(world, probe, x, y, z)) {
                continue;
            }
            world.addParticle(
                    kind ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME,
                    x,
                    y,
                    z,
                    (random.nextDouble() - 0.5D) * 0.02D,
                    (kind ? 0.03D : 0.01D) + random.nextDouble() * 0.02D,
                    (random.nextDouble() - 0.5D) * 0.02D
            );
            spawned++;
        }
        spawned = 0;
        double drift = kind ? GOLD_DRIFT : JOSS_PAPER_DRIFT;
        for (int attempt = 0; attempt < JOSS_PAPER_ATTEMPTS && spawned < JOSS_PAPER_PER_TICK; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double distance = Math.sqrt(random.nextDouble()) * JOSS_PAPER_RADIUS;
            double x = player.getX() + Math.cos(angle) * distance;
            double z = player.getZ() + Math.sin(angle) * distance;
            double y = player.getY() + JOSS_PAPER_MIN_HEIGHT
                    + random.nextDouble() * (JOSS_PAPER_MAX_HEIGHT - JOSS_PAPER_MIN_HEIGHT);
            if ((kind && distance < KIND_MIN_RADIUS) || !isAir(world, probe, x, y, z)) {
                continue;
            }
            // Only the gold flecks need downward velocity. The paper sets its own fall speed.
            // 仅金屑需要向下的初速度。纸钱自行决定下落速度。
            world.addParticle(
                    kind ? ParticleTypes.WAX_ON : SpecterParticles.jossPaper(),
                    x,
                    y,
                    z,
                    (random.nextDouble() * 2.0D - 1.0D) * drift,
                    kind ? GOLD_FALL : 0.0D,
                    (random.nextDouble() * 2.0D - 1.0D) * drift
            );
            spawned++;
        }
    }

    private static boolean isAir(ClientWorld world, BlockPos.Mutable probe, double x, double y, double z) {
        return world.getBlockState(probe.set(x, y, z)).isAir();
    }
}
