package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.client.scope.ScopeClient;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;

/**
 * Client state of the Tremor scope shake ({@link TremorShakeRules}): a client-tick clock and the fade envelope,
 * advanced once per client tick (active while the local player has the {@code tremor} effect and
 * {@link ScopeClient#isScoped()}), read per frame by {@code TremorScopeShakeCameraMixin}. Reads have no side effect,
 * so the two {@code tiltViewWhenHurt} calls of a frame agree. Presentation only: nothing is sent or synced.
 * 战栗开镜抖动（{@link TremorShakeRules}）的客户端状态：一个客户端 tick 时钟与渐变包络，每个客户端 tick 推进一次（本地玩家带有
 * {@code tremor} 效果且 {@link ScopeClient#isScoped()} 时激活），由 {@code TremorScopeShakeCameraMixin} 每帧读取。读取没有副作用，
 * 所以一帧内两次 {@code tiltViewWhenHurt} 调用结果一致。仅为表现：不发送也不同步任何内容。
 */
public final class TremorScopeShake {
    private static long clock;
    private static float previousEnvelope;
    private static float envelope;

    private TremorScopeShake() {
    }

    /** End of client tick. / 客户端 tick 末。 */
    public static void tick(MinecraftClient client) {
        clock++;
        previousEnvelope = envelope;
        envelope = TremorShakeRules.stepEnvelope(envelope, active(client.player));
    }

    private static boolean active(ClientPlayerEntity player) {
        return player != null && player.isAlive() && !player.isSpectator()
                && player.hasStatusEffect(BodyConditionEffects.tremor()) && ScopeClient.isScoped();
    }

    /**
     * Camera mixin: the shake to add this frame, in world degrees, scaled by the envelope and vanilla's Distortion
     * Effects slider. / 镜头 mixin：本帧要追加的抖动（世界角度，度），按包络与原版“视觉扭曲效果”滑块缩放。
     */
    public static TremorShakeRules.Angles currentAngles(float tickDelta) {
        float strength = MathHelper.lerp(tickDelta, previousEnvelope, envelope);
        if (strength <= 0.0F) {
            return TremorShakeRules.Angles.ZERO;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        float scale = strength * TremorShakeRules.accessibilityScale(
                client.options.getDistortionEffectScale().getValue());
        return TremorShakeRules.shake(clock + tickDelta).scaled(scale);
    }

    /** Disconnect and join: the envelope starts at rest. / 断开连接与加入时：包络从静止开始。 */
    public static void reset() {
        previousEnvelope = 0.0F;
        envelope = 0.0F;
    }
}
