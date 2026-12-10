package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianBerserkService;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianProtection;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Barbarian's wild guard: the victim is made a Barbarian holding the form's price (call after the round's roles
 * are set; the round puts the roles back), and the attacker stays the round's killer. The killer's knife attack is
 * stopped in both modes and starts the berserk form, after which the guard is spent (the form runs). Closing ends the
 * form without a death and puts the coins back.
 * 野人的野性抵挡：受害者被设为持有形态所需金币的野人（在对局职业设置之后调用；对局会恢复职业），攻击者仍是对局的杀手。杀手的一次
 * 小刀攻击在两种模式下都被挡下并开始魔了形态，此后抵挡已用掉（形态进行中）。关闭时不带死亡地结束形态并恢复金币。
 */
public final class BarbarianProtectionParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final Map<ServerPlayerEntity, Integer> before = new LinkedHashMap<>();

    @Override
    public Identifier protection() {
        return BarbarianProtection.PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        if (attacker == null) {
            throw new IllegalArgumentException("the rule answers a killer's attack");
        }
        GameWorldComponent.KEY.get(victim.getWorld()).addRole(victim, SparkDlcRoles.barbarian());
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(victim);
        before.putIfAbsent(victim, shop.getBalance());
        shop.setBalance(BarbarianRules.BERSERK_COINS);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return !BarbarianBerserkService.inForm(victim);
    }

    @Override
    public void close() {
        before.forEach((victim, balance) -> {
            BarbarianBerserkService.clear(victim);
            PlayerShopComponent.KEY.get(victim).setBalance(balance);
        });
        before.clear();
    }
}
