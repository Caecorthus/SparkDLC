package dev.caecorthus.sparkdlc.mixin.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusPlatterService;
import dev.doctor4t.wathe.item.CocktailItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A drink a virus-laced platter handed out infects its drinker even when its item never reaches Wathe's
 * {@code PoisonUtils.applyFoodPoison}: NoellesRoles' Fine Drink and Base Spirit, which a platter can serve, override
 * {@code finishUsing} without eating, so {@code PoisonUtilsVirusFoodMixin} never sees them. Written like
 * {@code ItemStackPoisonAppleDrinkMixin}: every cocktail finishing use is reported here first; the Virus on the item
 * is spent at once ({@code VirusPlatterService.onEat}), so a cocktail that does eat is not infected twice.
 * 放了病毒的餐盘发出的饮品，即使其物品从不调用 Wathe 的 {@code PoisonUtils.applyFoodPoison}，也会感染饮用者：餐盘可以盛放的
 * NoellesRoles 精酿与基酒重写了 {@code finishUsing} 且不走进食，因此 {@code PoisonUtilsVirusFoodMixin} 看不到它们。写法同
 * {@code ItemStackPoisonAppleDrinkMixin}：每一杯鸡尾酒使用完毕时先在此报告；物品上的病毒当即用掉
 * （{@code VirusPlatterService.onEat}），因此会走进食的鸡尾酒不会被感染两次。
 */
@Mixin(ItemStack.class)
public abstract class ItemStackVirusDrinkMixin {
    @Inject(method = "finishUsing", at = @At("HEAD"))
    private void sparkdlc$infectFromVirusDrink(
            World world,
            LivingEntity user,
            CallbackInfoReturnable<ItemStack> cir
    ) {
        ItemStack stack = (ItemStack) (Object) this;
        if (user instanceof PlayerEntity player && stack.getItem() instanceof CocktailItem) {
            VirusPlatterService.onEat(player, stack);
        }
    }
}
