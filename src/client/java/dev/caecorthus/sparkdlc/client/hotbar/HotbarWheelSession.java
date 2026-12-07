package dev.caecorthus.sparkdlc.client.hotbar;

/**
 * The hotbar wheel's input state, free of Minecraft classes. It deals in segments, segment 0 at twelve o'clock and the
 * rest clockwise; which hotbar slot each one stands for is {@link HotbarWheel}'s business. Two ways to use it:
 * <ul>
 *   <li>Hold: the wheel opens while the key is held; the mouse points at a segment and letting go of the key picks
 *   it. Letting go without having pointed at anything picks nothing.</li>
 *   <li>Tap: a press shorter than {@link #TAP_MILLIS} without pointing leaves the wheel open; then a left click or
 *   another press of the key picks the segment pointed at (or closes the wheel when none is).</li>
 * </ul>
 * A left click picks at once in both ways, a right click closes without picking, and the scroll wheel steps the
 * highlight one segment per notch (up = the previous segment, as on the hotbar). The pointer is a virtual cursor fed by
 * the mouse deltas that would otherwise turn the camera; only its direction counts, and the last segment pointed at
 * stays highlighted when the pointer comes back into the dead zone. A wheel closed while its key is still down does
 * not open again until the key is released.
 * 快捷栏轮盘的输入状态，不依赖 Minecraft 类。它只处理格：第 0 格在 12 点方向，其余顺时针排列；每格代表哪个快捷栏槽位由
 * HotbarWheel 决定。两种用法：
 * 按住：按住按键时轮盘打开，鼠标指向某一格，松开按键即选中；没指向任何格就松开则什么也不选。
 * 轻点：短于 TAP_MILLIS 且未指向的按下会让轮盘保持打开；之后左键或再按一次按键选中所指的格（没有所指时关闭轮盘）。
 * 两种用法下左键都会立即选中，右键关闭而不选，滚轮每格把高亮移动一格（向上 = 上一格，与快捷栏一致）。指针是由本该转动
 * 视角的鼠标位移驱动的虚拟光标，只看方向；指针回到死区时保留最后指向的那一格。按键仍按住时关闭的轮盘，在松开按键前不会再次打开。
 */
public final class HotbarWheelSession {
    /** Nothing picked / nothing highlighted. 未选中 / 无高亮。 */
    public static final int NONE = -1;
    /** Longest press that counts as a tap. 计为轻点的最长按下时长。 */
    public static final long TAP_MILLIS = 250L;
    /** Pointer travel (in look-delta units) below which no segment is pointed at. 低于此位移（视角位移单位）不指向任何格。 */
    public static final double DEAD_ZONE = 14.0;
    /** The pointer never travels further than this, so turning back is always quick. 指针最远移动距离，回头总是很快。 */
    public static final double REACH = 48.0;

    private boolean open;
    private boolean sticky;
    private boolean awaitRelease;
    private long openedAt;
    private double pointerX;
    private double pointerY;
    private double scrollCarry;
    private int hovered = NONE;
    private int count;

    public boolean isOpen() {
        return open;
    }

    /** The highlighted segment, or {@link #NONE}. 当前高亮的格，或 NONE。 */
    public int hovered() {
        return hovered;
    }

    /** True while the pointer is outside the dead zone, i.e. the mouse is aiming. 指针在死区之外（正在瞄准）时为真。 */
    public boolean aiming() {
        return pointerX * pointerX + pointerY * pointerY >= DEAD_ZONE * DEAD_ZONE;
    }

    /** Pointer direction, clockwise radians from twelve o'clock. 指针方向，自 12 点方向起顺时针的弧度。 */
    public double pointerAngle() {
        return clockwiseAngle(pointerX, pointerY);
    }

    /**
     * Once per client tick, before the vanilla hotbar keys are read.
     * 每个客户端 tick 调用一次，在原版快捷栏按键被读取之前。
     *
     * @param allowed  whether the wheel may be shown now (in game, no screen, mouse captured) / 现在能否显示轮盘
     * @param keyDown  whether the wheel key is held / 轮盘键是否按住
     * @param pressed  whether the wheel key was pressed since the last tick / 自上个 tick 以来轮盘键是否被按下过
     * @param now      a monotonic clock in milliseconds / 单调时钟（毫秒）
     * @param slots    the number of segments (slots on the wheel) / 格数（轮盘上的槽位数）
     * @return the segment to pick now, or {@link #NONE} / 此刻要选的格，或 NONE
     */
    public int tick(boolean allowed, boolean keyDown, boolean pressed, long now, int slots) {
        if (!open) {
            if (awaitRelease) {
                // Presses made while the old press is still down are dropped with it. 旧按键未松开时的按下一并丢弃。
                awaitRelease = keyDown;
                return NONE;
            }
            if (allowed && slots > 0 && (keyDown || pressed)) {
                openAt(now, slots);
            }
            return NONE;
        }
        if (!allowed || slots <= 0) {
            close(keyDown);
            return NONE;
        }
        count = slots;
        if (hovered >= count) {
            hovered = NONE;
        }
        if (!sticky) {
            if (keyDown) {
                return NONE;
            }
            if (hovered != NONE) {
                return pick(false);
            }
            if (now - openedAt < TAP_MILLIS) {
                sticky = true;
            } else {
                close(false);
            }
            return NONE;
        }
        return pressed ? pick(keyDown) : NONE;
    }

    /**
     * A mouse button pressed while the wheel is open (callers only forward presses, never releases).
     * 轮盘打开时按下的鼠标键（调用方只转发按下，不转发松开）。
     *
     * @param left    the left button / 左键
     * @param right   the right button / 右键
     * @param keyDown whether the wheel key is held / 轮盘键是否按住
     * @return the segment to pick now, or {@link #NONE} / 此刻要选的格，或 NONE
     */
    public int click(boolean left, boolean right, boolean keyDown) {
        if (!open) {
            return NONE;
        }
        if (left && (hovered != NONE || sticky)) {
            return pick(keyDown);
        }
        if (right) {
            close(keyDown);
        }
        return NONE;
    }

    /** Mouse movement that would have turned the camera, screen axes (y down). 本该转动视角的鼠标位移，屏幕坐标（y 向下）。 */
    public void point(double dx, double dy) {
        if (!open) {
            return;
        }
        pointerX += dx;
        pointerY += dy;
        double length = Math.sqrt(pointerX * pointerX + pointerY * pointerY);
        if (length > REACH) {
            pointerX *= REACH / length;
            pointerY *= REACH / length;
        }
        if (aiming()) {
            hovered = segmentAt(pointerAngle(), count);
        }
    }

    /**
     * Scroll notches (positive = up). Steps from the highlighted segment, or from {@code selected} (the segment in
     * hand) when none is; with neither, up lands on the last segment and down on the first. Re-centres the pointer so
     * the scrolled choice holds until the mouse aims again.
     * 滚轮格数（正 = 向上）。从高亮的格起步，没有高亮时从 selected（手中物品所在的格）起步；两者都没有时，向上落在最后一格、
     * 向下落在第一格。并把指针拉回中心，使滚动的选择保持到鼠标再次瞄准。
     */
    public void scroll(double notches, int selected) {
        if (!open || count <= 0) {
            return;
        }
        scrollCarry += notches;
        int steps = (int) scrollCarry;
        if (steps == 0) {
            return;
        }
        scrollCarry -= steps;
        int from = hovered != NONE ? hovered : selected >= 0 && selected < count ? selected : NONE;
        hovered = from != NONE ? Math.floorMod(from - steps, count)
                : Math.floorMod(steps > 0 ? -steps : -steps - 1, count);
        pointerX = 0.0;
        pointerY = 0.0;
    }

    /** Closes without picking; {@code keyDown} keeps it shut until the key is released. 关闭而不选中。 */
    public void close(boolean keyDown) {
        open = false;
        sticky = false;
        hovered = NONE;
        pointerX = 0.0;
        pointerY = 0.0;
        scrollCarry = 0.0;
        awaitRelease = keyDown;
    }

    /** Drops everything, e.g. on a new connection. 全部清空，例如新连接时。 */
    public void reset() {
        close(false);
        count = 0;
    }

    /**
     * The segment a direction falls in: segment {@code i} is centred on {@code i * 360 / count} degrees clockwise from
     * twelve o'clock.
     * 方向所在的格：第 i 格以自 12 点起顺时针 i * 360 / count 度为中心。
     */
    public static int segmentAt(double clockwiseAngle, int count) {
        if (count <= 0) {
            return NONE;
        }
        double step = Math.PI * 2.0 / count;
        int segment = (int) Math.floor((clockwiseAngle + step / 2.0) / step);
        return Math.floorMod(segment, count);
    }

    /** Clockwise radians from twelve o'clock of a screen vector (y down), in [0, 2π). 屏幕向量（y 向下）自 12 点起的顺时针弧度。 */
    public static double clockwiseAngle(double x, double y) {
        double angle = Math.atan2(x, -y);
        return angle < 0.0 ? angle + Math.PI * 2.0 : angle;
    }

    private void openAt(long now, int slots) {
        open = true;
        sticky = false;
        awaitRelease = false;
        openedAt = now;
        count = slots;
        hovered = NONE;
        pointerX = 0.0;
        pointerY = 0.0;
        scrollCarry = 0.0;
    }

    private int pick(boolean keyDown) {
        int picked = hovered;
        close(keyDown);
        return picked;
    }
}
