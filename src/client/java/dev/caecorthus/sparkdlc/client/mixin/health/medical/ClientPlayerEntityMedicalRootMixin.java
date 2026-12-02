package dev.caecorthus.sparkdlc.client.mixin.health.medical;

import dev.caecorthus.sparkdlc.health.medical.MedicalUse;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The client half of the surgery root ({@link MedicalUse#rooted}, owner 2026-12-01): right after {@code Input.tick} in
 * {@code tickMovement} (the drone pilot's injection point, before sprint, jump and travel read the input) the walk and
 * jump input of a rooted local player is dropped. The common {@code PlayerEntityMedicalRootMixin} already refuses the
 * travel input and the jump on this client; dropping the input here as well keeps vanilla from starting a sprint it
 * would have to take back every tick (no sprint flicker, no sprint FOV) and ends a running sprint by vanilla's own
 * "no forward input" rule. Sneaking and looking around are left alone. Not rooted, nothing is touched.
 *
 * 手术禁锢的客户端部分（{@link MedicalUse#rooted}，所有者 2026-12-01）：在 {@code tickMovement} 中紧接 {@code Input.tick}（无人机
 * 驾驶的注入点，早于疾跑、跳跃与移动读取输入）丢弃被禁锢的本地玩家的行走与跳跃输入。通用的 {@code PlayerEntityMedicalRootMixin}
 * 已经在本客户端拒绝移动输入与跳跃；这里再丢弃输入，使原版不会开始一次每刻都要收回的疾跑（不会有疾跑闪烁与疾跑视野变化），并按
 * 原版自己的“没有前进输入”规则结束进行中的疾跑。潜行与转动视角不受影响。未被禁锢时不改动任何东西。
 */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMedicalRootMixin {
    @Inject(method = "tickMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/input/Input;tick(ZF)V", shift = At.Shift.AFTER))
    private void sparkdlc$dropMovementInputDuringSurgery(CallbackInfo ci) {
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        Input input = self.input;
        if (input == null || !MedicalUse.rooted(self)) {
            return;
        }
        input.movementForward = 0.0F;
        input.movementSideways = 0.0F;
        input.pressingForward = false;
        input.pressingBack = false;
        input.pressingLeft = false;
        input.pressingRight = false;
        input.jumping = false;
    }
}
