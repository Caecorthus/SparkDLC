package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.item.crowbar.CrowbarRules;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceCrowbarService;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.block.VentHatchBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Prying a vent hatch takes the same crowbar cooldown as a door: 30 s ({@link CrowbarRules#COOLDOWN_TICKS}), two
 * minutes for Conscience killers.
 * 撬开通风口与撬门使用相同的撬棍冷却：30 秒（{@link CrowbarRules#COOLDOWN_TICKS}），善良杀手为两分钟。
 */
@Mixin(value = VentHatchBlock.class, remap = false)
public abstract class VentHatchBlockMixin {
    @Redirect(
            method = "onUse",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/ItemCooldownManager;set(Lnet/minecraft/item/Item;I)V",
                    ordinal = 1
            )
    )
    private void sparkdlc$setConscienceCrowbarVentCooldown(
            ItemCooldownManager cooldownManager,
            Item item,
            int cooldownTicks,
            BlockState state,
            World world,
            BlockPos pos,
            PlayerEntity player,
            BlockHitResult hit
    ) {
        int effectiveCooldownTicks = SparkDlcServerConnection.isUnconfirmedClientEntity(player)
                ? cooldownTicks
                : ConscienceCrowbarService.crowbarCooldownTicks(player, CrowbarRules.COOLDOWN_TICKS);
        cooldownManager.set(item, effectiveCooldownTicks);
    }
}
