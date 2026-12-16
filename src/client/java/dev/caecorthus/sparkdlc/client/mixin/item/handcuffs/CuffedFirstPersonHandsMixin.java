package dev.caecorthus.sparkdlc.client.mixin.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First person: a cuffed local player sees neither hands nor held items, their hands being behind the back. HEAD of
 * the first-person {@code HeldItemRenderer#renderItem(float, MatrixStack, Immediate, ClientPlayerEntity, int)}, as
 * {@code ScopeHeldItemRendererMixin} does it: this is the method vanilla's {@code renderHand} calls and Iris's
 * {@code HandRenderer} calls directly, so the hands stay hidden with and without a shader pack, and the in-wall,
 * underwater and fire overlays, which a cancelled {@code GameRenderer#renderHand} would drop, still draw.
 * 第一人称：被铐的本地玩家看不到双手与手持物品，因为双手在背后。与 {@code ScopeHeldItemRendererMixin} 一样作用于第一人称
 * {@code HeldItemRenderer#renderItem(float, MatrixStack, Immediate, ClientPlayerEntity, int)} 的 HEAD：原版 {@code renderHand}
 * 调用的正是这个方法，Iris 的 {@code HandRenderer} 也直接调用它，因此无论是否开光影包手都保持隐藏；而取消
 * {@code GameRenderer#renderHand} 会一并丢掉的墙内、水下与着火覆盖层照常绘制。
 */
@Mixin(HeldItemRenderer.class)
public abstract class CuffedFirstPersonHandsMixin {
    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;"
            + "Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;"
            + "Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"), cancellable = true)
    private void sparkdlc$hideCuffedHands(float tickDelta, MatrixStack matrices,
                                          VertexConsumerProvider.Immediate vertexConsumers,
                                          ClientPlayerEntity player, int light, CallbackInfo ci) {
        if (Handcuffs.isCuffed(player)) {
            ci.cancel();
        }
    }
}
