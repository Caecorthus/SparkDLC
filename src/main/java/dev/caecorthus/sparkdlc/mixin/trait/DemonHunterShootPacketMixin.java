package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.trait.compat.noellesroles.SilencedKillerRestrictionService;
import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.demonhunter.DemonHunterShootC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DemonHunterShootC2SPacket.Receiver.class, priority = 2200, remap = false)
public abstract class DemonHunterShootPacketMixin {
    @Inject(
            method = "receive(Lorg/agmas/noellesroles/demonhunter/DemonHunterShootC2SPacket;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void sparkdlc$blockSilencedDemonHunterShot(
            DemonHunterShootC2SPacket payload,
            ServerPlayNetworking.Context context,
            CallbackInfo ci
    ) {
        // Phase rejection must precede even restriction feedback, not just ammo, cooldown and hit resolution.
        // 脱险禁用先于限制提示、弹药、冷却及命中结算，不影响既有延迟攻击。
        if (LastEscapeService.isActive(context.player())
                || SilencedKillerRestrictionService.denyActiveAbilityIfRestricted(context.player())
                // The registered weapon-action blocks (the Decree Mage's 禁止使用枪械 / 禁止使用物品), asked about the
                // held pistol; the rule tells the shooter. / 已登记的武器动作封锁（律令法师的“禁止使用枪械 / 物品”），针对手持的
                // 手枪询问；由规则提示射手。
                || dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi.refusesWeaponActionByRule(context.player(),
                        context.player().getMainHandStack().isEmpty()
                                ? context.player().getOffHandStack() : context.player().getMainHandStack())) {
            ci.cancel();
        }
    }
}
