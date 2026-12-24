package dev.caecorthus.sparkdlc.mixin.item;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCombat;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A poison arrow from a round bow is resolved once, by its bow, before vanilla damage: one attack of the attack core
 * (owner ruling 2, 2026-12-03: the kill in classic mode, a hit of {@code RoundBowItem.ARROW_DAMAGE} on the part the
 * arrow's flight enters on the pool), handed the arrow so the hit is placed by its position and motion at impact.
 * 圆弓射出的毒箭在原版伤害之前由其弓结算一次：攻击核心的一次攻击（所有者裁决 2，2026-12-03：原模式下为击杀，血量池上为落在箭的
 * 飞行轨迹进入的部位、伤害为 {@code RoundBowItem.ARROW_DAMAGE} 的受击），把箭交给它，按箭命中时的位置与速度确定受击部位。
 */
@Mixin(PersistentProjectileEntity.class)
public abstract class PersistentProjectilePoisonArrowMixin {
    @Shadow
    protected boolean inGround;

    /** Projectiles pass through Seeker devices, so the arrow's path is swept here. / 投射物会穿过搜寻者设备，因此在此扫掠箭的路径。 */
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$breakSeekerDevice(CallbackInfo ci) {
        PersistentProjectileEntity arrow = (PersistentProjectileEntity) (Object) this;
        if (inGround || arrow.getWorld().isClient || !arrow.getItemStack().isOf(SparkDlcItems.poisonArrow())) return;
        if (SeekerDeviceHits.onPoisonArrowSweep(arrow, arrow.getOwner(), arrow.getPos(),
                arrow.getPos().add(arrow.getVelocity()))) {
            arrow.discard();
            ci.cancel();
        }
    }

    /**
     * Vanilla drops the collision before onEntityHit when PvP or friendly fire is off. The Detective bow uses
     * the round's target rules there instead of vanilla damage.
     * 原版关闭 PvP 或友伤时，会在 onEntityHit 前丢弃碰撞。侦探弓在那里按对局规则判定目标，不造成原版伤害。
     */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/PlayerEntity;shouldDamagePlayer(Lnet/minecraft/entity/player/PlayerEntity;)Z"))
    private boolean sparkdlc$keepDetectiveArrowHit(PlayerEntity shooter, PlayerEntity target, Operation<Boolean> original) {
        return original.call(shooter, target)
                || DetectiveCombat.handlesHit(shooter, target, (PersistentProjectileEntity) (Object) this);
    }

    @Inject(method = "onEntityHit", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$resolvePoisonArrow(EntityHitResult hit, CallbackInfo ci) {
        PersistentProjectileEntity arrow = (PersistentProjectileEntity) (Object) this;
        if (arrow.getWorld().isClient || !arrow.getItemStack().isOf(SparkDlcItems.poisonArrow())) return;
        ItemStack bow = arrow.getWeaponStack();
        if (arrow.getOwner() instanceof ServerPlayerEntity shooter
                && hit.getEntity() instanceof ServerPlayerEntity victim && bow != null) {
            if (bow.isOf(SparkDlcItems.detectiveBow())) DetectiveCombat.hit(shooter, victim, arrow);
            if (bow.isOf(SparkDlcItems.dreamBow())) DreamRole.arrowHit(shooter, victim, arrow);
        }
        arrow.discard();
        ci.cancel();
    }
}
