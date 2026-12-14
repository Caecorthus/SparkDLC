package dev.caecorthus.sparkdlc.block.teleport;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A teleport pad, a map-maker block: a player who stands on it is moved on top of the block it is linked to, a
 * landing (one way) or another pad (both ways, see {@link TeleportPadService}). The link is made with the teleport
 * linker and kept by the pad's block entity. Like the other map fixtures it cannot be broken outside creative and drops
 * nothing.
 * <p>
 * 传送点，供地图作者使用的方块：站上去的玩家会被移到它所绑定方块的上方，绑定的是落点则为单向，绑定另一个传送点则为双向（见
 * {@link TeleportPadService}）。绑定由传送绑定器完成，保存在传送点的方块实体里。与其他地图设施一样，创造模式以外无法破坏，
 * 也不掉落。
 */
public class TeleportPadBlock extends Block implements BlockEntityProvider {
    public static final MapCodec<TeleportPadBlock> CODEC = createCodec(TeleportPadBlock::new);

    public TeleportPadBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    @Nullable
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new TeleportPadBlockEntity(pos, state);
    }

    @Override
    public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType options) {
        super.appendTooltip(stack, context, tooltip, options);
        tooltip.add(Text.translatable("block.sparkdlc.teleport_pad.tooltip").formatted(Formatting.GRAY));
    }
}
