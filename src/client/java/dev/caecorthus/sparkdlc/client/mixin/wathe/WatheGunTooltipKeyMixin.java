package dev.caecorthus.sparkdlc.client.mixin.wathe;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.util.UpstreamTextKeys;
import dev.doctor4t.ratatouille.util.TextUtils;
import dev.doctor4t.wathe.client.util.WatheItemTooltips;
import net.minecraft.item.Item;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/**
 * External Wathe seam (pinned in {@code watheClientMixinContracts}): Wathe's item tooltips whose upstream text the mod
 * retunes ({@link UpstreamTextKeys#textKey}; today the revolver's and the derringer's, which said right-click before
 * the pistols moved to left click) are drawn from the mod's own key, with Wathe's style and line breaks. Wathe builds
 * each line from {@code <item translation key>.tooltip} through ratatouille's {@code TextUtils.getTooltipForItem};
 * redefining that key would leave the shown text to namespace order. Every other item keeps Wathe's call.
 * 外部 Wathe 接缝（已固定在 {@code watheClientMixinContracts}）：本模组改写了上游文字的 Wathe 物品提示
 * （{@link UpstreamTextKeys#textKey}；目前是左轮和德林加的，手枪改为左键开枪前它们写的是右键）改从本模组自己的键绘制，
 * 沿用 Wathe 的样式与分行。Wathe 通过 ratatouille 的 {@code TextUtils.getTooltipForItem} 从 {@code <物品翻译键>.tooltip}
 * 生成各行；重新定义该键时显示哪段文字取决于命名空间顺序。其余物品仍走 Wathe 原本的调用。
 */
@Mixin(WatheItemTooltips.class)
public abstract class WatheGunTooltipKeyMixin {
    @WrapOperation(
            method = "addTooltipForItem",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/ratatouille/util/TextUtils;getTooltipForItem(Lnet/minecraft/item/Item;Lnet/minecraft/text/Style;)Ljava/util/List;"
            )
    )
    private static List<Text> sparkdlc$retunedTooltipKey(Item item, Style style, Operation<List<Text>> original) {
        // The key ratatouille would build. / ratatouille 会生成的键。
        String key = TextUtils.getItemTranslationKey(item) + ".tooltip";
        String retuned = UpstreamTextKeys.textKey(key);
        if (retuned.equals(key)) {
            return original.call(item, style);
        }
        return TextUtils.getWithLineBreaks(Text.translatable(retuned).setStyle(style));
    }
}
