package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPardonService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPlayerComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Charon's pardon (owner ruling 3 of 2026-12-03): the victim is made the Charon (call after the round's roles are
 * set) with the pardon ready, and every part of its pool is put at 1 so that the probe would kill it on the pool too
 * (the pardon holds only an attack that would kill, as every classic attack would); the attacker's knife attack is held
 * in both modes (blocked) and the window stays open. {@link #close} closes the windows and puts the pools back, so no
 * held attack is replayed afterwards.
 * 卡戎的宽恕（所有者 2026-12-03 裁决 3）：受害者被设为卡戎（在对局职业设置之后调用），宽恕就绪，其血量池的每个部位都被设为 1，使
 * 探测攻击在血量池上同样会致死（宽恕只扣住会致死的攻击，与原模式的每次攻击一致）；攻击者的小刀攻击在两种模式下都被扣住（挡下），
 * 窗口保持开启。{@link #close} 关闭窗口并恢复血量池，之后不会重放任何被扣住的攻击。
 */
public final class CharonPardonParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final List<ServerPlayerEntity> armed = new ArrayList<>();

    @Override
    public Identifier protection() {
        return FerrymanPardonService.PARDON_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        GameWorldComponent.KEY.get(victim.getWorld()).addRole(victim, SparkDlcRoles.ferryman());
        FerrymanPlayerComponent.KEY.get(victim).setCooldown(0);
        BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
        for (BodyPart part : BodyPart.values()) {
            pool.setHealth(part, 1);
        }
        armed.add(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return FerrymanPlayerComponent.KEY.get(victim).isPardoning();
    }

    @Override
    public void close() {
        for (ServerPlayerEntity victim : armed) {
            FerrymanPlayerComponent component = FerrymanPlayerComponent.KEY.get(victim);
            if (component.isPardoning()) {
                component.closePardon();
            }
            BodyHealthComponent.KEY.get(victim).restoreAll();
        }
        armed.clear();
    }
}
