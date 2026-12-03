package dev.caecorthus.sparkdlc.mixin.item.blade;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A cancelled item use ends the blade stance ({@link BladeStance}). Every stun, daze, feign, session, parry and
 * Last Escape of the mod lowers a raised knife by calling {@code clearActiveItem()} directly, so that no release (and
 * no stab) fires; a hotbar change or a hand swap during a use ends in the same call. That is the one path they share,
 * and here it ends the stance as well. Vanilla's two ordinary ends of a use also finish in {@code clearActiveItem()}:
 * {@code stopUsingItem} (the use key was released) and {@code consumeItem} (the use ran its full time). Those leave
 * the stance alone, since a sharpened blade stays raised without the use key, so the hook ignores the call while
 * either is running. A release is also where a charge that the client counted full a tick or two ahead of the
 * server raises the stance ({@code BladeStance.released}). Server players only.
 *
 * <p>A clear that cancels nothing, vanilla's hotbar packet for a player using no item, is let through too
 * ({@code BladeStance.clearCancellingNothing}, from {@code ServerPlayNetworkHandlerBladeStanceMixin}).</p>
 *
 * <p>The lock sites that clear a use only while one is running end the stance themselves ({@code BladeStance.end}
 * next to their {@code clearActiveItem()}): a stance outlives the use that raised it.</p>
 *
 * 被取消的物品使用会结束举刀架势（{@link BladeStance}）。本模组的所有眩晕、假死、会话、格挡与脱险都通过直接调用
 * {@code clearActiveItem()} 来放下举起的刀，从而不触发松手（也就不会刺出）；使用期间切换快捷栏或换手同样以这个调用收尾。这是
 * 它们共有的唯一路径，这里让它同时结束架势。原版两种正常结束使用的方式也以 {@code clearActiveItem()} 收尾：
 * {@code stopUsingItem}（松开使用键）与 {@code consumeItem}（使用时间走完）。这两种不影响架势——磨好的刀不需要按住使用键也保持
 * 举起——因此在它们执行期间本钩子忽略该调用。松手同时也是“客户端比服务端早一两刻数满蓄力”时举起架势的时机
 * （{@code BladeStance.released}）。仅作用于服务端玩家。
 *
 * <p>未取消任何东西的清除——原版快捷栏数据包对未在使用物品的玩家的清除——同样放行（{@code BladeStance.clearCancellingNothing}，由
 * {@code ServerPlayNetworkHandlerBladeStanceMixin} 调用）。</p>
 *
 * <p>只在物品使用进行时才清除它的锁定点会自行结束架势（在其 {@code clearActiveItem()} 旁调用 {@code BladeStance.end}）：
 * 架势比举起它的那次使用活得更久。</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityBladeStanceMixin {
    /** How many ordinary ends of a use are running on this entity. / 该实体上正在执行的“正常结束使用”的层数。 */
    @Unique
    private int sparkdlc$ordinaryUseEnds;

    @WrapMethod(method = "stopUsingItem")
    private void sparkdlc$releaseKeepsStance(Operation<Void> original) {
        if ((Object) this instanceof ServerPlayerEntity player) {
            // The use is still running here: a charge that is complete at this release raises the stance.
            // 此时使用仍在进行：在这次松手时已完成的蓄力会举起架势。
            BladeStance.released(player);
        }
        sparkdlc$ordinaryUseEnds++;
        try {
            original.call();
        } finally {
            sparkdlc$ordinaryUseEnds--;
        }
    }

    @WrapMethod(method = "consumeItem")
    private void sparkdlc$finishedUseKeepsStance(Operation<Void> original) {
        sparkdlc$ordinaryUseEnds++;
        try {
            original.call();
        } finally {
            sparkdlc$ordinaryUseEnds--;
        }
    }

    @Inject(method = "clearActiveItem", at = @At("HEAD"))
    private void sparkdlc$cancelledUseEndsStance(CallbackInfo ci) {
        // A clear that cancels nothing (vanilla's hotbar packet with no use running) ends no stance either.
        // 未取消任何东西的清除（未在使用物品时原版的快捷栏数据包）同样不结束架势。
        if (sparkdlc$ordinaryUseEnds == 0 && !BladeStance.isClearCancellingNothing()
                && (Object) this instanceof ServerPlayerEntity player) {
            BladeStance.end(player);
        }
    }
}
