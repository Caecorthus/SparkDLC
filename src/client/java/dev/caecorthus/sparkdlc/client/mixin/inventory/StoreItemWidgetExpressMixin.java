package dev.caecorthus.sparkdlc.client.mixin.inventory;

import dev.caecorthus.sparkdlc.client.inventory.shop.ShopEntryPainter;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A Wathe shop entry ({@code LimitedInventoryScreen.StoreItemWidget}, which only ever lives on the in-round inventory)
 * is drawn by {@link ShopEntryPainter} in the 商店 panel's look instead of Wathe's {@code renderWidget} (vanilla button
 * sprite, {@code shop_slot_*} frame, white highlight, price tooltip box above the item). This replaced the two former
 * mixins on that method: the non-coin currency labels ({@code ShopCurrencyTexts}) are drawn by the painter itself,
 * and the engine discount's former green tint is gone (a discounted coin price is gold like the rest). Rendering only: the button's press action ({@code StoreBuyPayload(index)}), hitbox and
 * index are Wathe's.
 * Wathe 商店商品（{@code LimitedInventoryScreen.StoreItemWidget}，只存在于局内背包）改由 {@link ShopEntryPainter} 按“商店”面板
 * 外观绘制，取代 Wathe 的 {@code renderWidget}（原版按钮贴图、{@code shop_slot_*} 边框、白色高亮、物品上方的价格提示框）。它取代了
 * 该方法上原有的两个 mixin：非金币货币标签（{@code ShopCurrencyTexts}）由绘制类自己处理，动力折扣原有的绿色已取消（打折的金币价与其他金币价同为金色）。仅为渲染：按钮的按下动作
 * （{@code StoreBuyPayload(index)}）、点击范围与下标都保持 Wathe 原样。
 */
@Mixin(LimitedInventoryScreen.StoreItemWidget.class)
public abstract class StoreItemWidgetExpressMixin {
    // Keep Yarn: remapJar rewrites the selector to its intermediary name, which verifyUpstreamMixinSelectors checks.
    // 保持 Yarn：remapJar 会把选择器改写为 intermediary 名称，由 verifyUpstreamMixinSelectors 校验。
    @Inject(method = "renderWidget(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$renderExpressEntry(DrawContext context, int mouseX, int mouseY, float delta,
                                             CallbackInfo ci) {
        LimitedInventoryScreen.StoreItemWidget widget = (LimitedInventoryScreen.StoreItemWidget) (Object) this;
        ShopEntryPainter.paint(context, widget, ((ClickableWidget) (Object) this).isHovered());
        ci.cancel();
    }
}
