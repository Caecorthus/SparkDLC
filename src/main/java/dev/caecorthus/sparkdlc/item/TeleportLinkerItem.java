package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.block.teleport.TeleportPadService;
import net.minecraft.block.BlockState;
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
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;

/**
 * The teleport linker, a map-maker tool: right-click a teleport pad or landing, then another, to link them (see
 * {@link TeleportPadService}); left-click a pad to switch its announcement. It glints while it holds a first choice;
 * sneak-right-clicking the air drops that choice.
 * <p>
 * 传送绑定器，供地图作者使用的工具：先右键一个传送点或落点，再右键另一个，即可绑定（见 {@link TeleportPadService}）；左键
 * 传送点开关它的传送提示。持有首个选择时物品发光；潜行对空气右键放弃该选择。
 */
public class TeleportLinkerItem extends Item {

    public TeleportLinkerItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        if (!TeleportPadService.isTeleportBlock(world.getBlockState(pos))) {
            return ActionResult.PASS;
        }
        if (world instanceof ServerWorld serverWorld && context.getPlayer() instanceof ServerPlayerEntity player) {
            TeleportPadService.useLinker(player, context.getStack(), serverWorld, pos);
        }
        return ActionResult.success(world.isClient);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!user.isSneaking() || !TeleportPadService.hasSelection(stack)) {
            return TypedActionResult.pass(stack);
        }
        if (user instanceof ServerPlayerEntity player) {
            TeleportPadService.dropSelection(player, stack);
        }
        return TypedActionResult.success(stack, world.isClient);
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return TeleportPadService.hasSelection(stack) || super.hasGlint(stack);
    }

    /**
     * A left-click on a pad switches its announcement, the way the debug stick acts on a left-click; the linker never
     * breaks a teleport block, so a creative-mode click cannot remove one by accident.
     * 左键传送点开关它的传送提示，与调试棒响应左键的方式相同；绑定器从不破坏传送方块，因此创造模式下的点击不会误拆。
     */
    @Override
    public boolean canMine(BlockState state, World world, BlockPos pos, PlayerEntity miner) {
        if (world instanceof ServerWorld serverWorld && miner instanceof ServerPlayerEntity player
                && state.isOf(SparkDlcBlocks.teleportPad())) {
            TeleportPadService.toggleAnnouncement(player, serverWorld, pos);
        }
        return !TeleportPadService.isTeleportBlock(state);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        tooltip.add(Text.translatable("item.sparkdlc.teleport_linker.tooltip.bind").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.sparkdlc.teleport_linker.tooltip.unlink").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.sparkdlc.teleport_linker.tooltip.announce").formatted(Formatting.GRAY));
        BlockPos selected = TeleportPadService.selectedPos(stack);
        if (selected != null) {
            tooltip.add(Text.translatable("item.sparkdlc.teleport_linker.tooltip.selected",
                    TeleportPadService.coords(selected)).formatted(Formatting.AQUA));
        }
    }
}
