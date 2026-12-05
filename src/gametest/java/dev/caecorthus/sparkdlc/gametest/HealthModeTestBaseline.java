package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/**
 * Game-test baseline: health mode has been on by default since 2026-12-05, but the game tests were written when it
 * was off, and many of them (the parity fixtures among them) kill with a weapon and expect a kill outright. So
 * {@code ./gradlew runGameTest} turns it off once the server has started; a test that needs it on switches it on, as
 * it already did, and the new default itself is checked in {@code BodyHealthGameTest}. Only the game-test run
 * ({@code -Dfabric-api.gametest}) does this; the sandbox, the client audit and the HUD snapshots keep the default.
 * 游戏测试基线：血量模式自 2026-12-05 起默认开启，但游戏测试写于它默认关闭的时期，其中许多（包括各 parity 夹具）用武器击杀
 * 并期望直接击杀。因此 {@code ./gradlew runGameTest} 在服务器启动后将其关闭；需要开启的测试自行开启（一如既往），新默认值
 * 本身由 {@code BodyHealthGameTest} 检查。只有游戏测试运行（{@code -Dfabric-api.gametest}）这样做；沙盒、客户端检查与
 * HUD 截图保留默认值。
 */
public final class HealthModeTestBaseline implements ModInitializer {
    @Override
    public void onInitialize() {
        if (System.getProperty("fabric-api.gametest") == null) {
            return;
        }
        ServerLifecycleEvents.SERVER_STARTED.register(server ->
                HealthModeComponent.KEY.get(server.getScoreboard()).setEnabled(false));
    }
}
