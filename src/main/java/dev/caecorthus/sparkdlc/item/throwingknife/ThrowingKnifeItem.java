package dev.caecorthus.sparkdlc.item.throwingknife;

import net.minecraft.item.Item;

/** Placeholder for the Throwing Knife (飞刀); the item feature fills it in. / 飞刀的占位类，由物品功能补全。 */
public class ThrowingKnifeItem extends Item {
    public ThrowingKnifeItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }
}
