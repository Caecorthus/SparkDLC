/*
 * Derived from StarRailExpress Decree at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The Decree Mage's fixed word list (律令词库). The order is a contract: {@link #ordinal()} is the bit of the
 * "used this round" mask in {@link DecreeMageComponent} and the number written by {@link DecreeBoundComponent}'s sync,
 * so a new decree is appended, never inserted. {@link #id()} (the lower-case name) is what the cast payload carries.
 * The price and the duration are read on the server only from this table. Pure, safe on both sides.
 * 律令法师的固定词库。顺序即契约：{@link #ordinal()} 是 {@link DecreeMageComponent} 中“本局已用”掩码的位，也是
 * {@link DecreeBoundComponent} 同步时写出的数字，因此新律令只能追加、不能插入。{@link #id()}（小写名）是施放数据包携带的内容。
 * 价格与持续时间只由服务端从此表读取。纯数据，两端可用。
 */
public enum Decree {
    /** 禁止杀人: 7 s, the only short one. / 禁止杀人：7 秒，唯一较短的一条。 */
    MURDER(275, 140),
    MOVEMENT(300),
    SPEECH(100),
    TELEPORT(100),
    INVISIBILITY(150),
    ITEM_USE(200),
    INVENTORY(125),
    SKILL(140),
    MORPH(150),
    GUN(175),
    KNIFE(175),
    /** 禁止盲视: takes Blindness and Darkness away, and beats an overlapping LIGHT. / 禁止盲视：清除失明与黑暗，并压过重叠的禁止光明。 */
    BLINDNESS(80),
    SPRINT(100),
    REVIVAL(140),
    HOTBAR(125),
    /** 禁止光明: the one decree that spares its own caster. / 禁止光明：唯一豁免施法者本人的律令。 */
    LIGHT(125);

    /** A domain is a sphere of this many blocks around its caster, the edge included. / 领域是以施法者为球心、此格数为半径的球体，含边界。 */
    public static final int RADIUS = 15;
    public static final double RADIUS_SQUARED = (double) RADIUS * RADIUS;
    /** 11 s, every decree but {@link #MURDER}. / 11 秒，{@link #MURDER} 以外的所有律令。 */
    public static final int DEFAULT_DURATION_TICKS = 220;
    /** The longest {@link #id()} the cast payload accepts. / 施放数据包接受的 {@link #id()} 最大长度。 */
    public static final int MAX_ID_LENGTH = 32;

    private final int cost;
    private final int durationTicks;
    private final String id;

    Decree(int cost) {
        this(cost, DEFAULT_DURATION_TICKS);
    }

    Decree(int cost, int durationTicks) {
        this.cost = cost;
        this.durationTicks = durationTicks;
        this.id = name().toLowerCase(Locale.ROOT);
    }

    public String id() {
        return id;
    }

    public int cost() {
        return cost;
    }

    public int durationTicks() {
        return durationTicks;
    }

    /** {@code decree.sparkdlc.<id>}: the word itself (杀人, 移动 ...). / {@code decree.sparkdlc.<id>}：词语本身（杀人、移动……）。 */
    public String translationKey() {
        return "decree.sparkdlc." + id;
    }

    /** The decree of that exact id, or null. / 该 id 对应的律令；没有则为 null。 */
    public static @Nullable Decree byId(@Nullable String id) {
        if (id == null) {
            return null;
        }
        for (Decree decree : values()) {
            if (decree.id.equals(id)) {
                return decree;
            }
        }
        return null;
    }

    /** The decree of that ordinal, or null (an unknown number from the wire). / 该序号对应的律令；未知序号为 null。 */
    public static @Nullable Decree byOrdinal(int ordinal) {
        Decree[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }

    /** Whether a point at that squared distance from the caster is inside a domain (edge included). / 距施法者该平方距离的点是否在领域内（含边界）。 */
    public static boolean inRange(double distanceSquared) {
        return Double.isFinite(distanceSquared) && distanceSquared >= 0.0 && distanceSquared <= RADIUS_SQUARED;
    }

    /**
     * Whether a domain of this decree binds a player at that squared distance from its caster: inside the sphere, and
     * LIGHT never binds its own caster.
     * 该律令的领域是否约束距施法者该平方距离的玩家：位于球内；禁止光明从不约束施法者本人。
     */
    public boolean contains(double distanceSquared, boolean isCaster) {
        return inRange(distanceSquared) && !(this == LIGHT && isCaster);
    }
}
