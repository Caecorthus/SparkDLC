package dev.caecorthus.sparkdlc.client.mixin.inventory;

import dev.caecorthus.sparkdlc.client.inventory.action.NoellesActionRow;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * NoellesRoles draws the Swapper's pick prompt and the Voodoo's natural-death notice itself at the HEAD of Wathe's
 * inventory {@code render}, before the screen's dim veil, centred just under the hotbar, where the 技能 panel now
 * stands. Its handlers are merged into Wathe's screen under mangled names, so no injection can reach their calls; this
 * drops exactly those draws ({@code drawTextWithShadow} with one of the three NoellesRoles keys while the in-round
 * inventory is open, {@link NoellesActionRow#relocatedPrompt}) and the panel draws the same text as its MUTED line.
 * Every other text draw goes through untouched.
 * NoellesRoles 在 Wathe 背包 {@code render} 的 HEAD 处、界面暗幕之前自行绘制交换者的选择提示与巫毒师的自然死亡提示，居中位于
 * 热栏正下方，即现在“技能”面板所在之处。它的处理方法以混淆名合并进 Wathe 界面，任何注入都无法命中其调用；这里只丢弃这几次绘制
 * （局内背包打开时、带三个 NoellesRoles 键之一的 {@code drawTextWithShadow}，见 {@link NoellesActionRow#relocatedPrompt}），由面板
 * 以 MUTED 行绘制相同文字。其他文字绘制一律不受影响。
 */
@Mixin(DrawContext.class)
public abstract class NoellesInventoryPromptMixin {
    @Inject(
            method = "drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;III)I",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$dropRelocatedPrompt(TextRenderer textRenderer, Text text, int x, int y, int color,
                                              CallbackInfoReturnable<Integer> cir) {
        if (NoellesActionRow.relocatedPrompt(text)) {
            cir.setReturnValue(x);
        }
    }
}
