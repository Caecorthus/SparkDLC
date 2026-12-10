package dev.caecorthus.sparkdlc.client.mixin.render;

import dev.caecorthus.sparkdlc.client.health.condition.PainVisionRenderer;
import dev.caecorthus.sparkdlc.client.item.noose.NooseStrangleView;
import dev.caecorthus.sparkdlc.client.role.neutral.jester.JesterMomentGrayscale;
import dev.caecorthus.sparkdlc.client.role.civilian.perfumer.PerfumerBlurRenderer;
import dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestHeavenShader;
import dev.caecorthus.sparkdlc.client.role.civilian.undercover.UndercoverThermalRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmShader;
import dev.caecorthus.sparkdlc.client.timestop.TimeStopScreenFilter;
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
 * and the role views stack on top of it unchanged. The Noose victim's sharpen-and-grey view (added 2026-12-04) runs
 * between the Jester grayscale and the Cooling Oil blur: it is the victim's own sight of the world, so it comes before
 * the effects that obscure it (sharpening after the blur would undo the blur), and its desaturation and the Jester's
 * scale saturation alike, so their order hardly shows; the Undercover, whose thermal view runs last, is never caught
 * by a noose. The time stop's grey world (added 2026-12-08) runs last: stopped time greys whatever the viewer sees,
 * role views included. The Sack Ghost realm's screen (added 2026-12-09: edge warp, cracks, grain, edge darkening)
 * runs after the Cooling Oil blur and before the Undercover thermal: the realm is how the world looks, so its fine
 * cracks and grain are laid over the blurred picture instead of being blurred away, the thermal image replaces
 * whatever was there, and the time stop greys the realm with everything else. The Priest's heaven screen (added
 * 2026-12-09: golden tint, then a swirl and squeeze once time accelerates) runs after the Undercover thermal and before
 * the time stop: it bends the whole picture the viewer has, role views included, and a time stop greys the result.
 * {@code require = 0}, as the three hooks had: the effects are cosmetic, so if a renderer mod (Iris, or another mod
 * reworking this method) leaves the point unmatched, the game launches without them instead of crashing.
 * 职业套件的世界后处理效果，集中在一个钩子里。{@code render} 中只有一处 {@code Framebuffer.beginWrite(Z)V} 调用，
 * 位于“本帧渲染了世界”分支内，紧接在世界、实体描边与原版共享后处理之后、HUD 之前；在其前注入（抑郁词条与
 * 黑鸦也用此处）只改变世界，HUD 保持原色与清晰。每个效果持有私有处理器并读写主帧缓冲，因此按固定顺序叠加
 * （即原先三个独立钩子按 mixin 配置顺序执行的顺序）：小丑时刻灰度，然后风油精模糊，最后卧底热成像。伤病状态的疼痛视野排在
 * 它们全部之前：它锐化原始世界画面（只作用于亮度）并模糊其边缘，各职业视图照旧叠加在其上。套绳受害者的锐化去色画面
 * （2026-12-04 加入）位于小丑灰度与风油精模糊之间：它是受害者自己看到的世界，因此排在遮挡视线的效果之前（在模糊之后锐化
 * 会抵消模糊），它与小丑灰度都是按比例降低饱和度，先后顺序几乎看不出差别；最后运行热成像的卧底不会被套绳套住。时停的灰色世界
 * （2026-12-08 加入）排在最后：停止的时间让观看者看到的一切都变灰，职业视图也不例外。布袋鬼里世界的画面（2026-12-09 加入：边缘扭曲、
 * 裂纹、颗粒、边缘压暗）位于风油精模糊之后、卧底热成像之前：里世界是世界本身的样貌，其细小的裂纹与颗粒叠在模糊后的画面上而不会被
 * 模糊抹掉，热成像会取代原有画面，时停则把里世界连同其他一切一起变灰。
 * 神父的天堂画面（2026-12-09 加入：金色染色，时间加速后再加上旋绕与挤压）位于卧底热成像之后、时停之前：它扭曲观看者看到的整幅画面
 * （职业视图也不例外），时停再把结果变灰。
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
        NooseStrangleView.render(client, tickDelta);
        PerfumerBlurRenderer.render(client, tickDelta);
        SackGhostRealmShader.render(client, tickDelta);
        UndercoverThermalRenderer.render(client, tickDelta);
        PriestHeavenShader.render(client, tickDelta);
        TimeStopScreenFilter.render(client, tickDelta);
    }
}
