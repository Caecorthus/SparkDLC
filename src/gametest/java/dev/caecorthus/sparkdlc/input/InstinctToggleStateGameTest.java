package dev.caecorthus.sparkdlc.input;

import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.InstinctKeyMode;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/**
 * The instinct toggle as a virtual hold (owner 2026-12-13): a press edge flips the latch, repeated key-down events do
 * not, nothing about a block is asked, and only a press made outside a round is ignored. Hold mode reports the key.
 * 本能切换即“一直按住”（所有者 2026-12-13）：按下沿翻转开关，重复的按下事件不翻转，不询问任何封锁，只忽略对局之外的按下。
 * 按住模式如实报告按键。
 */
public final class InstinctToggleStateGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPressFlipsTheLatchOnceAndAReleaseKeepsIt(TestContext test) {
        InstinctToggleState state = new InstinctToggleState();
        state.keyChanged(InstinctKeyMode.TOGGLE, true, () -> true);
        state.keyChanged(InstinctKeyMode.TOGGLE, true, () -> true);
        test.assertTrue(state.effectivePressed(InstinctKeyMode.TOGGLE, true), "a press latches the key on");
        state.keyChanged(InstinctKeyMode.TOGGLE, false, () -> true);
        test.assertTrue(state.effectivePressed(InstinctKeyMode.TOGGLE, false), "the release keeps the latch on");
        state.keyChanged(InstinctKeyMode.TOGGLE, true, () -> true);
        state.keyChanged(InstinctKeyMode.TOGGLE, false, () -> true);
        test.assertFalse(state.effectivePressed(InstinctKeyMode.TOGGLE, false), "the next press switches it off");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPressOutsideARoundIsIgnoredButStillTracked(TestContext test) {
        InstinctToggleState state = new InstinctToggleState();
        state.keyChanged(InstinctKeyMode.TOGGLE, true, () -> false);
        test.assertFalse(state.effectivePressed(InstinctKeyMode.TOGGLE, true), "a lobby press does not latch");
        // Still held when the round begins: no new edge, so no replay. / 开局时仍按着：没有新的按下沿，不补触发。
        state.keyChanged(InstinctKeyMode.TOGGLE, true, () -> true);
        test.assertFalse(state.effectivePressed(InstinctKeyMode.TOGGLE, true), "holding through the round start");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void holdModeReportsTheKeyAndClearsTheLatch(TestContext test) {
        InstinctToggleState state = new InstinctToggleState();
        state.keyChanged(InstinctKeyMode.TOGGLE, true, () -> true);
        state.keyChanged(InstinctKeyMode.HOLD, false, () -> true);
        test.assertFalse(state.toggled(), "switching to hold mode clears the latch");
        test.assertTrue(state.effectivePressed(InstinctKeyMode.HOLD, true), "hold mode reports a held key");
        test.assertFalse(state.effectivePressed(InstinctKeyMode.HOLD, false), "hold mode reports a released key");
        test.complete();
    }
}
