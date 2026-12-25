package dev.caecorthus.sparkdlc.mixin.role.civilian.demonhunter;

import dev.caecorthus.sparkdlc.role.civilian.demonhunter.DemonHunterPistolService;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Predicate;

/**
 * The second half of {@code DemonHunterGunPickupMixin}: only the picker's inventory scan ignores empty Demon Hunter
 * pistols (also loaded ones for a Demon Hunter). Other inventories and scans outside this pickup are untouched.
 * {@code DemonHunterGunPickupMixin} 的另一半：仅拾取者的背包扫描忽略空猎魔枪（猎魔人也忽略有弹的猎魔枪）。
 * 其他背包和本次拾取之外的扫描不受影响。
 */
@Mixin(PlayerInventory.class)
public abstract class DemonHunterHeldGunMixin {
    @Shadow
    @Final
    public PlayerEntity player;

    @ModifyVariable(method = "contains(Ljava/util/function/Predicate;)Z", at = @At("HEAD"), argsOnly = true)
    private Predicate<ItemStack> sparkdlc$pistolIsNoHeldGun(Predicate<ItemStack> predicate) {
        return DemonHunterPistolService.heldGunTest(this.player, predicate);
    }
}
