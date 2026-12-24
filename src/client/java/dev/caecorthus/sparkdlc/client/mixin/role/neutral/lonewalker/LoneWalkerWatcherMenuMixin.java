package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient;
import net.minecraft.client.gui.hud.SpectatorHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The teleport menu lists survivors too. At zero height vanilla closes it before drawing any entries.
 * 传送菜单也会列出存活者。高度为零时，原版会在绘制任何条目前关闭菜单。
 */
@Mixin(SpectatorHud.class)
public abstract class LoneWalkerWatcherMenuMixin {
    @ModifyReturnValue(method = "getSpectatorMenuHeight", at = @At("RETURN"))
    private float sparkdlc$closeWatcherMenu(float height) {
        return LoneWalkerWatcherClient.isLocalWatcher() ? 0.0F : height;
    }
}
