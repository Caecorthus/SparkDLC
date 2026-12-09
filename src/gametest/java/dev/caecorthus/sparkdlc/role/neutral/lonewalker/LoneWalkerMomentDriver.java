package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * Lets a game test of another feature run a Lone Walker Moment through its real code (the queue, the opening, the
 * rewind), at ticks the test chooses: the calls behind it are package-private in production, and the rules forbid a
 * production-only accessor. {@code LoneWalkerMomentGameTest} drives the same calls directly.
 * 让其他功能的游戏测试能在自己选定的刻上，经由真实代码（排队、开启、回溯）运行一次孤行者时刻：其背后的调用在生产代码中是包私有的，
 * 而规则禁止只为测试服务的生产访问器。{@code LoneWalkerMomentGameTest} 直接驱动同样的调用。
 */
public final class LoneWalkerMomentDriver {
    private LoneWalkerMomentDriver() {
    }

    /**
     * Queues the dead {@code refugee} as due at {@code now} and runs that tick: the Moment opens (snapshot, revival,
     * promotion to the Lone Walker). / 让已死的 {@code refugee} 在 {@code now} 到期并执行该刻：时刻开启（快照、复活、转化为孤行者）。
     */
    public static void open(ServerWorld world, ServerPlayerEntity refugee, long now) {
        RefugeeComponent component = RefugeeComponent.get(world);
        component.queue(refugee, now - LoneWalkerMomentRules.REVIVE_DELAY_TICKS);
        component.tickAt(world, now);
    }

    /** One tick of the round's Refugee state at {@code now} (a pending rewind runs here). / 在 {@code now} 执行一刻（待执行的回溯在此发生）。 */
    public static void tick(ServerWorld world, long now) {
        RefugeeComponent.get(world).tickAt(world, now);
    }

    /** Drops the round's Refugee state, a running Moment included. / 丢弃本局的难民状态，包括进行中的时刻。 */
    public static void reset(ServerWorld world) {
        RefugeeComponent.get(world).resetRound();
    }
}
