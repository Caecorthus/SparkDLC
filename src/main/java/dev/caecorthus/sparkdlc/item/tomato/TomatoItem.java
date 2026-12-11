/*
 * Derived from StarRailExpress TomatoItem at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.tomato;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * The Tomato (西红柿, owner 2026-12-09, adapted from StarRailExpress): one per stack, thrown with the drop key
 * ({@code mixin/item/tomato/ServerPlayNetworkHandlerTomatoDropMixin}, {@link TomatoThrows}). A Tomato Head drops one
 * at its death, but the item belongs to no role: whoever holds it throws it. The use key does nothing
 * (StarRailExpress's charged throw is not ported).
 * 西红柿（所有者 2026-12-09，改编自 StarRailExpress）：每组一个，用丢弃键投出
 * （{@code mixin/item/tomato/ServerPlayNetworkHandlerTomatoDropMixin}、{@link TomatoThrows}）。特码头死亡时会掉落一颗，但该物品不属于
 * 任何职业：谁持有谁就能投。使用键没有作用（未移植 StarRailExpress 的蓄力投掷）。
 */
public class TomatoItem extends Item {
    public TomatoItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (String line : Text.translatable("item.sparkdlc.tomato.desc").getString().split("\n")) {
            tooltip.add(Text.literal(line).formatted(Formatting.GRAY));
        }
    }
}
