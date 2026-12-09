package dev.caecorthus.sparkdlc.round.mapreset.slime;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

/** Explicit adapters for world-specific mod state stored behind a process-global API; global player data stays global. */
public final class SlimeSharedWorldData {
    public interface Provider {
        String id();
        /** Adds bytes under relative data/... paths, as observed by the source world at publication. */
        void capture(ServerWorld source, Map<String, byte[]> assets) throws IOException;
        /** Returns an instance-relative data name only for this adapter's own global data paths. */
        @Nullable String redirect(Path originalPath, ServerWorld runtime);
    }
    private static final CopyOnWriteArrayList<Provider> PROVIDERS = new CopyOnWriteArrayList<>();
    private SlimeSharedWorldData() { }

    public static void register(Provider provider) {
        if (PROVIDERS.stream().noneMatch(existing -> existing.id().equals(provider.id()))) PROVIDERS.add(provider);
    }

    public static void capture(ServerWorld source, Map<String, byte[]> assets) throws IOException {
        for (Provider provider : PROVIDERS) provider.capture(source, assets);
    }

    public static @Nullable SlimeWorldData.Access redirect(Path originalPath) {
        ServerWorld world = SlimeWorldContext.current();
        if (world == null || !NativeSlimeWorld.isRuntime(world)) return null;
        for (Provider provider : PROVIDERS) {
            String name = provider.redirect(originalPath, world);
            if (name == null) continue;
            NativeSlimeWorld instance = NativeSlimeWorld.find(world);
            return instance == null ? SlimeWorldData.closedAccess(name) : new SlimeWorldData.Access(instance.savedData(), name);
        }
        return null;
    }
}
