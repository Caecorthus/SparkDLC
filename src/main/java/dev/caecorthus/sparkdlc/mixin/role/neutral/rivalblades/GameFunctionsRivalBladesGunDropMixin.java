package dev.caecorthus.sparkdlc.mixin.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesFactions;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A Rival Blades never drops a gun (owner 2026-12-12): Wathe's death-drop loop skips his guns, which stay on him
 * ({@link RivalBladesFactions#keepsGunOnDeath}). Server only: {@code killPlayer} never runs on the client.
 * 对立双刃永不掉枪（所有者 2026-12-12）：Wathe 的死亡掉落流程跳过他的枪，枪留在他身上
 * （{@link RivalBladesFactions#keepsGunOnDeath}）。仅服务端：{@code killPlayer} 从不在客户端运行。
 */
@Mixin(GameFunctions.class)
public abstract class GameFunctionsRivalBladesGunDropMixin {
    @Inject(method = "shouldDropOnDeath", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$rivalBladesKeepsGuns(ItemStack stack, PlayerEntity victim,
                                                      CallbackInfoReturnable<Boolean> cir) {
        if (RivalBladesFactions.keepsGunOnDeath(stack, victim)) {
            cir.setReturnValue(false);
        }
    }
}
