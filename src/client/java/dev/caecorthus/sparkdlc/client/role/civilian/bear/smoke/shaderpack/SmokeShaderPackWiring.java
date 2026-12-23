package dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.shaderpack;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.compat.iris.IrisShaderPacks;
import dev.caecorthus.sparkdlc.client.net.ClientPlaySessions;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeClientState;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeVolumes;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.render.SmokeRenderer;
import dev.caecorthus.sparkdlc.client.render.entity.SecondaryWorldPass;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;

/**
 * Client wiring of BEAR smoke fairness when the ray-marched smoke may not be on screen. It began with Iris shader
 * packs; since a phone player's GL translation layer silently drew no smoke at all (2026-11-24) it also covers the
 * game without a pack:
 * <ul>
 *   <li>{@code WorldRenderEvents.START} of each main-view world render latches whether the billboard fallback must
 *   draw: under a pack while the after-final-pass smoke ({@link SmokeShaderPackBridge}, driven by
 *   {@code SmokeIrisFinalPassMixin}) did not work in the previous frame, without a pack until the ray march has drawn
 *   a frame with no exception and no GL error ({@link SmokeRenderer#proven()}), and always while the player's smoke
 *   setting resolves to simple smoke ({@link SmokeRenderer#simpleSmoke()}: chosen, or {@code AUTO} on a phone or a
 *   GLES translation layer, where the march can fail without any error);</li>
 *   <li>{@code WorldRenderEvents.AFTER_ENTITIES}: while it must, {@link SmokeBillboards} draws the smoke through the
 *   vanilla translucent entity layer (the pack's own entity program under a pack; fail closed);</li>
 *   <li>end of each client tick: {@link SmokeEntityOcclusion} recomputes which entities are behind smoke, for the
 *   {@code hasOutline} veto, with or without a pack;</li>
 *   <li>login, disconnect and resource reload reset all of it.</li>
 * </ul>
 * Client-only presentation; reads {@code SmokeClientState} and {@code SmokeVolumes} only.
 * 射线步进的烟雾可能没有画上屏幕时 BEAR 烟雾公平性的客户端接线。最初只为 Iris 光影包而设；自从一位手机玩家的 GL 转译层
 * 静默地完全画不出烟（2026-11-24），没有光影包时也同样生效：每次主画面世界渲染的 {@code WorldRenderEvents.START} 锁存
 * 公告板兜底是否必须绘制——开光影包时为上一帧“最终处理之后的烟雾”（{@link SmokeShaderPackBridge}，由
 * {@code SmokeIrisFinalPassMixin} 驱动）不正常，未开光影包时为光线步进尚未无异常、无 GL 错误地画完一帧
 * （{@link SmokeRenderer#proven()}），玩家的烟雾设置解析为简易烟雾时（{@link SmokeRenderer#simpleSmoke()}：手动选择，或在手机、
 * GLES 转译层上的 {@code AUTO}，那里步进可能毫无错误地失败）则始终绘制；
 * {@code WorldRenderEvents.AFTER_ENTITIES}：必须绘制时由 {@link SmokeBillboards} 通过原版半透明实体图层画烟（开光影包时由光影包
 * 自己的实体程序绘制；失败即遮挡）；每个客户端 tick 结束时 {@link SmokeEntityOcclusion} 重新计算哪些实体在烟后，供
 * {@code hasOutline} 否决使用，有无光影包皆然；登录、断线与资源重载时全部重置。纯客户端展示；只读取
 * {@code SmokeClientState} 与 {@code SmokeVolumes}。
 */
public final class SmokeShaderPackWiring {
    private static final Identifier RELOAD_LISTENER_ID = SparkDLC.id("bear_smoke_shader_pack");
    private static boolean registered;
    private static boolean fallback;

    private SmokeShaderPackWiring() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        WorldRenderEvents.START.register(context -> {
            if (!SecondaryWorldPass.isActive()) {
                boolean shaderPack = IrisShaderPacks.inUseOrUnknown();
                SmokeShaderPackBridge.onMainWorldPassStart();
                fallback = SmokeRenderer.simpleSmoke()
                        || (shaderPack ? !SmokeShaderPackBridge.primaryHealthy() : !SmokeRenderer.proven());
                // The billboards cannot show bullet tunnels, so outlines must not see through them either (WP5).
                // 公告板显示不了子弹通道，描边也就不能透过通道（WP5）。
                SmokeVolumes.showTunnels(!fallback);
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            if (fallback && !SmokeClientState.isEmpty()) {
                SmokeBillboards.render(context);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> SmokeEntityOcclusion.tick(client, fallback));
        ClientLoginConnectionEvents.INIT.register((handler, client) -> client.execute(SmokeShaderPackWiring::reset));
        ClientPlaySessions.registerClientThreadReset(SmokeShaderPackWiring::reset);
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public Identifier getFabricId() {
                        return RELOAD_LISTENER_ID;
                    }

                    @Override
                    public void reload(ResourceManager manager) {
                        reset();
                    }
                });
    }

    private static void reset() {
        SmokeShaderPackBridge.reset();
        SmokeBillboards.reset();
        SmokeEntityOcclusion.clear();
    }
}
