package dev.caecorthus.sparkdlc.mixin.item.crowbar;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.item.crowbar.CrowbarRules;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wathe's room door knows its crowbar by item constant, twice: {@code determineInteractionType} reports
 * {@code USE_CROWBAR} to the {@code DoorInteraction} listeners, and {@code onUse} fails a locked door silently for it
 * (no "needs a key" sound or line), after which vanilla runs the item's own {@code useOnBlock}, the pry. Both questions
 * are also answered yes for the Destruction Crowbar ({@link CrowbarRules#isCrowbar}), so a door treats the two crowbars
 * alike; every other {@code ItemStack.isOf} of the two methods (lockpick, key) is passed through untouched, and Wathe's
 * own crowbar gets the answer it always got. Both sides, like the methods themselves.
 * Wathe 的房门两次按物品常量识别自己的撬棍：{@code determineInteractionType} 向 {@code DoorInteraction} 监听器报告
 * {@code USE_CROWBAR}；{@code onUse} 对上锁的门静默失败（没有“需要钥匙”的声音与提示），随后原版执行物品自己的
 * {@code useOnBlock}，也就是撬门。这两次询问对破坏撬棍同样回答“是”（{@link CrowbarRules#isCrowbar}），因此门对两根撬棍一视同仁；
 * 两个方法中其他的 {@code ItemStack.isOf}（撬锁器、钥匙）原样放行，Wathe 自己的撬棍得到的回答与原先相同。两端通用，与这两个方法
 * 本身一致。
 */
@Mixin(SmallDoorBlock.class)
public abstract class SmallDoorBlockDestructionCrowbarMixin {
    @WrapOperation(
            method = {"onUse", "determineInteractionType"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;isOf(Lnet/minecraft/item/Item;)Z"),
            require = 2
    )
    private boolean sparkdlc$eitherCrowbarIsACrowbarToTheDoor(ItemStack stack, Item item,
                                                               Operation<Boolean> original) {
        return original.call(stack, item) || (item == WatheItems.CROWBAR && CrowbarRules.isCrowbar(stack));
    }
}
