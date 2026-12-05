package dev.caecorthus.sparkdlc.client.role.civilian.blind.render;

import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindPerceptionClientState;

import java.util.List;

/**
 * Where this frame's echo reveals a non-player entity (owner decision 2026-12-02). The Blind sees the line art of every
 * block of the map at all times, but a corpse, a dropped item or any other non-player entity still shows only where a
 * sound reveals it, exactly as before. The captured depth holds whatever the world pass drew, so such an entity is
 * kept out of the frame unless its box reaches a place the echo shader lights: a live pulse's sphere (the shader's
 * {@code pulseReveal}, same front, fade and rim) or the {@link #PLAYER_REVEAL_RADIUS} around a perceived body (the
 * shader's {@code playerReveal}). Both falls off with distance, so the box's nearest point decides. Pure: filled once
 * per frame at {@code WorldRenderEvents.START} by {@link BlindEchoView#beginFrame} and asked per entity by the
 * {@code WorldRenderer#renderEntity} veto ({@code BlindClientGates.hidesEntity}).
 * 本帧回声在何处显出非玩家实体（所有者决定 2026-12-02）。盲人始终能看到地图上所有方块的线稿，但尸体、掉落物和其他非玩家
 * 实体仍然只在声音照到的地方显示，与之前完全一致。捕获的深度包含世界 pass 画出的一切，因此这类实体只有在其碰撞箱触及回声
 * 着色器会点亮的位置时才进入画面：有效脉冲的球体（着色器的 {@code pulseReveal}，波前、淡出与边缘衰减相同），或被感知身体
 * 周围 {@link #PLAYER_REVEAL_RADIUS} 格（着色器的 {@code playerReveal}）。两者都随距离减弱，所以由碰撞箱最近的点决定。
 * 纯逻辑：由 {@link BlindEchoView#beginFrame} 在 {@code WorldRenderEvents.START} 每帧填充一次，并由
 * {@code WorldRenderer#renderEntity} 否决（{@code BlindClientGates.hidesEntity}）逐实体查询。
 */
public final class BlindEchoReveal {
    /**
     * A pulse reveals an entity above this level, the cut the shader used for its lines before the map was always
     * drawn ({@code reveal > 0.003}). / 脉冲在高于此值时显出实体，即地图始终绘制之前着色器画线所用的阈值。
     */
    public static final float REVEAL_EPSILON = 0.003f;
    /** {@code PLAYER_REVEAL_RADIUS} in {@code sparkdlc_blind_echo.fsh}. / 着色器中的 {@code PLAYER_REVEAL_RADIUS}。 */
    public static final float PLAYER_REVEAL_RADIUS = 1.3f;
    /** Pulse fields: x, y, z, radius, age s, duration s, expand s. / 脉冲字段：x、y、z、半径、已过秒数、持续秒数、扩张秒数。 */
    private static final int PULSE_STRIDE = 7;
    private static final int BODY_STRIDE = 3;

    private final double[] pulses = new double[BlindEchoUniforms.MAX_PULSES * PULSE_STRIDE];
    private final double[] bodies = new double[BlindEchoUniforms.MAX_PLAYERS * BODY_STRIDE];
    private int pulseCount;
    private int bodyCount;

    /** Nothing is revealed: every non-player entity stays out of the frame. / 不显出任何东西：所有非玩家实体都不进入画面。 */
    public void clear() {
        pulseCount = 0;
        bodyCount = 0;
    }

    /**
     * Keeps the pulses the shader gets this frame: the newest {@link BlindEchoUniforms#MAX_PULSES} of the live ones,
     * as {@link BlindEchoUniforms#packPulses} keeps them, with their age at {@code nowNanos}.
     * 保留本帧着色器拿到的脉冲：与 {@link BlindEchoUniforms#packPulses} 相同，取仍有效脉冲中最新的
     * {@link BlindEchoUniforms#MAX_PULSES} 个，年龄按 {@code nowNanos} 计。
     */
    public void setPulses(List<BlindPerceptionClientState.Pulse> active, long nowNanos) {
        pulseCount = 0;
        int first = Math.max(0, active.size() - BlindEchoUniforms.MAX_PULSES);
        for (int i = first; i < active.size(); i++) {
            BlindPerceptionClientState.Pulse pulse = active.get(i);
            if (pulse == null || pulse.isExpired(nowNanos)) {
                continue;
            }
            int offset = pulseCount * PULSE_STRIDE;
            pulses[offset] = pulse.x();
            pulses[offset + 1] = pulse.y();
            pulses[offset + 2] = pulse.z();
            pulses[offset + 3] = Math.max(0.0f, pulse.radius());
            pulses[offset + 4] = pulse.ageSeconds(nowNanos);
            pulses[offset + 5] = pulse.durationSeconds();
            pulses[offset + 6] = BlindEchoUniforms.expandSeconds(pulse.kind(), pulse.durationSeconds());
            pulseCount++;
        }
    }

    /**
     * Adds a perceived body centre (world coordinates); at most {@link BlindEchoUniforms#MAX_PLAYERS}, like the shader.
     * 添加一个被感知身体的中心（世界坐标）；与着色器一样至多 {@link BlindEchoUniforms#MAX_PLAYERS} 个。
     */
    public void addBody(double x, double y, double z) {
        if (bodyCount >= BlindEchoUniforms.MAX_PLAYERS) {
            return;
        }
        int offset = bodyCount * BODY_STRIDE;
        bodies[offset] = x;
        bodies[offset + 1] = y;
        bodies[offset + 2] = z;
        bodyCount++;
    }

    /**
     * Whether the echo shader lights any point of the box this frame. / 本帧回声着色器是否点亮该碰撞箱内的任一点。
     */
    public boolean reveals(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        for (int i = 0; i < bodyCount; i++) {
            int o = i * BODY_STRIDE;
            if (distanceToBox(bodies[o], bodies[o + 1], bodies[o + 2], minX, minY, minZ, maxX, maxY, maxZ)
                    < PLAYER_REVEAL_RADIUS) {
                return true;
            }
        }
        for (int i = 0; i < pulseCount; i++) {
            int o = i * PULSE_STRIDE;
            double distance = distanceToBox(pulses[o], pulses[o + 1], pulses[o + 2],
                    minX, minY, minZ, maxX, maxY, maxZ);
            if (pulseReveal(pulses[o + 3], pulses[o + 4], pulses[o + 5], pulses[o + 6], distance) > REVEAL_EPSILON) {
                return true;
            }
        }
        return false;
    }

    /**
     * One pulse's reveal at {@code distance} from its centre, exactly as {@code pulseReveal} in
     * {@code sparkdlc_blind_echo.fsh} computes it (it never grows with distance).
     * 距脉冲中心 {@code distance} 处的 reveal，与 {@code sparkdlc_blind_echo.fsh} 中 {@code pulseReveal} 的算法完全一致
     * （随距离只减不增）。
     */
    public static double pulseReveal(double radius, double age, double duration, double expand, double distance) {
        duration = Math.max(duration, 0.001);
        expand = Math.max(expand, 0.001);
        double grow = Math.clamp(age / expand, 0.0, 1.0);
        double front = radius * (1.0 - (1.0 - grow) * (1.0 - grow));
        double inside = 1.0 - smoothstep(front - 0.6, front, distance);
        double fade = 1.0 - smoothstep(Math.max(expand, duration * 0.4), duration, age);
        double rim = mix(1.0, 0.6, smoothstep(radius * 0.6, radius, distance));
        return inside * fade * rim;
    }

    /** Distance from a point to the nearest point of a box (0 inside). / 点到碰撞箱最近点的距离（在内部为 0）。 */
    public static double distanceToBox(double x, double y, double z, double minX, double minY, double minZ,
                                       double maxX, double maxY, double maxZ) {
        double dx = Math.max(Math.max(minX - x, 0.0), x - maxX);
        double dy = Math.max(Math.max(minY - y, 0.0), y - maxY);
        double dz = Math.max(Math.max(minZ - z, 0.0), z - maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** GLSL {@code smoothstep}, including its edge0 == edge1 step. / GLSL 的 {@code smoothstep}（含两端相等时的阶跃）。 */
    static double smoothstep(double edge0, double edge1, double x) {
        if (edge1 == edge0) {
            return x < edge0 ? 0.0 : 1.0;
        }
        double t = Math.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double mix(double a, double b, double t) {
        return a + (b - a) * t;
    }
}
