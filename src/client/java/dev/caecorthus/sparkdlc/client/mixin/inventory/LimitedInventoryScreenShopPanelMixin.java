package dev.caecorthus.sparkdlc.client.mixin.inventory;

import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenZones;
import dev.caecorthus.sparkdlc.client.inventory.shop.InventoryShopPanel;
import dev.caecorthus.sparkdlc.client.inventory.shop.ShopPageArrowWidget;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The 商店 panel on Wathe's {@code LimitedInventoryScreen}. At the RETURN of {@code init} (both returns) the two header
 * page arrows are added (hidden until {@link InventoryShopPanel#place} shows them); at the TAIL of
 * {@code drawBackground}, which Wathe's {@code render} calls before any widget is drawn, the panel is painted under
 * the shop entries. The entries themselves are moved by {@code InventoryScreenZones.refresh} and drawn by
 * {@code StoreItemWidgetExpressMixin}. Display only.
 * Wathe {@code LimitedInventoryScreen} 上的“商店”面板。在 {@code init} 的 RETURN 处（两处返回）加入标题栏的两个翻页箭头（在
 * {@link InventoryShopPanel#place} 显示之前隐藏）；在 {@code drawBackground} 的 TAIL 处（Wathe 的 {@code render} 在绘制任何控件
 * 之前调用它）于商品之下绘制面板。商品本身由 {@code InventoryScreenZones.refresh} 移动、由 {@code StoreItemWidgetExpressMixin}
 * 绘制。仅为显示。
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class LimitedInventoryScreenShopPanelMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    protected LimitedInventoryScreenShopPanelMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    // Keep Yarn: init overrides Screen.init; remapJar rewrites the selector to its intermediary name.
    // 保持 Yarn：init 覆写 Screen.init，remapJar 会把选择器改写为 intermediary 名称。
    @Inject(method = "init()V", at = @At("RETURN"))
    private void sparkdlc$addShopPageArrows(CallbackInfo ci) {
        addDrawableChild(new ShopPageArrowWidget(this, ExpressUi.Direction.PREVIOUS));
        addDrawableChild(new ShopPageArrowWidget(this, ExpressUi.Direction.NEXT));
    }

    @Inject(method = "drawBackground", at = @At("TAIL"))
    private void sparkdlc$drawShopPanel(DrawContext context, float delta, int mouseX, int mouseY, CallbackInfo ci) {
        InventoryScreenLayout.Result layout = InventoryScreenZones.layoutOf(this);
        if (layout != null) {
            InventoryShopPanel.paint(context, this.textRenderer, this, layout);
        }
    }
}
