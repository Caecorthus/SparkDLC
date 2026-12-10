/*
 * Derived from StarRailExpress EntityDisguisePlayerRenderMixin (the tomato's branch) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoFormView;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player in the Tomato Head's tomato form is drawn as a dropped Tomato: {@code PlayerEntityRenderer#render} is
 * cancelled at HEAD, so the model, every feature layer (armour, held items, cape, the mod's own layers) and the
 * vanilla name tag never run, and {@code TomatoFormView#replace} draws the item in their place. The first statement
 * there is the form read: a player outside the form returns at once. Every pass that draws the player through its
 * renderer (the world, an outline pass, {@code EntityRedraw}) therefore gets the tomato.
 * <p>Priority 910: right after the Sack Ghost's form (900; a Shroud hides its wearer, tomato or not) and before every
 * default-priority HEAD hook of this method, for the reasons written at {@code SackGhostPlayerRendererMixin}: the Pig
 * trait's replacement (1000) also cancels at HEAD and would draw a pig, and a HEAD hook that opens state for one
 * render and closes it at RETURN is never closed by a later cancel. The whole-method wrap of
 * {@code SkateboardReplacedBodyMixin} still sees the cancel; its {@code renderUnderReplacedBody} asks
 * {@code TomatoFormView#replacesBody} and draws no board under a tomato.
 * 处于特码头西红柿形态的玩家绘制为掉落的西红柿：在 HEAD 取消 {@code PlayerEntityRenderer#render}，模型、所有附加层（护甲、手持物、
 * 披风、本模组自己的附加层）与原版名牌都不会运行，由 {@code TomatoFormView#replace} 在原位绘制物品。那里的第一条语句就是读取形态：
 * 不在形态中的玩家立即返回。因此所有经由玩家渲染器绘制玩家的通道（世界、描边、{@code EntityRedraw}）得到的都是西红柿。
 * 优先级 910：紧随布袋鬼形态（900；隐身会藏起穿戴者，无论是否是西红柿），早于本方法所有默认优先级的 HEAD 钩子，理由见
 * {@code SackGhostPlayerRendererMixin}：猪词条的替换（1000）同样在 HEAD 取消，否则会画出猪；在 HEAD 为单次绘制打开状态、在 RETURN
 * 关闭的钩子不会被之后的取消关闭。{@code SkateboardReplacedBodyMixin} 的整方法包裹仍能看到取消；它的
 * {@code renderUnderReplacedBody} 会询问 {@code TomatoFormView#replacesBody}，西红柿脚下不画滑板。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 910)
public abstract class TomatoFormPlayerRendererMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$drawTomatoForm(
            AbstractClientPlayerEntity player,
            float yaw,
            float tickDelta,
            MatrixStack matrices,
            VertexConsumerProvider vertexConsumers,
            int light,
            CallbackInfo ci
    ) {
        if (TomatoFormView.replace(player, tickDelta, matrices, vertexConsumers, light)) {
            ci.cancel();
        }
    }
}
