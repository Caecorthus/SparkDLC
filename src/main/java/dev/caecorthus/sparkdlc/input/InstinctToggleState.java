package dev.caecorthus.sparkdlc.input;

import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig.InstinctKeyMode;

/**
 * Rising-edge toggle state for Wathe's hold-based instinct key.
 * 只在本能键从松开变为按下时记录一次待翻转，避免一次按住被多次切换。
 *
 * <p>Owner 2026-12-11: the flip is deferred to {@link #takePendingFlip()} so the client can first ask whether instinct
 * is usable at all. A press made while a Reality Anchor or a Grand Witch spell blocks instinct leaves the state alone,
 * and a state that was on comes back by itself once the block ends; the player never has to press Alt again.
 * 所有者 2026-12-11：翻转推迟到 {@link #takePendingFlip()}，让客户端先判断本能是否可用。被现实稳定锚或大魔女法术封锁
 * 期间按下本能键不会改变状态；原本开启的状态在封锁结束后自动恢复，玩家不必再次按 Alt。
 */
public final class InstinctToggleState {
    private boolean toggled;
    private boolean previousPhysicalDown;
    private boolean pendingFlip;

    public boolean effectivePressed(InstinctKeyMode mode, boolean physicalDown) {
        if (mode != InstinctKeyMode.TOGGLE) {
            this.previousPhysicalDown = physicalDown;
            this.toggled = false;
            this.pendingFlip = false;
            return physicalDown;
        }

        if (physicalDown && !this.previousPhysicalDown) {
            this.pendingFlip = true;
        }
        this.previousPhysicalDown = physicalDown;
        return this.toggled;
    }

    /** Consumes a rising edge observed since the last call. / 取出并清除上次调用以来观察到的一次按下。 */
    public boolean takePendingFlip() {
        boolean pending = this.pendingFlip;
        this.pendingFlip = false;
        return pending;
    }

    /** Applies the deferred flip. / 应用推迟的翻转。 */
    public void flip() {
        this.toggled = !this.toggled;
    }

    public void reset() {
        this.toggled = false;
        this.previousPhysicalDown = false;
        this.pendingFlip = false;
    }

    public boolean toggled() {
        return toggled;
    }
}
