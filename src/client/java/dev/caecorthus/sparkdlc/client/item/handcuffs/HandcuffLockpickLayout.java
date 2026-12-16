package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockRules;

/**
 * The lock face in GUI pixels. Only the panel origin is in screen coordinates.
 * 锁面以界面像素为单位，只有面板原点使用屏幕坐标。
 */
record HandcuffLockpickLayout(int left, int top) {
    static final int WIDTH = 252;
    static final int HEIGHT = 156;
    static final int CENTER = WIDTH / 2;
    static final int TRACK_LEFT = 26;
    static final int TRACK_WIDTH = WIDTH - 2 * TRACK_LEFT;
    static final int TRACK_Y = 104;

    static HandcuffLockpickLayout of(int width, int height) {
        return new HandcuffLockpickLayout((width - WIDTH) / 2, (height - HEIGHT) / 2);
    }

    boolean contains(double x, double y) {
        return x >= left && x < left + WIDTH && y >= top && y < top + HEIGHT;
    }

    static int pinX(int pin) {
        return CENTER + (pin - HandcuffLockRules.PINS / 2) * 36;
    }

    static int strikeX(int strike) {
        return WIDTH - 31 - (HandcuffLockRules.MAX_STRIKES - 1 - strike) * 12;
    }

    static int trackX(int position) {
        return TRACK_LEFT + position * TRACK_WIDTH / HandcuffLockRules.TRACK;
    }

    /** Both end positions count, including for odd widths. / 两端的点位都算命中，奇数宽度也一样。 */
    record Notch(int left, int right) {
        static Notch of(int target, int width) {
            return new Notch(trackX(target - width / 2), trackX(target + width / 2));
        }
    }
}
