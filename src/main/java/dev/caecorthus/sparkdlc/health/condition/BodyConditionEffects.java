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
 * tier - 1; bleeding is per part, so several can show at once), {@code pain}, {@code tremor} and {@code broken_bone}
 * (one effect for every fracture, whatever the part, owner 2026-12-04: amplifier = the arms, legs and feet that are
 * fractured, destroyed or not (owner 2026-12-05) - 1). Input effects are given by whoever grants them, with the duration they choose
 * ({@code /effect} works too), and only read here (except the infinite {@code sedation} the killers and the Undercover
 * are kept in, owner 2026-12-04, which {@link BodyConditionService} gives): {@code sedation} and
 * {@code last_stand} sedate, {@code fear} brings Tremor, {@code bloodlust} is an indicator with no effect yet. A
 * destroyed part has no effect of its own (owner 2026-12-01: the part going dark on the body HUD shows it): not the
 * stomach, and not a limb, which is still impaired for every rule; only a fracture counts towards
 * {@code broken_bone}, and a destroyed limb's fracture still does (owner 2026-12-05: the fracture moodle must not
 * vanish when its limb is destroyed).</p>
 *
 * 伤病状态的状态效果，由 {@code SparkDLC#registerBodyHealth} 注册一次。稳定 id（全部为 {@code sparkdlc:}）；图标为
 * {@code textures/mob_effect/<id>.png}，名称为 {@code effect.sparkdlc.<id>}。
 *
 * <p>镜像效果显示 {@link BodyConditionComponent} 与部位血量池的状态；只有 {@link BodyConditionService} 添加和移除它们，持续时间
 * 无限、无粒子、显示图标，被其他东西移除时会补回：{@code minor_bleeding}、{@code moderate_bleeding}、{@code heavy_bleeding}、
 * {@code catastrophic_bleeding}（每个有部位处于的出血等级一个，等级 = 处于该等级的部位数 - 1；出血按部位计，因此可同时显示
 * 多个）、{@code pain}、{@code tremor} 与 {@code broken_bone}（无论哪个部位骨折都只有这一个效果，所有者 2026-12-04：等级 =
 * 已骨折的手臂、腿与脚的数量（无论是否损毁，所有者 2026-12-05）- 1）。输入效果由授予者给出，持续时间由其决定（{@code /effect}
 * 同样可用），这里只读取（杀手与卧底始终拥有的无限 {@code sedation} 除外，所有者 2026-12-04，由 {@link BodyConditionService} 给予）：{@code sedation} 与 {@code last_stand} 带来镇静，{@code fear} 带来战栗，{@code bloodlust} 只是标记，
 * 暂无效果。损毁的部位没有自己的效果（所有者 2026-12-01：由部位血量 HUD 上该部位变暗来显示）：胃部如此，肢体与脚也如此——损毁的
 * 肢体在各项规则里仍算受损；只有骨折计入 {@code broken_bone}，损毁肢体的骨折照样计入（所有者 2026-12-05：肢体损毁后骨折
 * moodle 不能消失）。</p>
 */
public final class BodyConditionEffects {
    private static RegistryEntry<StatusEffect> minorBleeding;
    private static RegistryEntry<StatusEffect> moderateBleeding;
    private static RegistryEntry<StatusEffect> heavyBleeding;
    private static RegistryEntry<StatusEffect> catastrophicBleeding;
    private static RegistryEntry<StatusEffect> pain;
    private static RegistryEntry<StatusEffect> tremor;
    private static RegistryEntry<StatusEffect> brokenBone;
    private static RegistryEntry<StatusEffect> sedation;
    private static RegistryEntry<StatusEffect> lastStand;
    private static RegistryEntry<StatusEffect> fear;
    private static RegistryEntry<StatusEffect> bloodlust;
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
        brokenBone = register("broken_bone", StatusEffectCategory.HARMFUL, 0x8F6B52);
        sedation = register("sedation", StatusEffectCategory.BENEFICIAL, 0x7FB8D8);
        lastStand = register("last_stand", StatusEffectCategory.BENEFICIAL, 0xE8C547);
        fear = register("fear", StatusEffectCategory.HARMFUL, 0x3D3552);
        bloodlust = register("bloodlust", StatusEffectCategory.NEUTRAL, 0xD0284F);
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

    public static RegistryEntry<StatusEffect> brokenBone() {
        return ready(brokenBone);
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
