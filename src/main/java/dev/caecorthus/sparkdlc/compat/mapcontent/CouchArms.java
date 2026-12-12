/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block.property.CouchArms,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.util.StringIdentifiable;

/**
 * The couch/toilet armrest enum the old TMM maps store: the plain seat, a single left or right
 * armrest of a joined row, and the standalone armless variant.
 * <p>
 * 旧 TMM 地图存储的沙发/马桶扶手枚举：普通座位、连排中的左扶手或右扶手、无扶手的独立变体。
 */
public enum CouchArms implements StringIdentifiable {
    SINGLE("single"),
    LEFT("left"),
    RIGHT("right"),
    NO_ARMS("no_arms");

    private final String name;

    CouchArms(String name) {
        this.name = name;
    }

    @Override
    public String asString() {
        return name;
    }
}
