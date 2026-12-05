package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.health.WornOnlyByBodyDamage;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;

import java.util.List;

/**
 * The Bodyguard's bulletproof vest: chest armour whose vanilla armour and toughness are its default attribute
 * modifiers (SparkDlcItems; owner 2026-12-01). Right-click equips it like vanilla armour, it shows on the body for
 * everyone, and it only stops a kill while worn (BodyguardVestService). For the body-health pool those attributes make
 * it armour for the chest, abdomen and arms (health.BodyArmor), and only body damage wears its durability
 * ({@link WornOnlyByBodyDamage}); for a victim the pool covers it is armour only and stops no kill (owner 2026-11-30,
 * BodyguardProtectionService.vestStopsKills).
 * 保镖的防弹衣：原版护甲与韧性来自其默认属性修饰符的胸甲（SparkDlcItems；所有者 2026-12-01）。像原版护甲一样右键穿上，所有人
 * 都能看到穿在身上，只有穿着时才能挡下击杀（BodyguardVestService）。对部位血量池而言，这些属性使它成为胸、腹与双臂的护甲
 * （health.BodyArmor），其耐久只由部位伤害损耗（{@link WornOnlyByBodyDamage}）；对血量池覆盖的受害者它只是护甲，不再挡下击杀
 * （所有者 2026-11-30，BodyguardProtectionService.vestStopsKills）。
 */
public final class BodyguardVestItem extends ArmorItem implements WornOnlyByBodyDamage {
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
