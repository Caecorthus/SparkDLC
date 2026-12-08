/*
 * Derived from StarRailExpress MinecraftRivalBladeInputMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.rivallongblade;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Attack and use keys of the Rival Longblade ({@code RivalLongbladeInput}), on the house press-edge scheme of the
 * blade-stance and pistol input mixins. The {@code wasPressed()} wrap in {@code handleInputEvents} always calls
 * through and only observes: in a blade clash a press of the attack / use key becomes clash input A / B (StarRailExpress
 * sent it from {@code startAttack} / {@code startUseItem} HEAD, which missed presses while an item was in use and
 * repeated B every tick while the use key was held). The HEAD cancels of {@code doAttack}, {@code doItemUse} (which
 * also covers vanilla's held-key repeat) and {@code handleBlockBreaking} keep vanilla quiet during the clash; outside it
 * {@code doAttack} HEAD starts the optimistic swing and {@code doItemUse} HEAD the predicted guard, neither cancelling.
 * Other HEAD cancels on these methods answer for their own items and states only.
 *
 * 对立长刀的攻击键与使用键（{@code RivalLongbladeInput}），沿用刀架势与手枪输入 mixin 的按下沿方案。{@code handleInputEvents}
 * 中的 {@code wasPressed()} 包装始终继续调用、只做观察：拼刀中攻击键 / 使用键的按下成为拼刀输入 A / B（StarRailExpress 在
 * {@code startAttack} / {@code startUseItem} 的 HEAD 发送，使用物品期间会漏掉按键，按住使用键时还会每刻重复发送 B）。
 * {@code doAttack}、{@code doItemUse}（同时覆盖原版按住按键的重复使用）与 {@code handleBlockBreaking} 的 HEAD 取消让原版在拼刀期间
 * 不做任何事；拼刀之外，{@code doAttack} HEAD 开始乐观挥刀，{@code doItemUse} HEAD 开始预判格挡，二者都不取消。这些方法上的其他
 * HEAD 取消只对各自的物品与状态作答。
 */
@Mixin(MinecraftClient.class)
public abstract class RivalLongbladeInputMixin {
    @WrapOperation(method = "handleInputEvents",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/KeyBinding;wasPressed()Z"))
    private boolean sparkdlc$rivalClashInputOnPress(KeyBinding key, Operation<Boolean> original) {
        boolean pressed = original.call(key);
        RivalLongbladeInput.onKeyRead((MinecraftClient) (Object) this, key, pressed);
        return pressed;
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$rivalLongbladeAttack(CallbackInfoReturnable<Boolean> cir) {
        if (RivalLongbladeInput.onAttack((MinecraftClient) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$rivalLongbladeUse(CallbackInfo ci) {
        if (RivalLongbladeInput.onUse((MinecraftClient) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$rivalClashNoBlockBreaking(boolean breaking, CallbackInfo ci) {
        if (RivalLongbladeInput.cancelsBlockBreaking((MinecraftClient) (Object) this)) {
            ci.cancel();
        }
    }
}
