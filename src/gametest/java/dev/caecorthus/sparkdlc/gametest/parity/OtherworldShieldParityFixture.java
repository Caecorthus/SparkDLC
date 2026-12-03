package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillService;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Specter's Otherworld shield, one layer: the victim's Otherworld window opens with a single layer. Classic mode
 * asks it at Wathe's psycho-armour step, the pool as a shield. The probe is a knife stab.
 * 幽魂的里世界护盾，一层：受害者的里世界窗口以单独一层打开。原模式下在 Wathe 疯魔护甲结算点询问它，血量池上作为护盾询问。探测攻击
 * 是一次刀刺。
 */
public final class OtherworldShieldParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return SpecterSecondSkillService.OTHERWORLD_SHIELD_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        SpecterSecondSkillComponent specter = SpecterSecondSkillComponent.KEY.get(victim);
        specter.clear();
        if (!specter.activate(1)) {
            throw new GameTestException("the Otherworld window does not open");
        }
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return SpecterSecondSkillComponent.KEY.get(victim).getShieldLayers() > 0;
    }
}
