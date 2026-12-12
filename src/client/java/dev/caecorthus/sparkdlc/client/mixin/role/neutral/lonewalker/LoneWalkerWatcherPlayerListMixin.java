package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient;
import dev.caecorthus.sparkdlc.client.render.WraithSteveProjection;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tab and spectator HUD portraits can be drawn without a player entity. / Tab 和旁观 HUD 可在没有玩家实体时绘制头像。 */
@Mixin(PlayerListEntry.class)
public abstract class LoneWalkerWatcherPlayerListMixin {
    @ModifyReturnValue(method = "getSkinTextures", at = @At("RETURN"))
    private SkinTextures sparkdlc$hideListSkinFromWatcher(SkinTextures original) {
        PlayerListEntry entry = (PlayerListEntry) (Object) this;
        return LoneWalkerWatcherClient.hidesSkinAndBody(entry.getProfile().getId())
                ? WraithSteveProjection.steveSkinTextures() : original;
    }
}
