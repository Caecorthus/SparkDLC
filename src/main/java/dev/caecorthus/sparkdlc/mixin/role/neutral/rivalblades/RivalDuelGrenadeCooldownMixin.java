package dev.caecorthus.sparkdlc.mixin.role.neutral.rivalblades;

import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.item.GrenadeItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Cap only the throw's base cooldown on both sides, before traits modify it. A refill never clears other locks.
 * 双端只在投掷时缩短基础冷却，词条仍照常生效。补给时不会清除其他限制。
 */
@Mixin(GrenadeItem.class)
public abstract class RivalDuelGrenadeCooldownMixin {
    @ModifyArg(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/ItemCooldownManager;set(Lnet/minecraft/item/Item;I)V"), index = 1)
    private int sparkdlc$duelGrenadeCooldown(Item item, int ticks, @Local(argsOnly = true) PlayerEntity player) {
        return item == WatheItems.GRENADE && RivalDuelWorldComponent.isDueling(player)
                ? Math.min(ticks, RivalBladesRules.GRENADE_COOLDOWN_TICKS) : ticks;
    }
}
