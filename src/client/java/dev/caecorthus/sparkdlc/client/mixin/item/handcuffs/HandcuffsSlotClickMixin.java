package dev.caecorthus.sparkdlc.client.mixin.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.Handcuffs;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The client half of the cuffed player's click refusal: {@code clickSlot} applies a click to the local screen handler
 * before it sends the packet, so every slot click of a cuffed player (the server refuses them all) is dropped here
 * and nothing flickers. The inventory still opens for looking; the number keys, the off-hand key and the drop key
 * over a slot all end in this method. Same hook as {@code ClientPlayerInteractionManagerDecreeHandsMixin}; either one
 * cancelling is the whole result. Vanilla target, remap = true.
 * 被铐玩家点击拒绝的客户端部分：{@code clickSlot} 在发包之前先把点击应用到本地界面处理器，因此被铐玩家的每次槽位点击（服务端
 * 全部拒绝）在这里直接丢弃，不会闪烁。背包仍可打开查看；数字键、副手键与悬停槽位时的丢弃键最终都到这个方法。与
 * {@code ClientPlayerInteractionManagerDecreeHandsMixin} 是同一个钩子；任一方取消即为最终结果。原版目标，remap = true。
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class HandcuffsSlotClickMixin {
    @Inject(method = "clickSlot", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$dropCuffedClick(int syncId, int slotId, int button, SlotActionType actionType,
                                          PlayerEntity player, CallbackInfo ci) {
        if (Handcuffs.isCuffed(player)) {
            ci.cancel();
        }
    }
}
