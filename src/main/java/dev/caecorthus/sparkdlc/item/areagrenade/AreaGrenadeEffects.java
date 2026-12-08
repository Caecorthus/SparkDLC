/*
 * Derived from StarRailExpress ServerGrenadeAreaManager (its JUMP_DECREASE effect) at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.areagrenade;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/**
 * Registers {@code sparkdlc:slimed} (粘住), the Slime Grenade's "no jumping": while it lasts the holder's
 * {@code generic.jump_strength} is multiplied by 0 (StarRailExpress used a Jump Boost-like effect at amplifier 100 for
 * the same). The attribute is a tracked one, so the player's own client, which decides its jumps, gets the change.
 * It shows no icon, as in StarRailExpress; the Slowness III given with it does.
 * 注册 {@code sparkdlc:slimed}（粘住），即粘液弹的“无法跳跃”：持续期间持有者的 {@code generic.jump_strength} 乘以 0
 * （StarRailExpress 用一个放大值 100 的类跳跃提升效果实现同样的事）。该属性会被同步，因此决定跳跃的玩家本人客户端会得到这一变化。
 * 它不显示图标，与 StarRailExpress 一致；与它一起给予的缓慢 III 会显示。
 */
public final class AreaGrenadeEffects {
    /** The effect's id, published. / 效果的 id，已发布。 */
    public static final Identifier SLIMED_ID = SparkDLC.id("slimed");
    private static final Identifier SLIMED_JUMP_MODIFIER_ID = SparkDLC.id("slimed_no_jump");
    private static final int SLIMED_COLOR = 0x7EBF6E;

    private static RegistryEntry<StatusEffect> slimed;
    private static boolean registered;

    private AreaGrenadeEffects() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        slimed = Registry.registerReference(Registries.STATUS_EFFECT, SLIMED_ID, new SlimedEffect()
                .addAttributeModifier(EntityAttributes.GENERIC_JUMP_STRENGTH, SLIMED_JUMP_MODIFIER_ID, -1.0D,
                        EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        registered = true;
    }

    public static RegistryEntry<StatusEffect> slimed() {
        if (slimed == null) {
            throw new IllegalStateException("Area grenade effects are not registered yet");
        }
        return slimed;
    }

    private static final class SlimedEffect extends StatusEffect {
        SlimedEffect() {
            super(StatusEffectCategory.HARMFUL, SLIMED_COLOR);
        }
    }
}
