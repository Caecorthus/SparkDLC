package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.mapedit.MapEditScreen;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep native editing, scrolling, caret and selection; only workbench-owned text loses its shadow. */
@Mixin(TextFieldWidget.class)
public abstract class MapEditTextFieldMixin {
    @WrapOperation(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/OrderedText;III)I"))
    private int sparkdlc$plainOwnedText(DrawContext context, TextRenderer renderer, OrderedText text, int x, int y, int color, Operation<Integer> original) {
        return MapEditScreen.ownsInput(this) ? context.drawText(renderer, text, x, y, color, false) : original.call(context, renderer, text, x, y, color);
    }

    @WrapOperation(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;III)I"))
    private int sparkdlc$plainOwnedPlaceholder(DrawContext context, TextRenderer renderer, Text text, int x, int y, int color, Operation<Integer> original) {
        return MapEditScreen.ownsInput(this) ? context.drawText(renderer, text, x, y, color, false) : original.call(context, renderer, text, x, y, color);
    }

    @WrapOperation(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;III)I"))
    private int sparkdlc$plainOwnedCaret(DrawContext context, TextRenderer renderer, String text, int x, int y, int color, Operation<Integer> original) {
        return MapEditScreen.ownsInput(this) ? context.drawText(renderer, text, x, y, color, false) : original.call(context, renderer, text, x, y, color);
    }
}
