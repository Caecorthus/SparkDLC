package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.civilian.impostor.ImpostorRevolverService;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Settles a gun on an Impostor's cursor when a screen closes, before vanilla's offer path (which the Impostor insert
 * guard would turn into a silent deletion). In the player's own inventory screen every slot is the Impostor's own, so
 * the gun was already theirs (bought in the shop) and goes back into a free slot; in any other screen it may come from
 * a container and is still dropped, as before.
 * 屏幕关闭时处理内鬼光标上的枪械，先于原版 offer 路径（内鬼入包拦截会让它被静默删除）。在玩家自己的背包界面里每个槽位都属于
 * 内鬼本人，所以这把枪本来就是他的（在商店买的），放回空槽位；在其他界面里它可能来自容器，仍像以前一样丢出。
 */
@Mixin(value = ScreenHandler.class, priority = 2000)
public abstract class ScreenHandlerMixin {
    @Shadow
    public abstract ItemStack getCursorStack();

    @Shadow
    public abstract void setCursorStack(ItemStack stack);

    @Inject(method = "onClosed", at = @At("HEAD"))
    private void sparkdlc$dropImpostorCursorGun(PlayerEntity player, CallbackInfo ci) {
        if (player.isCreative() || player.getWorld().isClient) {
            return;
        }
        ItemStack cursorStack = this.getCursorStack();
        if (!ImpostorRevolverService.shouldBlockNonShopGunAcquisition(
                TraitPlayerComponent.KEY.get(player).getActiveTraitIds(),
                cursorStack.isIn(WatheItemTags.GUNS)
        )) {
            return;
        }
        // Own inventory screen: the gun came out of the Impostor's own slots, so it goes back, never onto the floor
        // where the Impostor may not pick it up and anyone else may (T-0055).
        // 自己的背包界面：枪来自内鬼自己的槽位，因此放回背包，绝不掉到内鬼捡不起、别人却能捡的地上（T-0055）。
        if ((Object) this == player.playerScreenHandler
                && player instanceof ServerPlayerEntity serverPlayer
                && ImpostorRevolverService.returnCursorGunToOwnInventory(serverPlayer, cursorStack)) {
            this.setCursorStack(ItemStack.EMPTY);
            return;
        }
        // Preserve the item entity instead of letting Wathe silently insert or delete the cursor gun.
        // 保留地面物品实体，避免 Wathe 静默把光标枪械塞入背包或因拦截失败而吞掉。
        player.dropItem(cursorStack.copy(), false);
        this.setCursorStack(ItemStack.EMPTY);
    }
}
