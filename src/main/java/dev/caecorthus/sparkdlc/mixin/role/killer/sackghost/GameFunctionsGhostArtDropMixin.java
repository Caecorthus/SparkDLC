package dev.caecorthus.sparkdlc.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtGuards;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps ghost arts out of Wathe's death-drop loop, whatever any {@code ShouldDropOnDeath} listener answers (BEAR /
 * USEC precedent); the victim's arts are then deleted by the {@code KillPlayer.AFTER} cleanup
 * ({@code GhostArtFeature}). Reads the item only. Server only: {@code killPlayer} never runs on the client.
 * 将诡物排除出 Wathe 死亡掉落流程，无论任何 {@code ShouldDropOnDeath} 监听器如何回答（沿用 BEAR / USEC 先例）；死者身上的诡物随后由
 * {@code KillPlayer.AFTER} 清理删除（{@code GhostArtFeature}）。只看物品。仅服务端。
 */
@Mixin(GameFunctions.class)
public abstract class GameFunctionsGhostArtDropMixin {
    @Inject(method = "shouldDropOnDeath", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$excludeGhostArts(ItemStack stack, PlayerEntity victim,
                                                  CallbackInfoReturnable<Boolean> cir) {
        if (GhostArtGuards.blocksDeathDrop(stack)) {
            cir.setReturnValue(false);
        }
    }
}
