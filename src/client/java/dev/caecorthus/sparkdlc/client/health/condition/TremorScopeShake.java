package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.client.compat.tacz.TaczLocalAim;
import dev.caecorthus.sparkdlc.client.scope.ScopeClient;
import dev.caecorthus.sparkdlc.client.scope.ScopeProfile;
import dev.caecorthus.sparkdlc.client.scope.ScopeRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;

/**
 * Client state of the Tremor scope shake ({@link TremorShakeRules}): a client-tick clock and the fade envelope,
 * advanced once per client tick (active while the local player has the {@code tremor} effect and either
 * {@link ScopeClient#isScoped()} or, with TACZ Refabricated installed, aims down the sights of a TACZ gun:
 * {@link TaczLocalAim}), read per frame by {@code TremorScopeShakeCameraMixin}, with the FOV multiplier of the active
 * scope or TACZ sight sampled at the same ticks (kept while the shake fades out after scoping out). One of the mod's
 * own scopes comes first; the two cannot be active together, a scope needs its own item in the main hand. Reads have
 * no side effect, so the two {@code tiltViewWhenHurt} calls of a frame agree. Presentation only: nothing is sent or
 * synced, and TACZ's aim, spread and recoil are not touched.
 * 战栗开镜抖动（{@link TremorShakeRules}）的客户端状态：一个客户端 tick 时钟与渐变包络，每个客户端 tick 推进一次（本地玩家带有
 * {@code tremor} 效果，并且 {@link ScopeClient#isScoped()}，或在装有 TACZ Refabricated 时正用 TACZ 枪械举枪瞄准
 * （{@link TaczLocalAim}）时激活），由 {@code TremorScopeShakeCameraMixin} 每帧读取；当前瞄准镜或 TACZ 瞄具的
 * FOV 乘数在同样的 tick 采样（退出开镜后抖动渐隐期间保留上次的值）。本模组自己的瞄准镜优先；两者不会同时生效，瞄准镜需要
 * 主手拿着它自己的物品。读取没有副作用，所以一帧内两次 {@code tiltViewWhenHurt} 调用结果一致。仅为表现：不发送也不同步任何
 * 内容，也不改动 TACZ 的瞄准、散布与后坐力。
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
        boolean aiming = false;
        // Tremor is asked first: without it nothing is sampled, and TACZ is not asked at all.
        // 先判断战栗：没有战栗时不采样，也完全不询问 TACZ。
        if (trembles(client.player)) {
            ScopeProfile scope = ScopeClient.activeProfile();
            if (scope != null) {
                aiming = true;
                fovMultiplier = ScopeRules.zoomFactor(scope.fovMultiplier());
            } else {
                float magnification = TaczLocalAim.magnification(client.player);
                if (magnification != TaczLocalAim.NOT_AIMING) {
                    aiming = true;
                    fovMultiplier = TremorShakeRules.magnificationFovMultiplier(magnification);
                }
            }
        }
        envelope = TremorShakeRules.stepEnvelope(envelope, aiming);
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
