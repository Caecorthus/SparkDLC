package dev.caecorthus.sparkdlc.client.sabotage.linesight;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;

/**
 * Client wiring of the blackout line vision ({@link BlackoutLineSightView}): the frame decision at
 * {@code WorldRenderEvents.START}, the terrain depth capture at {@code BEFORE_ENTITIES}, the composite at {@code END},
 * and {@link BlackoutLineSightView#reset()} on login, join, disconnect and resource reload. The fog lift around
 * {@code setupTerrain} runs from {@code BlackoutLineSightFogMixin}.
 * 熄灯线条视野（{@link BlackoutLineSightView}）的客户端接线：{@code WorldRenderEvents.START} 做本帧判定，
 * {@code BEFORE_ENTITIES} 捕获地形深度，{@code END} 合成，并在登录、加入、断线与资源重载时调用
 * {@link BlackoutLineSightView#reset()}。{@code setupTerrain} 前后的雾抬高由 {@code BlackoutLineSightFogMixin} 执行。
 */
public final class BlackoutLineSightWiring {
    private static final Identifier RELOAD_LISTENER_ID = SparkDLC.id("blackout_line_sight");
    private static boolean registered;

    private BlackoutLineSightWiring() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        WorldRenderEvents.START.register(BlackoutLineSightView::beginFrame);
        WorldRenderEvents.BEFORE_ENTITIES.register(BlackoutLineSightView::captureTerrain);
        WorldRenderEvents.END.register(BlackoutLineSightView::composite);
        ClientLoginConnectionEvents.INIT.register((handler, client) -> BlackoutLineSightView.reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> BlackoutLineSightView.reset());
        // A proxy backend switch re-joins without a disconnect. / 代理切换后端时不会断线而是重新加入。
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> BlackoutLineSightView.reset());
        // Reload listeners apply on the render thread, where GL objects may be released.
        // 重载监听器在渲染线程执行，可在此安全释放 GL 对象。
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public Identifier getFabricId() {
                        return RELOAD_LISTENER_ID;
                    }

                    @Override
                    public void reload(ResourceManager manager) {
                        BlackoutLineSightView.reset();
                    }
                });
    }
}
