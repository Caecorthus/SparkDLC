package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaFeatureService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Ninja's parry: the victim becomes a Ninja with the parry window open. A barrier: it takes any attack a distinct
 * player answers for, so the probe needs an attacker; it stands while the window is open. The probe is a knife stab.
 * The caller's round restores the victim's role.
 * 忍者格挡：受害者成为格挡窗口已打开的忍者。一道屏障：它接下任何一次由另一名玩家负责的攻击，因此探测攻击需要攻击者；窗口打开期间
 * 视为仍在。探测攻击是一次刀刺。受害者的职业由调用方的对局恢复。
 */
public final class NinjaParryParityFixture implements ProtectionParityFixture {
    /** Ticks of the parry window. / 格挡窗口的刻数。 */
    private static final int WINDOW_TICKS = 50;

    @Override
    public Identifier protection() {
        return NinjaFeatureService.PARRY_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        GameWorldComponent.KEY.get(context.getWorld()).addRole(victim, SparkDlcRoles.ninja());
        WitchPlayerComponent.KEY.get(victim).beginNinjaParryWindow(WINDOW_TICKS);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return WitchPlayerComponent.KEY.get(victim).isNinjaParryActive();
    }
}
