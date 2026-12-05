package dev.caecorthus.sparkdlc.client.mixin.input.gun;

import dev.caecorthus.sparkdlc.client.input.gun.GunFireController;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The left button fires the covered guns while the client setting is on: the click calls the item's own client-side
 * {@code use} and the attack is cancelled, so a gun neither swings nor mines nor hits with the left button in that mode.
 * 客户端设置打开时左键给覆盖的枪开火：这次点击调用物品自己的客户端 {@code use}，随后取消攻击，因此该模式下左键既不挥击、
 * 不挖也不打人。
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientGunFireMixin {
    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$fireCoveredGunOnLeftClick(CallbackInfoReturnable<Boolean> cir) {
        if (GunFireController.fireOnLeftClick((MinecraftClient) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
