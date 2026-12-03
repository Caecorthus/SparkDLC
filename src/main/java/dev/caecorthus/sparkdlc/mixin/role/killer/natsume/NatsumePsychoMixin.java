package dev.caecorthus.sparkdlc.mixin.role.killer.natsume;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeService;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeTasks;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Predicate;

/** Retains the native psycho timer, skin and music without the bat loadout. / 复用原生疯魔计时、皮肤和音乐，跳过球棒发放。 */
@Mixin(value = PlayerPsychoComponent.class, remap = false)
public abstract class NatsumePsychoMixin {
    @Shadow @Final private PlayerEntity player;

    @WrapOperation(method = "startPsycho(Ldev/doctor4t/wathe/api/event/PsychoType;)Z",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/util/ShopEntry;insertStackInFreeSlot(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/item/ItemStack;)Z"))
    private boolean sparkdlc$skipManiaBat(PlayerEntity owner, ItemStack stack, Operation<Boolean> original) {
        return NatsumeTasks.manic(owner) && NatsumeService.isNatsume(owner) || original.call(owner, stack);
    }

    @WrapOperation(method = "clientTick", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/game/GameFunctions;isPlayerPlayingAndAlive(Lnet/minecraft/entity/player/PlayerEntity;)Z"))
    private boolean sparkdlc$keepManiaHotbar(PlayerEntity owner, Operation<Boolean> original) {
        return !NatsumeTasks.manic(owner) && original.call(owner);
    }

    @WrapOperation(method = "stopPsycho", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/player/PlayerInventory;remove(Ljava/util/function/Predicate;ILnet/minecraft/inventory/Inventory;)I"))
    private int sparkdlc$keepExistingBat(PlayerInventory inventory, Predicate<ItemStack> matches, int max,
                                         Inventory craftingInput, Operation<Integer> original) {
        return NatsumeTasks.manic(player) ? 0 : original.call(inventory, matches, max, craftingInput);
    }
}
