package dev.caecorthus.sparkdlc.mixin.item.crowbar;

import dev.caecorthus.sparkdlc.item.crowbar.CrowbarRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets a player in adventure mode (every Wathe round) mine a window with the crowbar ({@link CrowbarRules#mayMineWindow});
 * both the client (whether to start breaking) and the server (whether to accept it) ask this. Every other block,
 * item and player keeps vanilla's answer; against a server without this mod the client keeps it too.
 * 允许冒险模式（Wathe 的每一局）的玩家用撬棍挖窗户（{@link CrowbarRules#mayMineWindow}）；客户端（是否开始破坏）与服务端
 * （是否接受）都会询问这里。其他方块、物品与玩家保持原版结果；连接到未装本模组的服务端时，客户端同样保持原版结果。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityCrowbarWindowMixin {
    @Inject(method = "isBlockBreakingRestricted", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$crowbarMinesWindows(World world, BlockPos pos, GameMode gameMode,
                                               CallbackInfoReturnable<Boolean> cir) {
        PlayerEntity player = (PlayerEntity) (Object) this;
        if (!SparkDlcServerConnection.isUnconfirmedClientEntity(player)
                && CrowbarRules.mayMineWindow(player, world.getBlockState(pos))) {
            cir.setReturnValue(false);
        }
    }
}
