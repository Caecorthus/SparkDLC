package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * One status effect of the medical items ({@link MedicalEffects}). {@code stimulated} and {@code r03} do nothing by
 * themselves: their stamina and their hit scaling are read where they apply ({@link MedicalStamina},
 * {@link MedicalEffects#answerR03Hit}). {@code regenerating} heals: vanilla calls its update while the remaining
 * duration is 1 more than a multiple of 20, i.e. every second counted from the dose (the first one 20 ticks after it,
 * the last on the effect's last tick), and on the server, for a player the body pool covers, every part gains
 * {@link MedicalRules#REGENERATING_HEAL_PER_SECOND} up to its current maximum, a destroyed part included.
 * 医疗物品的一个状态效果（{@link MedicalEffects}）。{@code stimulated} 与 {@code r03} 本身什么都不做：其体力与受击缩放在各自生效
 * 处读取（{@link MedicalStamina}、{@link MedicalEffects#answerR03Hit}）。{@code regenerating} 会治疗：剩余时间比 20 的倍数多 1 时
 * 原版调用其更新，即自注射起每秒一次（第一次在注射后 20 刻，最后一次在效果的最后一刻）；在服务端、对部位血量池覆盖的玩家，每个
 * 部位恢复 {@link MedicalRules#REGENERATING_HEAL_PER_SECOND} 点，至其当前上限，损毁的部位也包括在内。
 */
public final class MedicalEffect extends StatusEffect {
    private final boolean regenerates;

    MedicalEffect(StatusEffectCategory category, int color, boolean regenerates) {
        super(category, color);
        this.regenerates = regenerates;
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return regenerates && duration % 20 == 1;
    }

    @Override
    public boolean applyUpdateEffect(LivingEntity entity, int amplifier) {
        if (regenerates && entity instanceof ServerPlayerEntity player && BodyDamageService.applies(player)) {
            BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
            for (BodyPart part : BodyPart.values()) {
                body.heal(part, MedicalRules.REGENERATING_HEAL_PER_SECOND);
            }
        }
        return true;
    }
}
