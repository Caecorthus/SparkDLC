package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendImmunityService;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The dormant Fiend, a barrier: the victim is made the Fiend (call after the round's roles are set); a knife attack is
 * blocked in both modes (the attacker pays a kill's price, the Fiend is paid by weapon class) and the Fiend stays
 * dormant. With no Wathe match record running, as in a game test, the feign the block would start does not start.
 * 休眠魔人，一道屏障：受害者被设为魔人（在对局职业设置之后调用）；小刀攻击在两种模式下都被挡下（攻击者付出一次击杀的代价，魔人按武器
 * 类别获得报酬），魔人保持休眠。没有正在进行的 Wathe 对局记录时（游戏测试中即是如此），挡下所触发的假死不会开始。
 */
public final class DormantFiendParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return FiendImmunityService.DORMANT_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        GameWorldComponent.KEY.get(victim.getWorld()).addRole(victim, SparkDlcRoles.fiend());
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return FiendParticipation.isDormantFiend(victim);
    }
}
