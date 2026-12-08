package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeEvasion;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Rival Blades' gun evasion: the attacker and the victim are made a DUELING pair and the victim is inside its
 * dodge i-frames; the rival's gun shot is voided in both modes and the i-frames stay. {@link #close} removes the rows
 * and clears both players' duel state.
 * 对立双刃的枪击闪避：攻击者与受害者被设为一对决斗中的宿敌，受害者处于闪避无敌帧内；宿敌的一枪在两种模式下都被判无效，无敌帧仍在。
 * {@link #close} 移除两行并清除双方的决斗状态。
 */
public final class RivalBladesEvasionParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final List<ServerPlayerEntity> armed = new ArrayList<>();

    @Override
    public Identifier protection() {
        return RivalBladeEvasion.PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        if (attacker == null) {
            throw new IllegalArgumentException("the gun evasion answers a rival's shot");
        }
        RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(victim.getWorld());
        duel.put(new RivalDuelWorldComponent.Duellist(victim.getUuid(), attacker.getUuid(), RivalBladesRules.SIDE_CRIMSON,
                RivalDuelWorldComponent.Phase.DUELING, RivalDuelWorldComponent.Choice.NONE, true));
        duel.put(new RivalDuelWorldComponent.Duellist(attacker.getUuid(), victim.getUuid(), RivalBladesRules.SIDE_AZURE,
                RivalDuelWorldComponent.Phase.DUELING, RivalDuelWorldComponent.Choice.NONE, true));
        RivalBladesPlayerComponent.KEY.get(victim).setDodgeIFramesUntil(victim.getServerWorld().getTime() + 20 * 60);
        armed.add(victim);
        armed.add(attacker);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.GUN;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return RivalBladesPlayerComponent.KEY.get(victim).inDodgeIFrames(victim.getServerWorld().getTime());
    }

    @Override
    public void close() {
        for (ServerPlayerEntity player : armed) {
            RivalDuelWorldComponent.KEY.get(player.getWorld()).remove(player.getUuid());
            RivalBladesPlayerComponent.KEY.get(player).clear();
        }
        armed.clear();
    }
}
