package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeWorldData;
import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.nbt.scanner.NbtScanner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Covers native/mod callers using path-based NBT IO directly under an instance's data directory. */
@Mixin(NbtIo.class)
public abstract class SlimeNbtDataIoMixin {
    @Inject(method = "readCompressed(Ljava/nio/file/Path;Lnet/minecraft/nbt/NbtSizeTracker;)Lnet/minecraft/nbt/NbtCompound;",
            at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$readCompressedData(Path path, NbtSizeTracker tracker,
                                                   CallbackInfoReturnable<NbtCompound> cir) throws IOException {
        var access = SlimeWorldData.forFile(path);
        if (access != null) cir.setReturnValue(access.storage().readNbt(access.name(), tracker));
    }

    @Inject(method = "read(Ljava/nio/file/Path;)Lnet/minecraft/nbt/NbtCompound;", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$readData(Path path, CallbackInfoReturnable<NbtCompound> cir) throws IOException {
        var access = SlimeWorldData.forFile(path);
        if (access == null) return;
        try { cir.setReturnValue(access.storage().readNbt(access.name(), NbtSizeTracker.ofUnlimitedBytes())); }
        catch (FileNotFoundException missing) { cir.setReturnValue(null); }
    }

    @Inject(method = "writeCompressed(Lnet/minecraft/nbt/NbtCompound;Ljava/nio/file/Path;)V", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$writeCompressedData(NbtCompound tag, Path path, CallbackInfo ci) throws IOException {
        var access = SlimeWorldData.forFile(path);
        if (access == null) return;
        access.storage().writeNbt(access.name(), tag, true);
        ci.cancel();
    }

    @Inject(method = "write(Lnet/minecraft/nbt/NbtCompound;Ljava/nio/file/Path;)V", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$writeData(NbtCompound tag, Path path, CallbackInfo ci) throws IOException {
        var access = SlimeWorldData.forFile(path);
        if (access == null) return;
        access.storage().write(access.name(), SlimeNbt.encode(tag));
        ci.cancel();
    }

    @Inject(method = "scanCompressed(Ljava/nio/file/Path;Lnet/minecraft/nbt/scanner/NbtScanner;Lnet/minecraft/nbt/NbtSizeTracker;)V",
            at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$scanData(Path path, NbtScanner scanner, NbtSizeTracker tracker, CallbackInfo ci) throws IOException {
        var access = SlimeWorldData.forFile(path);
        if (access == null) return;
        try (var input = new ByteArrayInputStream(access.storage().read(access.name()))) {
            NbtIo.scanCompressed(input, scanner, tracker);
        }
        ci.cancel();
    }
}
