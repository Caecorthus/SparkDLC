package dev.caecorthus.sparkdlc.mixin.role.civilian.knight;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wathe checks infinity for jumps and input, but reads ticks and exhaustion directly for sprinting on both sides.
 * Wathe 的跳跃和按键检查无限体力标志，双端的疾跑限制却直接读取剩余体力和力竭状态。
 */
@Mixin(PlayerStaminaComponent.class)
public abstract class KnightDuelStaminaMixin {
    @Shadow
    @Final
    private PlayerEntity player;

    @Shadow
    private int maxSprintTime;

    @Unique
    private boolean sparkdlc$duelingKnight() {
        return KnightDuelWorldComponent.KEY.get(player.getWorld()).isKnight(player.getUuid());
    }

    @ModifyReturnValue(method = "isInfiniteStamina()Z", at = @At("RETURN"))
    private boolean sparkdlc$unlimitedDuringDuel(boolean original) {
        return original || sparkdlc$duelingKnight();
    }

    @ModifyReturnValue(method = "getSprintingTicks()F", at = @At("RETURN"))
    private float sparkdlc$fullDuringDuel(float original) {
        return sparkdlc$duelingKnight() ? Math.max(1, maxSprintTime) : original;
    }

    @ModifyReturnValue(method = "isExhausted()Z", at = @At("RETURN"))
    private boolean sparkdlc$noExhaustionDuringDuel(boolean original) {
        return original && !sparkdlc$duelingKnight();
    }
}
