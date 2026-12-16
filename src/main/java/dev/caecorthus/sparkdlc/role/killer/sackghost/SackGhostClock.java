package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.component.AntiFastRoundComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * The Sack Ghost's clock: every timer of the role ({@link SackGhostComponent.Counter}) goes down once per server tick
 * on which this says "not paused", from the one ticker in {@code SackGhostService}. Vanilla item cooldowns of the arts
 * are not on this clock (they never pause; accepted).
 * 布袋鬼的时钟：职业的每项计时（{@link SackGhostComponent.Counter}）在本类回答“未暂停”的每个服务端刻减一，由
 * {@code SackGhostService} 中唯一的计时器驱动。诡物的原版物品冷却不走这个时钟（它们从不暂停；已接受）。
 */
public final class SackGhostClock {
    private SackGhostClock() {
    }

    /**
     * Whether the clock stands still for {@code ghost}: no ACTIVE round, the surface world of a Rain-Prayer Village
     * round, the round's safe-time window is open, or a time stop freezes it (the rule of
     * {@code RivalDuelClock.paused}, plus the round's own state).
     * 时钟对 {@code ghost} 是否停走：没有 ACTIVE 回合、祈雨村对局处于表世界、本局安全时间窗口开启，或被时停冻结（即
     * {@code RivalDuelClock.paused} 的规则，再加上对局自身的状态）。
     */
    public static boolean paused(ServerPlayerEntity ghost) {
        ServerWorld world = ghost.getServerWorld();
        if (GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || RainVillageRoundComponent.KEY.get(world).onSurface()) {
            return true;
        }
        AntiFastRoundComponent safeTime = AntiFastRoundComponent.KEY.get(world.getScoreboard());
        return safeTime.hasOpenWindow() && world.getTime() < safeTime.getWindowEnd() || TimeStops.isFrozen(ghost);
    }
}
