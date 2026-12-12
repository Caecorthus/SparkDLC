package dev.caecorthus.sparkdlc.input;

import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.InstinctKeyMode;

import java.util.function.BooleanSupplier;

/**
 * Rising-edge toggle state for Wathe's hold-based instinct key. A blocked press still counts as down, so holding
 * through the end of a block cannot replay it. Reads during rendering never change the latch.
 * 本能键只在按下沿切换。封锁时也记住按下状态，持续按到解封不会补触发。渲染时读取按键不改变开关。
 */
public final class InstinctToggleState {
    private boolean toggled;
    private boolean previousPhysicalDown;

    public void keyChanged(InstinctKeyMode mode, boolean physicalDown, BooleanSupplier usable) {
        boolean pressed = physicalDown && !previousPhysicalDown;
        previousPhysicalDown = physicalDown;
        if (mode != InstinctKeyMode.TOGGLE) {
            toggled = false;
        } else if (pressed && usable.getAsBoolean()) {
            toggled = !toggled;
        }
    }

    public boolean effectivePressed(InstinctKeyMode mode, boolean physicalDown) {
        return mode == InstinctKeyMode.TOGGLE ? toggled : physicalDown;
    }

    public void reset() {
        toggled = false;
        previousPhysicalDown = false;
    }

    public boolean toggled() {
        return toggled;
    }
}
