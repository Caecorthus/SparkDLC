/*
 * Derived from StarRailExpress TomatoSauceHud at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.tomato;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.item.tomato.TomatoEffects;
import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.caecorthus.sparkdlc.item.tomato.TomatoVictimComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * The tomato sauce over the screen of a player a Tomato hit (owner 2026-12-09: "砸中玩家时，屏幕被番茄酱糊满3秒"):
 * {@code sparkdlc:textures/gui/tomato_sauce.png} stretched over the whole screen while
 * {@link TomatoEffects#sauceTicksLeft} of the local player runs, with {@link TomatoSauceRules}' fade. Drawn at
 * {@code InGameHud.render} HEAD ({@code TomatoSauceHudMixin}), the place of the Perfumer's overlays: over the world,
 * under the hotbar, the chat, every other HUD layer and every screen, and outside vanilla's F1 gate. It reads the
 * victim's own synced state and nothing about a role: whoever is hit sees it.
 * 被西红柿砸中的玩家屏幕上的番茄酱（所有者 2026-12-09：“砸中玩家时，屏幕被番茄酱糊满3秒”）：本地玩家的
 * {@link TomatoEffects#sauceTicksLeft} 进行期间，把 {@code sparkdlc:textures/gui/tomato_sauce.png} 拉伸铺满整个屏幕，淡入淡出见
 * {@link TomatoSauceRules}。在 {@code InGameHud.render} 的 HEAD 绘制（{@code TomatoSauceHudMixin}），与调香师覆盖层的位置相同：位于
 * 世界画面之上，快捷栏、聊天、其他所有 HUD 层与所有界面之下，且在原版 F1 门控之外。它只读取受害者自己的同步状态，不读取任何职业：
 * 谁被砸中谁就看到。
 */
public final class TomatoSauceOverlay {
    private static final Identifier TEXTURE = SparkDLC.id("textures/gui/tomato_sauce.png");

    // The splat being shown: its end tick as last seen and the tick its fade-in counts from (render thread).
    // 正在显示的糊屏：上次看到的结束刻，以及淡入的起算刻（渲染线程）。
    private static long splatEnd;
    private static long splatStart;

    private TomatoSauceOverlay() {
    }

    /** Called at InGameHud.render HEAD on the render thread. / 在渲染线程的 InGameHud.render HEAD 调用。 */
    public static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            splatEnd = 0L;
            return;
        }
        // Cheapest first: one component read for everyone without sauce. / 先做开销最小的判断：没有番茄酱的人只花费一次组件读取。
        int left = TomatoEffects.sauceTicksLeft(player);
        if (left <= 0) {
            return;
        }
        if (!TomatoSauceRules.shows(SparkDlcServerConnection.isConfirmedServer(),
                GameFunctions.isPlayerPlayingAndAlive(player), left)) {
            return;
        }
        long now = client.world.getTime();
        long end = TomatoVictimComponent.KEY.get(player).sauceEndTick();
        if (end != splatEnd) {
            splatStart = TomatoSauceRules.splatStart(splatStart, splatEnd, end, now, TomatoRules.SAUCE_TICKS);
            splatEnd = end;
        }
        float alpha = TomatoSauceRules.alpha(now - splatStart + tickDelta, left - tickDelta);
        if (alpha <= TomatoSauceRules.MIN_DRAWN_ALPHA) {
            return;
        }
        // Like the vanilla vignette and the Perfumer's overlays: never write depth, or HUD layers drawn below z=0
        // (hotbar at -90) would fail the depth test where this quad was drawn.
        // 与原版暗角及调香师覆盖层一致：不写入深度，否则绘制在 z=0 以下的 HUD 层（快捷栏 z=-90）会在此处深度测试失败。
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            context.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
            context.drawTexture(TEXTURE, 0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                    0.0F, 0.0F, TomatoSauceRules.TEXTURE_WIDTH, TomatoSauceRules.TEXTURE_HEIGHT,
                    TomatoSauceRules.TEXTURE_WIDTH, TomatoSauceRules.TEXTURE_HEIGHT);
        } finally {
            context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }
}
