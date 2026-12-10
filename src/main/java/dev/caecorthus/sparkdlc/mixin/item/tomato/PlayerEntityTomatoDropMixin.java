package dev.caecorthus.sparkdlc.mixin.item.tomato;

import dev.caecorthus.sparkdlc.item.tomato.TomatoThrows;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A Tomato a player lays down by hand counts as that player's throw ({@link TomatoThrows#laidDown}). The drop key
 * never drops a Tomato in a round (it throws, {@code ServerPlayNetworkHandlerTomatoDropMixin}), and Wathe refuses the
 * inventory screen's drops (a throw click on a slot, a click outside the window) only while the train HUD is on
 * ({@code ScreenHandlerMixin#wathe$preventInScreenDrop}). Where it lets one through, the drop ends in vanilla
 * {@code PlayerEntity#dropItem(ItemStack, boolean, boolean)} with ownership retained. RETURN of that method (vanilla target, default remap; the drop itself is never changed or cancelled, so
 * the order among the RETURN hooks here decides nothing): the entity vanilla built already carries the dropper as its
 * thrower, this adds the dropper's 20 s cooldown. A drop without ownership (a death drop, an overflow of
 * {@code offerOrDrop}) is nobody's throw and passes. Reads the item and the round, never a role.
 * 玩家亲手放下的西红柿算作该玩家的一次投掷（{@link TomatoThrows#laidDown}）。对局中丢弃键从不丢下西红柿（而是投出，见
 * {@code ServerPlayNetworkHandlerTomatoDropMixin}），而 Wathe 只在列车 HUD 开启时拒绝背包界面的丢弃（对槽位的丢弃点击、在窗口外的
 * 点击；{@code ScreenHandlerMixin#wathe$preventInScreenDrop}）。在它放行之处，丢弃最终进入原版
 * {@code PlayerEntity#dropItem(ItemStack, boolean, boolean)} 且保留归属。挂在该方法的 RETURN（原版目标，
 * 默认 remap；丢弃本身从不被改动或取消，因此此处各 RETURN 钩子的顺序不影响任何结果）：原版构造的实体已把丢弃者记为投掷者，这里再
 * 加上丢弃者的 20 秒冷却。不保留归属的丢弃（死亡掉落、{@code offerOrDrop} 的溢出）不是任何人的投掷，直接放行。只读物品与回合，
 * 从不读职业。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityTomatoDropMixin {
    @Inject(method = "dropItem(Lnet/minecraft/item/ItemStack;ZZ)Lnet/minecraft/entity/ItemEntity;", at = @At("RETURN"))
    private void sparkdlc$countLaidDownTomato(ItemStack stack, boolean throwRandomly, boolean retainOwnership,
                                              CallbackInfoReturnable<ItemEntity> cir) {
        if (retainOwnership) {
            TomatoThrows.laidDown((PlayerEntity) (Object) this, cir.getReturnValue());
        }
    }
}
