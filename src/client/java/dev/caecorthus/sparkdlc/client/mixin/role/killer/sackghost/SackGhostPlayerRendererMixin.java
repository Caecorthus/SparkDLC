/*
 * Derived from StarRailExpress SackGhostPlayerRenderMixin at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostFormRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player in a Sack Ghost form is not drawn as a player: {@code PlayerEntityRenderer#render} is cancelled at HEAD, so
 * the model, every feature layer (armour, held items, cape, the mod's own layers) and the vanilla name tag never run,
 * and the realm ghost / the shade gets the black-mist body in their place ({@code SackGhostFormRenderer#replace}). A
 * Shroud draws nothing. The first statement there is the flags read: a player without flags returns at once.
 * <p>Priority 900, before every default-priority HEAD hook of this method (HEAD hooks run in ascending priority; only
 * {@code WraithPlayerModelMixin} at 100, which merely re-selects a model, is earlier). StarRailExpress used 1900 (after
 * everything); here the form has to win first, for two reasons: the Pig trait's replacement
 * ({@code PigPlayerRendererMixin}, 1000) also cancels at HEAD and would otherwise draw a pig instead of the mist, and
 * a HEAD hook that opens state for one render and closes it at RETURN ({@code UsecScopeLensPlayerRenderMixin}) is
 * never closed by a later cancel, because RETURN hooks do not see a HEAD cancel. The whole-method wrap of
 * {@code SkateboardReplacedBodyMixin} still sees the cancel, and its {@code renderUnderReplacedBody} asks
 * {@code SackGhostFormRenderer#replacesBody}, so no board is drawn under a hidden or mist body; a Shroud also carries
 * vanilla invisibility, which that wrap and the dispatcher's shadow already skip.
 * 处于布袋鬼形态的玩家不按玩家绘制：在 HEAD 取消 {@code PlayerEntityRenderer#render}，模型、所有附加层（护甲、手持物、披风、本模组
 * 自己的附加层）与原版名牌都不会运行，里世界鬼形态 / 鬼影改为绘制黑雾身体（{@code SackGhostFormRenderer#replace}）。隐身时什么都不画。
 * 那里的第一条语句就是读取标记：没有标记的玩家立即返回。
 * 优先级 900，早于本方法所有默认优先级的 HEAD 钩子（HEAD 钩子按优先级升序执行；更早的只有 100 的 {@code WraithPlayerModelMixin}，
 * 它只是重新选择模型）。StarRailExpress 用的是 1900（在所有钩子之后）；这里形态必须最先生效，原因有二：猪词条的替换
 * （{@code PigPlayerRendererMixin}，1000）同样在 HEAD 取消，否则会画出猪而不是黑雾；在 HEAD 为单次绘制打开状态、在 RETURN 关闭的钩子
 * （{@code UsecScopeLensPlayerRenderMixin}）不会被之后的取消关闭，因为 RETURN 钩子看不到 HEAD 取消。{@code SkateboardReplacedBodyMixin}
 * 的整方法包裹仍能看到取消，而它的 {@code renderUnderReplacedBody} 会询问 {@code SackGhostFormRenderer#replacesBody}，因此被隐藏的身体
 * 或黑雾身体下不画滑板；隐身还带有原版隐身效果，该包裹与分发器的影子本就会跳过。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 900)
public abstract class SackGhostPlayerRendererMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$replaceSackGhostForm(
            AbstractClientPlayerEntity player,
            float yaw,
            float tickDelta,
            MatrixStack matrices,
            VertexConsumerProvider vertexConsumers,
            int light,
            CallbackInfo ci
    ) {
        if (SackGhostFormRenderer.replace(player, tickDelta, matrices, vertexConsumers)) {
            ci.cancel();
        }
    }
}
