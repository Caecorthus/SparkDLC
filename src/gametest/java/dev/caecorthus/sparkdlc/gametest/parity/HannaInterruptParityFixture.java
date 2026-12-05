package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.civilian.hanna.HannaComponent;
import dev.caecorthus.sparkdlc.role.civilian.hanna.HannaFloatService;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Hanna's float interrupt, a protection that never voids: the victim floats (a float started this tick, as her skill
 * leaves it, without the speed modifier); the attacker's knife attack is not stopped by it in either mode and
 * interrupts the float in both (classic: at her {@code KillPlayer.BEFORE} listener; the pool: when the hit is asked,
 * though it only wounds), so the protection no longer stands. Arm and probe in the same tick: the world tick ends the
 * float of a player who is no living Hanna. {@link #close} forgets what is left of it.
 * 汉娜的浮游打断，一项从不判无效的保护：受害者正在浮游（本刻开始的浮游，与技能留下的状态相同，但不带速度修饰符）；攻击者的小刀攻击
 * 在两种模式下都不会被它挡下，并在两种模式下都打断浮游（原模式：在她的 {@code KillPlayer.BEFORE} 监听处；血量池：询问这一击时，
 * 尽管它只造成伤势），因此这项保护不再存在。须在同一刻内布置与探测：世界刻会结束并非存活汉娜的玩家的浮游。{@link #close} 遗忘其残余。
 */
public final class HannaInterruptParityFixture implements ProtectionParityFixture, AutoCloseable {
    private @Nullable ServerPlayerEntity floater;

    @Override
    public Identifier protection() {
        return HannaFloatService.INTERRUPT_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        Objects.requireNonNull(attacker, "the float is interrupted by another player");
        HannaComponent.KEY.get(victim).startFloat(victim.getServerWorld().getTime());
        floater = victim;
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return HannaComponent.KEY.get(victim).isFloating();
    }

    @Override
    public void close() {
        if (floater != null) {
            HannaComponent.KEY.get(floater).clear();
        }
    }
}
