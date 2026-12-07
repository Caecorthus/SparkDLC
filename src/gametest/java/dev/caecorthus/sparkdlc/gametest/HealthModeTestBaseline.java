package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/**
 * Game-test baseline: every run of {@code ./gradlew runGameTest} starts with health mode off, the default (off again
 * since 2026-12-07; it was on from 2026-12-05). The game-test world is reused between runs and the switch is saved with
 * it, so a run stopped while a test had switched health mode on would otherwise start the next run on, and the many
 * tests that kill with a weapon and expect a kill outright (the parity fixtures among them) would fail for no real
 * reason. A test that needs it on switches it on itself, and the default is checked in {@code BodyHealthGameTest}. Only
 * the game-test run ({@code -Dfabric-api.gametest}) does this; the sandbox and the HUD snapshots set it themselves.
 * 游戏测试基线：每次 {@code ./gradlew runGameTest} 都以血量模式关闭（即默认值；自 2026-12-07 起恢复关闭，2026-12-05 起曾默认开启）
 * 开始。游戏测试世界在多次运行之间复用，开关随之保存；若某次运行在测试开启血量模式期间被中止，下一次运行就会以开启状态开始，
 * 许多用武器击杀并期望直接击杀的测试（包括各 parity 夹具）会无故失败。需要开启的测试自行开启，默认值由
 * {@code BodyHealthGameTest} 检查。只有游戏测试运行（{@code -Dfabric-api.gametest}）这样做；沙盒与 HUD 截图自行设置。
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
