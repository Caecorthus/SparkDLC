package dev.caecorthus.sparkdlc.round.mapreset.slime;

import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

/** World identity for optional APIs that otherwise address a process-global world-data path. */
public final class SlimeWorldContext {
    private static final ThreadLocal<ServerWorld> CURRENT = new ThreadLocal<>();
    private SlimeWorldContext() { }
    public static @Nullable ServerWorld current() { return CURRENT.get(); }
    public static Scope enter(ServerWorld world) {
        Scope scope = new Scope(CURRENT.get());
        CURRENT.set(world);
        return scope;
    }
    public static Runnable wrap(Runnable action) {
        ServerWorld captured = CURRENT.get();
        return () -> {
            if (captured == null) { action.run(); return; }
            try (Scope ignored = enter(captured)) { action.run(); }
        };
    }
    public static final class Scope implements AutoCloseable {
        private final @Nullable ServerWorld previous;
        private boolean closed;
        private Scope(@Nullable ServerWorld previous) { this.previous = previous; }
        @Override public void close() {
            if (closed) return;
            closed = true;
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }
}
