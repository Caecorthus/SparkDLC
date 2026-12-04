package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import net.minecraft.util.Identifier;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Arrays;

/**
 * The status effects of the medical items and what two vanilla effects do to the body pool (owner revision
 * 2026-12-01).
 *
 * <p><b>Our effects</b>, registered once from {@code SparkDLC#registerBodyHealth} right after the body conditions'
 * effects, names {@code effect.sparkdlc.<id>}:</p>
 * <ul>
 *     <li>{@code sparkdlc:vigor} (活力 / Vigor), beneficial, with its own icon ({@code textures/mob_effect/vigor.png},
 *     a lightning bolt in vanilla-style pixel art, {@code tools/hud/condition_icons.py}) and a mark on the portrait's
 *     head: amplifier {@code a} gives Wathe's max stamina
 *     {@code +50 % × (a + 1)} and stamina regeneration {@code ×(1 + 0.5 × (a + 1))} ({@link MedicalStamina}). The
 *     stimulant gives Vigor I for 60 s, icon shown, no particles.</li>
 *     <li>{@code sparkdlc:regen_fatigue} (再生疲劳 / Regeneration Fatigue), harmful and hidden: no texture ships, the
 *     injector applies it with {@code showIcon = false} and no particles, and the portrait leaves it out. It carries
 *     the injector's max stamina −50 % and stamina regeneration ×0.5 for the 15 s of its Regeneration.</li>
 * </ul>
 *
 * <p><b>Vanilla effects on the pool</b>, whatever gave them ({@code /effect}, a beacon, an item of this mod):</p>
 * <ul>
 *     <li>Resistance ({@link #answerResistanceHit}, the last immunity of {@code SparkDLC#registerProtections}): every
 *     body hit is scaled on every part by vanilla's factor ({@link MedicalRules#resistanceFactor}: I −20 %, II −40 %,
 *     V and above the hit is void before any shield), except a source in {@code BYPASSES_EFFECTS} (starvation) or
 *     {@code BYPASSES_RESISTANCE} (the void, {@code /kill}), which vanilla's Resistance lets through too. A hit shared
 *     over several parts is scaled as a whole, then shared ({@code BodyDamageService#land}), so a small spread hit
 *     loses vanilla's share and not a point per part. The body pool takes the hit before vanilla's
 *     {@code modifyAppliedDamage} would apply Resistance, so this is the only place it acts. A condition's damage (bleed ticks, strain) asks no
 *     rule and is not reduced. The R-03 serum gives Resistance II for 60 s.</li>
 *     <li>Regeneration ({@link #regenerationPulse}, from {@code mixin.health.medical.RegenerationStatusEffectBodyHealMixin}):
 *     at each of vanilla's pulses (whenever {@code RegenerationStatusEffect.applyUpdateEffect} runs: every
 *     {@code 50 >> amplifier} ticks of the remaining duration, every tick when that is 0, III every 12 ticks), every
 *     part of a server player the pool covers gains {@link MedicalRules#REGENERATION_HEAL_PER_PULSE}, a destroyed part
 *     included, up to its current maximum. Vanilla's own +1 health still follows: it is left alone, and Wathe's
 *     vanilla health does not count in health mode. The injector gives Regeneration III for 15 s.</li>
 * </ul>
 * Item doses go through vanilla's {@code addStatusEffect}: the same level restarts at the full duration, a stronger or
 * longer instance from elsewhere is kept (a weaker dose that outlasts it waits beneath it as a hidden instance). With
 * health mode off the effects still exist; their body effects do nothing (the pool is not hit or healed).
 *
 * 医疗物品的状态效果，以及两个原版效果对部位血量池的作用（所有者修订 2026-12-01）。
 *
 * <p><b>本模组的效果</b>，由 {@code SparkDLC#registerBodyHealth} 在伤病状态效果之后注册一次，名称为
 * {@code effect.sparkdlc.<id>}：</p>
 * <ul>
 *     <li>{@code sparkdlc:vigor}（活力），有益，有自己的图标（{@code textures/mob_effect/vigor.png}，原版风格像素画的一道闪电，
 *     {@code tools/hud/condition_icons.py}），并在正面像头部
 *     显示标记：等级 {@code a} 使 Wathe 体力上限 {@code +50% × (a + 1)}、体力恢复 {@code ×(1 + 0.5 × (a + 1))}
 *     （{@link MedicalStamina}）。耐力增强剂给予 60 秒活力 I，显示图标、无粒子。</li>
 *     <li>{@code sparkdlc:regen_fatigue}（再生疲劳），有害且隐藏：不附带贴图，强效剂以 {@code showIcon = false}、无粒子施加，
 *     正面像也不显示。它承载强效剂在其生命恢复的 15 秒内体力上限 −50%、体力恢复 ×0.5 的效果。</li>
 * </ul>
 *
 * <p><b>原版效果作用于血量池</b>，无论来源（{@code /effect}、信标、本模组的物品）：</p>
 * <ul>
 *     <li>抗性提升（{@link #answerResistanceHit}，{@code SparkDLC#registerProtections} 的最后一个免疫）：每次部位受击在每个部位上
 *     按原版系数缩放（{@link MedicalRules#resistanceFactor}：I −20%、II −40%、V 及以上整击在任何护盾之前即无效），
 *     {@code BYPASSES_EFFECTS}（饥饿）与 {@code BYPASSES_RESISTANCE}（虚空、{@code /kill}）中的来源除外，原版抗性同样放过
 *     它们。由多个部位分担的受击先整体缩放、再分担（{@code BodyDamageService#land}），因此小额的分摊受击按原版比例减免，而不是
 *     每个部位至少扣 1 点。血量池在原版 {@code modifyAppliedDamage} 计算抗性之前就接下受击，因此只有这里生效。伤病伤害（出血跳伤、
 *     劳损）不询问规则，不减免。R-03 试验剂给予 60 秒抗性提升 II。</li>
 *     <li>生命恢复（{@link #regenerationPulse}，由 {@code mixin.health.medical.RegenerationStatusEffectBodyHealMixin} 调用）：在原版的
 *     每次脉冲（每当 {@code RegenerationStatusEffect.applyUpdateEffect} 执行：剩余时长每 {@code 50 >> amplifier} 刻一次，该值为 0
 *     时每刻一次，III 为每 12 刻），血量池覆盖的服务端玩家的每个部位恢复 {@link MedicalRules#REGENERATION_HEAL_PER_PULSE} 点，损毁
 *     部位也包括在内，至其当前上限。原版自身的 +1 生命照常发生：不去改动它，血量模式下 Wathe 的原版生命不计。再生强效剂给予 15 秒
 *     生命恢复 III。</li>
 * </ul>
 * 物品给予效果时经由原版 {@code addStatusEffect}：同等级会重新开始完整时长，其他来源更强或更长的实例会保留（比它弱但持续更久的
 * 一剂作为隐藏实例在其下等待）。血量模式关闭时效果依然存在；其对身体的作用不生效（血量池既不受击也不被治疗）。
 */
public final class MedicalEffects {
    /**
     * Vanilla Resistance on the pool as a protection (an immunity that scales). Not saved, not on the wire.
     * 原版抗性提升作用于血量池，作为一项保护（缩放的免疫）。不保存，也不上线路。
     */
    public static final Identifier RESISTANCE_PROTECTION = SparkDLC.id("resistance");

    private static RegistryEntry<StatusEffect> vigor;
    private static RegistryEntry<StatusEffect> regenFatigue;
    private static boolean registered;

    private MedicalEffects() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        vigor = register("vigor", StatusEffectCategory.BENEFICIAL, 0xE8A33D);
        regenFatigue = register("regen_fatigue", StatusEffectCategory.HARMFUL, 0x7D7468);
        registered = true;
    }

    private static RegistryEntry<StatusEffect> register(String id, StatusEffectCategory category, int color) {
        return Registry.registerReference(Registries.STATUS_EFFECT, SparkDLC.id(id), new MedicalEffect(category, color));
    }

    /** {@code sparkdlc:vigor}. / 活力。 */
    public static RegistryEntry<StatusEffect> vigor() {
        return ready(vigor);
    }

    /** {@code sparkdlc:regen_fatigue}, hidden. / 再生疲劳，隐藏。 */
    public static RegistryEntry<StatusEffect> regenFatigue() {
        return ready(regenFatigue);
    }

    /**
     * Vanilla Resistance on the body pool, an immunity registered last ({@code SparkDLC#registerProtections}): while
     * the victim has Resistance, a hit whose source vanilla's Resistance would reduce is scaled on every part by
     * {@link MedicalRules#resistanceFactor} of its amplifier, and at a factor of 0 (V and above) it is voided here, so
     * no shield after the immunities is asked about it or spends a layer on it; otherwise it passes. The sources it
     * lets through are vanilla's: {@code BYPASSES_EFFECTS} (starvation), for which vanilla's
     * {@code modifyAppliedDamage} returns before any effect, and {@code BYPASSES_RESISTANCE} (the void, {@code /kill}).
     * It spends nothing. Pool-only by design: a classic attack is a whole kill with no damage to scale, so the rule has
     * no classic hook and passes a classic attack.
     * 原版抗性提升作用于部位血量池，最后注册的一项免疫（{@code SparkDLC#registerProtections}）：受害者带有抗性提升时，原版抗性会
     * 减免其来源的受击在每个部位上按其等级的 {@link MedicalRules#resistanceFactor} 缩放；系数为 0（V 及以上）时在此直接判为无效，
     * 因此免疫之后的护盾不会就它被询问，也不会为它消耗一层；否则放行。放行的来源与原版一致：{@code BYPASSES_EFFECTS}（饥饿，原版
     * {@code modifyAppliedDamage} 在计算任何效果之前就对它返回）与 {@code BYPASSES_RESISTANCE}（虚空、{@code /kill}）。不消耗任何东西。按设计只作用于血量池：原模式的攻击是一次
     * 完整的击杀，没有可缩放的伤害，因此该规则没有原模式钩子，对原模式攻击放行。
     */
    public static ProtectionAnswer answerResistanceHit(Attack hit) {
        StatusEffectInstance resistance = hit.victim().getStatusEffect(StatusEffects.RESISTANCE);
        if (hit.classic() || resistance == null || hit.source().isIn(DamageTypeTags.BYPASSES_EFFECTS)
                || hit.source().isIn(DamageTypeTags.BYPASSES_RESISTANCE)) {
            return ProtectionAnswer.pass();
        }
        float factor = MedicalRules.resistanceFactor(resistance.getAmplifier());
        if (factor >= 1.0F) {
            return ProtectionAnswer.pass();
        }
        if (factor <= 0.0F) {
            // A scaled answer goes on to the shields; a void one ends the asking before them (ProtectionDispatch).
            // 缩放的答复会继续交给护盾；无效的答复在护盾之前就结束询问（ProtectionDispatch）。
            return ProtectionAnswer.voided();
        }
        float[] factors = new float[BodyPart.values().length];
        Arrays.fill(factors, factor);
        return ProtectionAnswer.scaled(factors);
    }

    /**
     * One pulse of vanilla Regeneration on the body pool: every part of {@code entity} +
     * {@link MedicalRules#REGENERATION_HEAL_PER_PULSE} up to its current maximum, a destroyed part included, when
     * {@code entity} is a server player the pool covers ({@link BodyDamageService#applies}); nothing otherwise (a
     * client's own prediction of the effect included). Called by the mixin each time vanilla applies Regeneration.
     * 原版生命恢复在部位血量池上的一次脉冲：当 {@code entity} 是血量池覆盖的服务端玩家（{@link BodyDamageService#applies}）时，其每个
     * 部位恢复 {@link MedicalRules#REGENERATION_HEAL_PER_PULSE} 点，至当前上限，损毁部位也包括在内；否则什么都不做（包括客户端
     * 对该效果的本地预测）。每当原版施加生命恢复时由 mixin 调用。
     */
    public static void regenerationPulse(LivingEntity entity) {
        if (!(entity instanceof ServerPlayerEntity player) || !BodyDamageService.applies(player)) {
            return;
        }
        int[] points = new int[BodyPart.values().length];
        Arrays.fill(points, MedicalRules.REGENERATION_HEAL_PER_PULSE);
        // One sync for the whole pulse, which comes every tick at a high amplifier. / 整次脉冲只同步一次（高等级时每刻一次）。
        BodyHealthComponent.KEY.get(player).healEach(points);
    }

    private static RegistryEntry<StatusEffect> ready(RegistryEntry<StatusEffect> effect) {
        if (effect == null) {
            throw new IllegalStateException("Medical effects are not registered yet");
        }
        return effect;
    }
}
