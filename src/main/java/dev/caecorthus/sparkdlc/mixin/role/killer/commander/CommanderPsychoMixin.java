package dev.caecorthus.sparkdlc.mixin.role.killer.commander;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderShop;
import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** Keep native public psycho lifecycle and music, bypassing only its bat grant and bat selection.
 *  保留原版公开疯魔的生命周期及音乐，只跳过发放与强选球棒。 */
@Mixin(value = PlayerPsychoComponent.class, remap = false)
public abstract class CommanderPsychoMixin {
    @Shadow @Final private PlayerEntity player;

    @Inject(method = "startPsycho(Ldev/doctor4t/wathe/api/event/PsychoType;)Z", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$checkCommanderPurchase(PsychoType type, CallbackInfoReturnable<Boolean> cir) {
        if (player instanceof ServerPlayerEntity server && CommanderRole.isCommander(server)
                && (type != PsychoType.PUBLIC || !CommanderShop.mayStartPsycho(server))) cir.setReturnValue(false);
    }

    @WrapOperation(method = "startPsycho(Ldev/doctor4t/wathe/api/event/PsychoType;)Z",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/util/ShopEntry;insertStackInFreeSlot(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/item/ItemStack;)Z"))
    private boolean sparkdlc$skipCommanderBat(PlayerEntity owner, ItemStack stack, Operation<Boolean> original) {
        return CommanderRole.isCommander(owner) || original.call(owner, stack);
    }

    @Inject(method = "startPsycho(Ldev/doctor4t/wathe/api/event/PsychoType;)Z", at = @At("RETURN"))
    private void sparkdlc$refreshCommanderCooldowns(PsychoType type, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && player instanceof ServerPlayerEntity server && CommanderRole.isCommander(server)) {
            CommanderShop.refreshPsychoCooldowns(server);
        }
    }

    @WrapOperation(method = "clientTick", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/game/GameFunctions;isPlayerPlayingAndAlive(Lnet/minecraft/entity/player/PlayerEntity;)Z"))
    private boolean sparkdlc$keepCommanderHotbar(PlayerEntity owner, Operation<Boolean> original) {
        return !CommanderRole.isCommander(owner) && original.call(owner);
    }

    @WrapOperation(method = "stopPsycho", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/player/PlayerInventory;remove(Ljava/util/function/Predicate;ILnet/minecraft/inventory/Inventory;)I"))
    private int sparkdlc$keepExistingCommanderBat(PlayerInventory inventory, Predicate<ItemStack> matches, int max,
                                                 Inventory craftingInput, Operation<Integer> original) {
        return CommanderRole.isCommander(player) ? 0 : original.call(inventory, matches, max, craftingInput);
    }
}
