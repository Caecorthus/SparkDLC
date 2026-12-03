package dev.caecorthus.sparkdlc.mixin.health.medical;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.health.medical.MedicalSessions;
import dev.caecorthus.sparkdlc.health.medical.MedicalTreatments;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A cancelled item use also cancels a medical use from the inventory (owner 2026-12-01: a stun interrupts a use).
 * Every stun, daze, freeze, feign and session of the mod cancels a use in the hand by calling {@code clearActiveItem()}
 * directly; an inventory use ({@link MedicalSessions}) runs with no item use, so here the same call ends it as well
 * ({@link MedicalSessions#interrupt}), and forgets the part a held medkit was working on. Vanilla's two ordinary ends
 * of a use, {@code stopUsingItem} (released) and {@code consumeItem} (ran its full time), also finish in
 * {@code clearActiveItem()}; they are no lock, so the hook ignores the call while either runs (as
 * {@code LivingEntityBladeStanceMixin} does). The lock sites that clear a use only while one runs call
 * {@code MedicalSessions.interrupt} themselves. Server players only.
 *
 * 被取消的物品使用同样会取消背包中的医疗使用（所有者 2026-12-01：眩晕会打断使用）。本模组的所有眩晕、饕餮眩晕、定身、假死与会话都
 * 通过直接调用 {@code clearActiveItem()} 取消手中的使用；背包中的使用（{@link MedicalSessions}）并不是一次物品使用，因此这里让同一
 * 调用也结束它（{@link MedicalSessions#interrupt}），并忘记手持急救包正在处理的部位。原版两种正常结束使用的方式
 * {@code stopUsingItem}（松开）与 {@code consumeItem}（用满时间）也以 {@code clearActiveItem()} 收尾；它们不是锁定，因此在其执行
 * 期间本钩子忽略该调用（与 {@code LivingEntityBladeStanceMixin} 相同）。只在使用进行时才清除使用的锁定点会自行调用
 * {@code MedicalSessions.interrupt}。仅作用于服务端玩家。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMedicalUseLockMixin {
    /** How many ordinary ends of a use are running on this entity. / 该实体上正在执行的“正常结束使用”的层数。 */
    @Unique
    private int sparkdlc$medicalOrdinaryUseEnds;

    @WrapMethod(method = "stopUsingItem")
    private void sparkdlc$releaseIsNoMedicalLock(Operation<Void> original) {
        sparkdlc$medicalOrdinaryUseEnds++;
        try {
            original.call();
        } finally {
            sparkdlc$medicalOrdinaryUseEnds--;
        }
    }

    @WrapMethod(method = "consumeItem")
    private void sparkdlc$finishedUseIsNoMedicalLock(Operation<Void> original) {
        sparkdlc$medicalOrdinaryUseEnds++;
        try {
            original.call();
        } finally {
            sparkdlc$medicalOrdinaryUseEnds--;
        }
    }

    @Inject(method = "clearActiveItem", at = @At("HEAD"))
    private void sparkdlc$cancelledUseInterruptsMedicalUse(CallbackInfo ci) {
        if (sparkdlc$medicalOrdinaryUseEnds == 0 && (Object) this instanceof ServerPlayerEntity player) {
            MedicalSessions.interrupt(player);
            MedicalTreatments.endTreatment(player);
        }
    }
}
