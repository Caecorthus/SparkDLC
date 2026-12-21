package dev.caecorthus.sparkdlc.mixin.role.civilian.bartender;

import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderMixing;
import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.doctor4t.wathe.item.CocktailItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.agmas.noellesroles.item.BaseSpiritItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * After NoellesRoles' silence check, an unfinished glass opens the shaker instead of starting a sip. Both sides
 * read ice and sugar from the same finished stack. / 在 NoellesRoles 沉默检查后，待调的酒打开摇酒壶而非开始饮用。
 * 两端从同一杯成品读取冰块与方糖。
 */
@Mixin(CocktailItem.class)
public abstract class BartenderCocktailUseTimeMixin {
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/item/ItemUsage;consumeHeldItem(Lnet/minecraft/world/World;"
                    + "Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/util/Hand;)Lnet/minecraft/util/TypedActionResult;"))
    private TypedActionResult<ItemStack> sparkdlc$mixBeforeDrinking(World world, PlayerEntity player, Hand hand,
            Operation<TypedActionResult<ItemStack>> original) {
        ItemStack glass = player.getStackInHand(hand);
        if (!BartenderMixing.pending(glass)) {
            return original.call(world, player, hand);
        }
        BartenderMixing.openHeld(player, hand);
        return TypedActionResult.success(glass, world.isClient());
    }

    @ModifyReturnValue(method = "getMaxUseTime", at = @At("RETURN"))
    private int sparkdlc$drinkTime(int useTicks, @Local(argsOnly = true) ItemStack stack) {
        if (stack.getItem() instanceof BaseSpiritItem && !BartenderMixing.pending(stack)) {
            return BartenderRules.drinkTicks(BaseSpiritItem.getIngredients(stack), useTicks);
        }
        return useTicks;
    }
}
