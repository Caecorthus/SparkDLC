package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.client.scope.ScopeClient;
import dev.caecorthus.sparkdlc.client.scope.ScopeProfile;
import dev.caecorthus.sparkdlc.client.scope.ScopeRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;

/**
 * Client state of the Tremor scope shake ({@link TremorShakeRules}): a client-tick clock and the fade envelope,
 * advanced once per client tick (active while the local player has the {@code tremor} effect and
 * {@link ScopeClient#isScoped()}), read per frame by {@code TremorScopeShakeCameraMixin}, with the active scope's FOV
 * multiplier sampled at the same ticks (kept while the shake fades out after scoping out). Reads have no side effect,
 * so the two {@code tiltViewWhenHurt} calls of a frame agree. Presentation only: nothing is sent or synced.
 * 战栗开镜抖动（{@link TremorShakeRules}）的客户端状态：一个客户端 tick 时钟与渐变包络，每个客户端 tick 推进一次（本地玩家带有
 * {@code tremor} 效果且 {@link ScopeClient#isScoped()} 时激活），由 {@code TremorScopeShakeCameraMixin} 每帧读取；当前瞄准镜的
 * FOV 乘数在同样的 tick 采样（退出开镜后抖动渐隐期间保留上次的值）。读取没有副作用，
 * 所以一帧内两次 {@code tiltViewWhenHurt} 调用结果一致。仅为表现：不发送也不同步任何内容。
 */
public final class TremorScopeShake {
    private static long clock;
    private static float previousEnvelope;
    private static float envelope;
    private static float previousFovMultiplier = 1.0F;
    private static float fovMultiplier = 1.0F;

    private TremorScopeShake() {
    }

    /** End of client tick. / 客户端 tick 末。 */
    public static void tick(MinecraftClient client) {
        clock++;
        previousEnvelope = envelope;
        previousFovMultiplier = fovMultiplier;
        ScopeProfile scope = ScopeClient.activeProfile();
        if (scope != null) {
            fovMultiplier = ScopeRules.zoomFactor(scope.fovMultiplier());
        }
        envelope = TremorShakeRules.stepEnvelope(envelope, scope != null && trembles(client.player));
    }

    private static boolean trembles(ClientPlayerEntity player) {
        return player != null && player.isAlive() && !player.isSpectator()
                && player.hasStatusEffect(BodyConditionEffects.tremor());
    }

    /**
     * Camera mixin: the shake to add this frame, in world degrees, scaled by the envelope only. It ignores vanilla's
     * Distortion Effects slider (owner 2026-12-05): Tremor is a game state, not a screen effect, so it cannot be turned
     * off. / 镜头 mixin：本帧要追加的抖动（世界角度，度），只按包络缩放。它无视原版“视觉扭曲效果”滑块（所有者 2026-12-05）：
     * 战栗是游戏状态而不是屏幕效果，因此不能被关闭。
     */
    public static TremorShakeRules.Angles currentAngles(float tickDelta) {
        float strength = MathHelper.lerp(tickDelta, previousEnvelope, envelope);
        if (strength <= 0.0F) {
            return TremorShakeRules.Angles.ZERO;
        }
        float zoom = MathHelper.lerp(tickDelta, previousFovMultiplier, fovMultiplier);
        return TremorShakeRules.shake(clock + tickDelta, zoom).scaled(strength);
    }

    /** Disconnect and join: the envelope starts at rest. / 断开连接与加入时：包络从静止开始。 */
    public static void reset() {
        previousEnvelope = 0.0F;
        envelope = 0.0F;
        previousFovMultiplier = 1.0F;
        fovMultiplier = 1.0F;
    }
}
