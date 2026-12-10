package dev.caecorthus.sparkdlc.tablet;

import java.util.Collection;
import java.util.EnumSet;

/**
 * Role-granted tablet sections that are not chat networks. Wire bits are a stable packet contract; never use ordinal().
 * 由身份授予、不属于聊天网络的平板分区。wire 位是稳定的网络包契约，禁止使用 ordinal()。
 *
 * <p>Features are independent of the viewed {@link TabletChannel}: a holder with no channel ("no signal") still sees
 * its features, and features never affect channel membership, links or the police electorate. {@link #CAMERAS} is
 * granted by police-network membership (identity, not the viewed channel), so an Impostor viewing the killer channel
 * keeps it. {@link #LIVE} is a role page like {@link #DRONE}: it only sends the stream request, which the server
 * validates like the ability key's.
 * 功能与当前查看的频道相互独立：没有频道（无信号）的持有者仍能看到其功能；功能不影响频道成员资格、互认或义警选民。
 * {@link #CAMERAS} 按义警网络成员资格授予（按身份而非当前查看的频道），因此正在查看杀手频道的内鬼仍保留它。
 * {@link #LIVE} 与 {@link #DRONE} 一样是职业页面：它只发送开播请求，服务端按与技能键相同的方式校验。</p>
 */
public enum TabletFeature {
    /** Attendant room-door monitor. / 乘务员房门监控。 */
    DOOR_LOG("door_log", 1),
    /** Bomber drone control (real Bomber only). / 炸弹客无人机操控（仅真实炸弹客）。 */
    DRONE("drone", 2),
    /** Killer-team sabotage page (see {@code SabotageAccess}). / 杀手阵营破坏页（见 SabotageAccess）。 */
    SABOTAGE("sabotage", 3),
    /**
     * The Seekers' wall cameras, for every living member of the police network while a camera stands (owner spec
     * 2026-11-28).
     * 搜寻者的摄像头监控，在有摄像头存在时面向义警网络的每名存活成员（所有者规格 2026-11-28）。
     */
    CAMERAS("cameras", 4),
    /**
     * 泽渡可可's live stream page (start a stream, her stream state, the minigames), for a living real Koko (owner spec
     * 2026-12-04).
     * 泽渡可可的直播页（开播、直播状态、小游戏说明），面向存活的真实可可（所有者规格 2026-12-04）。
     */
    LIVE("live", 5),
    /**
     * The medical shop: every SparkDLC medical item for coins, for every living round player while health mode is on
     * (owner 2026-12-05; see {@link TabletMedicalShopRules}).
     * 医疗商城：用金币购买 SparkDLC 的全部医疗物品，血量模式开启时面向每名存活的局内玩家（所有者 2026-12-05；见
     * {@link TabletMedicalShopRules}）。
     */
    MEDICAL("medical", 6),
    /**
     * The Conductor's power monitor: whether the lights and the engine run, and the look of every wired junction box
     * (intact, pried open, hacked), for a living real Conductor (owner 2026-12-09; see
     * {@code PowerMonitorTabletSnapshots}). It names nobody and carries no killer timer.
     * 列车长的配电监控：灯光与动力是否正常，以及每个已接线的接线箱的样子（完好、已被撬开、已被入侵），面向存活的真实列车长
     * （所有者 2026-12-09；见 PowerMonitorTabletSnapshots）。它不指名任何人，也不带杀手的计时。
     */
    POWER_MONITOR("power_monitor", 7);

    private final String id;
    private final int wire;

    TabletFeature(String id, int wire) {
        this.id = id;
        this.wire = wire;
    }

    public String id() {
        return id;
    }

    public int wire() {
        return wire;
    }

    public static int mask(Collection<TabletFeature> features) {
        int mask = 0;
        for (TabletFeature feature : features) {
            mask |= 1 << feature.wire;
        }
        return mask;
    }

    public static EnumSet<TabletFeature> fromMask(int mask) {
        EnumSet<TabletFeature> features = EnumSet.noneOf(TabletFeature.class);
        for (TabletFeature feature : values()) {
            if ((mask & (1 << feature.wire)) != 0) {
                features.add(feature);
            }
        }
        return features;
    }
}
