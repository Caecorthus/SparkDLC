package dev.caecorthus.sparkdlc.client.mixin.health.medical;

import dev.caecorthus.sparkdlc.client.health.medical.InventoryMedicalUse;
import dev.caecorthus.sparkdlc.client.health.medical.MedicalPortraitOverlay;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Inventory use of a medical item on Wathe's in-round screen ({@link InventoryMedicalUse}, owner 2026-12-01). A left
 * press with a medical stack on the cursor on a part of the top-left HUD body figure, which stays on screen under the
 * inventory, is taken at the HEAD of
 * {@code mouseClicked}: the payload is sent, the press reports handled, and Wathe's private {@code cancelNextRelease} is set, so its
 * {@code mouseReleased} returns before the cursor-stack PICKUP it would otherwise send for a press outside every slot.
 * Wathe's {@code onMouseClick(Slot, …)}, the one path of every slot click it predicts and sends, is bracketed so a
 * click that changed the cursor stack ends the predicted use; {@code tick} advances it, {@code removed} ends it and
 * the TAIL of {@code render} draws it with the hover tooltip ({@link MedicalPortraitOverlay}). Every other press,
 * release and slot click is untouched.
 * Wathe 局内界面上医疗物品的背包使用（{@link InventoryMedicalUse}，所有者 2026-12-01）。光标上是医疗物品时在背包下方仍显示的左上角 HUD 身体示意图部位上
 * 按下左键，于 {@code mouseClicked} 的 HEAD 处接管：发送数据包、报告已处理，并设置 Wathe 的私有字段 {@code cancelNextRelease}，
 * 使其 {@code mouseReleased} 在本会为点到槽位之外的按下发送的光标 PICKUP 之前返回。Wathe 的 {@code onMouseClick(Slot, …)} 是它
 * 预测并发送每次槽位点击的唯一路径，在其前后检查，使改变了光标物品堆的点击结束预测中的使用；{@code tick} 推进它，
 * {@code removed} 结束它，{@code render} 的 TAIL 连同悬停提示一起绘制它（{@link MedicalPortraitOverlay}）。其他按下、松开与
 * 槽位点击一律不变。
 */
@Mixin(LimitedHandledScreen.class)
public abstract class LimitedHandledScreenMedicalUseMixin extends Screen {
    @Shadow
    @Final
    protected ScreenHandler handler;
    @Shadow
    private boolean cancelNextRelease;

    protected LimitedHandledScreenMedicalUseMixin(Text title) {
        super(title);
    }

    // Keep Yarn: intermediary selectors crash runClient; remapJar emits the intermediary form verifyClientMixinSelectors checks.
    // 保持 Yarn：intermediary 选择器会使 runClient 崩溃；remapJar 生成的 intermediary 形式由 verifyClientMixinSelectors 校验。
    @Inject(method = "mouseClicked(DDI)Z", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$medicalPress(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (client != null && client.player != null
                && InventoryMedicalUse.press(this, handler, client.player, mouseX, mouseY, button)) {
            // Wathe's release clears the flag and returns; its press would have cleared it first.
            // Wathe 的松开会清除该标志并返回；它的按下本会先将其清除。
            cancelNextRelease = true;
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "onMouseClick(Lnet/minecraft/screen/slot/Slot;IILnet/minecraft/screen/slot/SlotActionType;)V",
            at = @At("HEAD"))
    private void sparkdlc$beforeSlotClick(Slot slot, int slotId, int button, SlotActionType action, CallbackInfo ci) {
        InventoryMedicalUse.beforeSlotClick(handler);
    }

    @Inject(method = "onMouseClick(Lnet/minecraft/screen/slot/Slot;IILnet/minecraft/screen/slot/SlotActionType;)V",
            at = @At("TAIL"))
    private void sparkdlc$afterSlotClick(Slot slot, int slotId, int button, SlotActionType action, CallbackInfo ci) {
        InventoryMedicalUse.afterSlotClick(handler);
    }

    @Inject(method = "tick()V", at = @At("HEAD"))
    private void sparkdlc$tickMedicalUse(CallbackInfo ci) {
        InventoryMedicalUse.tick(handler, client == null ? null : client.player);
    }

    @Inject(method = "removed()V", at = @At("HEAD"))
    private void sparkdlc$endMedicalUse(CallbackInfo ci) {
        InventoryMedicalUse.clear();
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("TAIL"))
    private void sparkdlc$drawMedicalUse(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (client != null && client.player != null) {
            MedicalPortraitOverlay.render(context, textRenderer, this, handler, client.player, mouseX, mouseY,
                    client.getRenderTickCounter().getTickDelta(false));
        }
    }
}
