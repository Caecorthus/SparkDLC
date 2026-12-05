package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.compat.wathe.WathePsychoArmourCompat;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Wathe's psycho armour, one layer: the victim is in psycho mode with one armour layer (set directly; the round's own
 * psycho counter is not touched). Classic mode spends it at Wathe's own psycho-armour step, the pool in
 * {@code WathePsychoArmourCompat.answerHit}. The probe is a knife stab. Disarm by setting both fields back to 0.
 * Wathe 疯魔护甲，一层：受害者处于疯魔模式且有一层护甲（直接设置；不触碰对局自己的疯魔计数）。原模式下由 Wathe 自身的疯魔护甲结算点
 * 消耗，血量池上由 {@code WathePsychoArmourCompat.answerHit} 消耗。探测攻击是一次刀刺。把两个字段都设回 0 即解除。
 */
public final class PsychoArmourParityFixture implements ProtectionParityFixture {
    /** Ticks of psycho mode. / 疯魔模式的刻数。 */
    private static final int PSYCHO_TICKS = 200;

    @Override
    public Identifier protection() {
        return WathePsychoArmourCompat.PSYCHO_ARMOUR_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
        psycho.psychoTicks = PSYCHO_TICKS;
        psycho.armour = 1;
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
        return psycho.getPsychoTicks() > 0 && psycho.getArmour() > 0;
    }
}
