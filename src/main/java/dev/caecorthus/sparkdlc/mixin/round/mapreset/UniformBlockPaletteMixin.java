package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import java.util.List;
import java.util.Optional;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.collection.IndexedIterable;
import net.minecraft.world.chunk.PalettedContainer;
import net.minecraft.world.chunk.ReadableContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Chunk saves during mass transfers expand even a single block state into 4096 indices, then discard them.
 * Return vanilla's single-entry representation before that allocation. Mixed palettes, biomes and packet
 * encoding stay on their original paths.
 * 集体转场触发区块保存时，原版即使整段只有一种方块状态，也会展开 4096 个索引再丢弃。
 * 在分配前直接返回原版单值格式；混合调色板、生物群系和网络编码仍走原流程。
 */
@Mixin(PalettedContainer.class)
public abstract class UniformBlockPaletteMixin {
    @Inject(method = "serialize", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$serializeUniformBlocks(IndexedIterable<BlockState> ids, PalettedContainer.PaletteProvider provider,
                                                CallbackInfoReturnable<ReadableContainer.Serialized<BlockState>> cir) {
        if (ids != Block.STATE_IDS || provider != PalettedContainer.PaletteProvider.BLOCK_STATE) return;
        var blocks = (PalettedContainer<?>) (Object) this;
        blocks.lock();
        try {
            BlockState first = (BlockState) blocks.get(0, 0, 0);
            if (!blocks.hasAny(state -> state != first)) {
                cir.setReturnValue(new ReadableContainer.Serialized<>(List.of(first), Optional.empty()));
            }
        } finally {
            blocks.unlock();
        }
    }
}
