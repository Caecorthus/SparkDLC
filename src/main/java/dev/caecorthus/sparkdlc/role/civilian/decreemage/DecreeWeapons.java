/*
 * Derived from StarRailExpress DecreeService (isGun, isKnife) at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostThreat;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import org.jetbrains.annotations.Nullable;

/**
 * What 禁止使用枪械 and 禁止使用刀具 call a gun and a knife. Both answers read the item alone, never its holder (the
 * iron rule: an item works, or here does not work, for whoever holds it), through tags the server sends, so both sides
 * agree.
 * <ul>
 *     <li><b>A gun</b> is an item in {@code sparkdlc:decree_guns}: Wathe's {@code wathe:guns}, the handguns
 *     ({@code sparkdlc:pistols}), the guns with a chosen fire button ({@code sparkdlc:fire_button_guns}: the
 *     double-barrel shotgun), the rifles (AXMC, M1903A4, M16A4), the launchers that shoot (the M32A1, the Potion
 *     Gunner's launcher), the Taser, the Shriek Gun and the Wither Gohei (its crimson skull is treated as a gunshot
 *     elsewhere, owner Q5); or anything the Sack Ghost's gun warning calls a gun ({@link SackGhostThreat#isGun}), so a
 *     rifle added to the Murder Sense list later is a gun here without a change. No gun: bows, the drones (they are
 *     flown, not fired), the capture device, thrown things, and the Murderous Witch's death ray, which is a skill of
 *     that role with no item (禁止释放技能 is the decree for it).</li>
 *     <li><b>A knife</b> is an item in {@code sparkdlc:decree_knives}: the thrust weapons
 *     ({@code sparkdlc:thrust_weapons}: Wathe's knife, the poison needle, the Feather Blade, the Ninja Knife), the
 *     thrown blades (the Ninja Shuriken, the Throwing Knife), and the other knives and swords (Swordfish, Cross Sword,
 *     Vendetta Knife, Barbarian Blade, Outlaw Knife, Rival Longblade, Ceremonial Sword, Blade of Justice, Peachwood
 *     Sword, Savior Lightsaber); or any item with a blade profile ({@link BladeProfiles#of}), so a new blade of the
 *     stance mechanic is a knife here without a change. No knife: axes (the tomahawk, the Dream's axe, the throwing
 *     axe), the bat and the fire poker.</li>
 * </ul>
 * A data pack may add to either tag.
 *
 * “禁止使用枪械”与“禁止使用刀具”所说的枪与刀。两个答案都只读取物品本身，从不读取持有者（铁令：物品对任何持有者都生效——在这里是
 * 都失效），并经由服务端下发的标签读取，因此两端一致。<b>枪</b>：{@code sparkdlc:decree_guns} 中的物品——Wathe 的
 * {@code wathe:guns}、各把手枪（{@code sparkdlc:pistols}）、可自选开火键的枪（{@code sparkdlc:fire_button_guns}：双管猎枪）、
 * 步枪（AXMC、M1903A4、M16A4）、会发射的发射器（M32A1、药炮手的炮筒）、电击枪、尖啸枪与凋灵御币（其赤色凋灵之首在别处按枪击
 * 处理，所有者 Q5）；或被布袋鬼的枪械警示认作枪的任何物品（{@link SackGhostThreat#isGun}），因此日后加入杀意感知清单的步枪无需
 * 改动此处。不算枪：弓、无人机（是操控而非开火）、捕捉装置、投掷物，以及杀意魔女的死亡射线——那是该职业的技能，没有物品（对应的
 * 律令是“禁止释放技能”）。<b>刀</b>：{@code sparkdlc:decree_knives} 中的物品——刺击武器（{@code sparkdlc:thrust_weapons}：
 * Wathe 小刀、毒针、羽刃、忍者刀）、投掷刀具（手里剑、飞刀），以及其他刀剑（剑鱼、十字剑、仇杀者之刃、野人利刃、亡命徒之刀、对立
 * 长刀、仪式剑、义之剑、桃木剑、救世主光剑）；或任何带刀刃配置的物品（{@link BladeProfiles#of}），因此架势机制的新刀无需改动此处。
 * 不算刀：斧（战术斧、巨幕铁斧、飞斧）、球棒与火钳。数据包可以向两个标签追加物品。
 */
public final class DecreeWeapons {
    public static final TagKey<Item> GUNS = TagKey.of(RegistryKeys.ITEM, SparkDLC.id("decree_guns"));
    public static final TagKey<Item> KNIVES = TagKey.of(RegistryKeys.ITEM, SparkDLC.id("decree_knives"));

    private DecreeWeapons() {
    }

    /** Both sides: whether 禁止使用枪械 forbids this stack. / 两端通用：“禁止使用枪械”是否禁止该物品堆。 */
    public static boolean isGun(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && (stack.isIn(GUNS) || SackGhostThreat.isGun(stack));
    }

    /** Both sides: whether 禁止使用刀具 forbids this stack. / 两端通用：“禁止使用刀具”是否禁止该物品堆。 */
    public static boolean isKnife(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && (stack.isIn(KNIVES) || BladeProfiles.of(stack) != null);
    }
}
