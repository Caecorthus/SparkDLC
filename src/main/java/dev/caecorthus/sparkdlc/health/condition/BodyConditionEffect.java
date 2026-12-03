package dev.caecorthus.sparkdlc.health.condition;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;

/**
 * One status effect of the body conditions ({@link BodyConditionEffects}). It does nothing by itself: a mirror effect
 * shows the state of {@link BodyConditionComponent}, an input effect (sedation, Last Stand, Fear, Bloodlust) is read
 * by {@link BodyConditionService}. No update tick.
 * 伤病状态的一个状态效果（{@link BodyConditionEffects}）。它本身什么都不做：镜像效果显示 {@link BodyConditionComponent} 的状态，
 * 输入效果（镇静、背水一战、恐惧、嗜血）由 {@link BodyConditionService} 读取。没有更新刻。
 */
public final class BodyConditionEffect extends StatusEffect {
    BodyConditionEffect(StatusEffectCategory category, int color) {
        super(category, color);
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return false;
    }
}
