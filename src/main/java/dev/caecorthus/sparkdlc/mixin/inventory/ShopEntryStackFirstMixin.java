package dev.caecorthus.sparkdlc.mixin.inventory;

import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Owner 2026-12-14: a stackable item a player gets joins the pile they already have. Wathe's
 * {@code insertStackInFreeSlot} only ever takes an empty hotbar slot; at its HEAD the whole stack first tops up the
 * shown stacks it joins ({@link LimitedInventoryDelivery#topUpShownStacks}), and only otherwise does Wathe's own empty-
 * slot search run. The one hook covers Wathe's default {@code onBuy} (ghost trigger, fish bait, static rope deployer
 * and every other plain shop row), the psycho bat and every SparkDLC delivery that calls the static or
 * {@link LimitedInventoryDelivery#insertInShownSlot}. Wrappers of the call site (the second-row fallback, the psycho
 * mixins) still run around it. Items that never stack (max count 1) are untouched.
 * 所有者 2026-12-14：玩家新获得的可堆叠物品先并入已有的那一堆。Wathe 的 {@code insertStackInFreeSlot} 只会占用空的快捷栏位；
 * 在其 HEAD 处，整份物品堆先补充可合并的显示栏位堆叠（{@link LimitedInventoryDelivery#topUpShownStacks}），放不下时才执行
 * Wathe 自己的空栏位查找。这一个钩子覆盖 Wathe 默认的 {@code onBuy}（鬼魂触发器、鱼饵、包芯静力绳放置器及其他普通商店条目）、
 * 狂暴球棒，以及 SparkDLC 中调用该静态方法或 {@link LimitedInventoryDelivery#insertInShownSlot} 的所有交付。调用处的包装
 * （第二行回退、各狂暴 mixin）照常在外层执行。永不堆叠的物品（最大数量 1）不受影响。
 */
@Mixin(ShopEntry.class)
public abstract class ShopEntryStackFirstMixin {
    @Inject(method = "insertStackInFreeSlot", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$stackFirst(PlayerEntity player, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (LimitedInventoryDelivery.topUpShownStacks(player, stack)) {
            cir.setReturnValue(true);
        }
    }
}
