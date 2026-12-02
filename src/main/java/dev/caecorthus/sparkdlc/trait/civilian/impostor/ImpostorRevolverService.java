package dev.caecorthus.sparkdlc.trait.civilian.impostor;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Collection;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitService;

/**
 * Adds the paid revolver route for Impostors without restoring ground pickup.
 * 为内鬼添加付费购买左轮的路径，但不恢复地面拾取权限。
 */
public final class ImpostorRevolverService {
    public static final Identifier REVOLVER_SHOP_ID = SparkDLC.id("impostor_revolver");
    public static final int REVOLVER_PRICE = 150;

    private ImpostorRevolverService() {
    }

    public static void register() {
        BuildShopEntries.EVENT.register(ImpostorRevolverService::addRevolver);
    }

    public static boolean shouldAddRevolverToShop(Role role, Collection<Identifier> traits) {
        return traits != null && EffectiveTraitService.hasImpostor(traits);
    }

    /** Keeps Impostors on the paid shop route for guns instead of free inventory acquisition.
     *  让内鬼只能通过付费商店路径获得枪械，不能通过免费入包绕过。 */
    public static boolean shouldBlockNonShopGunAcquisition(Collection<Identifier> traits, boolean gunStack) {
        return gunStack && traits != null && EffectiveTraitService.hasImpostor(traits);
    }

    /** Keeps the older ground-pickup call site readable while sharing the stricter policy.
     *  保留地面拾取调用点的可读性，同时复用更严格的非商店拿枪策略。 */
    public static boolean shouldBlockGroundGunPickup(Collection<Identifier> traits, boolean gunStack) {
        return shouldBlockNonShopGunAcquisition(traits, gunStack);
    }

    /**
     * Server, {@code ScreenHandler#onClosed} of the Impostor's own inventory screen: puts the gun lifted onto the cursor
     * straight back into a free main slot (in the limited inventory's visible-first order), bypassing the insert guard
     * above because the gun is already the Impostor's own. Only while the player is alive and connected, the case in
     * which vanilla would offer the cursor stack back too; {@code false} (nothing changed) otherwise or when full.
     * 服务端，内鬼自己背包界面的 {@code ScreenHandler#onClosed}：把拿到光标上的枪直接放回一个空的主背包槽位（按受限物品栏
     * 先可见行的顺序），绕过上面的入包拦截，因为这把枪本来就是内鬼自己的。仅在玩家存活且在线时（原版也会把光标物品 offer
     * 回去的情形）；否则或背包已满时返回 {@code false}，不做任何改动。
     */
    public static boolean returnCursorGunToOwnInventory(ServerPlayerEntity player, ItemStack cursorGun) {
        if (cursorGun.isEmpty() || !player.isAlive() || player.isDisconnected()) {
            return false;
        }
        PlayerInventory inventory = player.getInventory();
        int slot = inventory.getEmptySlot();
        if (slot < 0) {
            return false;
        }
        inventory.setStack(slot, cursorGun.copy());
        return true;
    }

    private static void addRevolver(PlayerEntity player, BuildShopEntries.ShopContext context) {
        GameWorldComponent gameComponent = GameWorldComponent.KEY.get(player.getWorld());
        if (!shouldAddRevolverToShop(gameComponent.getRole(player), TraitPlayerComponent.KEY.get(player).getActiveTraitIds())) {
            return;
        }
        boolean alreadyPresent = context.getEntries().stream()
                .anyMatch(entry -> REVOLVER_SHOP_ID.toString().equals(entry.id()) || entry.stack().isOf(WatheItems.REVOLVER));
        if (alreadyPresent) {
            return;
        }
        context.addEntry(new ShopEntry.Builder(
                REVOLVER_SHOP_ID.toString(),
                WatheItems.REVOLVER.getDefaultStack(),
                REVOLVER_PRICE,
                ShopEntry.Type.WEAPON
        ).build());
    }
}
