package dev.caecorthus.sparkdlc.mixin.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoForm;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player in tomato form has no entity collision (owner 2026-12-09, "获得无碰撞"): vanilla's mutual push
 * ({@code Entity#pushAwayFrom}, both sides) is skipped when either party is a tomato, so nobody shoves the tomato and
 * the tomato shoves nobody; walking onto it is what trips. Every other pair is untouched.
 * 处于西红柿形态的玩家没有实体碰撞（所有者 2026-12-09，“获得无碰撞”）：只要任一方是西红柿，就跳过原版的相互推挤
 * （{@code Entity#pushAwayFrom}，两端），因此没有人能推动西红柿，西红柿也不会推动别人；走到它上面则会被绊倒。其他任意两个实体不受影响。
 */
@Mixin(Entity.class)
public abstract class EntityTomatoFormPushMixin {
    @Inject(method = "pushAwayFrom", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$noPushForTomatoForm(Entity other, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if ((self instanceof PlayerEntity selfPlayer && TomatoForm.isInForm(selfPlayer))
                || (other instanceof PlayerEntity otherPlayer && TomatoForm.isInForm(otherPlayer))) {
            ci.cancel();
        }
    }
}
