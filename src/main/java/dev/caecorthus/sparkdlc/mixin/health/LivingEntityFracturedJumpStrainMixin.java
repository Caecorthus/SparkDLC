package dev.caecorthus.sparkdlc.mixin.health;

import dev.caecorthus.sparkdlc.health.condition.BodyConditionPenalties;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The jump of the sedated jump strain (owner 2026-12-01, {@link BodyConditionPenalties#onJump}): {@code jump} TAIL on
 * {@code LivingEntity}, common, acting only for a {@link ServerPlayerEntity}. On the server a player's jump is seen
 * when vanilla's move handler finds a grounded player moving up and calls {@code jump()}; {@code PlayerEntity.jump}
 * calls this one through {@code super}. It sits on {@code LivingEntity} rather than on {@code PlayerEntity} so that a
 * jump a HEAD cancel refused costs nothing: Wathe's map gate ({@code wathe$restrictJump}, a map that forbids jumping
 * or stamina short of the jump's cost), the Wraith's own jump and the Sphinx crawl's refusal never reach the TAIL. A
 * jump with no lift (jump strength 0, vanilla's {@code 1.0E-5} floor) is no jump. Vanilla also calls {@code jump()}
 * for an upward launch off the ground that was no key press (a hit's knockback); that counts as a jump here, as it
 * does for vanilla's jump statistic.
 * 镇静跳跃劳损所用的跳跃（所有者 2026-12-01，{@link BodyConditionPenalties#onJump}）：{@code LivingEntity} 的 {@code jump}
 * TAIL，通用配置，只对 {@link ServerPlayerEntity} 生效。服务端在原版移动处理发现着地的玩家向上移动并调用 {@code jump()} 时看到
 * 玩家的跳跃；{@code PlayerEntity.jump} 经由 {@code super} 调用到这里。注入 {@code LivingEntity} 而非 {@code PlayerEntity}，使被
 * HEAD 取消拒绝的跳跃不付代价：Wathe 的地图门槛（{@code wathe$restrictJump}：地图禁止跳跃或体力不足以支付跳跃消耗）、冤魂自己的
 * 跳跃以及斯芬克斯爬行的拒绝都到不了 TAIL。没有升力的跳跃（跳跃力度为 0，低于原版 {@code 1.0E-5} 的下限）不算跳跃。原版对并非
 * 按键的离地上抛（受击击退）也会调用 {@code jump()}；这里与原版的跳跃统计一样把它算作跳跃。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityFracturedJumpStrainMixin {
    @Shadow
    protected abstract float getJumpVelocity();

    @Inject(method = "jump", at = @At("TAIL"))
    private void sparkdlc$strainFracturedLegsAndFeetOnJump(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity player && getJumpVelocity() > 1.0E-5F) {
            BodyConditionPenalties.onJump(player);
        }
    }
}
