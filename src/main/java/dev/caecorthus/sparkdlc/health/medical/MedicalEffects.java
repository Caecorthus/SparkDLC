package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyHitAnswer;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.Arrays;

/**
 * The status effects of the medical items (owner 2026-12-01), registered once from {@code SparkDLC#registerBodyHealth}
 * right after the body conditions' effects. Stable ids, names {@code effect.sparkdlc.<id>}, no icon of their own
 * (owner 2026-12-01: no {@code mob_effect} texture ships, the items apply them with no particles and
 * {@code showIcon = false}, and the portrait's head marks leave them out); all beneficial, given by the items (a new
 * dose restarts the full duration) or by {@code /effect}:
 * <ul>
 *     <li>{@code sparkdlc:stimulated} (Stamina Stimulant, 60 s): Wathe's max stamina +50 %, stamina regeneration ×1.5
 *     ({@link MedicalStamina});</li>
 *     <li>{@code sparkdlc:regenerating} (Regenerative Injector, 15 s): every part +10 HP a second
 *     ({@link MedicalEffect}); max stamina −50 %, regeneration ×0.5;</li>
 *     <li>{@code sparkdlc:r03} (R-03 Serum, 60 s): every hit's body damage ×0.75 on every part
 *     ({@link #answerR03Hit}, the last immunity of {@code SparkDLC#registerBodyHitRules}); a bleed tick or a strain is a
 *     condition's damage, which no rule is asked about, so it is not reduced.</li>
 * </ul>
 * With health mode off the effects still exist; their body effects do nothing (the pool is not hit or healed).
 *
 * 医疗物品的状态效果（所有者 2026-12-01），由 {@code SparkDLC#registerBodyHealth} 在伤病状态效果之后注册一次。稳定 id，名称
 * {@code effect.sparkdlc.<id>}，没有自己的图标（所有者 2026-12-01：不附带 {@code mob_effect} 贴图，物品施加时无粒子且
 * {@code showIcon = false}，肖像的头部标记也不显示它们）；全部为有益效果，由物品给予（再次使用会重新开始完整时长）或由
 * {@code /effect} 给予：
 * <ul>
 *     <li>{@code sparkdlc:stimulated}（耐力增强剂，60 秒）：Wathe 体力上限 +50%，体力恢复 ×1.5（{@link MedicalStamina}）；</li>
 *     <li>{@code sparkdlc:regenerating}（再生强效剂，15 秒）：每个部位每秒恢复 10 点（{@link MedicalEffect}）；体力上限 −50%，
 *     恢复 ×0.5；</li>
 *     <li>{@code sparkdlc:r03}（R-03 试验剂，60 秒）：每次受击在每个部位上的伤害 ×0.75（{@link #answerR03Hit}，
 *     {@code SparkDLC#registerBodyHitRules} 的最后一个免疫）；出血跳伤与劳损属于伤病伤害，不询问任何规则，因此不减免。</li>
 * </ul>
 * 血量模式关闭时效果依然存在；其对身体的作用不生效（血量池既不受击也不被治疗）。
 */
public final class MedicalEffects {
    private static RegistryEntry<StatusEffect> stimulated;
    private static RegistryEntry<StatusEffect> regenerating;
    private static RegistryEntry<StatusEffect> r03;
    private static boolean registered;

    private MedicalEffects() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        stimulated = register("stimulated", 0xE8A33D, false);
        regenerating = register("regenerating", 0x58C46A, true);
        r03 = register("r03", 0x6F8FD8, false);
        registered = true;
    }

    private static RegistryEntry<StatusEffect> register(String id, int color, boolean regenerates) {
        return Registry.registerReference(Registries.STATUS_EFFECT, SparkDLC.id(id),
                new MedicalEffect(StatusEffectCategory.BENEFICIAL, color, regenerates));
    }

    public static RegistryEntry<StatusEffect> stimulated() {
        return ready(stimulated);
    }

    public static RegistryEntry<StatusEffect> regenerating() {
        return ready(regenerating);
    }

    public static RegistryEntry<StatusEffect> r03() {
        return ready(r03);
    }

    /**
     * The R-03 rule, an immunity of the body pool registered last ({@code SparkDLC#registerBodyHitRules}): while the
     * victim has {@code sparkdlc:r03}, the hit is scaled by {@link MedicalRules#R03_DAMAGE_FACTOR} on every part,
     * before armour; otherwise it passes. It spends nothing.
     * R-03 规则，部位血量池最后注册的免疫（{@code SparkDLC#registerBodyHitRules}）：受害者带有 {@code sparkdlc:r03} 时，这一击在
     * 每个部位上于护甲之前按 {@link MedicalRules#R03_DAMAGE_FACTOR} 缩放；否则放行。不消耗任何东西。
     */
    public static BodyHitAnswer answerR03Hit(BodyHit hit) {
        if (!hit.victim().hasStatusEffect(r03())) {
            return BodyHitAnswer.pass();
        }
        float[] factors = new float[BodyPart.values().length];
        Arrays.fill(factors, MedicalRules.R03_DAMAGE_FACTOR);
        return BodyHitAnswer.scaled(factors);
    }

    private static RegistryEntry<StatusEffect> ready(RegistryEntry<StatusEffect> effect) {
        if (effect == null) {
            throw new IllegalStateException("Medical effects are not registered yet");
        }
        return effect;
    }
}
