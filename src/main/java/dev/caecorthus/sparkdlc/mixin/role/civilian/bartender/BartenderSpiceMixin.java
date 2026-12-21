package dev.caecorthus.sparkdlc.mixin.role.civilian.bartender;

import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderRules;
import org.agmas.noellesroles.item.ingredient.SpecialSpiceItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Only the spice's own mood bonus, before the upstream cap. / 只改特调香料自身的理智回复量，上限仍由上游处理。 */
@Mixin(value = SpecialSpiceItem.class, remap = false)
public abstract class BartenderSpiceMixin {
    @ModifyConstant(method = "applyEffect", constant = @Constant(floatValue = 0.6F))
    private float sparkdlc$spiceMoodBonus(float amount) {
        return BartenderRules.SPICE_MOOD_BONUS;
    }
}
