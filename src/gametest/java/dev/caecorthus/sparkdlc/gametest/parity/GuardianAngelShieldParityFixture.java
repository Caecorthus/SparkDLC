package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelFeatureService;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Guardian Angel's shield: the victim carries the shield effect; a knife attack spends it whole in both modes.
 * {@link #close} takes any shield left off again.
 * 守护天使的护盾：受害者带有护盾效果；一次小刀攻击在两种模式下都把它整个消耗掉。{@link #close} 移除残留的护盾。
 */
public final class GuardianAngelShieldParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final List<ServerPlayerEntity> armed = new ArrayList<>();

    @Override
    public Identifier protection() {
        return GuardianAngelFeatureService.SHIELD_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 20 * 60, 0));
        armed.add(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return victim.hasStatusEffect(GuardianAngelEffects.guardianShield());
    }

    @Override
    public void close() {
        for (ServerPlayerEntity victim : armed) {
            victim.removeStatusEffect(GuardianAngelEffects.guardianShield());
        }
        armed.clear();
    }
}
