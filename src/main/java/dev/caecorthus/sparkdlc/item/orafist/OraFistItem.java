/*
 * Derived from StarRailExpress BowenBadgeItem at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.orafist;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/**
 * The Ora Fist (欧拉一拳, owner 2026-12-09; StarRailExpress's {@code bowen_badge}), Jotaro's starter item. An item of no
 * role (iron rule): whoever holds it uses it, and nothing in its use, on either side, reads the holder's role. One per
 * stack.
 * 欧拉一拳（所有者 2026-12-09；残月的 {@code bowen_badge}），承太郎的开局物品。不属于任何职业的物品（铁令）：谁拿着谁就能用，
 * 两端的使用逻辑都不读取持有者的职业。每组一个。
 */
public class OraFistItem extends Item {
    public OraFistItem(Item.Settings settings) {
        super(settings);
    }

    public static Item.Settings createSettings() {
        return new Item.Settings().maxCount(1);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        return TypedActionResult.pass(user.getStackInHand(hand));
    }
}
