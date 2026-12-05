package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnComponent;
import dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Hiro's Return (owner ruling 3 of 2026-12-03): the victim is made 二阶堂希罗 (call after the round's roles are set)
 * and her window is open with her record point where she stands; a knife attack by the attacker fires the Return in
 * both modes before any shield, is blocked, and closes the window (it no longer stands).
 * 希罗的死亡回归（所有者 2026-12-03 裁决 3）：受害者被设为二阶堂希罗（在对局职业设置之后调用），其窗口已打开、记录点为她所站之处；
 * 攻击者的小刀攻击在两种模式下都先于任何护盾触发回归、被挡下，并关闭窗口（保护不再存在）。
 */
public final class HiroReturnParityFixture implements ProtectionParityFixture {
    @Override
    public Identifier protection() {
        return HiroReturnService.RETURN_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        GameWorldComponent.KEY.get(victim.getWorld()).addRole(victim, SparkDlcRoles.nikaidoHiro());
        HiroReturnComponent.KEY.get(victim).openWindow(victim.getServerWorld().getTime() + 300,
                HiroReturnComponent.RecordPoint.of(victim));
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return HiroReturnComponent.KEY.get(victim).isWindowActive(victim.getServerWorld().getTime());
    }
}
