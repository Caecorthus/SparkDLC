package dev.caecorthus.sparkdlc.mixin.role.civilian.bartender;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderMixing;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Vanilla can switch between two base spirits mid-sip. Stop before the poison and virus HEAD hooks, not just
 * before BaseSpiritItem applies the recipe. / 原版饮用途中可换成另一杯基酒。要先于毒和病毒的 HEAD 钩子拦下，
 * 不能只挡住 BaseSpiritItem 的酒效。
 */
@Mixin(ItemStack.class)
public abstract class UnmixedDrinkMixin {
    @WrapMethod(method = "finishUsing")
    private ItemStack sparkdlc$requireFinishedDrink(World world, LivingEntity user, Operation<ItemStack> original) {
        ItemStack stack = (ItemStack) (Object) this;
        return BartenderMixing.pending(stack) ? stack : original.call(world, user);
    }
}
