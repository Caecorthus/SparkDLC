package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.compat.mapcontent.MapHazardStrike;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Death reasons for linked scene hazards. Lethal hits use the shared map hazard strike.
 * 联动场景的死因；致命伤害走共用的地图机关伤害入口。
 */
public final class SceneDeaths {
    public static final Identifier THIRST = Identifier.of("sparkdlc", "thirst");
    public static final Identifier LOST_IN_FOG = Identifier.of("sparkdlc", "lost_in_fog");
    public static final Identifier ANCIENT_BITE = Identifier.of("sparkdlc", "ancient_bite");

    private SceneDeaths() { }

    static void strike(ServerPlayerEntity victim, boolean spawnBody, @Nullable ServerPlayerEntity killer,
                       Identifier reason, boolean force) {
        MapHazardStrike.strike(victim, spawnBody, killer, reason, force);
    }
}
