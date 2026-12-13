package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Death reasons of the climate hazards plus the one strike helper. Wathe's death reason table
 * is closed, so the ids live under sparkdlc exactly like the machine hazards do; the lang rows
 * ({@code death_reason.sparkdlc.*} / replay rows) are collected by the wiring owner.
 * <p>
 * 气候危害的死因与统一的致命打击。Wathe 死因表封闭，ID 与机关类一致置于 sparkdlc 命名空间；
 * 语言条目（death_reason.sparkdlc.* 与回放行）由接线方统一补充。
 */
public final class SceneDeaths {
    public static final Identifier THIRST = Identifier.of("sparkdlc", "thirst");
    public static final Identifier LOST_IN_FOG = Identifier.of("sparkdlc", "lost_in_fog");
    public static final Identifier ANCIENT_BITE = Identifier.of("sparkdlc", "ancient_bite");

    private static final float[] NO_POOL_DAMAGE = new float[BodyPart.values().length];

    private SceneDeaths() { }

    /** Map hazards stay lethal in both damage modes, mirroring the machine strikes. / 与机关一致的两种伤害模式下的致命打击。 */
    static void strike(ServerPlayerEntity victim, boolean spawnBody, @Nullable ServerPlayerEntity killer,
                       Identifier reason, boolean force) {
        var sources = victim.getDamageSources();
        var hit = BodyHit.of(victim, killer == null ? sources.generic() : sources.playerAttack(killer), killer, reason)
                .onEachPart(NO_POOL_DAMAGE)
                .outright()
                .build();
        Attacks.strike(hit, () -> GameFunctions.killPlayer(victim, spawnBody, killer, reason, force));
    }
}
