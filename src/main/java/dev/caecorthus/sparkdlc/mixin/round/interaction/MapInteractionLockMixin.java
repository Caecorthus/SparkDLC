package dev.caecorthus.sparkdlc.mixin.round.interaction;

import dev.caecorthus.sparkdlc.round.interaction.MapInteractionLock;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The block half of the round's map interaction lock (see {@link MapInteractionLock}): a locked block state answers its
 * two use entry points itself, {@code SKIP_DEFAULT_BLOCK_INTERACTION} and {@code PASS}, so the block does nothing and
 * vanilla goes on to the held item's own use. Both interaction managers call these two methods, so client prediction
 * and the server agree without a packet being dropped; a {@code UseBlockCallback} FAIL would end the whole right-click.
 * The question costs nothing for creative players, spectators and worlds without a running round.
 * 对局地图交互锁的方块部分（见 {@link MapInteractionLock}）：被锁的方块状态自己回答两个使用入口，分别返回
 * {@code SKIP_DEFAULT_BLOCK_INTERACTION} 与 {@code PASS}，方块因此什么也不做，原版继续执行手持物品自身的使用。两端的交互
 * 管理器都调用这两个方法，客户端预测与服务端结论一致，也不会丢包；{@code UseBlockCallback} 的 FAIL 则会终止整次右键。
 * 对创造模式玩家、旁观者以及没有进行中对局的世界，这次询问没有开销。
 */
@Mixin(AbstractBlock.AbstractBlockState.class)
public abstract class MapInteractionLockMixin {
    @Inject(method = "onUseWithItem", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$skipLockedUseWithItem(ItemStack stack, World world, PlayerEntity player, Hand hand,
                                                BlockHitResult hit, CallbackInfoReturnable<ItemActionResult> cir) {
        if (MapInteractionLock.locksBlock(player, world, hit.getBlockPos(), (BlockState) (Object) this)) {
            cir.setReturnValue(ItemActionResult.SKIP_DEFAULT_BLOCK_INTERACTION);
        }
    }

    @Inject(method = "onUse", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$skipLockedUse(World world, PlayerEntity player, BlockHitResult hit,
                                        CallbackInfoReturnable<ActionResult> cir) {
        if (MapInteractionLock.locksBlock(player, world, hit.getBlockPos(), (BlockState) (Object) this)) {
            cir.setReturnValue(ActionResult.PASS);
        }
    }
}
