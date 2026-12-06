package dev.caecorthus.sparkdlc.mixin.gamemode.demolition;

import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionService;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In a demolition round only a living attacker picks the bomb up from the ground
 * ({@link DemolitionService#mayPickUpBomb}); a defender walks over it. Vanilla target, default remap; every other
 * stack and every pickup outside such a round is untouched.
 * 爆破对局中只有存活的进攻方能从地上捡起炸弹（{@link DemolitionService#mayPickUpBomb}）；防守方只会从它上面走过。原版目标，默认
 * 重映射；其他物品堆以及此类对局之外的拾取都不受影响。
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityBombPickupMixin {
    @Shadow
    public abstract ItemStack getStack();

    @Inject(method = "onPlayerCollision", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$onlyAttackersTakeTheBomb(PlayerEntity player, CallbackInfo ci) {
        if (!player.getWorld().isClient && DemolitionService.isBomb(getStack())
                && !DemolitionService.mayPickUpBomb(player)) {
            ci.cancel();
        }
    }
}
