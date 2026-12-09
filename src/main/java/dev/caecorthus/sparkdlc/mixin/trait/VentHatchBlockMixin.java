package dev.caecorthus.sparkdlc.mixin.trait;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.item.crowbar.CrowbarRules;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceCrowbarService;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.block.VentHatchBlock;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Prying a vent hatch takes the same crowbar cooldown as a door: 30 s ({@link CrowbarRules#COOLDOWN_TICKS}), two
 * minutes for Conscience killers. Wathe writes both of its cooldowns (the transient lock, then the real one) on its
 * crowbar constant; both are moved to the crowbar in the main hand ({@link CrowbarRules#mainHandCrowbar}), so a
 * Destruction Crowbar that pried the hatch cools down itself, by its own base, and Wathe's crowbar is left alone.
 * With Wathe's crowbar in hand both writes are what they were. The hatch's one question "does the main hand hold
 * Wathe's crowbar" ({@code onUse}'s only {@code ItemStack.isOf}) is also answered yes for the Destruction Crowbar.
 * 撬开通风口与撬门使用相同的撬棍冷却：30 秒（{@link CrowbarRules#COOLDOWN_TICKS}），善良杀手为两分钟。Wathe 把它的两次冷却
 * （先是临时锁定，再是真正的冷却）都写在自己的撬棍常量上；这里把两次都改写到主手里的那根撬棍（{@link
 * CrowbarRules#mainHandCrowbar}），因此撬开通风口的破坏撬棍按自己的基础值冷却自己，不影响 Wathe 撬棍。主手是 Wathe 撬棍时两次
 * 写入与原先相同。通风口唯一的那次询问“主手里是不是 Wathe 撬棍”（{@code onUse} 中唯一的 {@code ItemStack.isOf}）对破坏撬棍也回答
 * “是”。
 */
@Mixin(value = VentHatchBlock.class, remap = false)
public abstract class VentHatchBlockMixin {
    @WrapOperation(
            method = "onUse",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;isOf(Lnet/minecraft/item/Item;)Z"),
            require = 1,
            allow = 1
    )
    private boolean sparkdlc$eitherCrowbarPriesTheHatch(ItemStack stack, Item item, Operation<Boolean> original) {
        return original.call(stack, item) || (item == WatheItems.CROWBAR && CrowbarRules.isCrowbar(stack));
    }

    @Redirect(
            method = "onUse",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/ItemCooldownManager;set(Lnet/minecraft/item/Item;I)V",
                    ordinal = 0
            )
    )
    private void sparkdlc$lockTheCrowbarInHand(
            ItemCooldownManager cooldownManager,
            Item item,
            int cooldownTicks,
            BlockState state,
            World world,
            BlockPos pos,
            PlayerEntity player,
            BlockHitResult hit
    ) {
        cooldownManager.set(CrowbarRules.mainHandCrowbar(player), cooldownTicks);
    }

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
        Item crowbar = CrowbarRules.mainHandCrowbar(player);
        int effectiveCooldownTicks = SparkDlcServerConnection.isUnconfirmedClientEntity(player)
                ? cooldownTicks
                : ConscienceCrowbarService.crowbarCooldownTicks(player, CrowbarRules.cooldownTicks(crowbar));
        cooldownManager.set(crowbar, effectiveCooldownTicks);
    }
}
