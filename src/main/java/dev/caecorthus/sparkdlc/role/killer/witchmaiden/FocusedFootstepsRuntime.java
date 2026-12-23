package dev.caecorthus.sparkdlc.role.killer.witchmaiden;

import dev.caecorthus.sparkdlc.event.PlayerRoundReset;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.KillPlayer;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Clears the target-owned effect at terminal lifecycle boundaries without tracking its source.
 * 在终止生命周期边界清除目标自有的效果，不追踪施法来源。
 */
public final class FocusedFootstepsRuntime {
    private static boolean registered;

    private FocusedFootstepsRuntime() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.AFTER.register((victim, killer, deathReason) -> clear(victim));
        PlayerRoundReset.registerResetAndFinalize(FocusedFootstepsRuntime::clear);
        ServerDisconnectCleanup.register((player, server) -> clear(player));
    }

    private static void clear(ServerPlayerEntity player) {
        if (player.removeStatusEffect(FocusedFootstepsEffects.focusedFootsteps())) {
            player.setSprinting(false);
        }
    }
}
