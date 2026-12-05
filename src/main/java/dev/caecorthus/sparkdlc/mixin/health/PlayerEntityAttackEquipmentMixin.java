package dev.caecorthus.sparkdlc.mixin.health;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player's attack on the server works with the attributes of what the player holds when it is made. Vanilla puts
 * a held item's attribute modifiers on its holder only in the entity tick ({@code LivingEntity.sendEquipmentChanges},
 * through {@code getEquipmentChanges}), and a client handles its hotbar keys before its attack key, so a hotbar switch
 * and an attack in the same tick reach the server as two packets handled before that player's next tick: the attack
 * read the previous item's {@code generic.attack_damage} (a bat's 10 carried into a knife click or any other punch
 * Wathe lets through, and from there into the hurt cooldown, the knockback and, where no rule names the hit, 100
 * body points in health mode). The same step is therefore run at the head of {@code PlayerEntity.attack} on the server, always, with
 * health mode on or off: it applies what changed, so vanilla's attack reads the main-hand stack of this moment
 * ({@code health.MeleeAttackDamage}), and the tick that follows finds nothing left to apply. What it costs is what the
 * tick would do one tick later: the equipment packet of the change goes to the players tracking the attacker now
 * instead of at its tick (not twice), and every slot's modifiers, armour included, are brought up to date with it. A
 * player whose equipment did not change is untouched. Only the attributes: the attack charge vanilla resets for a
 * switched item ({@code PlayerEntity.tick}) and everything that runs before this method (the Fabric attack callbacks,
 * the wrappers around it) are as they were.
 * 服务端上玩家的攻击按发起攻击时手中物品的属性计算。原版只在实体刻中把手持物品的属性修饰加到持有者身上
 * （{@code LivingEntity.sendEquipmentChanges}，经由 {@code getEquipmentChanges}），而客户端先处理快捷栏键再处理攻击键，因此
 * 同一刻内的快捷栏切换与攻击以两个数据包到达服务端，并在该玩家下一刻之前处理完毕：这次攻击读到的是上一件物品的
 * {@code generic.attack_damage}（球棒的 10 被带进小刀的左键或 Wathe 放行的任何一拳，进而进入受击冷却与击退；在没有规则点名这一击的地方，血量模式下为 100 部位点）。因此在服务端 {@code PlayerEntity.attack}
 * 的开头执行同一步骤，始终如此，与血量模式开关无关：它应用发生的变化，于是原版攻击读取此刻主手中的物品堆
 * （{@code health.MeleeAttackDamage}），随后的那一刻也就没有剩下要应用的东西。其代价就是那一刻本会做的事被提前一刻：这次变化的
 * 装备数据包现在而非在该刻发给追踪攻击者的玩家（不会发送两次），所有槽位（包括护甲）的修饰也随之更新。装备没有变化的玩家不受影响。
 * 只涉及属性：原版为切换后的物品重置的攻击蓄力（{@code PlayerEntity.tick}），以及在此方法之前执行的一切（Fabric 攻击回调、包在它
 * 外面的包装）都保持原样。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityAttackEquipmentMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void sparkdlc$attackWithTheHeldItem(Entity target, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (!self.getWorld().isClient()) {
            ((LivingEntityEquipmentChangesInvoker) self).sparkdlc$sendEquipmentChanges();
        }
    }
}
