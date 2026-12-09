package dev.caecorthus.sparkdlc.compat.furniture;

import dev.caecorthus.sparkdlc.compat.OptionalModProbe;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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

    private static final String DATA_MANAGER = "net.conczin.immersive_furniture.data.FurnitureDataManager";
    private static final String REGISTRY = "net.conczin.immersive_furniture.data.ServerFurnitureRegistry";
    private static final String GET_DATA = "(Lnet/minecraft/class_2960;)Lnet/conczin/immersive_furniture/data/FurnitureData;";
    private static final String SAVE_HASH = "(Lnet/conczin/immersive_furniture/data/FurnitureData;)V";

    /**
     * Everything the three mixins in {@code mixin/compat/furniture} hook, in the names the production game runs
     * with. It mirrors their selectors one to one: change a selector there and its line here together.
     * {@code mixin/compat/furniture} 中三个 mixin 所挂钩的一切，取正式环境运行时的名字。与它们的选择器一一对应：
     * 改动那里的选择器时连同这里的对应行一起改。
     */
    public static final List<OptionalModProbe.Need> NEEDS = List.of(
            OptionalModProbe.Need.call(DATA_MANAGER, "getData", GET_DATA, "java/io/File", "exists", "()Z"),
            OptionalModProbe.Need.call(DATA_MANAGER, "getData", GET_DATA,
                    "net/conczin/immersive_furniture/data/FurnitureDataManager", "delete", "(Ljava/io/File;)V"),
            OptionalModProbe.Need.call(DATA_MANAGER, "saveHashData", SAVE_HASH,
                    "java/util/Set", "contains", "(Ljava/lang/Object;)Z"),
            OptionalModProbe.Need.call(DATA_MANAGER, "saveHashData", SAVE_HASH,
                    "java/util/Set", "add", "(Ljava/lang/Object;)Z"),
            OptionalModProbe.Need.call(DATA_MANAGER, "getFile", "(Lnet/minecraft/class_2960;)Ljava/io/File;",
                    "java/io/File", "mkdirs", "()Z"),
            OptionalModProbe.Need.call(REGISTRY, "getData",
                    "(Lnet/minecraft/class_3218;)Lnet/conczin/immersive_furniture/data/ServerFurnitureRegistry$FurnitureRegistrySavedData;",
                    "net/minecraft/server/MinecraftServer", "method_30002", "()Lnet/minecraft/class_3218;"),
            OptionalModProbe.Need.method("net.conczin.immersive_furniture.network.c2s.CraftRequest",
                    "handle", "(Lnet/minecraft/class_1657;)V"),
            OptionalModProbe.Need.method("net.conczin.immersive_furniture.network.c2s.FurnitureDataRequest",
                    "handle", "(Lnet/minecraft/class_1657;)V"));

    private static volatile boolean active;

    private SlimeFurnitureCompat() { }

    /**
     * Whether the adapter is on: the mod is installed and has everything in {@link #NEEDS}. Every mixin handler
     * asks first and behaves exactly like the mod itself when the answer is no.
     * 适配是否开启：模组已安装且具备 {@link #NEEDS} 中的一切。每个 mixin 处理器先问这里，答案为否时行为与模组自身完全一致。
     */
    public static boolean active() { return active; }

    /** Switched on by {@code SlimeModStorageCompat.install} only. / 仅由 {@code SlimeModStorageCompat.install} 开启。 */
    public static void activate() { active = true; }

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
