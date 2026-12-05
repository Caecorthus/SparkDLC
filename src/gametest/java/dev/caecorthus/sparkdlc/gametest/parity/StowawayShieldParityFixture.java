package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayKillRewardService;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayShieldFixture;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Stowaway bounty's earned shield, through {@link StowawayShieldFixture}: the victim holds one layer, whatever its
 * role (the bounty goes to whoever kills a camouflaged Stowaway). Classic mode asks it at Wathe's psycho-armour step,
 * the pool as a shield. The probe is a knife stab; a layer left over is cleared before the arm.
 * 偷渡客悬赏的奖励护盾，经 {@link StowawayShieldFixture}：受害者持有一层，与其职业无关（悬赏归杀死已变色偷渡客的人）。原模式下在 Wathe
 * 疯魔护甲结算点询问它，血量池上作为护盾询问。探测攻击是一次刀刺；挂上之前先清除残留的护盾。
 */
public final class StowawayShieldParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return StowawayKillRewardService.EARNED_SHIELD_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        StowawayShieldFixture.disarm(victim);
        StowawayShieldFixture.arm(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return StowawayShieldFixture.up(victim);
    }
}
