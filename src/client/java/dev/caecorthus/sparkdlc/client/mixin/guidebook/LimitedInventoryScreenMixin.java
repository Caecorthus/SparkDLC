package dev.caecorthus.sparkdlc.client.mixin.guidebook;

import dev.caecorthus.sparkdlc.guidebook.GuidebookInputState;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Owner readers share the live inventory without a modal layer. / 本人阅读区与背包共存，保持原有容器操作。 */
@Mixin(LimitedInventoryScreen.class)
public abstract class LimitedInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    @Unique private dev.caecorthus.sparkdlc.client.guidebook.GuidebookInventoryPanels sparkdlc$panels;
    @Unique private GuidebookInputState sparkdlc$guideInput;

    protected LimitedInventoryScreenMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void sparkdlc$addGuidebook(CallbackInfo ci) {
        LimitedInventoryScreen screen = (LimitedInventoryScreen) (Object) this;
        if (sparkdlc$panels == null) {
            sparkdlc$panels = new dev.caecorthus.sparkdlc.client.guidebook.GuidebookInventoryPanels(screen);
        }
        // Resize reinitializes this screen while a guide-owned press may still be held.
        // 窗口缩放会重新初始化同一界面，保留尚未释放的指南输入。
        if (sparkdlc$guideInput == null) sparkdlc$guideInput = new GuidebookInputState();
        ScreenEvents.afterRender(screen).register((current, context, mouseX, mouseY, delta) ->
                sparkdlc$panels.render(context, mouseX, mouseY));
        ScreenEvents.remove(screen).register(current -> sparkdlc$panels.close());
        ScreenMouseEvents.allowMouseClick(screen).register((current, x, y, button) -> {
            boolean captured = sparkdlc$panels.capturesMouse(x, y);
            sparkdlc$guideInput.pressMouse(button, captured);
            if (captured) sparkdlc$panels.mouseClicked(x, y, button);
            return !captured;
        });
        ScreenMouseEvents.allowMouseRelease(screen).register((current, x, y, button) -> {
            sparkdlc$panels.mouseReleased(button);
            return !sparkdlc$guideInput.releaseMouse(button, false);
        });
        ScreenMouseEvents.allowMouseScroll(screen).register((current, x, y, horizontal, vertical) -> {
            boolean captured = sparkdlc$panels.capturesScroll(x, y);
            if (captured) sparkdlc$panels.mouseScrolled(x, y, vertical);
            return !captured;
        });
    }

    // Fabric has no per-screen drag events in this Minecraft version. 当前版本的 Fabric 没有界面级拖动事件。
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (sparkdlc$panels != null && sparkdlc$panels.mouseDragged(mouseX, mouseY, button)) return true;
        if (sparkdlc$guideInput != null && sparkdlc$guideInput.dragMouse(button, false)) return true;
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }
}
