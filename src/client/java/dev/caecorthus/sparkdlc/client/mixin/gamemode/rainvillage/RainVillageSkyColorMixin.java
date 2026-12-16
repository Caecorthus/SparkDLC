package dev.caecorthus.sparkdlc.client.mixin.gamemode.rainvillage;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.gamemode.rainvillage.RainVillageUnderworldLook;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Darkens the sky in the underworld of a Rain-Prayer Village round, where {@code ClientWorldOtherworldSkyMixin} tints
 * it for the Specter's Otherworld; while that one is open this hands its colour on untouched.
 * 在祈雨村对局的里世界中压暗天空，位置与 {@code ClientWorldOtherworldSkyMixin} 为怨灵的里世界染色之处相同；后者开启期间原样传递它的
 * 颜色。
 */
@Mixin(ClientWorld.class)
public abstract class RainVillageSkyColorMixin {
    @ModifyReturnValue(method = "getSkyColor", at = @At("RETURN"))
    private Vec3d sparkdlc$underworldSkyColor(Vec3d vanilla, @Local(argsOnly = true) float tickDelta) {
        return RainVillageUnderworldLook.skyColor(vanilla, tickDelta);
    }
}
