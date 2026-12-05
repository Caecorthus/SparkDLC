package dev.caecorthus.sparkdlc.role.neutral.koko.live;

/**
 * Bit masks of the four minigame keys (arrows / WASD), as carried by the {@code held} and {@code pressed} bytes of
 * the input payload. Any other bit is ignored.
 * 小游戏四个按键（方向键 / WASD）的位掩码，即输入数据包中 {@code held} 与 {@code pressed} 字节的含义。其余位一律忽略。
 */
public final class KokoLiveInput {
    public static final int UP = 1;
    public static final int DOWN = 2;
    public static final int LEFT = 4;
    public static final int RIGHT = 8;
    public static final int ALL = UP | DOWN | LEFT | RIGHT;

    private KokoLiveInput() {
    }
}
