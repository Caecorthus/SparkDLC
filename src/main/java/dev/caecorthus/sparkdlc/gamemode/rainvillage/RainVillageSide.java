package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import org.jetbrains.annotations.Nullable;

/**
 * The two sides of the Rain-Prayer Village mode (owner 2026-12-13): the Operators (干员) and the Vengeful Souls (怨魂).
 * A side is what a player wins or loses with; the role says what the player is on that side. The {@link #id()} is
 * what the round component saves, so it must not change; the {@link #color()} is the side's colour in chat, titles
 * and the instinct outline of same-side players.
 * 祈雨村模式的两个阵营（所有者 2026-12-13）：干员与怨魂。阵营决定玩家与谁共同胜负；身份说明玩家在该阵营中是什么。{@link #id()} 是
 * 对局组件存盘用的名字，因此不得更改；{@link #color()} 是该阵营在聊天栏、标题以及同阵营玩家本能轮廓中的颜色。
 */
public enum RainVillageSide {
    /** The Operator's own role colour. / 干员身份自身的颜色。 */
    OPERATORS("operators", 0x6FA8DC),
    /** The Vengeful Spirit's role colour. / 怨灵身份的颜色。 */
    VENGEFUL_SOULS("vengeful_souls", 0xBCA8BC);

    private static final RainVillageSide[] VALUES = values();

    private final String id;
    private final int color;

    RainVillageSide(String id, int color) {
        this.id = id;
        this.color = color;
    }

    /** The saved name of the side. / 阵营的存盘名。 */
    public String id() {
        return id;
    }

    public int color() {
        return color;
    }

    /** The lang key of the side's name. / 阵营名称的语言键。 */
    public String nameKey() {
        return "message.sparkdlc.rain_village.side." + id;
    }

    public RainVillageSide opposite() {
        return this == OPERATORS ? VENGEFUL_SOULS : OPERATORS;
    }

    /** The side saved as {@code id}, null for anything else. / 以 {@code id} 存盘的阵营；其他值返回 null。 */
    public static @Nullable RainVillageSide byId(@Nullable String id) {
        for (RainVillageSide side : VALUES) {
            if (side.id.equals(id)) {
                return side;
            }
        }
        return null;
    }

    /** The side of a synced ordinal, null when out of range. / 同步序号对应的阵营；越界返回 null。 */
    public static @Nullable RainVillageSide byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : null;
    }
}
