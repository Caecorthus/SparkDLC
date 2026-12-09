package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;

/**
 * Wires the Sack Ghost's world effects and private screen feedback (the fx part of the client): the effects are drawn
 * at {@code WorldRenderEvents.AFTER_ENTITIES} into the world's own entity buffers (the hook the Mini Wither uses), the
 * claw marks and edge bands in the HUD pass, and one client tick ages everything. Everything is dropped on disconnect,
 * on join (a proxy's backend switch joins again without a disconnect), on a world change and whenever no round runs.
 * The effect packets themselves are handed to {@link SackGhostWorldEffects#accept} by {@code SackGhostClientModule}.
 * 接线布袋鬼的世界特效与私有屏幕反馈（客户端的特效部分）：特效在 {@code WorldRenderEvents.AFTER_ENTITIES} 写入世界自身的实体缓冲
 * （与小凋灵相同的钩子），爪痕与边缘色带在 HUD 阶段绘制，一个客户端刻推进所有计时。断线、加入（代理切换后端时不断线而是重新加入）、
 * 世界切换以及没有对局在进行时全部丢弃。特效数据包本身由 {@code SackGhostClientModule} 交给 {@link SackGhostWorldEffects#accept}。
 */
public final class SackGhostFxModule {
    private static boolean initialized;

    private SackGhostFxModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        WorldRenderEvents.AFTER_ENTITIES.register(SackGhostWorldEffects::render);
        HudRenderCallback.EVENT.register((context, tickCounter) ->
                SackGhostScreenFeedback.render(context, tickCounter.getTickDelta(false)));
        ClientTickEvents.END_CLIENT_TICK.register(SackGhostFxModule::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clear());
    }

    private static void tick(MinecraftClient client) {
        // No round in this world (never started, ended, or no world at all): nothing may linger.
        // 本世界没有对局（从未开始、已结束，或根本没有世界）：不留任何残余。
        if (!SackGhostFxClock.playable()) {
            clear();
            return;
        }
        SackGhostWorldEffects.tick(client);
        SackGhostScreenFeedback.tick(client);
        SackGhostFxClock.tick();
    }

    private static void clear() {
        SackGhostWorldEffects.clear();
        SackGhostScreenFeedback.clear();
        SackGhostFxClock.clear();
    }
}
