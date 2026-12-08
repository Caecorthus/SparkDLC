/*
 * Derived from StarRailExpress PlayerAnimationStopMixin at commit 398b503c46e278a11b310343c47264121cebacea
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.timestop;

import dev.caecorthus.sparkdlc.client.timestop.TimeStopClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A player drawn frozen is drawn at the end of its last tick (partial tick 1): limb swing, arm sway and every other
 * per-frame interpolation of the model stop on the pose it had when time stopped, as StarRailExpress'
 * {@code PlayerAnimationStopMixin} drew it with a fixed partial tick. Its tick is skipped meanwhile
 * ({@code TimeStopFrozenPlayerMixin}), so that pose does not change.
 * 按冻结状态绘制的玩家以其最后一刻结束时的姿态绘制（部分刻为 1）：四肢摆动、手臂晃动以及模型的其他逐帧插值都停在时间停止时的
 * 姿态上，与 StarRailExpress 的 {@code PlayerAnimationStopMixin} 以固定部分刻绘制相同。其 tick 同时被跳过
 * （{@code TimeStopFrozenPlayerMixin}），该姿态不会改变。
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class TimeStopPlayerRenderMixin {
    @ModifyVariable(
            method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"),
            ordinal = 1,
            argsOnly = true
    )
    private float sparkdlc$freezePartialTick(float tickDelta, AbstractClientPlayerEntity player) {
        return TimeStopClient.rendersFrozen(player) ? 1.0F : tickDelta;
    }
}
