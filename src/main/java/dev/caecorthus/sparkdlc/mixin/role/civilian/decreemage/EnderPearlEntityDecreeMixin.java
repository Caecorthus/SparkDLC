package dev.caecorthus.sparkdlc.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Decree Mage's 禁止传送 at a pearl's landing: a pearl whose thrower is bound when it lands (thrown before the
 * domain opened, or from outside into it) breaks without carrying them. The throw itself is refused in
 * {@code DreamPearlItem.use}; this is the same question asked again at the moment of the teleport. It reads where the
 * thrower stands, never a role or which pearl it is.
 * 律令法师“禁止传送”作用于珍珠落地：落地时投掷者受约束的珍珠（在领域出现前投出，或从领域外投入）直接碎掉，不带走投掷者。投掷本身在
 * {@code DreamPearlItem.use} 中被拒绝；这里是在传送发生的那一刻再问同一个问题。只读取投掷者所处的位置，不读取职业，也不区分是哪种珍珠。
 */
@Mixin(EnderPearlEntity.class)
public abstract class EnderPearlEntityDecreeMixin {
    @Inject(method = "onCollision", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$decreeForbidsPearlTeleport(HitResult hitResult, CallbackInfo ci) {
        EnderPearlEntity pearl = (EnderPearlEntity) (Object) this;
        if (!pearl.getWorld().isClient() && pearl.getOwner() instanceof ServerPlayerEntity thrower
                && DecreeEntryGates.refuseTeleport(thrower)) {
            pearl.discard();
            ci.cancel();
        }
    }
}
