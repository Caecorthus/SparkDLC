/*
 * Derived from StarRailExpress InvisbleHandItem (the GhostArtItem answer of AllowItemShowInHand) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArtItem;
import net.minecraft.item.ItemStack;

/**
 * A ghost art (诡物) is never drawn in a hand (StarRailExpress: "手持时不可见，背包图标正常显示"). The one question,
 * asked of the ITEM only (iron rule "items are never bound to a role": the holder's role, faction and form are never
 * read), so it is the same for whoever holds an art and for whoever looks:
 * <ul>
 * <li>first person, either hand: the hand is drawn as an empty hand ({@code GhostArtFirstPersonMixin}; the bare arm for
 * the main hand, nothing for the off hand, exactly as vanilla draws an empty stack);</li>
 * <li>third person, both hands, every viewer (the holder's own third-person view, spectators and the inventory doll
 * included): no item model ({@code GhostArtThirdPersonMixin}) and the arm hangs as with an empty hand
 * ({@code GhostArtArmPoseMixin});</li>
 * <li>other living players do not even receive the stack: the eight items are in
 * {@code compat.noellesroles.NoellesHiddenEquipmentRegistry} (registered in {@code SparkDLC}), so NoellesRoles'
 * equipment filter sends them an empty hand.</li>
 * </ul>
 * Nothing else is touched: the hotbar, inventory and tooltip icons, an item entity and an item frame use other
 * renderers and keep the item's model.
 * 诡物从不在手中绘制（StarRailExpress：“手持时不可见，背包图标正常显示”）。唯一的判断只看物品本身（铁令“物品永远不绑定角色”：
 * 从不读取持有者的职业、阵营或形态），因此谁拿、谁看都一样：
 * <ul>
 * <li>第一人称，任一只手：按空手绘制（{@code GhostArtFirstPersonMixin}；主手是空手臂，副手什么都不画，与原版绘制空物品堆完全一致）；</li>
 * <li>第三人称，双手，所有观察者（包括持有者自己的第三人称视角、旁观者与背包里的人物模型）：不画物品模型
 * （{@code GhostArtThirdPersonMixin}），手臂像空手一样垂下（{@code GhostArtArmPoseMixin}）；</li>
 * <li>其他存活玩家根本收不到这件物品：八件诡物已加入 {@code compat.noellesroles.NoellesHiddenEquipmentRegistry}
 * （在 {@code SparkDLC} 中注册），NoellesRoles 的装备过滤会给他们发送空手。</li>
 * </ul>
 * 其余一概不动：快捷栏、背包与提示框图标、掉落物实体和物品展示框使用别的渲染器，照常显示物品模型。
 */
public final class GhostArtHandVisibility {
    private GhostArtHandVisibility() {
    }

    /** Whether a held stack draws no model in the hand: any ghost art. / 手持物品堆是否不在手中绘制模型：任意诡物。 */
    public static boolean hidesInHand(ItemStack stack) {
        return stack.getItem() instanceof GhostArtItem;
    }

    /**
     * The stack a hand renderer should draw for {@code stack}: empty for a ghost art, the stack itself otherwise.
     * 手部渲染器应为 {@code stack} 绘制的物品堆：诡物为空，其余为物品堆本身。
     */
    public static ItemStack shownInHand(ItemStack stack) {
        return hidesInHand(stack) ? ItemStack.EMPTY : stack;
    }
}
