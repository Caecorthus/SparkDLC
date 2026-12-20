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
 * <p>The four bleeding tiers and {@code broken_bone} are display-only: the client reads the synced
 * {@link BodyConditionComponent}. A destroyed part goes dark on the body HUD (owner 2026-12-01); a fracture still
 * counts even if its limb is destroyed (owner 2026-12-05). {@link BodyConditionService} mirrors only {@code pain}
 * and {@code tremor} as infinite effects with an icon and no particles, restoring them if removed.</p>
 *
 * <p>Input effects keep the duration their source chooses ({@code /effect} works too): {@code sedation} and
 * {@code last_stand} sedate, {@code fear} brings Tremor, {@code bloodlust} is an indicator. The service itself
 * keeps killers and the Undercover under infinite {@code sedation} (owner 2026-12-04).</p>
 *
 * 伤病状态的状态效果，由 {@code SparkDLC#registerBodyHealth} 注册一次。稳定 id（全部为 {@code sparkdlc:}）；图标为
 * {@code textures/mob_effect/<id>.png}，名称为 {@code effect.sparkdlc.<id>}。
 *
 * <p>四级出血与 {@code broken_bone} 只供显示，客户端读取同步的 {@link BodyConditionComponent}。损毁的部位在血量 HUD 上变暗
 * （所有者 2026-12-01），肢体损毁后仍计入其骨折（所有者 2026-12-05）。{@link BodyConditionService} 只为 {@code pain} 与
 * {@code tremor} 给予无限时长、有图标、无粒子的镜像效果，被移除时会补回。</p>
 *
 * <p>输入效果的持续时间由授予者决定（{@code /effect} 同样可用）：{@code sedation} 与 {@code last_stand} 带来镇静，
 * {@code fear} 带来战栗，{@code bloodlust} 只是标记。服务本身让杀手与卧底始终拥有无限 {@code sedation}（所有者 2026-12-04）。</p>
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

    /**
     * These icons come from synced wounds, never from an active status effect.
     * 这些图标取自同步的伤口，而非玩家身上的状态效果。
     */
    public static boolean isInjuryIcon(RegistryEntry<StatusEffect> type) {
        for (int tier = 1; tier <= BodyConditionRules.MAX_BLEEDING_TIER; tier++) {
            if (type.value() == bleeding(tier).value()) {
                return true;
            }
        }
        return type.value() == brokenBone().value();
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
