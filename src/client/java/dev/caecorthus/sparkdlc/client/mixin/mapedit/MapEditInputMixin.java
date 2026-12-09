package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import dev.caecorthus.sparkdlc.client.mapedit.MapEditPicking;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The map editor's world picking. While a pick is armed, a left click writes the first corner instead of attacking
 * (and never breaks the block), a right click writes the second corner instead of using the held item. Both seams
 * only answer when {@link MapEditPicking} consumes the click, so nothing changes for a player who is not picking.
 * 地图编辑器的世界取点。取点预备期间，左键写入第一个角而非攻击（也绝不破坏方块），右键写入第二个角而非使用手中物品。
 * 两个接缝只在 {@link MapEditPicking} 消费点击时作答，因此对不在取点的玩家没有任何改变。
 */
@Mixin(value = MinecraftClient.class, priority = 1500)
public abstract class MapEditInputMixin {

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$mapEditPickFirstCorner(CallbackInfoReturnable<Boolean> cir) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (MapEditPicking.onAttack(client)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$mapEditPickSecondCorner(CallbackInfo ci) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (MapEditPicking.onUse(client)) {
            ci.cancel();
        }
    }

        @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
        private void sparkdlc$protectPickingBlocks(boolean breaking, CallbackInfo ci) {
            if (MapEditPicking.armed()) ci.cancel();
        }

        @Inject(method = "openGameMenu", at = @At("HEAD"), cancellable = true)
        private void sparkdlc$cancelPicking(boolean pauseOnly, CallbackInfo ci) {
            if (MapEditPicking.cancel((MinecraftClient) (Object) this)) ci.cancel();
        }
}
