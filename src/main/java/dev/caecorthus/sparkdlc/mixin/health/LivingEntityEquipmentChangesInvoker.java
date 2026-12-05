package dev.caecorthus.sparkdlc.mixin.health;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Vanilla's private {@code LivingEntity.sendEquipmentChanges()}, the step of the server entity tick that applies the
 * attribute modifiers of whatever changed in the equipment slots since the last tick and tells the players tracking
 * the entity. Called early by {@link PlayerEntityAttackEquipmentMixin}.
 * 原版私有的 {@code LivingEntity.sendEquipmentChanges()}：服务端实体刻中的一步，应用自上一刻以来装备槽中变化物品的属性修饰，并通知
 * 追踪该实体的玩家。由 {@link PlayerEntityAttackEquipmentMixin} 提前调用。
 */
@Mixin(LivingEntity.class)
public interface LivingEntityEquipmentChangesInvoker {
    @Invoker("sendEquipmentChanges")
    void sparkdlc$sendEquipmentChanges();
}
