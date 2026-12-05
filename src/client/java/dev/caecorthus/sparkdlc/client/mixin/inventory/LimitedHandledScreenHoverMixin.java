package dev.caecorthus.sparkdlc.client.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.DrawContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * On the in-round inventory ({@code LimitedInventoryScreen}) the hovered hotbar or backpack slot gets
 * {@link ExpressUi#hover} instead of Wathe's white highlight. Wathe calls {@code drawSlotHighlight} inside its slot
 * loop, translated so that (x, y) is the slot's item position; the well around it starts 1 px up-left. Every other
 * {@code LimitedHandledScreen} keeps Wathe's highlight.
 * 在局内背包（{@code LimitedInventoryScreen}）上，悬停的快捷栏或背包格改用 {@link ExpressUi#hover}，不再使用 Wathe 的白色高亮。
 * Wathe 在槽位循环中调用 {@code drawSlotHighlight}，坐标已平移为槽位物品的位置；其外的凹槽从左上 1 像素处开始。其他
 * {@code LimitedHandledScreen} 保留 Wathe 的高亮。
 */
@Mixin(LimitedHandledScreen.class)
public abstract class LimitedHandledScreenHoverMixin {
    @WrapOperation(
            method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/client/gui/screen/ingame/LimitedHandledScreen;drawSlotHighlight(Lnet/minecraft/client/gui/DrawContext;III)V"
            )
    )
    private void sparkdlc$expressHover(DrawContext context, int x, int y, int z, Operation<Void> original) {
        if ((Object) this instanceof LimitedInventoryScreen) {
            ExpressUi.hover(context, x - 1, y - 1, ExpressUi.WELL_SIZE);
        } else {
            original.call(context, x, y, z);
        }
    }
}
