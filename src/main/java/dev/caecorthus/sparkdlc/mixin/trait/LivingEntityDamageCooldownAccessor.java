package dev.caecorthus.sparkdlc.mixin.trait;

import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reads vanilla living-damage state so the Close Quarters parry ignores a knife hit that the vanilla hurt cooldown
 * already refuses.
 * 读取原版生物伤害状态，让狭路相逢的格挡忽略已被原版受伤冷却拒绝的刀击。
 */
@Mixin(LivingEntity.class)
public interface LivingEntityDamageCooldownAccessor {
    @Accessor("lastDamageTaken")
    float sparkdlc$getLastDamageTaken();
}
