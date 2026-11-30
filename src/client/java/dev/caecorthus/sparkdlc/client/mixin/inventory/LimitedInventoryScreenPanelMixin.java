package dev.caecorthus.sparkdlc.client.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.inventory.InventoryPanelPainter;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenZones;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The 背包 panel and the screen's layout on Wathe's {@code LimitedInventoryScreen}. Wathe's {@code drawBackground}
 * draws two things: its 176x32 strip texture, which becomes the {@link InventoryPanelPainter} panel (backpack row,
 * rule, hotbar row, selected slot, all on {@link InventoryScreenLayout}'s rectangles), and its logo
 * ({@code game.png}), which is no longer drawn on this screen. At the RETURN of {@code init} (both of its returns:
 * Wathe returns early when the shop is empty) the screen gets its {@link InventoryScreenZones}; the {@code init} TAIL
 * handlers of other features run at the same return after this one (they come later in the mixin config), so the
 * layout is valid from the head of the first {@code render}, where the zones are refreshed before anything is drawn.
 * Display only: no slot, click, packet or shop index changes.
 * Wathe {@code LimitedInventoryScreen} 上的“背包”面板与界面布局。Wathe 的 {@code drawBackground} 画两样东西：176x32 热栏条贴图
 * （改为 {@link InventoryPanelPainter} 面板：背包行、刻线、快捷栏行与选中格，均位于 {@link InventoryScreenLayout} 的矩形上）以及
 * 标志 {@code game.png}（本界面不再绘制）。在 {@code init} 的 RETURN 处（两处返回都覆盖：商店为空时 Wathe 会提前返回）为界面挂上
 * {@link InventoryScreenZones}；其他功能的 {@code init} TAIL 处理在同一返回点于其后执行（在 mixin 配置中排在后面），因此布局自
 * 第一次 {@code render} 开头起有效，区域在那里于任何绘制之前刷新。
 * 仅为显示：不改槽位、点击、数据包或商店下标。
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class LimitedInventoryScreenPanelMixin extends LimitedHandledScreen<PlayerScreenHandler>
        implements InventoryScreenZones.Holder {
    @Unique
    @Nullable
    private InventoryScreenZones sparkdlc$zones;

    protected LimitedInventoryScreenPanelMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Override
    public @Nullable InventoryScreenZones sparkdlc$zones() {
        return sparkdlc$zones;
    }

    // Keep Yarn: init overrides Screen.init; remapJar rewrites the selector to its intermediary name. init re-runs after
    // clearChildren() on resize, so the zones are rebuilt with the screen.
    // 保持 Yarn：init 覆写 Screen.init，remapJar 会把选择器改写为 intermediary 名称。缩放时会在 clearChildren() 后重新执行
    // init，区域随界面一起重建。
    @Inject(method = "init()V", at = @At("RETURN"))
    private void sparkdlc$attachZones(CallbackInfo ci) {
        sparkdlc$zones = InventoryScreenZones.attach((LimitedInventoryScreen) (Object) this, this.x, this.y,
                this::addDrawableChild);
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("HEAD"))
    private void sparkdlc$refreshZones(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (sparkdlc$zones != null) {
            sparkdlc$zones.refresh((LimitedInventoryScreen) (Object) this, this.x, this.y);
        }
    }

    /**
     * Wathe's strip texture becomes the 背包 panel. The zones exist from {@code init} on; the fallback layout only
     * covers a frame drawn before it. / Wathe 热栏条贴图改为“背包”面板；区域自 {@code init} 起即存在，兜底布局只用于其之前的帧。
     */
    @WrapOperation(
            method = "drawBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;drawTexture(Lnet/minecraft/util/Identifier;IIIIII)V"
            )
    )
    private void sparkdlc$drawInventoryPanel(DrawContext context, Identifier texture, int x, int y, int u, int v,
                                             int width, int height, Operation<Void> original) {
        InventoryScreenLayout.Result layout = sparkdlc$zones != null ? sparkdlc$zones.layout()
                : InventoryScreenLayout.compute(this.width, this.height, this.x, this.y,
                InventoryScreenLayout.Contents.DEFAULT);
        LimitedInventoryScreen screen = (LimitedInventoryScreen) (Object) this;
        InventoryPanelPainter.paint(context, this.textRenderer, layout.inventory(),
                screen.player.getInventory().selectedSlot);
    }

    /**
     * Wathe's logo is no longer drawn on this screen (not replaced). / 本界面不再绘制 Wathe 标志（不做替换）。
     */
    @WrapOperation(
            method = "drawBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFFFFFF)V"
            )
    )
    private void sparkdlc$skipLogo(DrawContext context, Identifier texture, int x1, int x2, int y1, int y2, int z,
                                   float u1, float u2, float v1, float v2, float red, float green, float blue,
                                   float alpha, Operation<Void> original) {
    }
}
