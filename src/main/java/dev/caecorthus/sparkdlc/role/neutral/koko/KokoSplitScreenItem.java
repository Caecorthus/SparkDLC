package dev.caecorthus.sparkdlc.role.neutral.koko;

import java.util.List;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;

/**
 * 小分屏 Split Screen ({@code sparkdlc:koko_split_screen}), sold in Koko's shop for 25 coins, {@code maxCount(1)},
 * hidden when held (NoellesRoles hidden equipment). Whoever holds one is part of her audience
 * ({@link KokoSplitScreenService}); right-clicking another player slips it into their pocket.
 * <p>Client/server authority: the client answers CONSUME for any player target, so the interaction is sent without an
 * arm swing and without a prediction; the server decides ({@link KokoSplitScreenService#give}) and also answers
 * CONSUME on success, so nobody around sees an arm swing either.
 * 小分屏（{@code sparkdlc:koko_split_screen}），可可的商店以 25 金币出售，{@code maxCount(1)}，手持时对他人隐藏（NoellesRoles
 * 隐藏装备）。持有者就是她的观众（{@link KokoSplitScreenService}）；右键另一名玩家即可把它塞进对方口袋。
 * <p>客户端/服务端权威：客户端对任何玩家目标都回答 CONSUME，因此交互会发出、但不挥手也不做预测；由服务端决定
 * （{@link KokoSplitScreenService#give}），成功时同样回答 CONSUME，周围的人也看不到挥手。
 */
public final class KokoSplitScreenItem extends Item {
    public KokoSplitScreenItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        if (!(entity instanceof PlayerEntity)) {
            return ActionResult.PASS;
        }
        if (user.getWorld().isClient()) {
            return ActionResult.CONSUME;
        }
        if (!(user instanceof ServerPlayerEntity giver) || !(entity instanceof ServerPlayerEntity target)) {
            return ActionResult.PASS;
        }
        return KokoSplitScreenService.give(giver, target, stack) ? ActionResult.CONSUME : ActionResult.FAIL;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        // Stack data only: the creative search index builds tooltips off-thread with no player.
        // 只读物品堆数据：创造模式搜索索引会在后台线程、无玩家时构建提示文本。
        tooltip.add(Text.translatable("item.sparkdlc.koko_split_screen.tooltip.watch").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.sparkdlc.koko_split_screen.tooltip.give").formatted(Formatting.GRAY));
        super.appendTooltip(stack, context, tooltip, type);
    }
}
