package dev.caecorthus.sparkdlc.client.item.noose;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.client.render.ManagedPostEffect;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;

/**
 * Client hub of the Noose (套绳, 二阶堂希罗's shop item); presentation only, the server owns every rule. The one line in
 * {@code SparkDLCClient} calls {@link #register()}. Pieces: the procedural renderer, the per-tick state read, the
 * thrown noose's flying item, the killer-faction instinct outline, the victim / rescuer HUD lines and the victim's screen effect with its lifecycle.
 * The hanged pose, the suppressed dismount hint, the screen-effect call and its HUD fallback are mixins
 * ({@code client.mixin.item.noose}, {@code client.mixin.render.WorldPostEffectsMixin}).
 * 套绳（二阶堂希罗的商店道具）的客户端注册中心；仅表现，全部规则由服务端负责。{@code SparkDLCClient} 中唯一的一行调用
 * {@link #register()}。组成：程序化渲染器、飞行中投掷套绳的物品图标、每 tick 的状态读取、杀手阵营的本能描边、受害者与解救者的 HUD 行，以及受害者的
 * 画面效果及其生命周期。吊起姿势、屏蔽下车提示、画面效果的调用点及其 HUD 回退由 mixin 完成
 * （{@code client.mixin.item.noose}、{@code client.mixin.render.WorldPostEffectsMixin}）。
 */
public final class NooseClientModule {
    private static boolean registered;

    private NooseClientModule() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        EntityRendererRegistry.register(SparkDlcEntities.noose(), NooseEntityRenderer::new);
        // A thrown noose in flight is drawn as its item, like every other thrown item.
        // 飞行中的投掷套绳与其他投掷物品一样绘制为物品图标。
        EntityRendererRegistry.register(SparkDlcEntities.nooseProjectile(), FlyingItemEntityRenderer::new);
        ClientTickEvents.END_CLIENT_TICK.register(NooseClientState::tick);
        NooseInstinctClientHooks.register();
        NooseHud.register();
        // Disconnect clears the state and the processor (render thread); stop and resource reload free the processor.
        // 断开连接时清除状态与处理器（渲染线程）；关闭客户端与资源重载时释放处理器。
        ManagedPostEffect.registerLifecycle(SparkDLC.id("noose_strangle"),
                () -> {
                    NooseClientState.reset();
                    NooseStrangleView.close();
                },
                NooseStrangleView::close,
                NooseStrangleView::close);
    }
}
