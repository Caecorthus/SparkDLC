package dev.caecorthus.sparkdlc.item.pistol;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;

/**
 * The handguns, item tag {@code sparkdlc:pistols} (owner 2026-12-03: "将所有手枪（左轮之类的）改成左键开枪吧"). Every
 * pistol fires with the left button: the client's pistol input ({@code client.item.pistol.PistolLeftClick}) turns a
 * left press with a pistol in the main hand into the very use that a right click made before, and a right click no
 * longer uses a pistol in either hand. The tag says only which items take that input; how each one fires, what it
 * costs and who it may hit stay with the item. It is read through the tags the server sends, so a server without this
 * mod leaves every gun on Wathe's right click. Long guns, launchers, the Taser and the Shriek Gun are not in it.
 * 手枪，物品标签 {@code sparkdlc:pistols}（所有者 2026-12-03：“将所有手枪（左轮之类的）改成左键开枪吧”）。每把手枪都用左键
 * 开火：客户端的手枪输入（{@code client.item.pistol.PistolLeftClick}）把主手持手枪时的左键按下变成以前右键做出的同一次使用，
 * 右键则不再使用任一只手上的手枪。标签只说明哪些物品采用这种输入；每把枪如何开火、消耗什么、能打谁仍由物品自己决定。它通过
 * 服务端下发的标签读取，所以没有本模组的服务端上每把枪仍是 Wathe 的右键。长枪、发射器、电击枪与尖啸枪不在其中。
 */
public final class Pistols {
    public static final TagKey<Item> TAG = TagKey.of(RegistryKeys.ITEM, SparkDLC.id("pistols"));

    private Pistols() {
    }

    public static boolean isPistol(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isIn(TAG);
    }
}
