package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.mixin.cooldown.ServerItemCooldownManagerAccessor;
import dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerItemCooldownManager;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Applies Fast Reload to police gun cooldowns on the revolver rule.
 * 快速装填只影响采用左轮冷却规则的警用枪械。
 */
@Mixin(value = ItemCooldownManager.class, priority = 925)
public abstract class FastReloadCooldownMixin {
    @ModifyVariable(method = "set", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int sparkdlc$reduceFastReloadRevolverCooldown(int duration, Item item) {
        if ((Object) this instanceof ServerItemCooldownManager serverCooldownManager) {
            ServerPlayerEntity player = ((ServerItemCooldownManagerAccessor) (Object) serverCooldownManager).sparkdlc$getPlayer();
            return VigilanteVeteranTraitService.fastReloadCooldown(item, duration, player);
        }
        return duration;
    }
}
