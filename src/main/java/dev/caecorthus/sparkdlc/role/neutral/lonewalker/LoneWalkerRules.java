package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Constants of the Refugee conversion and the Lone Walker role it produces. Numbers only, no world access.
 * 难民转化与它产出的孤行者身份的常量。只有数字，不访问世界。
 */
public final class LoneWalkerRules {
    public static final Identifier ROLE_ID = SparkDLC.id("lone_walker");
    public static final int COLOR = 0x8B0F10;
    /** Blood red used for every highlighted player while a Lone Walker is looking. / 孤行者观察时全场高亮所用的血红色。 */
    public static final int BLOOD_RED = 0x8B0F10;

    /** The Refugee trait never appears below this many threat players. / 威胁玩家少于此数时难民词条不出现。 */
    public static final int MIN_THREAT_PLAYERS = 3;
    /** Two minutes between the Refugee's death and the moment. / 难民死亡到时刻开启之间的两分钟。 */
    public static final int REVIVE_DELAY_TICKS = 120 * 20;
    /** Everyone's camera looks at the newborn Lone Walker for three seconds. / 全员摄像头聚焦新生孤行者三秒。 */
    public static final int FOCUS_TICKS = 60;

    /** How long the purgatory mark lasts, 150s upstream. / 炼狱标记持续 150 秒，与上游一致。 */
    public static final int PURGATORY_TICKS = 150 * 20;
    /** One shield layer per this many players. / 每多少名玩家一层护盾。 */
    public static final int SHIELD_DIVISOR = 6;
    public static final int MAX_SHIELD_LAYERS = 6;

    /** The knife's dash and hit sweep. / 亡命徒之刀的冲刺与命中扫掠。 */
    public static final double KNIFE_DASH_DISTANCE = 2.6D;
    public static final double KNIFE_DASH_SPEED = 1.15D;
    public static final double KNIFE_HIT_RADIUS = 1.1D;
    /** The gun's beam, its slow cloud radius and 缓慢 V. / 亡命徒之枪的光束、缓慢云半径与缓慢 V。 */
    public static final double GUN_RANGE = 20.0D;
    public static final double GUN_SLOW_RADIUS = 1.35D;
    public static final int GUN_SLOW_TICKS = 5 * 20;
    public static final int GUN_SLOW_AMPLIFIER = 4;
    /** Re-applied every second so the permanent buffs never expire. / 每秒刷新一次，保证常驻增益不会掉。 */
    public static final int BUFF_REFRESH_TICKS = 20;

    public static final String MOMENT_TITLE_KEY = "message.sparkwitch.lone_walker.moment_title";
    public static final String MOMENT_SUBTITLE_KEY = "message.sparkwitch.lone_walker.moment_subtitle";
    public static final String REVIVED_KEY = "message.sparkwitch.lone_walker.revived";
    public static final String MOMENT_ENDED_KEY = "message.sparkwitch.lone_walker.moment_ended";

    /** Shield layers for a round of {@code playerCount} players: one per six, capped at six. / 按人数算护盾层数：每六人一层，最多六层。 */
    public static int shieldLayers(int playerCount) {
        return Math.max(0, Math.min(MAX_SHIELD_LAYERS, playerCount / SHIELD_DIVISOR));
    }

    public static boolean isLoneWalker(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    private LoneWalkerRules() {
    }
}
