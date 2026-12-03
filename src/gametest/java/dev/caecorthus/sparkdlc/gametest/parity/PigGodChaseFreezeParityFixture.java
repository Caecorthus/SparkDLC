package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodFeatureService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Pig God's chase freeze: the victim is made the Pig God (call after the round's roles are set) and frozen; a knife
 * attack is voided in both modes and the freeze stays. {@link #close} puts the chase state back.
 * 皮革噶的的追杀定身：受害者被设为皮革噶的（在对局职业设置之后调用）并处于定身；一次小刀攻击在两种模式下都被判无效，定身保持。
 * {@link #close} 恢复追杀状态。
 */
public final class PigGodChaseFreezeParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final Map<ServerPlayerEntity, WitchPlayerComponent.PigChaseState> before = new LinkedHashMap<>();

    @Override
    public Identifier protection() {
        return PigGodFeatureService.CHASE_FREEZE_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        GameWorldComponent.KEY.get(victim.getWorld()).addRole(victim, SparkDlcRoles.pigGod());
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(victim);
        before.putIfAbsent(victim, witch.pigChaseState());
        witch.applyPigChaseState(new WitchPlayerComponent.PigChaseState(20 * 60, 0, 0, victim.getX(), victim.getY(),
                victim.getZ(), false));
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return WitchPlayerComponent.KEY.get(victim).isPigChaseFreezeActive();
    }

    @Override
    public void close() {
        before.forEach((victim, state) -> WitchPlayerComponent.KEY.get(victim).applyPigChaseState(state));
        before.clear();
    }
}
