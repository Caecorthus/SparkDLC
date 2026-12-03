package dev.caecorthus.sparkdlc.mixin.role.killer.silencer;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.bat.WatheBat;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.killer.silencer.SilencerQuietService;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 静语者使用 Wathe 球棒击杀时不播放 bat hit 音效。
 *
 * <p>Wathe 自己通过 {@code @WrapMethod(PlayerEntity#attack)} 实现球棒秒杀和声音。
 * 这里用更高优先级提前处理静语者/验尸官静语者伪装的球棒命中，只删除声音，
 * 其它角色仍交回 Wathe 原逻辑。</p>
 *
 * <p>Where the body-health pool covers the victim the quiet hit is a body hit like every bat hit
 * ({@code item.bat.WatheBat#strike}), still without the bat sound. / 血量池覆盖受害者时，静音的一击与所有球棒一击一样是部位
 * 受击（{@code item.bat.WatheBat#strike}），仍然没有球棒音效。</p>
 */
@Mixin(value = PlayerEntity.class, priority = 1200)
public abstract class SilencerBatAttackMixin {
    @Shadow public abstract float getAttackCooldownProgress(float baseTime);

    @Shadow public abstract void resetLastAttackedTicks();

    @WrapMethod(method = "attack")
    private void sparkdlc$silencerQuietBatHit(Entity target, Operation<Void> original) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (SilencerQuietService.shouldSilenceWatheBat(self)
                && SparkTraitsApi.blocksWeaponAction(self, self.getMainHandStack())) {
            return;
        }
        if (SilencerQuietService.shouldSilenceWatheBat(self)
                && self instanceof ServerPlayerEntity serverPlayer
                && target instanceof ServerPlayerEntity playerTarget
                && getAttackCooldownProgress(0.5F) >= 1.0F) {
            if (serverPlayer.isSpectator() || playerTarget.isSpectator()
                    || playerTarget == serverPlayer || playerTarget.distanceTo(serverPlayer) > 3.0D
                    || !SparkFactionApi.canAffectPlayer(serverPlayer, playerTarget, GameConstants.DeathReasons.BAT)
                    || SparkTraitsApi.blocksOrCancelsMeleeAttack(serverPlayer, playerTarget, self.getMainHandStack())) {
                return;
            }
            // Where the body-health pool covers the victim the swing is a body hit, with this kill for a lethal pool
            // (WatheBat); elsewhere the kill runs as before. / 血量池覆盖受害者时这一挥是部位受击，血量池致死时以此击杀
            // （WatheBat）；否则照旧执行击杀。
            WatheBat.strike(serverPlayer, playerTarget,
                    () -> GameFunctions.killPlayer(playerTarget, true, serverPlayer, GameConstants.DeathReasons.BAT));
            resetLastAttackedTicks();
            return;
        }

        original.call(target);
    }
}
