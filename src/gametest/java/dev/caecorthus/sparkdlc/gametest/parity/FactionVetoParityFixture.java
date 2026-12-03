package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.faction.target.PlayerAffectGuard;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The faction core's player-affect veto: a player-affect policy of the fixture's own, registered once through the
 * public API, refuses every action on an armed victim and nothing else; a knife attack by a player on it is voided in
 * both modes and the policy stands. {@link #close} un-arms the victims.
 * 阵营核心的玩家影响否决：夹具自己的一条玩家影响策略（经公开接口注册一次）拒绝对已布置受害者的一切行动、其余一律放行；玩家对其的
 * 小刀攻击在两种模式下都被判无效，策略仍在。{@link #close} 撤销对受害者的布置。
 */
public final class FactionVetoParityFixture implements ProtectionParityFixture, AutoCloseable {
    private static final Set<UUID> REFUSED = ConcurrentHashMap.newKeySet();
    private static boolean registered;

    private final Set<UUID> armed = ConcurrentHashMap.newKeySet();

    @Override
    public Identifier protection() {
        return PlayerAffectGuard.PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        register();
        REFUSED.add(victim.getUuid());
        armed.add(victim.getUuid());
    }

    private static synchronized void register() {
        if (!registered) {
            registered = true;
            SparkFactionApi.registerPlayerAffectPolicy((actor, target, action, game) -> !REFUSED.contains(target.getUuid()));
        }
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return REFUSED.contains(victim.getUuid());
    }

    @Override
    public void close() {
        REFUSED.removeAll(armed);
        armed.clear();
    }
}
