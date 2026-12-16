package dev.caecorthus.sparkdlc.gamemode.rainvillage;

/**
 * The two worlds a Rain-Prayer Village round passes through (owner 2026-12-15), in this order. They are two phases on
 * the one map, not two dimensions. The ordinal is the wire value and the save value.
 * 一局祈雨村依次经过的两个世界（所有者 2026-12-15）。它们是同一张地图上的两个阶段，而不是两个维度。序号即网络与存盘所用的值。
 */
public enum RainVillagePhase {
    /** 表世界: both sides prepare and buy; nobody can hurt anybody. / 表世界：双方准备与购物，谁也伤不了谁。 */
    SURFACE,
    /** 里世界: the Operators work on their escape, the souls hunt them. / 里世界：干员设法逃离，怨魂猎杀他们。 */
    UNDERWORLD;

    private static final RainVillagePhase[] VALUES = values();

    /** The name in a map's saved spawn points and in the command; it must not change. / 地图保存的出生点与命令中使用的名字，不得更改。 */
    public String id() {
        return this == SURFACE ? "surface" : "underworld";
    }

    /** The phase of an ordinal read from outside; anything unknown is {@link #SURFACE}. / 外部读入的序号对应的阶段；未知值为 {@link #SURFACE}。 */
    static RainVillagePhase byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : SURFACE;
    }
}
