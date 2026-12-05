package dev.caecorthus.sparkdlc.client.mixin.item.pistol;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.item.pistol.PistolLeftClick;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pistol left click (client intent only; the use it makes is the right click's, validated as before). The seam of
 * every left-click weapon ({@code UsecRifleInputMixin}), gated on a pistol in the main hand:
 * <ul>
 *   <li>{@code handleInputEvents}: the {@code KeyBinding.wasPressed()} calls are wrapped (always called through, never
 *   redirected). An attack press drained by either vanilla read is an edge for {@code PistolLeftClick.onPressEdge},
 *   the only fire path.</li>
 *   <li>{@code doAttack} HEAD: swallowed (answer false); a pistol never attacks or swings, and this never fires.</li>
 *   <li>{@code handleBlockBreaking} HEAD: always cancelled (no mining or swinging); a held button never fires.</li>
 * </ul>
 * Listed after the Death Ray's seams: at the same HEAD a cancelling injector hides the later ones, and the ray fires
 * whatever the hand holds. Each wrapper checks only its own item, so it chains with the other weapons' seams.
 * 手枪左键（仅为客户端意图；它做出的使用就是右键的那次使用，照旧复核）。即每把左键武器的接缝（{@code UsecRifleInputMixin}），
 * 以主手持手枪为条件：{@code handleInputEvents} 中包装 {@code KeyBinding.wasPressed()} 调用（始终继续调用，从不重定向），任一
 * 原版读取取出的攻击按键都是 {@code PistolLeftClick.onPressEdge} 的按下沿，也是唯一的开火路径；{@code doAttack} HEAD 吞掉攻击
 * （返回 false），手枪不攻击也不挥手，且此处从不开火；{@code handleBlockBreaking} HEAD 始终取消（不挖掘、不挥手），按住不放
 * 永不开火。排在死亡射线的接缝之后：同一 HEAD 处取消的注入会遮住其后的注入，而射线不论手持何物都会发射。每个包装只检查自己的
 * 物品，因此与其他武器的接缝串联。
 */
@Mixin(MinecraftClient.class)
public abstract class PistolInputMixin {
    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$swallowPistolAttack(CallbackInfoReturnable<Boolean> cir) {
        if (PistolLeftClick.onAttack((MinecraftClient) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(method = "handleInputEvents",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/KeyBinding;wasPressed()Z"))
    private boolean sparkdlc$firePistolOnPressEdge(KeyBinding key, Operation<Boolean> original) {
        boolean pressed = original.call(key);
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (pressed && key == client.options.attackKey) {
            PistolLeftClick.onPressEdge(client);
        }
        return pressed;
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$cancelPistolBlockBreaking(CallbackInfo ci) {
        if (PistolLeftClick.onBlockBreaking((MinecraftClient) (Object) this)) {
            ci.cancel();
        }
    }
}
