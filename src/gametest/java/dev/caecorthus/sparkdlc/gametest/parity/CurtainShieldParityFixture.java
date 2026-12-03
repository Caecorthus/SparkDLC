package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedCurtainShieldFixture;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedService;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Two-Faced curtain shield, through {@link DualFacedCurtainShieldFixture}: the victim is the gun member of a sworn
 * pair in its curtain moment, shield up. Classic mode asks it at Wathe's psycho-armour step, the pool as a shield. The
 * probe is a knife stab. Disarm with {@link DualFacedCurtainShieldFixture#disarm} (ends the oath).
 * 双面怜人的谢幕护盾，经 {@link DualFacedCurtainShieldFixture}：受害者是处于谢幕时刻的影誓搭档中的枪方，护盾就位。原模式下在 Wathe
 * 疯魔护甲结算点询问它，血量池上作为护盾询问。探测攻击是一次刀刺。用 {@link DualFacedCurtainShieldFixture#disarm} 解除（结束影誓）。
 */
public final class CurtainShieldParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return DualFacedService.CURTAIN_SHIELD_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        DualFacedCurtainShieldFixture.arm(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return DualFacedCurtainShieldFixture.up(victim);
    }
}
