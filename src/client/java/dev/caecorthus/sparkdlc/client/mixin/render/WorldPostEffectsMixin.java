package dev.caecorthus.sparkdlc.client.mixin.render;

import dev.caecorthus.sparkdlc.client.health.condition.PainVisionRenderer;
import dev.caecorthus.sparkdlc.client.role.neutral.jester.JesterMomentGrayscale;
import dev.caecorthus.sparkdlc.client.role.civilian.perfumer.PerfumerBlurRenderer;
import dev.caecorthus.sparkdlc.client.role.civilian.undercover.UndercoverThermalRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The role kits' world post effects, in one hook. {@code render} has exactly one {@code Framebuffer.beginWrite(Z)V}
 * call, inside the "world rendered this frame" branch, right after the world, entity outlines and vanilla's shared
 * post effect and before the HUD; injecting before it (the point the Depression trait and the Black Raven use
 * too) changes the world while the HUD keeps its colours and stays sharp. Each effect owns a private processor that
 * reads and writes the main framebuffer, so they stack in this fixed order (the order their three separate hooks ran
 * in, by mixin config order): Jester Moment grayscale, then Cooling Oil blur, then Undercover thermal. The body
 * conditions' Pain view comes before them all: it sharpens the raw world picture (luminance only) and blurs its edges,
 * and the role views stack on top of it unchanged.
 * {@code require = 0}, as the three hooks had: the effects are cosmetic, so if a renderer mod (Iris, or another mod
 * reworking this method) leaves the point unmatched, the game launches without them instead of crashing.
 * 职业套件的世界后处理效果，集中在一个钩子里。{@code render} 中只有一处 {@code Framebuffer.beginWrite(Z)V} 调用，
 * 位于“本帧渲染了世界”分支内，紧接在世界、实体描边与原版共享后处理之后、HUD 之前；在其前注入（抑郁词条与
 * 黑鸦也用此处）只改变世界，HUD 保持原色与清晰。每个效果持有私有处理器并读写主帧缓冲，因此按固定顺序叠加
 * （即原先三个独立钩子按 mixin 配置顺序执行的顺序）：小丑时刻灰度，然后风油精模糊，最后卧底热成像。伤病状态的疼痛视野排在
 * 它们全部之前：它锐化原始世界画面（只作用于亮度）并模糊其边缘，各职业视图照旧叠加在其上。
 * {@code require = 0}，与原先三个钩子一致：这些效果只是表现层，若渲染模组（Iris，或其他改写此方法的模组）使注入点无法匹配，
 * 游戏照常启动、只是没有这些效果，而不会崩溃。
 */
@Mixin(GameRenderer.class)
public abstract class WorldPostEffectsMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/render/RenderTickCounter;Z)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/Framebuffer;beginWrite(Z)V"),
            require = 0
    )
    private void sparkdlc$renderWorldPostEffects(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = tickCounter.getTickDelta(true);
        PainVisionRenderer.render(client, tickDelta);
        JesterMomentGrayscale.render(client, tickDelta);
        PerfumerBlurRenderer.render(client, tickDelta);
        UndercoverThermalRenderer.render(client, tickDelta);
    }
}
