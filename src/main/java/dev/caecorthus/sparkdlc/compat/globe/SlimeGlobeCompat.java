package dev.caecorthus.sparkdlc.compat.globe;

import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

    private SlimeGlobeCompat() { }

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
