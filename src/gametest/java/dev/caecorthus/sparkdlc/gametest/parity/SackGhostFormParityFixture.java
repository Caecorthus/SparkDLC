package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostProtection;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Sack Ghost's realm ghost form: the victim is put into the form (the rule reads the form, never the role); a
 * knife attack is voided in both modes, pierced or not, and the form, which is the rule, stands. True damage and the
 * shade are covered by {@code SackGhostRealmGameTest}.
 * 布袋鬼的里世界鬼形态：受害者被置入该形态（规则读取形态，从不读取职业）；一次小刀攻击无论是否穿透，在两种模式下都被判无效，而形态
 * （即规则本身）仍在。真实伤害与鬼影由 {@code SackGhostRealmGameTest} 覆盖。
 */
public final class SackGhostFormParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return SackGhostProtection.PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        SackGhostForms.set(victim, SackGhostFormComponent.REALM);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return SackGhostForms.has(victim, SackGhostFormComponent.REALM);
    }
}
