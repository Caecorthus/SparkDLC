package dev.caecorthus.sparkdlc.mixin.role.neutral.dualfaced;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedPairing;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Observe a successful normal deal (including the Bell Echo suppression), before task ticking.
 * 在检测任务完成前观察常规任务生成结果；敲钟人回响暂停发放时不提前发任务。 */
@Mixin(value = PlayerMoodComponent.class, remap = false)
public abstract class DualFacedFirstDealMixin {
    @Shadow @Final private PlayerEntity player;

    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent;generateTask()Ldev/doctor4t/wathe/cca/PlayerMoodComponent$TrainTask;"),
            require = 1, allow = 1)
    private PlayerMoodComponent.TrainTask sparkdlc$completeFirstDeal(PlayerMoodComponent.TrainTask generated) {
        return DualFacedPairing.firstDeal(player, (PlayerMoodComponent) (Object) this, generated);
    }
}
