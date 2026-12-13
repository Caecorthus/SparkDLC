package dev.caecorthus.sparkdlc.client.mixin.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawayCamouflageTextures;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A camouflaged Stowaway is drawn with its block texture for every viewer, a low-sanity one included (owner
 * 2026-12-12: "希望偷渡客不会被低san特效影响"). NoellesRoles' {@code insaneSeesMorphs} answers {@code getTexture} at HEAD
 * with a shuffled player's skin for a viewer below depressed sanity and returns early, which skips every RETURN hook;
 * Wathe's psycho skin and the Morphling reagent do the same. So the camouflage is a cancelling HEAD inject too, at
 * priority 400: HEAD callbacks run in ascending priority, so it answers before all of them (the Depression psycho skin
 * at 500 included). The {@code @WrapMethod}s on this method (Ponder actors, the Lone Walker's watcher) stay outside it.
 * 已变色的偷渡客对所有观察者（包括低理智观察者）都显示方块贴图（所有者 2026-12-12：“希望偷渡客不会被低san特效影响”）。
 * NoellesRoles 的 {@code insaneSeesMorphs} 会在 {@code getTexture} 的 HEAD 处为理智低于抑郁的观察者返回被洗牌玩家的皮肤并提前
 * 返回，从而跳过所有 RETURN 钩子；Wathe 的疯魔皮肤与变形者试剂同样如此。因此变色也是可取消的 HEAD 注入，优先级 400：HEAD
 * 回调按优先级从低到高执行，所以它先于上述全部作答（含优先级 500 的抑郁疯魔皮肤）。此方法上的 {@code @WrapMethod}（思索演员、
 * 独行者的旁观者）仍在它外层。
 */
@Mixin(value = PlayerEntityRenderer.class, priority = 400)
public abstract class StowawayCamouflageSkinMixin {
    @Inject(method = "getTexture(Lnet/minecraft/client/network/AbstractClientPlayerEntity;)Lnet/minecraft/util/Identifier;",
            at = @At("HEAD"), cancellable = true)
    private void sparkdlc$camouflageSkin(AbstractClientPlayerEntity player, CallbackInfoReturnable<Identifier> cir) {
        if (!StowawayCamouflageTextures.disguised(player)) return;
        Identifier texture = StowawayCamouflageTextures.texture(player, null);
        if (texture != null) cir.setReturnValue(texture);
    }
}
