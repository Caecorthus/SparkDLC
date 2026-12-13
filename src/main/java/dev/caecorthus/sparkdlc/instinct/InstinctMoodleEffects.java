package dev.caecorthus.sparkdlc.instinct;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;

/**
 * The two instinct moodles (owner 2026-12-13: "加两个 moddle"): {@code sparkdlc:instinct}, shown while the local
 * player's instinct sight is on, and {@code sparkdlc:instinct_blocked}, the debuff shown while it is blocked. They are
 * registered only for their name, icon and category: nobody is ever given them. The client builds an instance of one
 * of them each frame from its own instinct state ({@code client.instinct.InstinctMoodles}) and the status-effect row
 * shows it first.
 * 两个本能 moodle（所有者 2026-12-13：“加两个 moddle”）：{@code sparkdlc:instinct} 在本地玩家开启本能透视时显示，
 * {@code sparkdlc:instinct_blocked} 是本能透视被屏蔽时显示的负面效果。注册它们只为名称、图标与类别：从不施加给任何人。
 * 客户端每帧按自己的本能状态构造其中一个的实例（{@code client.instinct.InstinctMoodles}），状态效果行把它排在第一个。
 */
public final class InstinctMoodleEffects {
    private static RegistryEntry<StatusEffect> instinct;
    private static RegistryEntry<StatusEffect> instinctBlocked;
    private static boolean registered;

    private InstinctMoodleEffects() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        instinct = Registry.registerReference(Registries.STATUS_EFFECT, SparkDLC.id("instinct"),
                new DisplayOnlyEffect(StatusEffectCategory.BENEFICIAL, 0xB98CFF));
        instinctBlocked = Registry.registerReference(Registries.STATUS_EFFECT, SparkDLC.id("instinct_blocked"),
                new DisplayOnlyEffect(StatusEffectCategory.HARMFUL, 0x4A3A5C));
        registered = true;
    }

    /** Instinct sight is on. / 本能透视开启。 */
    public static RegistryEntry<StatusEffect> instinct() {
        if (instinct == null) {
            throw new IllegalStateException("Instinct moodle effects are not registered yet");
        }
        return instinct;
    }

    /** Instinct sight is blocked. / 本能透视被屏蔽。 */
    public static RegistryEntry<StatusEffect> instinctBlocked() {
        if (instinctBlocked == null) {
            throw new IllegalStateException("Instinct moodle effects are not registered yet");
        }
        return instinctBlocked;
    }

    /** A status effect that does nothing; it exists to be shown. / 什么也不做的状态效果，只为显示而存在。 */
    private static final class DisplayOnlyEffect extends StatusEffect {
        DisplayOnlyEffect(StatusEffectCategory category, int color) {
            super(category, color);
        }

        @Override
        public boolean canApplyUpdateEffect(int duration, int amplifier) {
            return false;
        }
    }
}
