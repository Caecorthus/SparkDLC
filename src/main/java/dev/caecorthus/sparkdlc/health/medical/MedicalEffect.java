package dev.caecorthus.sparkdlc.health.medical;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;

/**
 * One status effect of the medical items ({@link MedicalEffects}): {@code sparkdlc:vigor} and
 * {@code sparkdlc:regen_fatigue}. Neither does anything by itself; their stamina is read where it applies
 * ({@link MedicalStamina}).
 * 医疗物品的一个状态效果（{@link MedicalEffects}）：{@code sparkdlc:vigor} 与 {@code sparkdlc:regen_fatigue}。两者本身什么都
 * 不做；其体力部分在生效处读取（{@link MedicalStamina}）。
 */
public final class MedicalEffect extends StatusEffect {
    MedicalEffect(StatusEffectCategory category, int color) {
        super(category, color);
    }
}
