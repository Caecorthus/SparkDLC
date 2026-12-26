package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerProtection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Without Conscience a Cat Killer spares a Cat Necromancer: the attacker is made a Cat Killer and the victim a Cat
 * Necromancer (call after the round's roles are set; the round puts the roles back); the Cat Killer's knife attack
 * is voided in both modes, and the rule, which is the two roles, stands.
 * 不带善良的猫娘杀手杀不死猫娘召唤师：攻击者被设为猫娘杀手、受害者被设为猫娘召唤师（在对局职业设置之后调用；对局会恢复职业）；猫娘杀手的
 * 一次小刀攻击在两种模式下都被判无效，而规则（即两人的职业）仍在。
 */
public final class CatKillerProtectionParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return CatKillerProtection.PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        if (attacker == null) {
            throw new IllegalArgumentException("the rule answers a Cat Killer's attack");
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        game.addRole(attacker, SparkDlcRoles.catKiller());
        game.addRole(victim, SparkDlcRoles.catNecromancer());
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return SparkDlcRoles.catNecromancer() == GameWorldComponent.KEY.get(victim.getWorld()).getRole(victim);
    }
}
