package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;

/**
 * The status effects of the body conditions, registered once from {@code SparkDLC#registerBodyHealth}. Stable ids
 * (all {@code sparkdlc:}); their icons are {@code textures/mob_effect/<id>.png} and their names
 * {@code effect.sparkdlc.<id>}.
 *
 * <p>Mirror effects show the state of {@link BodyConditionComponent} and the body pool; {@link BodyConditionService}
 * alone adds and removes them, with infinite duration, no particles and an icon, and puts them back if anything else
 * removes them: {@code minor_bleeding}, {@code moderate_bleeding}, {@code heavy_bleeding},
 * {@code catastrophic_bleeding} (one for each tier that some part bleeds at, amplifier = the number of parts at that
 * tier - 1; bleeding is per part, so several can show at once), {@code pain}, {@code tremor}, {@code broken_leg} and
 * {@code broken_arm} and {@code broken_foot} (amplifier = the limbs or feet of that kind that are fractured and not
 * destroyed - 1; {@code broken_foot} came with the feet, owner 2026-12-01, and is registered last so the older effects
 * keep their order). The three fracture effects have the same icon, so only one of them draws it on the HUD: the
 * first of leg, arm, foot that is on; the others are given without their HUD icon
 * ({@code StatusEffectInstance#shouldShowIcon}) and get it back when the ones before them go; all stay on, each with
 * its own name. Input effects are given by whoever grants them, with the duration they choose ({@code /effect} works
 * too), and only read here: {@code sedation} and
 * {@code last_stand} sedate, {@code fear} brings Tremor, {@code bloodlust} is an indicator with no effect yet. A
 * destroyed part has no effect of its own (owner 2026-12-01: the part going dark on the body HUD shows it): not the
 * stomach, and not a limb, which is still impaired for every rule but raises no fracture effect, its own fracture
 * included until the limb is restored.</p>
 *
 * 伤病状态的状态效果，由 {@code SparkDLC#registerBodyHealth} 注册一次。稳定 id（全部为 {@code sparkdlc:}）；图标为
 * {@code textures/mob_effect/<id>.png}，名称为 {@code effect.sparkdlc.<id>}。
 *
 * <p>镜像效果显示 {@link BodyConditionComponent} 与部位血量池的状态；只有 {@link BodyConditionService} 添加和移除它们，持续时间
 * 无限、无粒子、显示图标，被其他东西移除时会补回：{@code minor_bleeding}、{@code moderate_bleeding}、{@code heavy_bleeding}、
 * {@code catastrophic_bleeding}（每个有部位处于的出血等级一个，等级 = 处于该等级的部位数 - 1；出血按部位计，因此可同时显示
 * 多个）、{@code pain}、{@code tremor}、{@code broken_leg} 与
 * {@code broken_arm} 与 {@code broken_foot}（等级 = 该类已骨折且未损毁的肢体或脚的数量 - 1；{@code broken_foot} 随双脚加入，
 * 所有者 2026-12-01，最后注册，使原有效果的顺序不变）。三个骨折效果的图标相同，因此 HUD 上只有一个绘制图标：腿、臂、脚中最先
 * 存在的那个；其余的不带 HUD 图标（{@code StatusEffectInstance#shouldShowIcon}），排在前面的消失后取回；三个效果都保留，各有
 * 自己的名称。输入效果由授予者给出，持续时间由其决定（{@code /effect}
 * 同样可用），这里只读取：{@code sedation} 与 {@code last_stand} 带来镇静，{@code fear} 带来战栗，{@code bloodlust} 只是标记，
 * 暂无效果。损毁的部位没有自己的效果（所有者 2026-12-01：由部位血量 HUD 上该部位变暗来显示）：胃部如此，肢体与脚也如此——损毁的
 * 肢体在各项规则里仍算受损，但不带来骨折效果，其自身的骨折在肢体恢复之前也不显示。</p>
 */
public final class BodyConditionEffects {
    private static RegistryEntry<StatusEffect> minorBleeding;
    private static RegistryEntry<StatusEffect> moderateBleeding;
    private static RegistryEntry<StatusEffect> heavyBleeding;
    private static RegistryEntry<StatusEffect> catastrophicBleeding;
    private static RegistryEntry<StatusEffect> pain;
    private static RegistryEntry<StatusEffect> tremor;
    private static RegistryEntry<StatusEffect> brokenLeg;
    private static RegistryEntry<StatusEffect> brokenArm;
    private static RegistryEntry<StatusEffect> sedation;
    private static RegistryEntry<StatusEffect> lastStand;
    private static RegistryEntry<StatusEffect> fear;
    private static RegistryEntry<StatusEffect> bloodlust;
    private static RegistryEntry<StatusEffect> brokenFoot;
    private static boolean registered;

    private BodyConditionEffects() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        minorBleeding = register("minor_bleeding", StatusEffectCategory.HARMFUL, 0xC94A4A);
        moderateBleeding = register("moderate_bleeding", StatusEffectCategory.HARMFUL, 0xB02A2A);
        heavyBleeding = register("heavy_bleeding", StatusEffectCategory.HARMFUL, 0x8E1414);
        catastrophicBleeding = register("catastrophic_bleeding", StatusEffectCategory.HARMFUL, 0x5C0606);
        pain = register("pain", StatusEffectCategory.HARMFUL, 0xE0A040);
        tremor = register("tremor", StatusEffectCategory.HARMFUL, 0x9C8FB8);
        brokenLeg = register("broken_leg", StatusEffectCategory.HARMFUL, 0x8F6B52);
        brokenArm = register("broken_arm", StatusEffectCategory.HARMFUL, 0xA7825F);
        sedation = register("sedation", StatusEffectCategory.BENEFICIAL, 0x7FB8D8);
        lastStand = register("last_stand", StatusEffectCategory.BENEFICIAL, 0xE8C547);
        fear = register("fear", StatusEffectCategory.HARMFUL, 0x3D3552);
        bloodlust = register("bloodlust", StatusEffectCategory.NEUTRAL, 0xD0284F);
        brokenFoot = register("broken_foot", StatusEffectCategory.HARMFUL, 0x9A7458);
        registered = true;
    }

    private static RegistryEntry<StatusEffect> register(String id, StatusEffectCategory category, int color) {
        return Registry.registerReference(Registries.STATUS_EFFECT, SparkDLC.id(id),
                new BodyConditionEffect(category, color));
    }

    public static RegistryEntry<StatusEffect> minorBleeding() {
        return ready(minorBleeding);
    }

    public static RegistryEntry<StatusEffect> moderateBleeding() {
        return ready(moderateBleeding);
    }

    public static RegistryEntry<StatusEffect> heavyBleeding() {
        return ready(heavyBleeding);
    }

    public static RegistryEntry<StatusEffect> catastrophicBleeding() {
        return ready(catastrophicBleeding);
    }

    /**
     * The bleeding effect of {@code tier} (1 minor .. 4 catastrophic). / {@code tier}（1 小流血 .. 4 灾难性出血）对应的出血效果。
     */
    public static RegistryEntry<StatusEffect> bleeding(int tier) {
        return switch (BodyConditionRules.clampTier(tier)) {
            case 1 -> minorBleeding();
            case 2 -> moderateBleeding();
            case 3 -> heavyBleeding();
            case 4 -> catastrophicBleeding();
            default -> throw new IllegalArgumentException("no bleeding effect for tier " + tier);
        };
    }

    public static RegistryEntry<StatusEffect> pain() {
        return ready(pain);
    }

    public static RegistryEntry<StatusEffect> tremor() {
        return ready(tremor);
    }

    public static RegistryEntry<StatusEffect> brokenLeg() {
        return ready(brokenLeg);
    }

    public static RegistryEntry<StatusEffect> brokenArm() {
        return ready(brokenArm);
    }

    public static RegistryEntry<StatusEffect> brokenFoot() {
        return ready(brokenFoot);
    }

    public static RegistryEntry<StatusEffect> sedation() {
        return ready(sedation);
    }

    public static RegistryEntry<StatusEffect> lastStand() {
        return ready(lastStand);
    }

    public static RegistryEntry<StatusEffect> fear() {
        return ready(fear);
    }

    public static RegistryEntry<StatusEffect> bloodlust() {
        return ready(bloodlust);
    }

    private static RegistryEntry<StatusEffect> ready(RegistryEntry<StatusEffect> effect) {
        if (effect == null) {
            throw new IllegalStateException("Body condition effects are not registered yet");
        }
        return effect;
    }
}
