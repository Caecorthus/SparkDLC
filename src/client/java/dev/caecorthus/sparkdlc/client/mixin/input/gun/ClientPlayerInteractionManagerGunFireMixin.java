package dev.caecorthus.sparkdlc.client.mixin.input.gun;

import dev.caecorthus.sparkdlc.client.input.gun.GunFireController;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * While the left button fires the covered guns, a right click must not fire them as well: the injection sits on
 * {@code interactItem}, which vanilla runs only after a block and an entity interaction had their turn, so doors,
 * buttons and containers keep the right click and only the leftover click is swallowed. With the setting off nothing is
 * swallowed and the guns keep their shipped right-click shot (owner 2026-12-05, "开枪的优先级比开门低").
 * 左键给覆盖的枪开火时，右键也不能同时开火：注入点在 {@code interactItem}，原版只有在方块与实体交互都试过之后才会走到这里，
 * 因此门、按钮与容器仍拿到右键，只有剩下的那次点击被吃掉。设置关闭时什么都不拦，枪械保留自带的右键射击
 * （所有者 2026-12-05，「开枪的优先级比开门低」）。
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerGunFireMixin {
    @Inject(method = "interactItem", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$keepRightClickForDoors(PlayerEntity player, Hand hand,
                                                 CallbackInfoReturnable<ActionResult> cir) {
        if (GunFireController.suppressesRightClickItemUse(player)) {
            cir.setReturnValue(ActionResult.PASS);
        }
    }
}
