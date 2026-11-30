package dev.caecorthus.sparkdlc.client.mixin.item.blade;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.item.blade.BladeStanceInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The attack key of a raised blade ({@code BladeStanceInput}; body-health mode only), on the scheme of the M32A1's and
 * the launchers' input mixins. Every {@code wasPressed()} read in {@code handleInputEvents} is wrapped and always
 * called through; a read of the attack key is handed on with its answer, and a press that stabbed makes the
 * {@code doAttack} vanilla runs for that same press answer false at HEAD, so the vanilla attack (the plain click) is
 * not sent as well. Vanilla reads attack presses in both of its branches: while an item is in use it only drains them,
 * which is why the edge is taken at the read and not in {@code doAttack}: the blade may still be held up by the use
 * key. Block breaking is left alone: nothing is fired from a held key.
 *
 * <p>Shared targets. The other wrappers of the same {@code wasPressed()} call (Potion launcher, AXMC, M16A4, M32A1,
 * Wither Gohei) each call through and answer for their own main-hand item only, as this one does, so their nesting
 * does not matter. The HEAD cancels on {@code doAttack} (Rift session, Seeker remote, Raven Form crow, drone pilot,
 * Death Ray, lightsaber, watch, Last Escape and the weapons above) answer for their own states and items; where one
 * of them returns first the flag this one would have consumed is dropped at the next read of the key. The Seeker
 * remote view, the Control Expert stun, the Kidnapper control and Last Escape make the attack key read as released,
 * so no press reaches this hook during them.</p>
 *
 * 举起的刀的攻击键（{@code BladeStanceInput}；仅部位血量模式），沿用 M32A1 与各炮筒输入 mixin 的方案。包装
 * {@code handleInputEvents} 中每次 {@code wasPressed()} 读取并始终继续调用；对攻击键的读取连同其结果一并转交，而一次已经刺出的
 * 按下会让原版为同一次按下执行的 {@code doAttack} 在 HEAD 处返回 false，因此不会再发送原版攻击（普通左键）。原版在两个分支中都会
 * 读取攻击按键：物品使用期间只是把它们取走，这正是按下沿取自读取处而非 {@code doAttack} 的原因——刀可能仍被使用键举着。挖掘不作
 * 处理：按住按键不会触发任何东西。
 *
 * <p>共用目标。同一 {@code wasPressed()} 调用上的其他包装（药水炮筒、AXMC、M16A4、M32A1、凋灵御币）都会继续调用，并只对各自的
 * 主手物品作答，本包装亦然，因此它们的嵌套顺序无关紧要。{@code doAttack} 上的各个 HEAD 取消（裂隙会话、搜寻者遥控、化鸦乌鸦、
 * 无人机驾驶、死光、光剑、怀表、脱险以及上述武器）只对各自的状态与物品作答；若其中之一先行返回，本钩子本应消耗的标记会在下一次
 * 读取该键时被丢弃。搜寻者遥控视角、控场专家眩晕、绑匪控制与脱险会让攻击键读作未按下，因此这些期间不会有按下到达本钩子。</p>
 */
@Mixin(MinecraftClient.class)
public abstract class BladeStanceInputMixin {
    @WrapOperation(method = "handleInputEvents",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/KeyBinding;wasPressed()Z"))
    private boolean sparkdlc$stabOnAttackPress(KeyBinding key, Operation<Boolean> original) {
        boolean pressed = original.call(key);
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (key == client.options.attackKey) {
            BladeStanceInput.onAttackKeyRead(client, pressed);
        }
        return pressed;
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$swallowAttackOfAStab(CallbackInfoReturnable<Boolean> cir) {
        if (BladeStanceInput.swallowsAttack()) {
            cir.setReturnValue(false);
        }
    }
}
