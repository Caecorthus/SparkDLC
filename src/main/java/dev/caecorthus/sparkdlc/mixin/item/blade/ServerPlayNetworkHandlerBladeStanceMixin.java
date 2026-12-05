package dev.caecorthus.sparkdlc.mixin.item.blade;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A hotbar change ends no off-hand blade stance ({@code item.blade.BladeStance}). Vanilla's slot packet
 * ({@code onUpdateSelectedSlot}) calls {@code clearActiveItem()} on every slot change of a player whose active hand is
 * the main hand, which is every player using no item; {@code LivingEntityBladeStanceMixin} would take that for a
 * cancelled use and end the stance, now at the stance's price. With no use running the clear cancels nothing, so it
 * runs through {@code BladeStance.clearCancellingNothing} and the stance stays: an off-hand stance outlives a hotbar
 * change, as the blade rule says, and a main-hand one still ends by its own tick, its slot left behind. A clear that
 * does cancel a main-hand use is left as it was.
 * 切换快捷栏不会结束副手的刀刃架势（{@code item.blade.BladeStance}）。原版快捷栏数据包（{@code onUpdateSelectedSlot}）在活动手为
 * 主手的玩家每次切换格子时都会调用 {@code clearActiveItem()}，而这包括所有未在使用物品的玩家；{@code LivingEntityBladeStanceMixin}
 * 会把它当作被取消的使用并结束架势，如今还要付出架势的价格。没有使用在进行时这次清除并未取消任何东西，因此经由
 * {@code BladeStance.clearCancellingNothing} 执行，架势保留：副手架势按刀规则在切换快捷栏后继续，主手架势仍因离开原格子由其自身的刻
 * 结束。确实取消了主手使用的清除保持原样。
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerBladeStanceMixin {
    @WrapOperation(method = "onUpdateSelectedSlot",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayerEntity;clearActiveItem()V"),
            require = 1, allow = 1)
    private void sparkdlc$hotbarChangeCancelsNoStance(ServerPlayerEntity player, Operation<Void> original) {
        if (player.isUsingItem()) {
            original.call(player);
        } else {
            BladeStance.clearCancellingNothing(() -> original.call(player));
        }
    }
}
