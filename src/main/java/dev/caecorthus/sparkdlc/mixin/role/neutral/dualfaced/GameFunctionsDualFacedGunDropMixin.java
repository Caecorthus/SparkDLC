package dev.caecorthus.sparkdlc.mixin.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedWeapons;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No Dual-Faced identity drops a gun (owner 2026-12-12): Wathe's death-drop loop skips their guns, the Oath gun among
 * them, which stay on the dead ({@link DualFacedWeapons#keepsGunOnDeath}). Server only.
 * 双面怜人的任何身份都不掉枪（所有者 2026-12-12）：Wathe 的死亡掉落流程跳过他们的枪（包括影誓之枪），枪留在死者身上
 * （{@link DualFacedWeapons#keepsGunOnDeath}）。仅服务端。
 */
@Mixin(GameFunctions.class)
public abstract class GameFunctionsDualFacedGunDropMixin {
    @Inject(method = "shouldDropOnDeath", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$dualFacedKeepsGuns(ItemStack stack, PlayerEntity victim,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (DualFacedWeapons.keepsGunOnDeath(stack, victim)) {
            cir.setReturnValue(false);
        }
    }
}
