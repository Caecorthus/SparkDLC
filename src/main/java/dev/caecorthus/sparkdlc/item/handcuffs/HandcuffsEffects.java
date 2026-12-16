package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;

/**
 * The moodle of the Handcuffs ({@code sparkdlc:handcuffed}, shown as 被铐住): a harmful status effect registered only
 * for its name, icon and category, and never given to anyone. {@link HandcuffedComponent} stays the one place the
 * state lives; the wearer's client builds the shown instance from it ({@code HandcuffedMoodle}), as the Specter's
 * fear does.
 * 手铐的 moodle（{@code sparkdlc:handcuffed}，显示名为“被铐住”）：一个有害状态效果，只为名称、图标与类别而注册，从不施加给任何人。
 * 状态仍只存在于 {@link HandcuffedComponent}；佩戴者的客户端据此构造要显示的实例（{@code HandcuffedMoodle}），与幽魂的恐惧相同。
 */
public final class HandcuffsEffects {
    /** Steel grey, the colour of the cuffs. / 钢灰色，手铐的颜色。 */
    private static final int HANDCUFFED_COLOR = 0x8A919B;
    private static RegistryEntry<StatusEffect> handcuffed;

    private HandcuffsEffects() {
    }

    public static synchronized void register() {
        if (handcuffed == null) {
            handcuffed = Registry.registerReference(Registries.STATUS_EFFECT, SparkDLC.id("handcuffed"),
                    new HandcuffedEffect());
        }
    }

    /** Display only; see the class comment. / 仅用于显示，见类注释。 */
    public static RegistryEntry<StatusEffect> handcuffed() {
        return handcuffed;
    }

    private static final class HandcuffedEffect extends StatusEffect {
        HandcuffedEffect() {
            super(StatusEffectCategory.HARMFUL, HANDCUFFED_COLOR);
        }
    }
}
