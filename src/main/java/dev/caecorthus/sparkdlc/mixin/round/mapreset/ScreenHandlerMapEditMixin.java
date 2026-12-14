package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A click inside a container of an editing copy (a chest stocked, a furnace emptied) changes the copy without a block
 * write, so it counts as unsaved work. The player's own inventory is no part of the map.
 * 在编辑副本的容器里点击（给箱子放货、清空熔炉）不经方块写入即改动副本，因此计为未保存工作。玩家自己的物品栏不属于地图。
 */
@Mixin(ScreenHandler.class)
abstract class ScreenHandlerMapEditMixin {
    @Inject(method = "onSlotClick", at = @At("HEAD"))
    private void sparkdlc$countContainerEdit(int slot, int button, SlotActionType action, PlayerEntity player,
                                             CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity editor && (Object) this != editor.playerScreenHandler) {
            SlimeMapEdits.markPlayerEdit(editor);
        }
    }
}
