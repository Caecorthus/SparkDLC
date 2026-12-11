package dev.caecorthus.sparkdlc.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtGuards;
import net.minecraft.block.BlockState;
import net.minecraft.block.DecoratedPotBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps a held ghost art out of a decorated pot on both sides: the pot answers
 * {@code SKIP_DEFAULT_BLOCK_INTERACTION}, so it never takes the item. A click with a ready art never reaches the pot
 * (it is forwarded to the art, {@code GhostArtFeature}); this covers an art on cooldown and a Wathe ornament that
 * forwards the click to its pot. Parallel to, never shared with, the other items' pot guards.
 * 在双端阻止饰纹陶罐收走手持的诡物：陶罐返回 {@code SKIP_DEFAULT_BLOCK_INTERACTION}，因此不会收走物品。诡物就绪时的点击到不了陶罐
 * （已转给诡物，见 {@code GhostArtFeature}）；这里覆盖冷却中的诡物以及把点击转发给所挂陶罐的 Wathe 装饰物。与其他物品的陶罐防护平行，
 * 绝不共享。
 */
@Mixin(DecoratedPotBlock.class)
public abstract class DecoratedPotBlockGhostArtMixin {
    @Inject(
            method = "onUseWithItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/block/BlockState;"
                    + "Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/Hand;"
                    + "Lnet/minecraft/util/hit/BlockHitResult;)Lnet/minecraft/util/ItemActionResult;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$keepGhostArtOutOfPot(ItemStack stack, BlockState state, World world, BlockPos pos,
                                               PlayerEntity player, Hand hand, BlockHitResult hit,
                                               CallbackInfoReturnable<ItemActionResult> cir) {
        if (GhostArtGuards.blocksBlockUse(stack, state)) {
            cir.setReturnValue(ItemActionResult.SKIP_DEFAULT_BLOCK_INTERACTION);
        }
    }
}
