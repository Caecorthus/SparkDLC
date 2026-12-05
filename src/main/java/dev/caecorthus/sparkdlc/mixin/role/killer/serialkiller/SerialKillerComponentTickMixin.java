package dev.caecorthus.sparkdlc.mixin.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.role.killer.serialkiller.SerialKillerCooldownService;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.serialkiller.SerialKillerPlayerComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hands the knife cooldown of a target kill to the mod's half refund: NoellesRoles' own delayed knife write is dropped
 * while the refund is pending, and the refund runs after the component's serverTick.
 * 把击杀目标后的刀冷却交给本模组的减半返还：返还待处理期间丢弃 NoellesRoles 自己的延迟刀冷却写入，并在组件 serverTick
 * 之后执行返还。
 */
@Mixin(value = SerialKillerPlayerComponent.class, remap = false)
public abstract class SerialKillerComponentTickMixin {
    @Shadow @Final private PlayerEntity player;
    @Shadow private int pendingKnifeCd;

    // NoellesRoles queues half the knife cooldown for a target knife kill and writes it on its next serverTick; the
    // refund already halves it, so the queued value would halve it a second time.
    // NoellesRoles 对刀杀目标排队“刀冷却减半”并在下一次 serverTick 写入；返还已经将其减半，排队值会再减半一次。
    @Inject(method = "serverTick", at = @At("HEAD"), remap = false)
    private void sparkdlc$dropNoellesKnifeOverride(CallbackInfo ci) {
        if (SerialKillerCooldownService.suppressNoellesKnifeOverride(player)) {
            pendingKnifeCd = 0;
        }
    }

    // RETURN 会覆盖 serverTick 内部的提前 return，确保组件 tick 之后仍能执行返还。
    @Inject(method = "serverTick", at = @At("RETURN"), remap = false)
    private void sparkdlc$refundCooldownAfterNoellesTick(CallbackInfo ci) {
        SerialKillerCooldownService.applyComponentTickReset(player);
    }
}
