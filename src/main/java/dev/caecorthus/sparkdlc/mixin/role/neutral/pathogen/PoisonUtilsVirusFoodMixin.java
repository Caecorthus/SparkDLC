package dev.caecorthus.sparkdlc.mixin.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusPlatterService;
import dev.doctor4t.wathe.util.PoisonUtils;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wathe calls {@code applyFoodPoison(target, stack)} whenever a food or drink is consumed (eaten, drunk or fed): an item
 * a virus-laced platter handed out infects its eater there ({@code VirusPlatterService.onEat}). Wathe's own poison on
 * the same item is left to Wathe.
 * Wathe 在每次食物或饮品被食用（吃、喝或被喂）时调用 {@code applyFoodPoison(target, stack)}：放了病毒的餐盘发出的物品在此
 * 感染食用者（{@code VirusPlatterService.onEat}）。同一物品上 Wathe 自己的毒仍由 Wathe 处理。
 */
@Mixin(value = PoisonUtils.class, remap = false)
public abstract class PoisonUtilsVirusFoodMixin {
    @Inject(method = "applyFoodPoison", at = @At("HEAD"))
    private static void sparkdlc$infectFromVirusFood(PlayerEntity target, ItemStack stack, CallbackInfo ci) {
        VirusPlatterService.onEat(target, stack);
    }
}
