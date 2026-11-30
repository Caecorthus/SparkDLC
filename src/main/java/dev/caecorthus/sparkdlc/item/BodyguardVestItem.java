package dev.caecorthus.sparkdlc.item;

import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;

import java.util.List;

/**
 * The Bodyguard's bulletproof vest: chest armour with no vanilla defence value. Right-click equips it like vanilla
 * armour, it shows on the body for everyone, and it only stops a kill while worn (BodyguardVestService). For the
 * body-health pool it is armour for the chest, abdomen and arms through its default {@code sparkdlc:body_armor}
 * component, and body damage wears its durability (health.BodyDamageService); a vest worn out that way is gone and
 * stops no kill.
 * 保镖的防弹衣：没有原版护甲值的胸甲。像原版护甲一样右键穿上，所有人都能看到穿在身上，只有穿着时才能挡下击杀
 * （BodyguardVestService）。对部位血量池而言，它通过默认组件 {@code sparkdlc:body_armor} 成为胸、腹与双臂的护甲，部位伤害
 * 会损耗其耐久（health.BodyDamageService）；因此损坏的防弹衣随之消失，也就挡不了击杀。
 */
public final class BodyguardVestItem extends ArmorItem {
    public BodyguardVestItem(RegistryEntry<ArmorMaterial> material, Settings settings) {
        super(material, Type.CHESTPLATE, settings);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= 2; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.bodyguard_vest.tooltip.line" + line)
                    .styled(style -> style.withColor(0x808080).withItalic(false)));
        }
    }
}
