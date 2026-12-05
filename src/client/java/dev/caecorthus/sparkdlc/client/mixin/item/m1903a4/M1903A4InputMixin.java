package dev.caecorthus.sparkdlc.client.mixin.item.m1903a4;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.item.m1903a4.M1903A4FireInput;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * M1903A4 left-click (owner 2026-12-05: left click fires, right click only raises the scope; client intent only, the
 * server validates every shot), the input seam of the M16A4 and the AXMC ({@code M16A4InputMixin},
 * {@code UsecRifleInputMixin}) gated on this rifle. While the local player's main hand holds it: every
 * {@code wasPressed()} read in {@code handleInputEvents} is wrapped (always called through, never redirected), and an
 * attack press drained by either branch (the item-in-use drain while the rifle is raised, or the {@code doAttack}
 * loop from the hip) is an edge for {@code M1903A4FireInput.onPressEdge}, the only fire path; {@code doAttack} HEAD
 * swallows the attack (answer false, no swing); {@code handleBlockBreaking} HEAD is cancelled, so a held key never
 * mines. The Seeker remote view, the Control Expert stun and the Kidnapper control make the attack key read as
 * released at {@code KeyBinding}, and a drone pilot drains it before vanilla does, so no edge reaches this path during
 * them. Each hook answers only for the M1903A4 and chains with the M16A4's, the launcher's, the AXMC's, the M32A1's,
 * the Gohei's and the Death Ray's hooks on the same calls.
 * M1903A4 左键（所有者 2026-12-05：左键开火，右键只负责举镜；仅为客户端意图，每一枪都由服务端复核），即 M16A4 与 AXMC 的
 * 输入接缝（{@code M16A4InputMixin}、{@code UsecRifleInputMixin}），改为以这把步枪为条件。本地玩家主手持该步枪时：包装
 * {@code handleInputEvents} 中每次 {@code wasPressed()} 读取（始终继续调用，从不重定向），任一分支（举枪时的使用中丢弃循环，
 * 或腰射时的 {@code doAttack} 循环）取出的攻击按键都是 {@code M1903A4FireInput.onPressEdge} 的按下沿，也是唯一的开火路径；
 * {@code doAttack} HEAD 吞掉攻击（返回 false，不挥动）；{@code handleBlockBreaking} HEAD 被取消，因此按住不放永远不会挖掘。
 * 搜寻者遥控视角、控场专家眩晕与绑匪控制会在 {@code KeyBinding} 层让攻击键读作未按下，无人机驾驶则先于原版取走按键，因此
 * 这些期间不会有按下沿到达本路径。每个钩子只对 M1903A4 作答，并与同一调用上的 M16A4、炮筒、AXMC、M32A1、御币与死亡射线
 * 钩子串联。
 */
@Mixin(MinecraftClient.class)
public abstract class M1903A4InputMixin {
    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$swallowM1903a4Attack(CallbackInfoReturnable<Boolean> cir) {
        if (M1903A4FireInput.onAttack((MinecraftClient) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(method = "handleInputEvents",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/KeyBinding;wasPressed()Z"))
    private boolean sparkdlc$fireM1903a4OnPressEdge(KeyBinding key, Operation<Boolean> original) {
        boolean pressed = original.call(key);
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (pressed && key == client.options.attackKey) {
            M1903A4FireInput.onPressEdge(client);
        }
        return pressed;
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$cancelM1903a4BlockBreaking(CallbackInfo ci) {
        if (M1903A4FireInput.onBlockBreaking((MinecraftClient) (Object) this)) {
            ci.cancel();
        }
    }
}
