package dev.caecorthus.sparkdlc.client.mixin.role.neutral.stowaway;

import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads the assembled sprite using the active resource pack. / 读取使用当前资源包烘焙的精灵贴图。 */
@Mixin(SpriteContents.class)
public interface StowawaySpriteImageAccessor {
    @Accessor("image")
    NativeImage sparkdlc$getImage();
}
