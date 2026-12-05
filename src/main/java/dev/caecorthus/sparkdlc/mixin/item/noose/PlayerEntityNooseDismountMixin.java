package dev.caecorthus.sparkdlc.mixin.item.noose;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.item.noose.NooseHold;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sneaking does not get a hanged player out of the Noose: only a rescue, a break, the strangle's end or the noose's
 * own removal lets it down ({@code NooseService}). Partygoer carry precedent ({@code PartygoerCarriedDismountMixin});
 * vanilla asks {@code shouldDismount} on the server in {@code PlayerEntity.tickRiding}.
 * 潜行无法让被吊住的玩家脱离套绳：只有解救、破坏、勒杀结束或套绳自身被移除才会放下它（{@code NooseService}）。沿用派对客扛人的
 * 先例（{@code PartygoerCarriedDismountMixin}）；原版在服务端的 {@code PlayerEntity.tickRiding} 中询问 {@code shouldDismount}。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityNooseDismountMixin {
    @ModifyReturnValue(method = "shouldDismount", at = @At("RETURN"))
    private boolean sparkdlc$hangsTight(boolean original) {
        return original && !NooseHold.isHeld((PlayerEntity) (Object) this);
    }
}
