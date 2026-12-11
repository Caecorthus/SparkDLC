/*
 * Derived from StarRailExpress RivalBladeRollInputMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.rivallongblade;

import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeAnimations;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the local dodge roll runs (400 ms) this tick's movement input is zeroed (forward, strafe, jump): the server's
 * dash carries the player. Only the computed input; key states are left alone, so a held key moves again as soon as
 * the roll ends. Priority 1100 so this TAIL runs after the default-priority TAIL hooks on {@code KeyboardInput.tick}
 * (the Focused Footsteps forced walk) and has the last word.
 * 本机闪避翻滚进行时（400 毫秒）清零本刻的移动输入（前后、左右、跳跃）：由服务端的冲刺带动玩家。只改计算后的输入，不动按键状态，
 * 翻滚结束后按住的键立即恢复移动。优先级 1100，使本 TAIL 在 {@code KeyboardInput.tick} 上默认优先级的 TAIL 钩子（专注脚步的强制
 * 前进）之后执行，拥有最终决定权。
 */
@Mixin(value = KeyboardInput.class, priority = 1100)
public abstract class RivalLongbladeRollInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void sparkdlc$rivalRollLocksMovement(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        if (!RivalLongbladeAnimations.localRolling()) {
            return;
        }
        KeyboardInput input = (KeyboardInput) (Object) this;
        input.movementForward = 0.0F;
        input.movementSideways = 0.0F;
        input.jumping = false;
    }
}
