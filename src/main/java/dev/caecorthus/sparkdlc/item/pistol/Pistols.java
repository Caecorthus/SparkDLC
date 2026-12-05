package dev.caecorthus.sparkdlc.item.pistol;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;

/**
 * The handguns, item tag {@code sparkdlc:pistols}, and the guns whose fire button each player chooses, item tag
 * {@code sparkdlc:fire_button_guns} (the pistols and the Hunter's double-barrel shotgun). Those guns fire with the
 * right button as in Wathe by default; the client setting "fire button" (owner 2026-12-05: "左轮、德林加、猎枪等其他枪械
 * 全部改回右键击发（除开镜枪、炮）。在 DLC 设置里加一个允许开火设置为鼠标左或右键的选项") moves them to the left button
 * instead, through the client's gun input ({@code client.item.pistol.PistolLeftClick}), which turns a left press with
 * such a gun in the main hand into the very use that a right click makes, and then lets a right click use none of them.
 * The tags say only which items take that input; how each one fires, what it costs and who it may hit stay with the
 * item. They are read through the tags the server sends, so a server without this mod leaves every gun on the right
 * click. The scoped rifles (M1903A4, AXMC), the launchers, the M16A4 (whose left button reloads), the Taser and the
 * Shriek Gun are in neither; from 2026-12-03 to 2026-12-05 the pistols fired with the left button for everyone.
 * 手枪，物品标签 {@code sparkdlc:pistols}；以及由每位玩家自选开火键的枪，物品标签 {@code sparkdlc:fire_button_guns}（各把手枪
 * 与猎人的双管猎枪）。这些枪默认与 Wathe 一样用右键开火；客户端设置“开火键”（所有者 2026-12-05：“左轮、德林加、猎枪等其他
 * 枪械全部改回右键击发（除开镜枪、炮）。在 DLC 设置里加一个允许开火设置为鼠标左或右键的选项”）可改为左键：客户端的枪械输入
 * （{@code client.item.pistol.PistolLeftClick}）把主手持此类枪时的左键按下变成右键所做的同一次使用，此时右键不再使用它们。
 * 标签只说明哪些物品采用这种输入；每把枪如何开火、消耗什么、能打谁仍由物品自己决定。它们通过服务端下发的标签读取，所以
 * 没有本模组的服务端上每把枪都是右键。开镜步枪（M1903A4、AXMC）、发射器、M16A4（其左键为换弹）、电击枪与尖啸枪都不在其中；
 * 2026-12-03 至 2026-12-05 期间手枪对所有人都是左键开火。
 */
public final class Pistols {
    public static final TagKey<Item> TAG = TagKey.of(RegistryKeys.ITEM, SparkDLC.id("pistols"));
    public static final TagKey<Item> FIRE_BUTTON_TAG = TagKey.of(RegistryKeys.ITEM, SparkDLC.id("fire_button_guns"));

    private Pistols() {
    }

    public static boolean isPistol(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isIn(TAG);
    }

    /** Whether the stack is a gun whose fire button the player chooses. / 是否是由玩家自选开火键的枪。 */
    public static boolean takesFireButton(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isIn(FIRE_BUTTON_TAG);
    }
}
