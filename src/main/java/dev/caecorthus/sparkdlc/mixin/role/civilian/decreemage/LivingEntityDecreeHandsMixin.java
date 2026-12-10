/*
 * Derived from StarRailExpress DecreeLivingMixin at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Two decrees on the living entity itself, both sides (vanilla target, remap = true; the bound player's own client
 * has its domains synced, so it predicts both without a packet):
 * <ul>
 *   <li>禁止疾跑, {@code setSprinting(true)} HEAD: refused, whoever asks (the sprint key, a double tap, the client's
 *   sprint command on the server). Stopping a sprint always passes. The sprint already running when the decree
 *   begins is cleared by {@link PlayerEntityDecreeHandsMixin}.</li>
 *   <li>禁止盲视, {@code addStatusEffect(StatusEffectInstance, Entity)} HEAD (every way of adding an effect ends
 *   here): Blindness and Darkness are refused with {@code false}. A HEAD refusal never reaches {@code onApplied}, so
 *   {@code BlackoutBlindnessLedger} and the Control Expert's owned-effect ledger record nothing for it.</li>
 * </ul>
 * Entities that are no player, and players in no such domain, never take a branch.
 * 作用在生物实体自身上的两条律令，两端运行（原版目标，remap = true；被约束玩家自己的客户端已同步其领域，无需数据包即可预测）：
 * <ul>
 *   <li>“禁止疾跑”，{@code setSprinting(true)} HEAD：无论谁请求都拒绝（疾跑键、双击前进、客户端发给服务端的疾跑指令）。停止疾跑始终
 *   放行。律令开始时正在进行的疾跑由 {@link PlayerEntityDecreeHandsMixin} 清除。</li>
 *   <li>“禁止盲视”，{@code addStatusEffect(StatusEffectInstance, Entity)} HEAD（所有添加效果的途径最终都到这里）：失明与黑暗以
 *   {@code false} 被拒绝。HEAD 处的拒绝不会到达 {@code onApplied}，因此 {@code BlackoutBlindnessLedger} 与控场专家的自有效果账本
 *   不会为它留下记录。</li>
 * </ul>
 * 非玩家实体以及不在此类领域内的玩家不会进入任何分支。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDecreeHandsMixin {
    @Inject(method = "setSprinting", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$refuseDecreedSprint(boolean sprinting, CallbackInfo ci) {
        if (sprinting && (Object) this instanceof PlayerEntity player && DecreeHands.refusesSprint(player)) {
            ci.cancel();
        }
    }

    @Inject(
            method = "addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;Lnet/minecraft/entity/Entity;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$refuseDecreedBlindness(StatusEffectInstance effect, Entity source,
                                                  CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof PlayerEntity player && DecreeHands.refusesEffect(player, effect)) {
            cir.setReturnValue(false);
        }
    }
}
