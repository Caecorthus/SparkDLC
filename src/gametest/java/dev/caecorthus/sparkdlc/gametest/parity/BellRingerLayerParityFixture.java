package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerBuffs;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerShieldFixture;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Bell Ringer's earned layer, through {@link BellRingerShieldFixture}: the victim becomes a Bell Ringer holding
 * the layer. Classic mode asks it at Wathe's psycho-armour step, the pool as a shield. The probe is a knife stab.
 * The caller's round restores the victim's role; {@link BellRingerShieldFixture#disarm} takes a layer left away.
 * 敲钟人获得的护盾层，经 {@link BellRingerShieldFixture}：受害者成为持有该层的敲钟人。原模式下在 Wathe 疯魔护甲结算点询问它，血量池上
 * 作为护盾询问。探测攻击是一次刀刺。受害者的职业由调用方的对局恢复；剩下的护盾层用 {@link BellRingerShieldFixture#disarm} 移除。
 */
public final class BellRingerLayerParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return BellRingerBuffs.EARNED_LAYER_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        GameWorldComponent.KEY.get(context.getWorld()).addRole(victim, SparkDlcRoles.bellRinger());
        BellRingerShieldFixture.arm(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return BellRingerShieldFixture.up(victim);
    }
}
