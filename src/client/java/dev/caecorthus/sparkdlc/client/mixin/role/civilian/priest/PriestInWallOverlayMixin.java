package dev.caecorthus.sparkdlc.client.mixin.role.civilian.priest;

import dev.caecorthus.sparkdlc.role.civilian.priest.PriestMobility;
import net.minecraft.block.BlockState;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A living Priest walks through blocks ({@code PriestMobility}, the common block-shape mixin), so its eyes are inside
 * a block whenever it crosses a wall; vanilla would cover the screen with that block's texture. For a mobile Priest
 * the "which block are the eyes in" question of {@code renderOverlays} answers none, so the overlay is not drawn;
 * fire and water overlays are untouched. With the eyes inside a block vanilla draws the world from there with that
 * block's faces culled: the Priest sees out of the wall on every side. Vanilla target, remap = true.
 * 存活的神父能穿过方块（{@code PriestMobility}，通用的方块形状 mixin），因此穿墙时眼睛会处在方块内部；原版会用该方块的贴图盖住屏幕。
 * 对可行动的神父，{@code renderOverlays} 的“眼睛在哪个方块里”回答为没有，因此不画这层遮挡；着火与水下遮挡不变。眼睛在方块内时，原版
 * 从那里绘制世界并剔除该方块的各面：神父能从墙里向四周看出去。原版目标，remap = true。
 */
@Mixin(InGameOverlayRenderer.class)
public abstract class PriestInWallOverlayMixin {
    @Inject(method = "getInWallBlockState", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$noInWallOverlayForPriest(PlayerEntity player,
                                                          CallbackInfoReturnable<BlockState> cir) {
        if (PriestMobility.isMobile(player)) {
            cir.setReturnValue(null);
        }
    }
}
