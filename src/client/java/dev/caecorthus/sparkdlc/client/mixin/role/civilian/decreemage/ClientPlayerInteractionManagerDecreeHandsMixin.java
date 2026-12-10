package dev.caecorthus.sparkdlc.client.mixin.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The client half of the click refusal: {@code clickSlot} applies a click to the local screen handler before it sends
 * the packet, so a click the server will refuse ({@link DecreeHands#refusesClick}, the same call with the same synced
 * state) is dropped here and nothing flickers. This matters under 禁止切换物品, where the inventory still opens: the
 * number keys, the off-hand key and the drop key over a slot all end in this method. Vanilla target, remap = true.
 * 点击拒绝的客户端部分：{@code clickSlot} 在发包之前先把点击应用到本地界面处理器，因此服务端将会拒绝的点击
 * （{@link DecreeHands#refusesClick}，同一调用、同一份同步状态）在这里直接丢弃，不会闪烁。这在背包仍可打开的“禁止切换物品”下尤其
 * 重要：数字键、副手键与悬停槽位时的丢弃键最终都到这个方法。原版目标，remap = true。
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerDecreeHandsMixin {
    @Inject(method = "clickSlot", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$dropDecreedClick(int syncId, int slotId, int button, SlotActionType actionType,
                                           PlayerEntity player, CallbackInfo ci) {
        if (DecreeHands.refusesClick(player, player.currentScreenHandler, slotId, actionType)) {
            ci.cancel();
        }
    }
}
