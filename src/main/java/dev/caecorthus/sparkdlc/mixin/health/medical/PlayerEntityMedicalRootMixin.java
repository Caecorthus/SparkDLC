package dev.caecorthus.sparkdlc.mixin.health.medical;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.health.medical.MedicalUse;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The surgery root (owner 2026-12-01: a surgery kit must not be applied while walking): while
 * {@link MedicalUse#rooted} says so, the player cannot walk, sprint or jump. Common (vanilla targets, remapped), so the
 * server and the owner's client run the same three hooks on the same predicate, and the predicate is derived from the
 * use itself, so the root ends in the tick the surgery completes, is released, switched away, interrupted or no
 * longer covered by health mode. Every other player, and every other medical item, falls through untouched.
 * <ul>
 *   <li>{@code travel}: no movement input, the Hunter trap's seam ({@code HunterPlayerMoveMixin}; the two wraps nest).
 *   Only the input is dropped, so gravity and a push from outside still move the player. On the first rooted call the
 *   horizontal velocity is zeroed once, so the player does not glide through the surgery on the momentum they had;
 *   velocity gained later (knockback) is left alone.</li>
 *   <li>{@code jump} HEAD: refused. In {@code PlayerEntity}, before {@code LivingEntity.jump}, so Wathe's jump rule
 *   never charges stamina for a jump that does not happen.</li>
 *   <li>{@code tickMovement} HEAD: the sprint is cleared (the Seeker lock's pattern), so a player who was sprinting
 *   when the surgery began drains no stamina while standing.</li>
 * </ul>
 * A player's position is the client's to report, so, as with the Hunter trap's root, the owner's client is where the
 * root is felt ({@code ClientPlayerEntityMedicalRootMixin} also drops the keys' input there); the server decides
 * whether the root is on and keeps its own simulation and flags in line, but does not pin the position (unlike the
 * Engineer's stun, which would also swallow every push).
 *
 * 手术的禁锢（所有者 2026-12-01：不得边走边使用手术包）：只要 {@link MedicalUse#rooted} 成立，玩家就不能行走、疾跑或跳跃。通用配置
 * （原版目标，需重映射），因此服务端与本人客户端在同一判定上运行同样的三个钩子；判定由使用本身推得，因此禁锢在手术完成、松开、
 * 切换物品、被打断或不再被血量模式覆盖的那一刻结束。其他玩家以及其他医疗物品都原样通过。
 * <ul>
 *   <li>{@code travel}：不接受移动输入，即猎人捕兽夹的接缝（{@code HunterPlayerMoveMixin}；两个包裹互相嵌套）。只丢弃输入，因此
 *   重力与外力仍会移动玩家。第一次被禁锢的调用会把水平速度清零一次，使玩家不会带着原有惯性滑过整场手术；之后获得的速度（击退）
 *   不受影响。</li>
 *   <li>{@code jump} HEAD：拒绝。位于 {@code PlayerEntity}、早于 {@code LivingEntity.jump}，因此 Wathe 的跳跃规则不会为没有发生的
 *   跳跃扣除体力。</li>
 *   <li>{@code tickMovement} HEAD：清除疾跑（搜寻者锁定的写法），使手术开始时正在疾跑的玩家不会站着消耗体力。</li>
 * </ul>
 * 玩家的位置由客户端上报，因此与猎人捕兽夹的禁锢一样，禁锢在本人客户端上生效（{@code ClientPlayerEntityMedicalRootMixin} 还会在
 * 那里丢弃按键输入）；禁锢是否开启由服务端决定，服务端也让自己的模拟与标志保持一致，但不钉住位置（不同于工程师的定身，那样会连
 * 外力也一并吞掉）。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMedicalRootMixin {
    /** Whether the last {@code travel} call was rooted. / 上一次 {@code travel} 调用是否处于禁锢。 */
    @Unique
    private boolean sparkdlc$medicalRooted;

    @WrapMethod(method = "travel")
    private void sparkdlc$noTravelInputDuringSurgery(Vec3d movementInput, Operation<Void> original) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        boolean rooted = MedicalUse.rooted(self);
        if (rooted && !sparkdlc$medicalRooted) {
            Vec3d velocity = self.getVelocity();
            self.setVelocity(0.0, velocity.y, 0.0);
        }
        sparkdlc$medicalRooted = rooted;
        original.call(rooted ? Vec3d.ZERO : movementInput);
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$noJumpDuringSurgery(CallbackInfo ci) {
        if (MedicalUse.rooted((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void sparkdlc$noSprintDuringSurgery(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (self.isSprinting() && MedicalUse.rooted(self)) {
            self.setSprinting(false);
        }
    }
}
