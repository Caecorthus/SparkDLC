package dev.caecorthus.sparkdlc.input;

import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.InstinctKeyMode;

import java.util.function.BooleanSupplier;

/**
 * Rising-edge toggle state for Wathe's hold-based instinct key. In toggle mode the latch is a virtual hold: a press
 * flips it and {@link #effectivePressed} then reports the key down, while hold mode always reports the physical press.
 * The latch never changes on its own and never reads during rendering, so a block that hides the instinct cannot touch
 * it and a press made during a block counts like holding through one. Only a press made outside a round (the lobby, an
 * Alt+Tab before the round starts) is ignored: {@code inRound} is asked on the press edge alone.
 * 本能键只在按下沿切换。切换模式下开关就是“一直按住”：按下翻转后 {@link #effectivePressed} 始终报告按下；按住模式则如实报告
 * 物理按键。开关不会自行改变，渲染时的读取也不会修改它，因此隐藏本能的封锁碰不到它，封锁期间的按下等同按住度过封锁。
 * 只有对局之外的按下（大厅里、开局前的 Alt+Tab）会被忽略：{@code inRound} 只在按下沿询问。
 */
public final class InstinctToggleState {
    private boolean toggled;
    private boolean previousPhysicalDown;

    public void keyChanged(InstinctKeyMode mode, boolean physicalDown, BooleanSupplier inRound) {
        boolean pressed = physicalDown && !previousPhysicalDown;
        previousPhysicalDown = physicalDown;
        if (mode != InstinctKeyMode.TOGGLE) {
            toggled = false;
        } else if (pressed && inRound.getAsBoolean()) {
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
