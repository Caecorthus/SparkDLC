package dev.caecorthus.sparkdlc.client.navigation;

import dev.caecorthus.sparkdlc.client.sabotage.BlackoutSightClient;
import dev.caecorthus.sparkdlc.navigation.NavigationStatus;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
/**
 * Owner-only gold guidance: each wave eases six metres ahead of the current player over three seconds,
 * then leaves a short quiet gap before starting again. The route remains server-authored.
 * 仅本人可见的金色引导：每波在三秒内缓慢推进到玩家前方约六米，短暂停顿后重新从当前位置发出。
 */
public final class TaskNavigationParticles {
    /** Vivid warm gold throughout the wave, without the muddy dark-gold particles. / 整波使用鲜明暖金色，不再混入暗金粒子。 */
    private static final DustParticleEffect GUIDE_DUST =
            new DustParticleEffect(new Vector3f(1.0F, 0xE4 / 255f, 0x5C / 255f), 1.15F);
    private static final double WAVE_LENGTH = 6.0;
    private static final double LIFT = 0.24;
    private static final int EMIT_INTERVAL_TICKS = 2;
    private static final int PINCH_MIN = 2, PINCH_SPAN = 2;
    private static final int WAVE_TICKS = 60;
    private static final int GAP_TICKS = 10;
    private static final double JITTER = 0.12;
    private static final double RISE = 0.006;
    private static int waveTick;
    private static int pauseTicks;
    private static long waveRouteGeneration = Long.MIN_VALUE;
    private static int emitCountdown;
    /**
     * The trail's own dust still alive, so a blackout or a session reset can remove exactly these and nothing else.
     * 仍存活的导航粉尘，使停电或会话重置能恰好移除它们而不波及其他粒子。
     */
    private static final List<Particle> LIVE_PARTICLES = new ArrayList<>();

    private TaskNavigationParticles() {
    }

    /** Clears the current wave with the navigation session. / 随导航会话清除当前一波。 */
    public static void reset() {
        clearParticles();
        waveTick = 0;
        pauseTicks = 0;
        waveRouteGeneration = Long.MIN_VALUE;
        emitCountdown = 0;
    }

    /** Clears navigation particles, preserving other effects. / 清除导航自身的粒子，其他世界效果保留。 */
    private static void clearParticles() {
        for (Particle particle : LIVE_PARTICLES) particle.markDead();
        LIVE_PARTICLES.clear();
    }

    /**
     * Emits only soft golden dust; cycle time stays constant while the player moves.
     * 只生成柔和的金色粉尘；玩家移动时一波的周期保持不变。
     */
    public static void tick(MinecraftClient client) {
        LIVE_PARTICLES.removeIf(particle -> !particle.isAlive());
        if (!shouldEmit(client)) {
            // Only a blackout removes dust already in the air (within this tick of its sync packet); a re-search, an
            // arrival or a special state just stops the emitter and lets the last dust fade as it always did.
            // 只有停电会移除已在空中的粉尘（在其同步包到达的当刻内）；重新寻路、到达或特殊状态只停止生成，让最后的
            // 粉尘照常淡出。
            if (BlackoutSightClient.isBlackoutActive()) clearParticles();
            return;
        }
        ClientWorld world = client.world;
        double headArc = advanceWave(NavigationSession.projectionArc,
                NavigationSession.pathCumulative[NavigationSession.pathCumulative.length - 1]);
        if (Double.isNaN(headArc)) return;
        if (--emitCountdown <= 0) {
            emitCountdown = EMIT_INTERVAL_TICKS;
            Vec3d point = NavigationPath.at(NavigationSession.snapshotPath, NavigationSession.pathCumulative, headArc);
            if (point != null) {
                var random = world.random;
                int count = PINCH_MIN + random.nextInt(PINCH_SPAN);
                for (int i = 0; i < count; i++) {
                    // Always spawned, straight through the particle manager (which also hands back the particle
                    // to track): the world's plain overload drops every particle on Particles = Minimal and about a
                    // third on Decreased, and the trail is the guide the player switched on.
                    // 直接经粒子管理器始终生成（同时取回粒子以便追踪）：世界的普通重载在粒子设置为“最少”时全部丢弃、
                    // “减少”时约丢弃三分之一，而这条粒子引导正是玩家主动开启的指引。
                    Particle particle = client.particleManager.addParticle(GUIDE_DUST,
                            point.x + (random.nextDouble() - 0.5) * JITTER,
                            point.y + LIFT + random.nextDouble() * 0.08,
                            point.z + (random.nextDouble() - 0.5) * JITTER,
                            0.0, RISE, 0.0);
                    if (particle != null) LIVE_PARTICLES.add(particle);
                }
            }
        }
    }

    /**
     * Advances the same clock used by the emitter, independently of rendering. Returns the arc of the wave's head,
     * or NaN during the gap between waves and when the route is too short to show one.
     * 推进生成器所用的同一时钟，与渲染无关。返回本波前端的弧长；两波之间的停顿期，或路线短到无法显示一波时返回 NaN。
     */
    static double advanceWave(double projection, double total) {
        if (waveRouteGeneration != NavigationSession.trailGeneration) {
            waveRouteGeneration = NavigationSession.trailGeneration;
            waveTick = 0;
            pauseTicks = 0;
            emitCountdown = 0;
        }
        if (pauseTicks > 0) {
            pauseTicks--;
            return Double.NaN;
        }
        double ahead = Math.min(WAVE_LENGTH, Math.max(0.0, total - projection));
        if (ahead <= 0.05) return Double.NaN;
        double headArc = projection + ahead * (++waveTick / (double) WAVE_TICKS);
        if (waveTick >= WAVE_TICKS) {
            waveTick = 0;
            pauseTicks = GAP_TICKS;
        }
        return headArc;
    }

    /**
     * The emission gate: the server must be following with a route in this dimension, the projection cache fresh, no
     * blackout over this world, and the local player out of every special state (the true Blind role, a blindness effect, death, feigned death in
     * spectator mode, a remote viewpoint camera). Screens and F1 do not matter here: the trail is world content, not
     * HUD.
     * 生成门槛：服务端必须处于带路线的 FOLLOWING 且路线属于当前维度，投影缓存新鲜，本世界没有停电，本地玩家不在任何特殊状态（真正的
     * 盲人职业、失明效果、死亡、旁观模式下的假死、远程视点镜头）中。打开界面与 F1 与此无关：粒子流是世界内容，
     * 而不是 HUD。
     */
    private static boolean shouldEmit(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null || !NavigationSession.hasSnapshot || !NavigationSession.projectionFresh
                || BlackoutSightClient.isBlackoutActive()) {
            return false;
        }
        if (!NavigationSession.snapshotEnabled || NavigationSession.snapshotStatus != NavigationStatus.FOLLOWING) {
            return false;
        }
        if (NavigationSession.snapshotPath.size() < 2) {
            return false;
        }
        if (NavigationSession.snapshotWorld == null
                || !NavigationSession.snapshotWorld.equals(world.getRegistryKey().getValue())) {
            return false;
        }
        return !player.isSpectator()
                && player.isAlive()
                && !player.hasStatusEffect(StatusEffects.BLINDNESS)
                && !BlindRules.isBlind(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))
                && client.getCameraEntity() == player;
    }
}
