package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.neutral.jester.JesterMomentService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Jester's fake corpse: the victim is made the Jester (call after the round's roles are set) and lies in its fake
 * death, kept in survival so the rule itself acts and not the pool's spectator gate; a knife attack is voided in both
 * modes and the fake death goes on. {@link #close} ends the fake death it started.
 * 小丑的假尸体：受害者被设为小丑（在对局职业设置之后调用）并处于假死，仍为生存模式，因此起作用的是规则本身而非血量池的旁观关卡；
 * 小刀攻击在两种模式下都被判无效，假死继续。{@link #close} 结束它开启的假死。
 */
public final class JesterFakeCorpseParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final List<ServerPlayerEntity> armed = new ArrayList<>();

    @Override
    public Identifier protection() {
        return JesterMomentService.FAKE_CORPSE_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        GameWorldComponent.KEY.get(victim.getWorld()).addRole(victim, Noellesroles.JESTER);
        JesterPlayerComponent.KEY.get(victim).spectatorTicks = 100;
        armed.add(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return JesterPlayerComponent.KEY.get(victim).spectatorTicks > 0;
    }

    @Override
    public void close() {
        for (ServerPlayerEntity victim : armed) {
            JesterPlayerComponent.KEY.get(victim).spectatorTicks = 0;
        }
        armed.clear();
    }
}
