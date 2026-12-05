package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.render.ManagedPostEffect;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/**
 * The client half of the body conditions ({@code health.condition}), registered once from {@code SparkDLCClient}:
 * the Pain view, sharpened with blurred screen edges ({@link PainVisionRenderer}, drawn from {@code WorldPostEffectsMixin}), the Tremor scope
 * shake, also while aiming a TACZ gun ({@link TremorScopeShake}, applied by {@code TremorScopeShakeCameraMixin}) and the blood drips of bleeding
 * players ({@link BleedingDrips}), and the status lines of the 装备 portrait's tooltip ({@link BodyConditionMarks}).
 * The first three only react to what the server syncs (the {@code pain} and {@code tremor}
 * effects of the local player, every player's bleeding tier of each part), which it only gives while health mode applies.
 * 伤病状态（{@code health.condition}）的客户端部分，由 {@code SparkDLCClient} 注册一次：疼痛视野：画面锐化、屏幕边缘模糊（{@link PainVisionRenderer}，
 * 由 {@code WorldPostEffectsMixin} 绘制）、战栗开镜抖动（用 TACZ 枪械瞄准时同样生效；{@link TremorScopeShake}，由 {@code TremorScopeShakeCameraMixin} 应用）
 * 、流血玩家的血滴（{@link BleedingDrips}），以及“装备”正面像提示框的状态行（{@link BodyConditionMarks}）。前三者都只响应服务端同步的内容（本地玩家的 {@code pain} 与 {@code tremor} 效果、
 * 每名玩家各部位的出血等级），而服务端只在部位血量模式生效时给出它们。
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
        BodyConditionMarks.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PainVisionRenderer.tick(client);
            TremorScopeShake.tick(client);
            BleedingDrips.tick(client);
        });
        ManagedPostEffect.registerLifecycle(SparkDLC.id("body_pain_vision"),
                PainVisionRenderer::reset, PainVisionRenderer::reset, PainVisionRenderer::close);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            TremorScopeShake.reset();
            BleedingDrips.reset();
        });
        // Also on JOIN: a proxy backend switch re-joins without a disconnect. / JOIN 时同样重置：代理切换后端时不会断线而是重新加入。
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> TremorScopeShake.reset());
    }
}
