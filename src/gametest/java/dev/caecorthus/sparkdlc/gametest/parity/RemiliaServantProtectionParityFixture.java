package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantProtection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * A servant never kills Remilia: the attacker is made a servant and the victim a Remilia (call after the round's roles
 * are set; the round puts the roles back); the servant's knife attack is voided in both modes, and the rule, which is
 * the two roles, stands.
 * 仆从永远杀不死蕾米莉亚：攻击者被设为仆从、受害者被设为蕾米莉亚（在对局职业设置之后调用；对局会恢复职业）；仆从的一次小刀攻击在
 * 两种模式下都被判无效，而规则（即两人的职业）仍在。
 */
public final class RemiliaServantProtectionParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return RemiliaServantProtection.PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        if (attacker == null) {
            throw new IllegalArgumentException("the rule answers a servant's attack");
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        game.addRole(attacker, SparkDlcRoles.remiliaServant());
        game.addRole(victim, SparkDlcRoles.remilia());
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return SparkDlcRoles.remilia() == GameWorldComponent.KEY.get(victim.getWorld()).getRole(victim);
    }
}
