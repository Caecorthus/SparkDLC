/*
 * Derived from StarRailExpress SackGhostClient (playable, clockRunning, visualPartial, visualTime) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import dev.caecorthus.sparkdlc.client.timestop.TimeStopClient;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;

/**
 * The clock the Sack Ghost's effects animate on: one count of client ticks that stands still whenever the round's own
 * time does (pause menu, frozen tick rate, a running time stop), so nothing of an effect's life or motion is spent
 * while the server's role clock is paused. Client thread only.
 * 布袋鬼特效所用的动画时钟：一个客户端刻计数，在对局自身时间停走时（暂停菜单、刻速冻结、进行中的时停）保持不动，因此服务端职业时钟
 * 暂停期间不会消耗特效的寿命或动作。仅限客户端线程。
 */
public final class SackGhostFxClock {
    private static int visualTicks;

    private SackGhostFxClock() {
    }

    /** Whether a round is running in the world this client is in. / 本客户端所在世界是否有对局在进行。 */
    public static boolean playable() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.world != null && client.player != null && GameWorldComponent.KEY.get(client.world).isRunning();
    }

    /**
     * Whether the local player sees the effects at all: only while playing and alive, as in StarRailExpress (a dead or
     * spectating viewer keeps none).
     * 本地玩家是否能看到特效：仅在参与对局且存活时，与 StarRailExpress 相同（死亡或旁观的观看者不保留任何特效）。
     */
    public static boolean viewerPlays() {
        MinecraftClient client = MinecraftClient.getInstance();
        return playable() && GameFunctions.isPlayerAliveAndSurvival(client.player);
    }

    /** Whether effect time passes on this tick. / 本刻特效时间是否流逝。 */
    public static boolean running() {
        MinecraftClient client = MinecraftClient.getInstance();
        return playable() && !client.isPaused() && !client.world.getTickManager().isFrozen()
                && !TimeStopClient.isActive();
    }

    /** The frame's tick delta, or 0 while the clock stands still. / 本帧的刻内插值；时钟停走时为 0。 */
    public static float partial(float tickDelta) {
        return running() ? Math.clamp(tickDelta, 0.0F, 1.0F) : 0.0F;
    }

    /** Animation time in ticks. / 以刻计的动画时间。 */
    public static float time(float tickDelta) {
        return visualTicks + partial(tickDelta);
    }

    static void tick() {
        if (running()) {
            visualTicks++;
        }
    }

    static void clear() {
        visualTicks = 0;
    }
}
