package dev.caecorthus.sparkdlc.mixin.compat.mapcontent;

import dev.caecorthus.sparkdlc.compat.mapcontent.player.MapPlayerBaselineService;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The map stamina multiplier's recovery seam ({@link MapPlayerBaselineService#scaleRegen}): stamina and the
 * exhausted flag are read at {@code tickMovement} HEAD before Wathe's sprint tick ({@code order = 0}); at TAIL
 * ({@code order = 1200}, after the destroyed stomach's 1100) the gain of this tick is scaled. Like the other
 * recovery seams it scales the gain the earlier ones left, so the factors multiply.
 * 地图体力倍率的恢复接缝：在 {@code tickMovement} HEAD、Wathe 疾跑刻之前读取体力与力竭标记（{@code order = 0}）；在 TAIL
 * （{@code order = 1200}，排在胃部损毁的 1100 之后）缩放本刻增量。与其他恢复接缝一样缩放前者留下的增量，系数相乘。
 */
@Mixin(PlayerEntity.class)
public abstract class MapPlayerStaminaRegenMixin {
    @Unique
    private float sparkdlc$mapPreviousSprintingTicks;
    @Unique
    private boolean sparkdlc$mapPreviousExhausted;

    @Inject(method = "tickMovement", at = @At("HEAD"), order = 0)
    private void sparkdlc$captureMapStamina(CallbackInfo ci) {
        PlayerEntity player = (PlayerEntity) (Object) this;
        sparkdlc$mapPreviousSprintingTicks = MapPlayerBaselineService.capture(player);
        sparkdlc$mapPreviousExhausted = !Float.isNaN(sparkdlc$mapPreviousSprintingTicks)
                && MapPlayerBaselineService.captureExhausted(player);
    }

    @Inject(method = "tickMovement", at = @At("TAIL"), order = 1200)
    private void sparkdlc$scaleMapStaminaRegen(CallbackInfo ci) {
        MapPlayerBaselineService.scaleRegen((PlayerEntity) (Object) this, sparkdlc$mapPreviousSprintingTicks,
                sparkdlc$mapPreviousExhausted);
    }
}
