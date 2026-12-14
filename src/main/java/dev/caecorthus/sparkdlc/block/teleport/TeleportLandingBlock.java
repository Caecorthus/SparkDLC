package dev.caecorthus.sparkdlc.block.teleport;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * A teleport landing, a map-maker block: where a pad linked one way puts its players, on top of it. It keeps nothing
 * itself; the pad holds the link.
 * <p>
 * 落点，供地图作者使用的方块：单向绑定的传送点把玩家放到它的上方。它自身不保存任何东西，绑定由传送点保存。
 */
public class TeleportLandingBlock extends Block {
    public static final MapCodec<TeleportLandingBlock> CODEC = createCodec(TeleportLandingBlock::new);

    public TeleportLandingBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType options) {
        super.appendTooltip(stack, context, tooltip, options);
        tooltip.add(Text.translatable("block.sparkdlc.teleport_landing.tooltip").formatted(Formatting.GRAY));
    }
}
