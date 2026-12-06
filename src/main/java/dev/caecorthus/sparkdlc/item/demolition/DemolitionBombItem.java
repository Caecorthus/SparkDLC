package dev.caecorthus.sparkdlc.item.demolition;

import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionRules;
import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionService;
import dev.doctor4t.wathe.util.AdventureUsable;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

import java.util.List;

/**
 * The bomb of the demolition mode ({@code sparkdlc:demolition_bomb}, owner 2026-12-06): drawn as a block of TNT with
 * an enchantment glint. Holding the use button on the top of a bomb site block ({@link DemolitionService#BOMB_SITES})
 * for {@link DemolitionRules#PLANT_TICKS} plants it (owner 2026-12-06: 4 s): the click starts a vanilla item use of
 * that length, as a brush does, each of its ticks asks whether the plant goes on, and its end is the plant. The item
 * itself is only the request, every rule is {@link DemolitionService}'s. Usable in adventure mode
 * ({@link AdventureUsable}), which is how rounds run. Unlike every other item its carrier may drop it with the drop
 * key ({@code ServerPlayNetworkHandlerBombDropMixin}), and only a living attacker picks it up
 * ({@code ItemEntityBombPickupMixin}).
 * 爆破模式的炸弹（{@code sparkdlc:demolition_bomb}，所有者 2026-12-06）：外观是带附魔光效的 TNT 方块。对安放点方块
 * （{@link DemolitionService#BOMB_SITES}）的顶面按住使用键 {@link DemolitionRules#PLANT_TICKS} 即可安放（所有者 2026-12-06：
 * 4 秒）：点击开始一次该时长的原版物品“使用”（与刷子相同），其间每刻询问安放是否继续，结束时即安放。物品本身只是请求，全部规则都在
 * {@link DemolitionService}。冒险模式下
 * 可用（{@link AdventureUsable}），对局内正是冒险模式。与其他物品不同，携带者可以用丢弃键把它丢出
 * （{@code ServerPlayNetworkHandlerBombDropMixin}），且只有存活的进攻方能捡起它（{@code ItemEntityBombPickupMixin}）。
 */
public final class DemolitionBombItem extends Item implements AdventureUsable {
    private static final int TOOLTIP_LINES = 3;

    public DemolitionBombItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1).fireproof()
                .component(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        PlayerEntity player = context.getPlayer();
        World world = context.getWorld();
        if (player == null) {
            return ActionResult.PASS;
        }
        if (world.isClient) {
            // The held use is predicted from synced state, so that the client keeps the button "in use"; the server
            // decides, and ends a use it does not share through the tracked "using item" flag.
            // 按同步状态预测“按住使用”，使客户端保持按键处于使用中；由服务端决定，服务端不认可的使用会经由同步的“使用物品”
            // 标志结束。
            if (!DemolitionService.mayPlant(player, world, context.getBlockPos(), context.getSide())) {
                return ActionResult.PASS;
            }
            player.setCurrentHand(context.getHand());
            return ActionResult.CONSUME;
        }
        if (!(player instanceof ServerPlayerEntity serverPlayer) || !(world instanceof ServerWorld serverWorld)) {
            return ActionResult.PASS;
        }
        if (!DemolitionService.startPlanting(serverPlayer, serverWorld, context.getBlockPos(), context.getSide())) {
            return ActionResult.FAIL;
        }
        player.setCurrentHand(context.getHand());
        return ActionResult.CONSUME;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return DemolitionRules.PLANT_TICKS;
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (user instanceof ServerPlayerEntity player
                && !DemolitionService.keepPlanting(player, DemolitionRules.PLANT_TICKS - remainingUseTicks)) {
            player.stopUsingItem();
        }
    }

    @Override
    public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
        if (user instanceof ServerPlayerEntity player) {
            DemolitionService.finishPlanting(player, stack);
        }
        return stack;
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (user instanceof ServerPlayerEntity player) {
            DemolitionService.stopPlanting(player);
        }
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        for (int line = 1; line <= TOOLTIP_LINES; line++) {
            tooltip.add(Text.translatable("item.sparkdlc.demolition_bomb.tooltip.line" + line)
                    .formatted(Formatting.GRAY));
        }
    }
}
