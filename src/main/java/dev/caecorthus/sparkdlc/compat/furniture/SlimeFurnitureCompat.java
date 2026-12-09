package dev.caecorthus.sparkdlc.compat.furniture;

import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.PersistentStateManager;
import org.jetbrains.annotations.Nullable;

/**
 * Freezes Immersive Furniture's world-bound pieces of state that live outside the source
 * dimension's own {@code data/} directory, and addresses its process-global content library
 * back into instance memory.
 *
 * <p>Two distinct pieces, deliberately different in kind:
 *
 * <ul>
 *   <li>The furniture registry ({@code immersive_furniture.dat}) is <b>mutable per-map state</b>:
 *   usage counts and hash-to-identifier assignments. Natively the mod keeps it in the overworld's
 *   {@link PersistentStateManager} no matter which world asks, so the generic dimension-data copy
 *   never sees the real file. Capture flushes that manager (the ordinary native save of data the
 *   source itself owns) and freezes the bytes the overworld actually uses; the runtime copy then
 *   evolves inside instance memory through the redirected manager.</li>
 *   <li>The hash content library ({@code <save>/immersive_furniture/...} shadowed by
 *   {@code ./immersive_furniture/...}) is <b>immutable content-addressed data</b>. It is frozen
 *   read-only at publication exactly as the mod resolves it, and every runtime read or write of
 *   either root redirects to the instance-relative {@code data/immersive_furniture/...} name, so a
 *   hash written inside a round never mutates the source library or the global {@code alreadySaved}
 *   ledger.</li>
 * </ul>
 *
 * 冻结 immersive_furniture 位于源维度 data/ 之外的世界态并把进程级内容库指回实例内存。注册表是每张地图的可变状态，
 * 捕获时以原生保存语义冲刷 overworld 管理器后冻结其真实字节；hash 内容库不可变，发布时按模组的实际解析顺序冻结为只读
 * 依赖，runtime 对任一根的读写都重定向到实例内相对名。
 */
public final class SlimeFurnitureCompat {
    public static final String PROVIDER_ID = "immersive_furniture";
    private static final String REGISTRY_FILE = "immersive_furniture.dat";

    private SlimeFurnitureCompat() { }

    public static final SlimeRuntimeAccess.Provider PROVIDER = new SlimeRuntimeAccess.Provider() {
        @Override public String id() { return PROVIDER_ID; }

        @Override public void capture(ServerWorld source, Map<String, byte[]> assets) throws IOException {
            MinecraftServer server = source.getServer();
            captureRegistry(server, assets);
            captureLibrary(server, assets);
        }

        @Override public @Nullable String redirect(Path originalPath, ServerWorld runtime) {
            Path normalized = originalPath.toAbsolutePath().normalize();
            return SlimeFurnitureStorage.libraryDataName(normalized,
                    SlimeFurnitureStorage.worldLibraryRoot(runtime.getServer()),
                    SlimeFurnitureStorage.gameLibraryRoot());
        }
    };

    /**
     * Flushes the overworld saved-data manager and freezes its registry file. The flush is the same
     * write vanilla performs on every autosave; nothing is created that the source itself would not
     * persist. A missing file means the map genuinely has no registry yet, and the runtime starts
     * with the same empty registry the source has.
     */
    private static void captureRegistry(MinecraftServer server, Map<String, byte[]> assets) throws IOException {
        ServerWorld overworld = server.getOverworld();
        if (overworld == null) {
            throw new IOException("cannot capture the furniture registry: the server has no overworld");
        }
        overworld.getPersistentStateManager().save();
        Path file = server.getSavePath(WorldSavePath.ROOT).resolve("data").resolve(REGISTRY_FILE);
        if (!Files.isRegularFile(file)) return;
        assets.put("data/" + REGISTRY_FILE, Files.readAllBytes(file));
    }

    private static void captureLibrary(MinecraftServer server, Map<String, byte[]> assets) throws IOException {
        SlimeFurnitureStorage.scanLibraryInto(
                SlimeFurnitureStorage.worldLibraryRoot(server),
                SlimeFurnitureStorage.gameLibraryRoot(),
                assets);
    }
}
