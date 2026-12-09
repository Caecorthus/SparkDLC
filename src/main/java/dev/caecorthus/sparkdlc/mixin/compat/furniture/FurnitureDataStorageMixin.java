package dev.caecorthus.sparkdlc.mixin.compat.furniture;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.compat.SlimeModStorageCompat;
import dev.caecorthus.sparkdlc.compat.furniture.SlimeFurnitureCompat;
import dev.caecorthus.sparkdlc.compat.furniture.SlimeFurnitureStorage;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import java.io.File;
import java.io.IOException;
import java.util.Set;
import net.minecraft.nbt.NbtIo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Makes Immersive Furniture's hash-content IO instance-aware at the points the generic path-based
 * NBT interception cannot reach.
 *
 * <p>Reads and writes themselves never need help: every one of them ends in
 * {@code NbtIo.readCompressed/writeCompressed(Path)}, whose paths resolve under the mod's fixed
 * library roots and are redirected into instance memory by the {@code immersive_furniture} storage
 * provider whenever a runtime world is in context. What the mod additionally does around them:
 *
 * <ul>
 *   <li>probe {@code File.exists()} before reading in {@code getData(Identifier)}. A file that only
 *   exists as frozen template bytes or instance memory answers {@code false} on real disk, the read
 *   is skipped, and furniture placed before or during the round vanishes. The probe is answered
 *   from the redirected memory layer instead (one small NBT parse per miss, only inside runtime
 *   context).</li>
 *   <li>skip writing in {@code saveHashData} when the process-global {@code alreadySaved} ledger
 *   already contains the content hash, and record the hash in that ledger after writing. Inside a
 *   runtime instance the dedup answer is forced to "not saved yet" (the write always happens, into
 *   instance memory) and the ledger {@code add} is emulated without mutating the set: a hash the
 *   source never persisted must not count as saved, or the source's own first save of the same
 *   content would later be skipped and lost across a restart. Outside a runtime instance both
 *   ledger operations keep their exact native behavior.</li>
 *   <li>create the parent directory in {@code getFile} before touching a library file. Inside a
 *   runtime instance the directory creation is suppressed: every subsequent IO for that file is
 *   redirected into memory, so the mkdirs would only litter the source library roots with empty
 *   directories.</li>
 *   <li>delete a corrupt library file after a failed parse in {@code getData}. Inside a runtime
 *   instance the delete is suppressed: the file on disk is the frozen source asset, which a round
 *   must never destroy. (Instance memory has no delete operation; corruption of content-addressed
 *   bytes is practically unreachable.)</li>
 * </ul>
 *
 * 让家具 hash 内容 IO 在通用路径拦截够不到的点上感知实例：exists 探测改由内存层回答；runtime 中去重读取强制放行写入、
 * 账本 add 只模拟不污染（否则源图真实首次保存会被误跳过、重启丢资源）；getFile 的 mkdirs 与损坏文件的 delete 在实例内
 * 全部抑制，runtime 绝不向源库根写空目录、绝不删源资产。实例外一切行为保持原生。
 *
 * <p>Immersive Furniture is a real optional mod: every injector here has {@code require = 0}, so a release that
 * renamed a target cannot crash the game at class load, and every handler first asks
 * {@link SlimeFurnitureCompat#active()}, which is true only when the mod has all the targets of all three
 * furniture mixins — otherwise each handler does exactly what the mod's own code did.
 * Immersive Furniture 是真实的可选模组：这里每个注入器都是 {@code require = 0}，改了目标名的新版本不会让游戏在类加载时
 * 崩溃；每个处理器先问 {@link SlimeFurnitureCompat#active()}，只有模组具备三个家具 mixin 的全部目标时才为真——否则各处理器
 * 的行为与模组自身代码完全一致。
 */
@Pseudo
@Mixin(targets = "net.conczin.immersive_furniture.data.FurnitureDataManager", remap = false)
public abstract class FurnitureDataStorageMixin {
    static {
        SlimeModStorageCompat.install();
    }

    private static boolean sparkdlc$inInstance() {
        if (!SlimeFurnitureCompat.active()) return false;
        var world = SlimeRuntimeAccess.current();
        return world != null && SlimeRuntimeAccess.isInstance(world);
    }

    @Redirect(
            method = "getData(Lnet/minecraft/class_2960;)Lnet/conczin/immersive_furniture/data/FurnitureData;",
            at = @At(value = "INVOKE", target = "Ljava/io/File;exists()Z"),
            require = 0
    )
    private static boolean sparkdlc$memoryAwareExists(File file) {
        if (file.exists()) return true;
        if (!SlimeFurnitureCompat.active() || SlimeRuntimeAccess.current() == null) return false;
        try {
            return NbtIo.read(file.toPath()) != null;
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }

    @Redirect(
            method = "getData(Lnet/minecraft/class_2960;)Lnet/conczin/immersive_furniture/data/FurnitureData;",
            at = @At(value = "INVOKE",
                    target = "Lnet/conczin/immersive_furniture/data/FurnitureDataManager;delete(Ljava/io/File;)V"),
            require = 0
    )
    private static void sparkdlc$neverDeleteSourceAssets(File file) {
        if (sparkdlc$inInstance()) return;
        file.delete();
    }

    @ModifyExpressionValue(
            method = "saveHashData(Lnet/conczin/immersive_furniture/data/FurnitureData;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/Set;contains(Ljava/lang/Object;)Z"),
            require = 0
    )
    private static boolean sparkdlc$alwaysWriteInInstance(boolean original) {
        if (sparkdlc$inInstance()) return false;
        return original;
    }

    @Redirect(
            method = "saveHashData(Lnet/conczin/immersive_furniture/data/FurnitureData;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z"),
            require = 0
    )
    private static boolean sparkdlc$emulatedLedgerAdd(Set<Object> ledger, Object hash) {
        if (sparkdlc$inInstance() && hash instanceof String content) {
            return SlimeFurnitureStorage.emulateLedgerAdd(ledger, content);
        }
        return ledger.add(hash);
    }

    @Redirect(
            method = "getFile(Lnet/minecraft/class_2960;)Ljava/io/File;",
            at = @At(value = "INVOKE", target = "Ljava/io/File;mkdirs()Z"),
            require = 0
    )
    private static boolean sparkdlc$suppressLibraryMkdirs(File directory) {
        if (sparkdlc$inInstance()) return true;
        return directory.mkdirs();
    }
}
