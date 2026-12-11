package dev.caecorthus.sparkdlc.round.mapreset.api;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSharedWorldData;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeWorldContext;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/** Narrow shared-core contract for optional mod storage adapters. */
public final class SlimeRuntimeAccess {
    private SlimeRuntimeAccess() { }
    public static boolean isInstance(World world) { return NativeSlimeWorld.isRuntime(world); }
    public static @Nullable ServerWorld current() { return SlimeWorldContext.current(); }
    public static Scope enter(ServerWorld world) {
        var scope = SlimeWorldContext.enter(world);
        return scope::close;
    }
    public static Runnable wrap(Runnable action) { return SlimeWorldContext.wrap(action); }
    /**
     * Runs {@code listener} right after a joining player's inventory is emptied on the way to the shared lobby or
     * the spectator seat of the running round. This is where Wathe's own join-time wipe used to be: a feature that
     * keeps items outside {@code PlayerInventory} empties them here. Server thread.
     * 在进服玩家被送往共享大厅或进行中对局的旁观位、背包刚被清空之后运行 {@code listener}。这里就是 Wathe 自己的进服清空原本
     * 所在的位置：把物品放在 {@code PlayerInventory} 之外的功能在这里清空它们。服务端线程。
     */
    public static void onJoinInventoryWipe(Consumer<ServerPlayerEntity> listener) {
        dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps.onJoinInventoryWipe(listener);
    }
    @FunctionalInterface public interface Scope extends AutoCloseable { @Override void close(); }
    public interface Provider {
        String id();
        void capture(ServerWorld source, Map<String, byte[]> assets) throws IOException;
        @Nullable String redirect(Path originalPath, ServerWorld runtime);
    }
    public static void register(Provider provider) {
        SlimeSharedWorldData.register(new SlimeSharedWorldData.Provider() {
            @Override public String id() { return provider.id(); }
            @Override public void capture(ServerWorld source, Map<String, byte[]> assets) throws IOException { provider.capture(source, assets); }
            @Override public String redirect(Path path, ServerWorld runtime) { return provider.redirect(path, runtime); }
        });
    }
}
