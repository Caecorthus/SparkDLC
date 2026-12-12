package dev.caecorthus.sparkdlc.client.mixin.role.neutral.lonewalker;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient;
import dev.caecorthus.sparkdlc.client.render.WraithSteveProjection;
import net.minecraft.client.texture.PlayerSkinProvider;
import net.minecraft.client.util.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Supplier;

/**
 * The spectator teleport menu keeps profile suppliers. Check at draw time so a rewind restores the original skin.
 * 旁观传送菜单保存的是头像读取函数。绘制时再检查，回溯后就能立即显示原皮肤。
 */
@Mixin(PlayerSkinProvider.class)
public abstract class LoneWalkerWatcherProfileMixin {
    @ModifyReturnValue(method = "getSkinTexturesSupplier", at = @At("RETURN"))
    private Supplier<SkinTextures> sparkdlc$watcherProfileSupplier(Supplier<SkinTextures> original, GameProfile profile) {
        return () -> LoneWalkerWatcherClient.hidesSkinAndBody(profile.getId())
                ? WraithSteveProjection.steveSkinTextures() : original.get();
    }
}
