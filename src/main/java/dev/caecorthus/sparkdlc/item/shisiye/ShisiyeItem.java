package dev.caecorthus.sparkdlc.item.shisiye;

import dev.doctor4t.wathe.item.CocktailItem;
import net.minecraft.component.type.FoodComponents;
import net.minecraft.item.Item;

/** Placeholder for 十四夜 (Shisiye); the item feature fills it in. / 十四夜的占位类，由物品功能补全。 */
public class ShisiyeItem extends CocktailItem {
    public ShisiyeItem(Item.Settings settings) {
        super(settings);
    }

    public static Item.Settings createSettings() {
        return new Item.Settings().maxCount(1).food(FoodComponents.HONEY_BOTTLE);
    }
}
