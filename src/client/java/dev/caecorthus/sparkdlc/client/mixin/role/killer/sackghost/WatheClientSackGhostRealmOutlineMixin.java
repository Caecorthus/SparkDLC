package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmOutline;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The Sack Ghost realm's mutual cyan outline, as the last fallback of Wathe's highlight: after the Black Raven (400),
 * the witch factor (300) and the Judge (200), fill absence only; an existing colour always wins, and the HEAD and
 * wrapping vetoes stay outside this point.
 * 布袋鬼里世界的同界青色描边，作为 Wathe 高亮的最后一个后备：排在黑羽鸦（400）、魔女因子（300）与法官（200）之后，仅填补无高亮；
 * 已有颜色始终优先，HEAD 与包裹式的否决仍在此点之外。
 */
@Mixin(value = WatheClient.class, remap = false, priority = 100)
public abstract class WatheClientSackGhostRealmOutlineMixin {
    @ModifyReturnValue(method = "getInstinctHighlight", at = @At("RETURN"))
    private static int sparkdlc$sackGhostRealmOutline(int originalColor, Entity target) {
        return SackGhostRealmOutline.resolve(originalColor, target);
    }
}
