package dev.caecorthus.sparkdlc.client.mixin.item.knife;

import dev.caecorthus.sparkdlc.client.item.knife.WatheKnifeClient;
import dev.doctor4t.wathe.item.KnifeItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The knife's release in body-health mode ({@code WatheKnifeClient.silencesRelease}): Wathe's client stabs from
 * {@code onStoppedUsing} when the use key is let go after the windup; where the holder may raise a blade stance that
 * release only sharpens the knife, so the client half of the method is skipped and no stab packet leaves. Wathe's
 * method does nothing else on a client (no sound, no swing, no cooldown: the server writes the knife cooldown and
 * vanilla syncs it), so there is no other prediction to undo. Client worlds only; the server never reaches Wathe's
 * client branch, and what the server does at a release ({@code CloseQuartersKnifeItemMixin}'s capture,
 * {@code BladeStance.released}) is not touched.
 *
 * <p>Shared target. {@code CloseQuartersKnifeItemMixin} (common, HEAD) acts on server players only and on a client can
 * only cancel; {@code CloseQuartersKnifePredictionMixin} (client, priority 2000) cancels a release under Last Escape
 * or a forced lock. All three only ever cancel the same client branch, so their order changes nothing. The Vendetta
 * knife overrides {@code onStoppedUsing} and never runs this method.</p>
 *
 * 部位血量模式下小刀的松手（{@code WatheKnifeClient.silencesRelease}）：Wathe 的客户端在前摇之后松开使用键时从
 * {@code onStoppedUsing} 刺出；在持有者可以举起举刀架势的情况下，这次松手只是磨刀，因此跳过该方法的客户端部分，不发出任何刺击
 * 数据包。Wathe 的这个方法在客户端上不做别的事（没有音效、挥手或冷却：小刀冷却由服务端写入、由原版同步），因此没有其他预测需要
 * 撤销。只作用于客户端世界；服务端永远走不到 Wathe 的客户端分支，服务端在松手时所做的事（{@code CloseQuartersKnifeItemMixin} 的
 * 捕获、{@code BladeStance.released}）不受影响。
 *
 * <p>共用目标。{@code CloseQuartersKnifeItemMixin}（公共端，HEAD）只对服务端玩家起作用，在客户端上只可能取消；
 * {@code CloseQuartersKnifePredictionMixin}（客户端，优先级 2000）在脱险或强制锁定期间取消松手。三者都只会取消同一个客户端分支，
 * 因此它们的顺序不改变任何结果。复仇刀重写了 {@code onStoppedUsing}，从不执行本方法。</p>
 */
@Mixin(KnifeItem.class)
public abstract class KnifeItemBladeReleaseMixin {
    @Inject(method = "onStoppedUsing", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$releaseOnlySharpens(ItemStack stack, World world, LivingEntity user, int remainingUseTicks,
                                              CallbackInfo ci) {
        if (world.isClient && user instanceof PlayerEntity holder && WatheKnifeClient.silencesRelease(holder, stack)) {
            ci.cancel();
        }
    }
}
