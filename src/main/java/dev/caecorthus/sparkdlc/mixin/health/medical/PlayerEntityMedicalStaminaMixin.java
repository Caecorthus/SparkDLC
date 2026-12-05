package dev.caecorthus.sparkdlc.mixin.health.medical;

import dev.caecorthus.sparkdlc.health.medical.MedicalStamina;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vigor's ×(1 + 0.5 × level) and regeneration fatigue's ×0.5 stamina regeneration (owner revision 2026-12-01), on
 * the seam of Excellent Physique, Depression, USEC and the destroyed stomach: the stamina is read at
 * {@code tickMovement} HEAD before Wathe's sprint tick ({@code order = 0}) and this tick's positive gain is scaled at
 * TAIL ({@code order = 1100}, after every default-order TAIL), each feature scaling the gain the ones before it left,
 * so the factors multiply. Both sides: the server for every player, a client for its local player only
 * ({@link MedicalStamina#capture}), so the stamina HUD does not jitter.
 * 活力 ×(1 + 0.5 × 等级) 与再生疲劳 ×0.5 的体力恢复（所有者修订 2026-12-01），沿用体质优异、抑郁、USEC 与胃部损毁的接缝：在
 * {@code tickMovement} HEAD、Wathe 疾跑刻之前读取体力（{@code order = 0}），在 TAIL（{@code order = 1100}，排在默认顺序的所有 TAIL 之后）缩放本刻的
 * 正向增量；每一项都缩放前面各项留下的增量，因此系数相乘。两端都执行：服务端对所有玩家，客户端只对本地玩家
 * （{@link MedicalStamina#capture}），使体力 HUD 不跳变。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMedicalStaminaMixin {
    @Unique
    private float sparkdlc$medicalPreviousSprintingTicks = Float.NaN;

    @Inject(method = "tickMovement", at = @At("HEAD"), order = 0)
    private void sparkdlc$captureStaminaForMedicalEffects(CallbackInfo ci) {
        sparkdlc$medicalPreviousSprintingTicks = MedicalStamina.capture((PlayerEntity) (Object) this);
    }

    @Inject(method = "tickMovement", at = @At("TAIL"), order = 1100)
    private void sparkdlc$scaleStaminaByMedicalEffects(CallbackInfo ci) {
        MedicalStamina.scaleRegeneration((PlayerEntity) (Object) this, sparkdlc$medicalPreviousSprintingTicks);
    }
}
