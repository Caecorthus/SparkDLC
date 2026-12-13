package dev.caecorthus.sparkdlc.mixin.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusPlatterService;
import dev.doctor4t.wathe.block.FoodPlatterBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Right-clicking a food platter or drink tray with the Pathogen's Virus lays it on the platter (owner 2026-12-12;
 * {@code VirusPlatterService.lace}), the way Wathe's poison vial is handled inside the same method. A hook on the
 * platter, not the item's {@code useOnBlock}: Wathe's rounds run in adventure mode, where the item is never asked. A
 * Virus in hand never falls through to Wathe's platter, whatever the verdict (a creative player would otherwise put the
 * vial on it as food). Server only; the client keeps Wathe's own answer.
 * 手持病原体的病毒右键餐盘或饮品托盘，把病毒放进餐盘（所有者 2026-12-12；{@code VirusPlatterService.lace}），与 Wathe 在同一
 * 方法中处理毒药瓶的方式相同。挂在餐盘上而不是物品的 {@code useOnBlock}：Wathe 的对局处于冒险模式，物品不会被询问。无论判定
 * 结果如何，手中的病毒都不会落入 Wathe 的餐盘逻辑（否则创造模式玩家会把药瓶当作食物放上去）。仅服务端；客户端保留 Wathe 自己的
 * 回答。
 */
@Mixin(FoodPlatterBlock.class)
public abstract class FoodPlatterBlockVirusMixin {
    @Inject(method = "onUse", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$laceVirus(
            BlockState state,
            World world,
            BlockPos pos,
            PlayerEntity player,
            BlockHitResult hit,
            CallbackInfoReturnable<ActionResult> cir
    ) {
        if (world.isClient || !(player instanceof ServerPlayerEntity user)) {
            return;
        }
        ItemStack held = player.getStackInHand(Hand.MAIN_HAND);
        if (!held.isOf(SparkDlcItems.virus())) {
            return;
        }
        VirusPlatterService.lace(user, held, pos);
        cir.setReturnValue(ActionResult.SUCCESS);
    }
}
