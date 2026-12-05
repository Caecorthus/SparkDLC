package dev.caecorthus.sparkdlc.client.mixin.block.vending;

import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlock;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Creative Ctrl + pick block on either half of a vending machine copies its goods. Vanilla's {@code doItemPick}
 * copies the block entity at the aimed position, and only the lower half has one (the upper half's state still
 * reports a block entity, so vanilla does ask); this points that one lookup at the lower half. Everything after is
 * vanilla: the copied data carries the lower half's position, from which the server re-reads its own machine when the
 * creative slot packet arrives, and placing the item stocks the new machine (see {@code VendingMachineBlockEntity}).
 * 创造模式下对售货机任意半边按 Ctrl + 鼠标中键都会复制它的货品。原版的 {@code doItemPick} 复制瞄准位置的方块实体，而只有
 * 下半部分有方块实体（上半部分的状态仍声称有方块实体，所以原版确实会去查）；这里把那一次查找指向下半部分。其余都是原版行为：
 * 复制的数据带着下半部分的坐标，服务端收到创造模式物品栏数据包时据此从自己的售货机重新读取，放下物品时新售货机带上这些货品
 * （见 {@code VendingMachineBlockEntity}）。
 */
@Mixin(MinecraftClient.class)
public abstract class VendingMachinePickMixin {
    @Shadow
    @Nullable
    public ClientWorld world;

    @ModifyArg(
            method = "doItemPick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/world/ClientWorld;getBlockEntity(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/entity/BlockEntity;"
            ),
            allow = 1
    )
    private BlockPos sparkdlc$pickTheVendingMachinesLowerHalf(BlockPos pos) {
        if (world == null) {
            return pos;
        }
        BlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof VendingMachineBlock ? VendingMachineBlock.lowerPos(state, pos) : pos;
    }
}
