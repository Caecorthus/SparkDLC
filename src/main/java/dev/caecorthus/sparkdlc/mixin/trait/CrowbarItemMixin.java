package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.item.crowbar.CrowbarRules;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceCrowbarService;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.item.CrowbarItem;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Sets the cooldown after a successful door pry: the crowbar's 30 s ({@link CrowbarRules#COOLDOWN_TICKS}, in place of
 * Wathe's 10 s), two minutes for Conscience killers. Against a server without this mod the client keeps Wathe's value.
 * The Destruction Crowbar is a {@code CrowbarItem} too and takes its own 10 s base here
 * ({@link CrowbarRules#cooldownTicks}, read from the item).
 * 设置成功撬门后的冷却：撬棍的 30 秒（{@link CrowbarRules#COOLDOWN_TICKS}，取代 Wathe 的 10 秒），善良杀手为两分钟。
 * 连接到未装本模组的服务端时，客户端保留 Wathe 的数值。破坏撬棍同样是 {@code CrowbarItem}，在这里取它自己的 10 秒基础冷却
 * （{@link CrowbarRules#cooldownTicks}，按物品读取）。
 */
@Mixin(value = CrowbarItem.class, remap = false)
public abstract class CrowbarItemMixin {
    @Redirect(
            method = "useOnBlock",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/ItemCooldownManager;set(Lnet/minecraft/item/Item;I)V",
                    ordinal = 1
            )
    )
    private void sparkdlc$setConscienceCrowbarDoorCooldown(
            ItemCooldownManager cooldownManager,
            Item item,
            int cooldownTicks,
            ItemUsageContext context
    ) {
        int effectiveCooldownTicks = SparkDlcServerConnection.isUnconfirmedClientEntity(context.getPlayer())
                ? cooldownTicks
                : ConscienceCrowbarService.crowbarCooldownTicks(context.getPlayer(), CrowbarRules.cooldownTicks(item));
        cooldownManager.set(item, effectiveCooldownTicks);
    }
}
