package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/** Map hazards retain their lethal outcome in both damage modes, with no pool damage value. */
public final class MapHazardStrike {
    private static final float[] NO_POOL_DAMAGE = new float[BodyPart.values().length];

    private MapHazardStrike() { }

    public static void strike(ServerPlayerEntity victim, boolean spawnBody, @Nullable ServerPlayerEntity killer,
                              Identifier reason, boolean force) {
        var sources = victim.getDamageSources();
        var hit = BodyHit.of(victim, killer == null ? sources.generic() : sources.playerAttack(killer), killer, reason)
                .onEachPart(NO_POOL_DAMAGE)
                .outright()
                .build();
        Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, spawnBody, killer, reason, force));
    }
}
