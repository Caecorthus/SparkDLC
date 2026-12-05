package dev.caecorthus.sparkdlc.mixin.health.medical;

import dev.caecorthus.sparkdlc.health.medical.MedicalUse;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A jump interrupts a surgery (owner 2026-12-02: a surgery is interrupted the moment its user moves). The position
 * watch of {@code MedicalUseComponent} would notice most jumps a tick later, but not one under a ceiling that leaves
 * the player within the still distance, so the jump itself counts. A server player never jumps by its own simulation:
 * vanilla's {@code ServerPlayNetworkHandler.onPlayerMove} calls {@code jump()} when the client's movement packet shows
 * the player leaving the ground upwards (a player knocked up off the ground looks the same to it), which is this
 * hook's one caller in play. HEAD of {@code PlayerEntity.jump}, before Wathe's jump rule can cancel the rest: the
 * client has left the ground either way. Nothing is cancelled and
 * the jump goes on; only a surgery in progress ends ({@link MedicalUse#interruptSurgery}), every other use and every
 * player without one fall through. Server players only.
 *
 * 跳跃会打断手术（所有者 2026-12-02：使用者一动手术就被打断）。{@code MedicalUseComponent} 的位置监视会在一刻之后发现大多数跳跃，但
 * 在低矮天花板下、玩家仍处于静止距离内的跳跃它发现不了，因此跳跃本身就算数。服务端玩家不会由自己的模拟起跳：原版的
 * {@code ServerPlayNetworkHandler.onPlayerMove} 在客户端的移动数据包显示玩家向上离开地面时调用 {@code jump()}（被击飞离地的玩家
 * 在它看来也一样），这是本钩子在实际游戏中唯一的调用方。位于 {@code PlayerEntity.jump} 的 HEAD，早于 Wathe 的跳跃规则可能取消其余部分之处：无论如何客户端都已离地。
 * 不取消任何东西，跳跃照常进行；只有进行中的手术会结束（{@link MedicalUse#interruptSurgery}），其他使用以及没有手术的玩家都原样
 * 通过。仅作用于服务端玩家。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntitySurgeryJumpMixin {
    @Inject(method = "jump", at = @At("HEAD"))
    private void sparkdlc$aJumpInterruptsSurgery(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity player) {
            MedicalUse.interruptSurgery(player);
        }
    }
}
