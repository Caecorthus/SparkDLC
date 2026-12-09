package dev.caecorthus.sparkdlc.item.crowbar;

import dev.doctor4t.wathe.item.CrowbarItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * The Destruction Crowbar (破坏撬棍, {@code sparkdlc:destruction_crowbar}, owner 2026-12-09): the Devil's Sister's
 * starter item, an item of no role (iron rule "items are never bound to a role"): whoever holds it pries doors and
 * vent hatches and mines windows as with Wathe's crowbar, and it cools down {@link CrowbarRules#DESTRUCTION_COOLDOWN_TICKS}
 * (10 s) where Wathe's cools down {@link CrowbarRules#COOLDOWN_TICKS} (30 s). It is a Wathe {@code CrowbarItem}, not a
 * look-alike class: the door pry is Wathe's own {@code useOnBlock} (adventure-usable, recorded in the replay under this
 * item's id) and every mixin of this mod into {@code CrowbarItem} applies to it. The places that ask "is this stack
 * Wathe's crowbar" (Wathe's vent hatch and room door, this mod's window, duel, Wraith and Magician rules) ask
 * {@link CrowbarRules#isCrowbar} instead. Nothing here reads the holder's role.
 * 破坏撬棍（{@code sparkdlc:destruction_crowbar}，所有者 2026-12-09）：恶魔之妹的开局物品，不属于任何职业（铁令“物品永远不绑定
 * 角色”）：任何持有者都能像用 Wathe 撬棍一样撬门、撬通风口、挖窗户，冷却为 {@link CrowbarRules#DESTRUCTION_COOLDOWN_TICKS}
 * （10 秒），而 Wathe 撬棍为 {@link CrowbarRules#COOLDOWN_TICKS}（30 秒）。它就是 Wathe 的 {@code CrowbarItem}，而不是外观相似的
 * 另一个类：撬门走 Wathe 自己的 {@code useOnBlock}（冒险模式可用，以本物品的 id 记入回放），本模组对 {@code CrowbarItem} 的每个
 * mixin 都对它生效。原先询问“这是不是 Wathe 撬棍”的地方（Wathe 的通风口与房门，本模组的窗户、决斗、冤魂与魔术师规则）改为询问
 * {@link CrowbarRules#isCrowbar}。这里不读取持有者的职业。
 */
public final class DestructionCrowbarItem extends CrowbarItem {
    public DestructionCrowbarItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.destruction_crowbar.desc").formatted(Formatting.GRAY));
    }
}
