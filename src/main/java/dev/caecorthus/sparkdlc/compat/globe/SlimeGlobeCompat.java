package dev.caecorthus.sparkdlc.compat.globe;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.OptionalModProbe;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;
import org.jetbrains.annotations.Nullable;

/**
 * Freezes Supplementaries' globe seed/pixel state, which Moonlight's {@code SINGLE_OVERWORLD} scope
 * stores in the overworld's saved-data manager as {@code supplementaries_globe_data.dat}
 * ({@code WorldSavedDataType} names are underscore-separated, so no colon ever reaches disk). The
 * generic dimension-data copy never sees that file, and a runtime copy asking for its globe must not
 * read or mutate the source's.
 *
 * <p>The pinpoint isolation itself lives in {@code mixin/compat/globe}: only the type literally
 * named {@code supplementaries_globe_data} is re-routed to the asking instance world; every other
 * {@code WorldSavedDataType} keeps its native scope untouched.
 * 冻结 supplementaries 的地球仪种子/像素状态：它在 Moonlight 的 SINGLE_OVERWORLD 作用域下落在 overworld 的
 * saved-data 管理器中，泛用维度 data 复制看不到。逐点隔离在 mixin/compat/globe 中仅按字面名
 * supplementaries_globe_data 生效，其余类型保持原生作用域。
 */
public final class SlimeGlobeCompat {
    public static final String PROVIDER_ID = "supplementaries_globe";
    /** The exact Moonlight type name {@code Identifier.of("supplementaries", "globe_data").toUnderscoreSeparatedString()}. */
    public static final String GLOBE_TYPE_NAME = "supplementaries_globe_data";
    private static final String GLOBE_FILE = GLOBE_TYPE_NAME + ".dat";

    private static final String SAVED_DATA_TYPE = "net.mehvahdjukaar.moonlight.api.misc.WorldSavedDataType";
    private static final String SCOPE = "net/mehvahdjukaar/moonlight/api/misc/WorldSavedDataType$Scope";
    private static final String TARGET_LEVEL = "(Lnet/minecraft/class_3218;)Lnet/minecraft/class_3218;";

    /**
     * Everything the mixin in {@code mixin/compat/globe} hooks and {@link #isGlobeType} reads, in the names the
     * production game runs with. It mirrors the mixin's selectors: change them together.
     * {@code mixin/compat/globe} 中的 mixin 所挂钩、以及 {@link #isGlobeType} 所读取的一切，取正式环境运行时的名字。
     * 与 mixin 的选择器对应：要改一起改。
     */
    public static final List<OptionalModProbe.Need> NEEDS = List.of(
            OptionalModProbe.Need.call(SAVED_DATA_TYPE, "getData",
                    "(Lnet/minecraft/class_1937;)Lnet/mehvahdjukaar/moonlight/api/misc/WorldSavedData;",
                    SCOPE, "getTargetLevel", TARGET_LEVEL),
            OptionalModProbe.Need.call(SAVED_DATA_TYPE, "setData",
                    "(Lnet/minecraft/class_1937;Lnet/mehvahdjukaar/moonlight/api/misc/WorldSavedData;)V",
                    SCOPE, "getTargetLevel", TARGET_LEVEL),
            OptionalModProbe.Need.method(SAVED_DATA_TYPE, "getName", "()Ljava/lang/String;"));

    private static volatile boolean active;
    private static volatile @Nullable Method nameGetter;

    private SlimeGlobeCompat() { }

    /** Whether the adapter is on: Supplementaries is installed and Moonlight has everything in {@link #NEEDS}. / 适配是否开启：已安装 Supplementaries 且 Moonlight 具备 {@link #NEEDS} 中的一切。 */
    public static boolean active() { return active; }

    /** Switched on by {@code SlimeModStorageCompat.install} only. / 仅由 {@code SlimeModStorageCompat.install} 开启。 */
    public static void activate() { active = true; }

    /**
     * Whether a Moonlight {@code WorldSavedDataType} is the globe's. The type's name is read through Moonlight's
     * public {@code getName()} by reflection instead of a mixin shadow of its private field: a shadow that no
     * longer resolves fails the whole mixin at class load, this cannot. Should the call ever fail, the adapter
     * switches itself off with one warning and every type keeps Moonlight's own scope.
     * 某个 Moonlight {@code WorldSavedDataType} 是否是地球仪的类型。类型名通过 Moonlight 公开的 {@code getName()} 反射读取，
     * 而不是用 mixin shadow 其私有字段：shadow 解析不到会让整个 mixin 在类加载时失败，这里不会。调用万一失败，适配以一条
     * 警告自行关闭，所有类型保持 Moonlight 自身的作用域。
     */
    public static boolean isGlobeType(Object type) {
        if (!active) return false;
        try {
            Method getter = nameGetter;
            if (getter == null) {
                getter = type.getClass().getMethod("getName");
                nameGetter = getter;
            }
            return GLOBE_TYPE_NAME.equals(getter.invoke(type));
        } catch (ReflectiveOperationException | RuntimeException error) {
            active = false;
            SparkDLC.LOGGER.warn("[SparkDLC] Could not read the name of a Moonlight saved-data type; the globe "
                    + "storage adapter is off: globe data is not kept per round copy", error);
            return false;
        }
    }

    public static final SlimeRuntimeAccess.Provider PROVIDER = new SlimeRuntimeAccess.Provider() {
        @Override public String id() { return PROVIDER_ID; }

        @Override public void capture(ServerWorld source, Map<String, byte[]> assets) throws IOException {
            MinecraftServer server = source.getServer();
            ServerWorld overworld = server.getOverworld();
            if (overworld == null) {
                throw new IOException("cannot capture the globe data: the server has no overworld");
            }
            overworld.getPersistentStateManager().save();
            Path file = server.getSavePath(WorldSavePath.ROOT).resolve("data").resolve(GLOBE_FILE);
            if (!Files.isRegularFile(file)) return;
            assets.put("data/" + GLOBE_FILE, Files.readAllBytes(file));
        }

        /** The globe state is reached through the persistent-state manager only; there is no raw path to redirect. */
        @Override public @Nullable String redirect(Path originalPath, ServerWorld runtime) { return null; }
    };
}
