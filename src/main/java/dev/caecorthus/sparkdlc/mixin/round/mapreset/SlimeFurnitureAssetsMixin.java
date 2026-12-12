package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.round.mapreset.slime.MapBundleAssets;
import java.io.File;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional furniture hashes resolve from the owning instance before the library's global files. */
@Pseudo
@Mixin(targets="net.conczin.immersive_furniture.data.FurnitureDataManager",remap=false)
public abstract class SlimeFurnitureAssetsMixin {
    @Shadow @Final public static Map<Identifier,?> DATA;
    @Shadow @Final public static Set<Identifier> REQUESTED_DATA;

    // Only the Identifier overload touches this field; the String overload delegates to it.
    // Anchor before the negative-cache check without a mapping-dependent method descriptor.
    @Inject(method="getData*",at=@At(value="FIELD",target="Lnet/conczin/immersive_furniture/data/FurnitureDataManager;REQUESTED_DATA:Ljava/util/Set;",ordinal=0))
    private static void sparkdlc$retryBundledDesign(Identifier id,CallbackInfoReturnable<Object> cir){
        if(!DATA.containsKey(id)&&MapBundleAssets.hasFurniture(id))REQUESTED_DATA.remove(id);
    }
    @Inject(method="getFile",at=@At("HEAD"),cancellable=true)
    private static void sparkdlc$instanceDesignFile(Identifier id,CallbackInfoReturnable<File> cir){
        try{var path=MapBundleAssets.furnitureFile(id);if(path!=null)cir.setReturnValue(path.toFile());}
        catch(java.io.IOException failure){SparkDLC.LOGGER.warn("Bundled furniture design {} could not be read: {}",id,failure.getMessage());}
    }
}
