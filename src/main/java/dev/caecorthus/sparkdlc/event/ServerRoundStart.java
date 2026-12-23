package dev.caecorthus.sparkdlc.event;

import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/**
 * Wathe supplies a World, not necessarily a ServerWorld. Keep the caller's Fabric phase: roles are final after
 * the default phase, but the round can still be STARTING, so an ACTIVE check would skip opening grants.
 * Wathe 传入的是 World，不保证是 ServerWorld。保留调用方的 Fabric 阶段：默认阶段之后身份已确定，但对局可能仍为 STARTING，
 * 此时检查 ACTIVE 会漏发开局物资。
 */
@FunctionalInterface
public interface ServerRoundStart extends GameEvents.OnFinishInitialize {
    void start(ServerWorld world, GameWorldComponent game);

    @Override
    default void onFinishInitialize(World world, GameWorldComponent game) {
        if (world instanceof ServerWorld serverWorld) {
            start(serverWorld, game);
        }
    }

    static void registerDefault(ServerRoundStart listener) {
        GameEvents.ON_FINISH_INITIALIZE.register(listener);
    }

    static void registerAfterDefault(Identifier phase, ServerRoundStart listener) {
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, phase);
        GameEvents.ON_FINISH_INITIALIZE.register(phase, listener);
    }
}
