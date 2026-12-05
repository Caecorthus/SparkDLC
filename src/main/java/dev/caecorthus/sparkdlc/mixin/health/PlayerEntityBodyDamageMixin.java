package dev.caecorthus.sparkdlc.mixin.health;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla damage becomes body damage. Wathe cancels {@code applyDamage} at HEAD (default priority 1000) for a player
 * of a running round; this HEAD callback has priority 900 so it runs before that cancel and sees the amount. When the
 * body-health pool takes the damage over ({@link BodyDamageService#onVanillaDamage}) it cancels the vanilla health
 * loss itself: the condition is the one Wathe cancels on, evaluated before a kill by this very damage could change
 * it, so vanilla health stays untouched exactly as before. With health mode off, or for a player outside a round,
 * nothing here acts.
 * 把原版伤害转为部位伤害。Wathe 会在 HEAD（默认优先级 1000）对对局中的玩家取消 {@code applyDamage}；本 HEAD 回调的优先级
 * 为 900，因此先于该取消执行并能读到伤害量。部位血量池接管伤害后（{@link BodyDamageService#onVanillaDamage}），由这里
 * 自行取消原版扣血：条件与 Wathe 取消时的条件相同，并且是在这次伤害可能造成的击杀改变该条件之前判定的，因此原版血量与
 * 此前一样保持不变。血量模式关闭或玩家不在对局中时，这里不做任何事。
 */
@Mixin(value = PlayerEntity.class, priority = 900)
public abstract class PlayerEntityBodyDamageMixin {
    @Inject(method = "applyDamage", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$damageBodyParts(DamageSource source, float amount, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity player
                && BodyDamageService.onVanillaDamage(player, source, amount)) {
            ci.cancel();
        }
    }
}
