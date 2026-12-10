/*
 * Derived from StarRailExpress BowenBadgeItem at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.orafist;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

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

    /**
     * One right click is one punch. The client predicts nothing (no swing of its own: the server swings the hand that
     * punched, for everyone); the server decides in {@link OraFistService#punch}. Vanilla never calls this while the
     * item cools down.
     * 一次右键就是一拳。客户端不做任何预测（不自己挥手：由服务端为所有人挥动出拳的那只手）；由服务端在
     * {@link OraFistService#punch} 中判定。物品冷却期间原版不会调用此方法。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user instanceof ServerPlayerEntity serverUser) {
            return OraFistService.punch(serverUser) ? TypedActionResult.consume(stack) : TypedActionResult.pass(stack);
        }
        return TypedActionResult.consume(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.ora_fist.desc").formatted(Formatting.GRAY));
    }
}
