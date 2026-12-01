package dev.caecorthus.sparkdlc.client.mixin.inventory;

import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The 技能 panel ({@link InventoryActionPanel}) on Wathe's {@code LimitedInventoryScreen}. A fresh panel is created at
 * the HEAD of {@code init} with injector {@code order = 900}, so it runs before every default-order (1000) role
 * handler at that HEAD whatever the order of the client mixin config, and the roles register their rows on the new
 * panel (also after a resize, which re-runs {@code init}); a role's {@code InventoryActionPanel.of(this)} is never
 * null or a stale panel. The panel is painted at the TAIL of Wathe's {@code drawBackground}, after the 背包 panel and before
 * the screen's widgets, so the role buttons draw over it. Its layout is fed and placed by {@code InventoryScreenZones}
 * at the head of {@code render}. Display only.
 * Wathe {@code LimitedInventoryScreen} 上的“技能”面板（{@link InventoryActionPanel}）。在 {@code init} 的 HEAD 处以注入器
 * {@code order = 900} 新建面板，因此无论客户端 mixin 配置的顺序如何，它都先于该 HEAD 处所有默认顺序（1000）的职业处理执行，职业把行
 * 注册到新面板上（缩放后重新执行 {@code init} 时同样如此）；职业读取的 {@code InventoryActionPanel.of(this)} 绝不会为 null 或旧面板。面板在 Wathe {@code drawBackground} 的 TAIL 处绘制，晚于背包面板、早于界面控件，职业按钮因此画在其上。其布局由
 * {@code InventoryScreenZones} 在 {@code render} 开头提供与放置。仅为显示。
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class LimitedInventoryScreenActionPanelMixin extends LimitedHandledScreen<PlayerScreenHandler>
        implements InventoryActionPanel.Holder {
    @Unique
    @Nullable
    private InventoryActionPanel sparkdlc$actionPanel;

    protected LimitedInventoryScreenActionPanelMixin(PlayerScreenHandler handler, PlayerInventory inventory,
                                                     Text title) {
        super(handler, inventory, title);
    }

    @Override
    public @Nullable InventoryActionPanel sparkdlc$actionPanel() {
        return sparkdlc$actionPanel;
    }

    // Keep Yarn: init overrides Screen.init; remapJar rewrites the selector to its intermediary name. order 900: before
    // the role rows' default-order HEAD handlers, which call InventoryActionPanel.of(this).
    // 保持 Yarn：init 覆写 Screen.init，remapJar 会把选择器改写为 intermediary 名称。order 900：先于调用
    // InventoryActionPanel.of(this) 的各职业默认顺序 HEAD 处理。
    @Inject(method = "init()V", at = @At("HEAD"), order = 900)
    private void sparkdlc$createActionPanel(CallbackInfo ci) {
        sparkdlc$actionPanel = InventoryActionPanel.create((LimitedInventoryScreen) (Object) this,
                this::addDrawableChild);
    }

    @Inject(method = "drawBackground", at = @At("TAIL"))
    private void sparkdlc$paintActionPanel(DrawContext context, float delta, int mouseX, int mouseY,
                                           CallbackInfo ci) {
        if (sparkdlc$actionPanel != null) {
            sparkdlc$actionPanel.paint(context, this.textRenderer);
        }
    }
}
