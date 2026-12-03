package dev.caecorthus.sparkdlc.mixin.role.killer.commander;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.item.GrenadeItem;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only the Commander's active psycho skips the throw cooldown. / 仅指挥官在特殊疯魔期间跳过投掷冷却。 */
@Mixin(GrenadeItem.class)
public abstract class CommanderPsychoGrenadeMixin {
    @WrapWithCondition(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/ItemCooldownManager;set(Lnet/minecraft/item/Item;I)V"))
    private boolean sparkdlc$coolDownGrenade(ItemCooldownManager cooldowns, Item grenade, int ticks,
            @Local(argsOnly = true) PlayerEntity player) {
        return !CommanderRole.isCommander(player) || PlayerPsychoComponent.KEY.get(player).getPsychoTicks() <= 0;
    }
}
