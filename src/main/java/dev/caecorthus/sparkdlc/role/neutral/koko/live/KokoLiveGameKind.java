package dev.caecorthus.sparkdlc.role.neutral.koko.live;

/**
 * The three minigames of Koko's live stream. The wire id is an explicit field, never {@code ordinal()}, so the enum
 * can be reordered without changing the frame format.
 * 可可直播的三个小游戏。网络 id 是显式字段而不是 {@code ordinal()}，因此调整枚举顺序不会改变帧格式。
 */
public enum KokoLiveGameKind {
    SNAKE(0, "snake"),
    PONG(1, "pong"),
    CROSSING(2, "crossing");

    private final int wire;
    private final String name;

    KokoLiveGameKind(int wire, String name) {
        this.wire = wire;
        this.name = name;
    }

    public int wire() {
        return wire;
    }

    /**
     * The kind of a wire id; throws {@link IllegalArgumentException} on an unknown id.
     * 网络 id 对应的种类；未知 id 抛出 {@link IllegalArgumentException}。
     */
    public static KokoLiveGameKind fromWire(int wire) {
        for (KokoLiveGameKind kind : values()) {
            if (kind.wire == wire) {
                return kind;
            }
        }
        throw new IllegalArgumentException("Unknown Koko live game kind " + wire);
    }

    /** {@code hud.sparkdlc.koko.live.game.<name>}. */
    public String translationKey() {
        return "hud.sparkdlc.koko.live.game." + name;
    }
}
