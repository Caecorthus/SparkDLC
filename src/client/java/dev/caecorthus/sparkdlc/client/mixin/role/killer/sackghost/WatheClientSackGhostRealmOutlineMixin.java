package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostBodyOutline;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostBodyOutlineRules;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmOutline;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Sack Ghost realm's mutual cyan outline, as the last fill-absence fallback of Wathe's highlight. Several
 * {@code @ModifyReturnValue(at RETURN)} hooks on one method run in ascending mixin priority (each is inserted right
 * before the {@code RETURN}, behind the ones applied earlier), so 450 answers after the Judge (200), the witch factor
 * (300) and the Black Raven resolver (400) had their say and only where all of them left -1; an existing colour always
 * wins. A return hook never sees the early return of a cancelling HEAD inject, and every {@code @WrapMethod} (Remilia's
 * Servant, the Undercover arbiter, Cooling Oil, the cloaks, blackout, Fear, the 2900+ vetoes) encloses it whatever its
 * priority, so each hide and veto still holds. {@code remap = false}: Wathe is not a Minecraft class.
 * 布袋鬼里世界的同界青色描边，作为 Wathe 高亮的最后一个“仅填补空缺”的后备。同一方法上的多个 {@code @ModifyReturnValue(at RETURN)}
 * 按 mixin 优先级升序执行（每个都插在 {@code RETURN} 之前、更早应用者之后），因此 450 在法官（200）、魔女因子（300）与黑羽鸦裁决（400）
 * 都作答之后、且它们都留下 -1 时才作答；已有颜色始终优先。返回钩子看不到取消式 HEAD 注入的提前返回，而所有 {@code @WrapMethod}
 * （大小姐的仆从、卧底裁决、风油精、各类隐蔽、熄灯、恐惧、2900 以上的否决）无论优先级都包在它外面，因此每一种隐藏与否决依然成立。
 * {@code remap = false}：Wathe 不是原版类。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 450)
public abstract class WatheClientSackGhostRealmOutlineMixin {
    /**
     * The realm's lying body, outlined for everyone in the Sack Ghost's colour (owner 2026-12-14). HEAD callbacks run
     * in ascending mixin priority, so 450 answers before the Fiend Moment (500, players only) and the Magician's puppet
     * answer (600), which would draw the body as its copied player, and before the trait and role HEADs (1000+): the
     * colour is the same for every viewer. Every {@code @WrapMethod} still encloses it (the Fear/Obscure veto exempts
     * it as a public outline).
     * 里世界的躺卧本体，以布袋鬼的颜色对所有人描边（所有者 2026-12-14）。HEAD 回调按 mixin 优先级升序执行，因此 450 早于魔人时刻
     * （500，只管玩家）与魔术师皮套的答复（600，否则会按被复制的玩家绘制本体）作答，也早于词条与职业的 HEAD（1000 以上）：每名观察者
     * 看到的颜色相同。所有 {@code @WrapMethod} 仍包在它外面（恐惧/障眼否决把它当作公开描边放行）。
     */
    @Inject(method = "getInstinctHighlight", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$sackGhostBodyOutline(Entity target, CallbackInfoReturnable<Integer> cir) {
        int color = SackGhostBodyOutline.color(target);
        if (color != SackGhostBodyOutlineRules.NONE) {
            cir.setReturnValue(color);
        }
    }

    @ModifyReturnValue(method = "getInstinctHighlight", at = @At("RETURN"))
    private static int sparkdlc$sackGhostRealmOutline(int originalColor, Entity target) {
        return SackGhostRealmOutline.resolve(originalColor, target);
    }
}
