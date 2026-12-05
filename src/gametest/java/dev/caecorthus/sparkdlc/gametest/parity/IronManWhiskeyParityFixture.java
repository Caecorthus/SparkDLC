package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesShieldLayersCompat;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.jetbrains.annotations.Nullable;

/**
 * NoellesRoles' Iron Man buff, one layer of the native Iron Man / whiskey protection (the whiskey stack is its other
 * kind of layer, spent the same way after Iron Man). Classic mode spends it in NoellesRoles' own listener, the pool in
 * {@code NoellesShieldLayersCompat.answerHit}. The probe is a knife stab, which the layers answer.
 * NoellesRoles 的铁人增益，原生铁人 / 威士忌保护的一层（威士忌层数是其另一种层，在铁人之后以同样方式消耗）。原模式下由 NoellesRoles
 * 自己的监听消耗，血量池上由 {@code NoellesShieldLayersCompat.answerHit} 消耗。探测攻击是一次刀刺，护盾层会对其作答。
 */
public final class IronManWhiskeyParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return NoellesShieldLayersCompat.IRON_MAN_WHISKEY_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        IronManPlayerComponent.KEY.get(victim).applyBuff();
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return IronManPlayerComponent.KEY.get(victim).hasBuff();
    }
}
