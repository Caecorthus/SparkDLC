package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.mojang.datafixers.DataFixer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeWorldData;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Map;
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateManager;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bind native saved-data managers once to their instance, including managers retained by late async work. */
@Mixin(PersistentStateManager.class)
public abstract class SlimePersistentStateManagerMixin {
    @Shadow @Final private File directory;
    @Shadow @Final private DataFixer dataFixer;
    @Shadow @Final private RegistryWrapper.WrapperLookup registryLookup;
    @Shadow @Final private Map<String, PersistentState> loadedStates;
    @Unique private @Nullable SlimeWorldData.Storage sparkdlc$instanceData;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void sparkdlc$bindSavedData(CallbackInfo ci) {
        sparkdlc$instanceData = SlimeWorldData.forDirectory(directory);
    }

    @WrapOperation(method = "readFromFile", at = @At(value = "INVOKE", target = "Ljava/io/File;exists()Z"))
    private boolean sparkdlc$memoryFileExists(File file, Operation<Boolean> original,
                                             @Local(argsOnly = true) String id) throws IOException {
        return sparkdlc$instanceData == null ? original.call(file) : sparkdlc$instanceData.has(id + ".dat");
    }

    @Inject(method = "readNbt", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$readFromMemory(String id, DataFixTypes type, int currentVersion,
                                       CallbackInfoReturnable<NbtCompound> cir) throws IOException {
        if (sparkdlc$instanceData == null) return;
        try {
            cir.setReturnValue(sparkdlc$instanceData.readState(id, type, currentVersion, dataFixer));
        } catch (FileNotFoundException missing) {
            throw missing;
        } catch (IOException | RuntimeException error) {
            sparkdlc$instanceData.recordFailure(error);
            throw error;
        }
    }

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$saveToMemory(CallbackInfo ci) {
        if (sparkdlc$instanceData == null) return;
        sparkdlc$instanceData.saveStates(loadedStates, registryLookup);
        ci.cancel();
    }
}
