package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/**
 * StarRailExpress marks the Lone Walker with its own {@code purgatory} effect and hangs every Moment-only system off
 * that one flag (the world rot, the shader, the bar). This is the same effect, registered under SparkDLC's namespace.
 * <p>
 * StarRailExpress 用自家的 {@code purgatory} 效果标记孤行者，并把所有只属于时刻的系统（世界腐烂、着色、状态条）
 * 都挂在这一个标记上。这里注册同一个效果，只是换到 SparkDLC 的命名空间。
 */
public final class LoneWalkerEffects {

    public static final Identifier PURGATORY_ID = Identifier.of(SparkDLC.MOD_ID, "purgatory");

    private static StatusEffect purgatory;

    private LoneWalkerEffects() {
    }

    public static void register() {
        // StatusEffect's constructor is protected in 1.21.1, so the plain marker effect needs an anonymous subclass.
        // 1.21.1 里 StatusEffect 的构造器是 protected，这个纯标记效果只能写成匿名子类。
        purgatory = Registry.register(Registries.STATUS_EFFECT, PURGATORY_ID,
                new StatusEffect(StatusEffectCategory.NEUTRAL, 0x8B0000) {
                });
    }

    public static StatusEffect purgatory() {
        if (purgatory == null) {
            throw new IllegalStateException("LoneWalkerEffects.register() has not run yet");
        }
        return purgatory;
    }

    public static RegistryEntry<StatusEffect> purgatoryEntry() {
        return Registries.STATUS_EFFECT.getEntry(PURGATORY_ID).orElseThrow(() ->
                new IllegalStateException("Missing SparkDLC status effect: " + PURGATORY_ID));
    }
}
