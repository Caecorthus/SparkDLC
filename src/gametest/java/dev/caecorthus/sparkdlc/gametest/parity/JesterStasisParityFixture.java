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
 * NoellesRoles' Jester stasis (its classic hook is NoellesRoles' own {@code KillPlayer.BEFORE} listener): the victim is
 * made the Jester (call after the round's roles are set) and put in stasis; a knife attack is voided in both modes and
 * the stasis goes on. {@link #close} ends the stasis it started.
 * NoellesRoles 的小丑禁锢（其原模式钩子是 NoellesRoles 自己的 {@code KillPlayer.BEFORE} 监听）：受害者被设为小丑（在对局职业设置
 * 之后调用）并处于禁锢；小刀攻击在两种模式下都被判无效，禁锢继续。{@link #close} 结束它开启的禁锢。
 */
public final class JesterStasisParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final List<ServerPlayerEntity> armed = new ArrayList<>();

    @Override
    public Identifier protection() {
        return JesterMomentService.STASIS_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        GameWorldComponent.KEY.get(victim.getWorld()).addRole(victim, Noellesroles.JESTER);
        JesterPlayerComponent.KEY.get(victim).inStasis = true;
        armed.add(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return JesterPlayerComponent.KEY.get(victim).inStasis;
    }

    @Override
    public void close() {
        for (ServerPlayerEntity victim : armed) {
            JesterPlayerComponent.KEY.get(victim).inStasis = false;
        }
        armed.clear();
    }
}
