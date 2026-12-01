package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.render.ManagedPostEffect;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * The client half of the body conditions ({@code health.condition}), registered once from {@code SparkDLCClient}:
 * the Pain screen sharpening ({@link PainSharpenRenderer}, drawn from {@code WorldPostEffectsMixin}). It only reacts
 * to the {@code pain} effect the server syncs to the local player, which it only gives while health mode applies.
 * 伤病状态（{@code health.condition}）的客户端部分，由 {@code SparkDLCClient} 注册一次：疼痛画面锐化（{@link PainSharpenRenderer}，
 * 由 {@code WorldPostEffectsMixin} 绘制）。它只响应服务端同步给本地玩家的 {@code pain} 效果，而服务端只在部位血量模式生效时给出它。
 */
public final class BodyConditionClient {
    private static boolean registered;

    private BodyConditionClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PainSharpenRenderer.tick(client);
        });
        ManagedPostEffect.registerLifecycle(SparkDLC.id("body_pain_sharpen"),
                PainSharpenRenderer::reset, PainSharpenRenderer::reset, PainSharpenRenderer::close);
    }
}
