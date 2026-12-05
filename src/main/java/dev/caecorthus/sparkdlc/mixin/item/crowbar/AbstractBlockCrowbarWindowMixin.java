package dev.caecorthus.sparkdlc.mixin.item.crowbar;

import dev.caecorthus.sparkdlc.item.crowbar.CrowbarRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A window under the crowbar breaks as fast as vanilla glass under an iron pickaxe
 * ({@link CrowbarRules#windowBreakingDelta}), whatever the window's own hardness. Both sides compute the progress, so
 * the client's crack animation and the server's acceptance agree. No window block overrides this method.
 * 撬棍下的窗户与铁镐下的原版玻璃破坏得一样快（{@link CrowbarRules#windowBreakingDelta}），与窗户自身的硬度无关。两端都计算
 * 进度，因此客户端的裂纹动画与服务端的判定一致。没有窗户方块覆写此方法。
 */
@Mixin(AbstractBlock.class)
public abstract class AbstractBlockCrowbarWindowMixin {
    @Inject(method = "calcBlockBreakingDelta", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$crowbarWindowSpeed(BlockState state, PlayerEntity player, BlockView world, BlockPos pos,
                                             CallbackInfoReturnable<Float> cir) {
        if (!SparkDlcServerConnection.isUnconfirmedClientEntity(player)
                && CrowbarRules.mayMineWindow(player, state)) {
            cir.setReturnValue(CrowbarRules.windowBreakingDelta(player, state));
        }
    }
}
