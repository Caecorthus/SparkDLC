package dev.caecorthus.sparkdlc.mixin.item.bat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.item.bat.WatheBat;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The fully charged Wathe bat on the body-health pool ({@link WatheBat}). Wathe's own {@code @WrapMethod} of
 * {@code PlayerEntity.attack} (default priority 1000) kills the victim and never calls the wrapped method, and a mixin
 * cannot reach into another mod's merged handler, so this wrapper sits just outside it (priority 1100: inside the
 * Silencer's quiet branch at 1200, which kills on its own and lands through {@link WatheBat#strike} too, inside the
 * Close Quarters guard at 1500 and the Last Escape guard at 2000). Where the pool applies to a player victim of a
 * fully charged swing it does what Wathe's wrapper did, the kill replaced by the body hit: the hit, Wathe's kill call
 * for a lethal pool, Wathe's hit sound and the charge reset. Everything else (an uncharged click, a non-player target,
 * health mode off, a victim outside the round) goes on to Wathe unchanged.
 * 部位血量池上满蓄力的 Wathe 球棒（{@link WatheBat}）。Wathe 自己对 {@code PlayerEntity.attack} 的 {@code @WrapMethod}（默认
 * 优先级 1000）会击杀受害者且从不调用被包装的方法，而 mixin 无法深入另一个模组合并进来的处理器，因此本包装紧贴在它的外层
 * （优先级 1100：位于静语者 1200 的静音分支之内——该分支自行击杀，同样经 {@link WatheBat#strike} 落下——也位于 1500 的狭路相逢
 * 守卫与 2000 的脱险守卫之内）。血量池适用于满蓄力挥击的玩家受害者时，它做 Wathe 包装所做的事，只是把击杀换成部位受击：这一击、
 * 血量池致死时 Wathe 的击杀调用、Wathe 的命中音与蓄力重置。其余一切（未蓄满的点击、非玩家目标、血量模式关闭、不在对局中的
 * 受害者）原样交给 Wathe。
 */
@Mixin(value = PlayerEntity.class, priority = 1100)
public abstract class PlayerEntityBatBodyHitMixin {
    @WrapMethod(method = "attack")
    private void sparkdlc$batOnTheBodyPool(Entity target, Operation<Void> original) {
        if ((Object) this instanceof ServerPlayerEntity attacker && target instanceof ServerPlayerEntity victim
                && WatheBat.isFullChargeSwing(attacker) && BodyDamageService.applies(victim)) {
            WatheBat.strike(attacker, victim,
                    () -> GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.BAT));
            WatheBat.playHitSound(attacker, victim);
            attacker.resetLastAttackedTicks();
            return;
        }
        original.call(target);
    }
}
