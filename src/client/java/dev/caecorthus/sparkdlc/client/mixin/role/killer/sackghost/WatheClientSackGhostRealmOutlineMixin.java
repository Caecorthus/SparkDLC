package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmOutline;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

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
    @ModifyReturnValue(method = "getInstinctHighlight", at = @At("RETURN"))
    private static int sparkdlc$sackGhostRealmOutline(int originalColor, Entity target) {
        return SackGhostRealmOutline.resolve(originalColor, target);
    }
}
