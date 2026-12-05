package dev.caecorthus.sparkdlc.client.mixin.hud;

import dev.caecorthus.sparkdlc.client.hud.moodle.MoodleHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces vanilla's top-right status-effect icons with the left-middle badge column ({@link MoodleHud}), in the same
 * HUD layer: vanilla's layered drawer runs this layer after the main HUD and before the boss bars, and draws chat, the
 * player list and the subtitles in a later group, so they stay over the column (owner 2026-12-04: "图层在聊天框之后").
 * Neither Wathe nor NoellesRoles touches this method; cancelling at HEAD drops vanilla's body only.
 * 用左侧中部的徽章列（{@link MoodleHud}）取代原版右上角的状态效果图标，并保持在同一个 HUD 层：原版分层绘制器在主 HUD 之后、
 * Boss 血条之前执行这一层，聊天、玩家列表与字幕在之后的一组中绘制，因此它们仍画在效果列之上（所有者 2026-12-04：“图层在聊天框
 * 之后”）。Wathe 与 NoellesRoles 都不触及此方法；在 HEAD 取消只会跳过原版方法体。
 */
@Mixin(InGameHud.class)
public abstract class StatusEffectMoodleMixin {
    @Shadow
    @Final
    private MinecraftClient client;

    @Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$drawMoodles(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        MoodleHud.render(context, client);
        ci.cancel();
    }
}
