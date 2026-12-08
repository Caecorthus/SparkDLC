package dev.caecorthus.sparkdlc.client.mixin.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesGlow;
import dev.doctor4t.wathe.client.WatheClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A duellist in a live duel has no keyed instinct: holding the key shows nobody. The rival's always-on outline is an
 * {@code always} highlight and does not need the key, so it stays.
 * 正在决斗的决斗者没有按键本能：按住本能键看不到任何人。宿敌的常驻描边是 {@code always} 高亮，不需要按键，因此仍然显示。
 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class RivalBladesInstinctGateMixin {
    @Inject(method = "isInstinctEnabled", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$noInstinctWhileDueling(CallbackInfoReturnable<Boolean> cir) {
        if (RivalBladesGlow.blocksOwnInstinct()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isInstinctEnabledAndIsKiller()Z", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$noKillerInstinctWhileDueling(CallbackInfoReturnable<Boolean> cir) {
        if (RivalBladesGlow.blocksOwnInstinct()) {
            cir.setReturnValue(false);
        }
    }
}
