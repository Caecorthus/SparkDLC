/*
 * Derived from StarRailExpress DecreeLivingMixin, DecreeJumpMixin and DecreeSprintMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Two decrees on the player itself, both sides (vanilla target, remap = true), so the bound player's client never
 * starts what the server would undo:
 * <ul>
 *   <li>禁止移动, {@code jump} HEAD: no jump (the Tomato Head's pattern). Wathe's own jump gate (map rule, stamina
 *   cost) hooks {@code LivingEntity.jump}, which this cancelled call never reaches, so a refused jump costs no
 *   stamina. Swimming up and climbing are no jumps and stay.</li>
 *   <li>禁止疾跑, {@code tickMovement} HEAD: a running sprint is cleared (the broken leg's pattern). Like Wathe's own
 *   sprint limit this only ever clears, so the two never fight, and a player who does not sprint regains stamina as
 *   usual.</li>
 * </ul>
 * 作用在玩家自身上的两条律令，两端运行（原版目标，remap = true），因此被约束玩家的客户端不会开始服务端会撤销的动作：
 * <ul>
 *   <li>“禁止移动”，{@code jump} HEAD：不能跳跃（沿用特码头的写法）。Wathe 自己的跳跃门槛（地图规则、体力消耗）挂在
 *   {@code LivingEntity.jump} 上，被取消的调用不会到达那里，因此被拒绝的跳跃不消耗体力。上浮与攀爬不是跳跃，保持不变。</li>
 *   <li>“禁止疾跑”，{@code tickMovement} HEAD：清除进行中的疾跑（沿用断腿的写法）。与 Wathe 自己的疾跑限制一样只会清除，两者互不
 *   冲突；不疾跑的玩家照常恢复体力。</li>
 * </ul>
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityDecreeHandsMixin {
    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseDecreedJump(CallbackInfo ci) {
        if (DecreeHands.refusesJump((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void sparkdlc$clearDecreedSprint(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (self.isSprinting() && DecreeHands.refusesSprint(self)) {
            self.setSprinting(false);
        }
    }
}
