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
 * The Undercover's CQCM ballistic mask: a helmet whose vanilla armour and knockback resistance are its default
 * attribute modifiers (SparkDlcItems; owner 2026-12-01), drawn on the face by the vanilla armour layer. Right-click
 * puts it on; the first time an Undercover puts it on, stage 2 begins (UndercoverService). It can be taken off again
 * (empty hand, Shift + right-click) without leaving stage 2. For the body-health pool its armour attribute makes it
 * head armour (health.BodyArmor), and only body damage wears its durability ({@link WornOnlyByBodyDamage}); a mask
 * worn out that way is gone, stage 2 stays.
 * 卧底的 CQCM 防弹面具：原版护甲与击退抗性来自其默认属性修饰符的头盔（SparkDlcItems；所有者 2026-12-01），由原版盔甲层画在
 * 脸上。右键戴上；卧底第一次戴上即进入第二阶段（UndercoverService）。可以再摘下（空手 Shift + 右键），摘下也不会退出第二阶段。
 * 对部位血量池而言，其护甲属性使它成为头部护甲（health.BodyArmor），其耐久只由部位伤害损耗（{@link WornOnlyByBodyDamage}）；
 * 因此损坏的面具随之消失，第二阶段不受影响。
 *
 * <p>Whoever holds it can wear it (owner 2026-11-30: use never reads the role), with vanilla's own armour use. A
 * wearer of another role gets what the mask itself does (the face model, the armour, the knockback resistance,
 * Speed I in a blackout) and never stage 2, which stays the Undercover's.</p>
 * <p>谁持有谁就能戴（负责人 2026-11-30：使用从不读取身份），走原版的盔甲使用逻辑。其他身份的佩戴者得到面具本身的效果
 * （脸上的模型、护甲、击退抗性、熄灯时的速度 I），但永远不会进入第二阶段，那只属于卧底。</p>
 */
public final class CqcmMaskItem extends ArmorItem implements WornOnlyByBodyDamage {
    public CqcmMaskItem(RegistryEntry<ArmorMaterial> material, Settings settings) {
        super(material, Type.HELMET, settings);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= 3; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.cqcm_mask.tooltip.line" + line)
                    .styled(style -> style.withColor(0x808080).withItalic(false)));
        }
    }
}
