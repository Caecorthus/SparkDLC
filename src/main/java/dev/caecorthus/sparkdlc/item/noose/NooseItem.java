package dev.caecorthus.sparkdlc.item.noose;

import dev.doctor4t.wathe.util.AdventureUsable;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Noose ({@code sparkdlc:noose}, 套绳): 二阶堂希罗's trap, sold in her shop for {@link NooseRules#PRICE} coins and
 * hung under a block by whoever holds it, or thrown (owner 2026-12-04): a right-click on a block places it
 * ({@code NoosePlacement}), a right-click at nothing throws it ({@code NooseThrow}; it hangs where it strikes the
 * underside of a block). Usable in adventure mode ({@link AdventureUsable}, like the Seeker camera), stackable, one
 * consumed per placement or throw. The item is only the request: the server decides every placement and throw; the
 * client predicts nothing (CONSUME on a block, a swing in the air).
 * 套绳（{@code sparkdlc:noose}）：二阶堂希罗的陷阱，在她的商店以 {@link NooseRules#PRICE} 金币出售，持有者可把它挂在方块下方。
 * 也可以扔出（所有者 2026-12-04）：对方块右键即放置（{@code NoosePlacement}），对空右键即扔出（{@code NooseThrow}；撞到方块底面就挂在
 * 那里）。冒险模式下可用（{@link AdventureUsable}，与搜寻者摄像头相同），可堆叠，每次放置或投掷消耗一个。物品本身只是请求：每次放置与
 * 投掷都由服务端决定；客户端不做任何预测（对方块返回 CONSUME，对空只挥手）。
 */
public final class NooseItem extends Item implements AdventureUsable {
    private static final int TOOLTIP_LINES = 4;
    /** Nooses per stack; each purchase still arrives as its own item. / 每组数量；每次购买仍单独到手。 */
    public static final int MAX_STACK = 16;

    public NooseItem(Settings settings) {
        super(settings);
    }

    public static Item.Settings createSettings() {
        return new Item.Settings().maxCount(MAX_STACK);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        if (context.getWorld().isClient()) {
            return ActionResult.CONSUME;
        }
        if (!(context.getPlayer() instanceof ServerPlayerEntity placer)) {
            return ActionResult.FAIL;
        }
        return NooseService.place(placer, context);
    }

    /**
     * A right-click at nothing throws (vanilla only calls {@code use} when no block took the click). The client swings
     * the arm and predicts nothing else; the server throws or refuses on the action bar.
     * 对空右键即投掷（只有没有方块接住这次点击时原版才会调用 {@code use}）。客户端只挥手、不做其他预测；服务端投掷或在动作栏说明拒绝原因。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient()) {
            return TypedActionResult.success(stack, true);
        }
        if (!(user instanceof ServerPlayerEntity thrower)) {
            return TypedActionResult.fail(stack);
        }
        return NooseService.toss(thrower, hand);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= TOOLTIP_LINES; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.noose.tooltip.line" + line).formatted(Formatting.GRAY));
        }
        super.appendTooltip(stack, context, tooltip, type);
    }
}
