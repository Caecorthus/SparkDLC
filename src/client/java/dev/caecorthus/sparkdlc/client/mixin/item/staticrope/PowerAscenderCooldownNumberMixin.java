package dev.caecorthus.sparkdlc.client.mixin.item.staticrope;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.item.staticrope.PowerAscenderClient;
import dev.doctor4t.wathe.client.gui.CooldownRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * While the power ascender is clipped onto a rope ({@link PowerAscenderClient#isClipped}), Wathe's cooldown number
 * above the selected slot (its one {@code drawTextWithShadow} in {@code CooldownRenderer#renderHud}) is skipped for
 * the ascender: the full overlay then means "clipped on", and the client-only cooldown behind it has no real length
 * to count down. Only that draw is wrapped, like {@code M32CooldownNumberMixin} on the same call, so the two wraps and
 * the Grand Witch sword's HEAD injector run in any order. Any other item, or the ascender when not clipped (the
 * 0.5 s toggle debounce), keeps Wathe's number. Pinned in {@code verifyClientMixinSelectors}.
 * 动力爬绳器扣在绳上期间（{@link PowerAscenderClient#isClipped}），对爬绳器跳过 Wathe 在选中格上方的冷却数字
 * （{@code CooldownRenderer#renderHud} 中唯一的 {@code drawTextWithShadow}）：此时满格遮罩表示「已扣绳」，其背后的仅客户端
 * 冷却没有可倒数的真实时长。与同一调用上的 {@code M32CooldownNumberMixin} 一样只包装这一次绘制，因此两个包装与大魔女仪礼剑的
 * HEAD 注入无论先后都不受影响。其他物品，或未扣绳时的爬绳器（0.5 秒切换防抖），都保留 Wathe 数字。已在
 * {@code verifyClientMixinSelectors} 中固定。
 */
@Mixin(CooldownRenderer.class)
public abstract class PowerAscenderCooldownNumberMixin {
    @WrapOperation(
            method = "renderHud",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;III)I"
            )
    )
    private static int sparkdlc$hideClippedAscenderNumber(
            DrawContext context,
            TextRenderer renderer,
            String text,
            int x,
            int y,
            int color,
            Operation<Integer> original
    ) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (PowerAscenderClient.isClipped() && client.player != null
                && client.player.getMainHandStack().isOf(SparkDlcItems.powerAscender())) {
            return 0;
        }
        return original.call(context, renderer, text, x, y, color);
    }
}
