package dev.caecorthus.sparkdlc.health;

/**
 * An armour item whose durability exists only for body damage: vanilla's own armour wear never touches it, health
 * mode on or off, in a round or out of one ({@code mixin.health.LivingEntityBodyArmorWearMixin},
 * {@link BodyDamageService#keepsVanillaWearOff}). Its protection is its vanilla armour attributes like any other
 * piece ({@link BodyArmor}); only who may wear it down differs. The items implement it themselves.
 * 耐久只为部位伤害而存在的护甲物品：无论血量模式开关、是否在对局中，原版自身的护甲损耗都不作用于它
 * （{@code mixin.health.LivingEntityBodyArmorWearMixin}，{@link BodyDamageService#keepsVanillaWearOff}）。它的防护与其他穿戴物
 * 一样来自其原版护甲属性（{@link BodyArmor}）；不同的只是谁能损耗它。由物品自己实现本接口。
 */
public interface WornOnlyByBodyDamage {
}
