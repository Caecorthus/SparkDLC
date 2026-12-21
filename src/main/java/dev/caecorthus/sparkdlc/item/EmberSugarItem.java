package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderRules;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import org.agmas.noellesroles.item.IngredientItem;

/**
 * Bartender spice B (Ember Sugar): the drink is downed instantly (see {@code BartenderCocktailUseTimeMixin}).
 * Speed starts after the base debuff unless iced, just like the spirits. Any
 * glass holding it is named 冠生以花 (生死相依 alongside spice A), so it needs no suffix.
 * 酒保调料 B（火种方糖）：这杯酒瞬间喝完（见 BartenderCocktailUseTimeMixin）。和烈酒一样，未加冰时要等基酒负面效果结束才加速。
 * 含它的酒一律名为冠生以花（与调料 A 同杯为生死相依），因此不需要后缀。
 */
public final class EmberSugarItem extends IngredientItem {
    public EmberSugarItem(Settings settings) {
        super(settings, BartenderRules.EMBER_SUGAR_ID);
    }

    @Override
    public void applyEffect(ServerPlayerEntity player, float durationMultiplier) {
        int ticks = (int) (BartenderRules.EMBER_SPEED_TICKS * durationMultiplier);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, ticks, 0, false, false, true));
    }

    @Override
    public boolean isModifier() {
        return true;
    }

    @Override
    public int getDisplayColorRgb() {
        return BartenderRules.EMBER_SUGAR_RGB;
    }

    @Override
    public int getShopPrice() {
        return BartenderRules.EMBER_SUGAR_PRICE;
    }
}
