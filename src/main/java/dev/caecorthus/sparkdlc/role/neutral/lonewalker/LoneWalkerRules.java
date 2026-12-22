package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Constants of the Refugee conversion and the Lone Walker role it produces, ported from StarRailExpress's Loose End
 * ({@code loose_end}). Numbers only, no world access.
 * 难民转化与它产出的孤行者身份的常量，移植自 StarRailExpress 的亡命徒（{@code loose_end}）。只有数字，不访问世界。
 */
public final class LoneWalkerRules {
    public static final Identifier ROLE_ID = SparkDLC.id("lone_walker");
    /**
     * StarRailExpress's colour of the role, kept as a crossover role (owner rule). It is also the instinct colour: the
     * Lone Walker sees every other player in it (owner: "小丑透视改为孤行者身份颜色的本能透视").
     * StarRailExpress 中该身份的颜色，作为联动身份保留（所有者规则）。它同时是本能颜色：孤行者以此颜色看到其他每名玩家
     * （所有者：“小丑透视改为孤行者身份颜色的本能透视”）。
     */
    public static final int COLOR = 0x9F0000;

    /** The Refugee trait never appears below this many threat players. / 威胁玩家少于此数时难民词条不出现。 */
    public static final int MIN_THREAT_PLAYERS = 3;
    /** Two minutes between the Refugee's death and the moment. / 难民死亡到时刻开启之间的两分钟。 */
    public static final int REVIVE_DELAY_TICKS = 120 * 20;
    /** Everyone's camera looks at the newborn Lone Walker for three seconds. / 全员摄像头聚焦新生孤行者三秒。 */
    public static final int FOCUS_TICKS = 60;

    /** How long the purgatory mark lasts, 150s upstream. / 炼狱标记持续 150 秒，与上游一致。 */
    public static final int PURGATORY_TICKS = 150 * 20;

    /** One shield layer per this many living other players. / 每这么多名存活的其他玩家一层护盾。 */
    public static final int SHIELD_DIVISOR = 6;
    public static final int MIN_SHIELD_LAYERS = 1;
    public static final int MAX_SHIELD_LAYERS = 3;

    /** Speed II: amplifier 1. / 速度 II：等级参数 1。 */
    public static final int SPEED_AMPLIFIER = 1;
    /** Re-applied every second so the permanent buffs never expire. / 每秒刷新一次，保证常驻增益不会掉。 */
    public static final int BUFF_REFRESH_TICKS = 20;
    /** Length of one refresh of the permanent buffs. / 常驻增益每次刷新的时长。 */
    public static final int BUFF_TICKS = 60 * 20;
    /** A buff with less left than this is refreshed. / 剩余时间少于此值的增益会被刷新。 */
    public static final int BUFF_RENEW_BELOW_TICKS = 10 * 20;

    /** The Outlaw Knife is charged after this many held ticks. / 亡命徒之刀按住这么多刻后蓄力完成。 */
    public static final int KNIFE_CHARGE_TICKS = 4;
    /** Upstream keeps 60% of the original 1.35 impulse. / 上游保留原始 1.35 冲量的 60%。 */
    public static final double KNIFE_DASH_SPEED = 1.35D * 0.6D;
    /** The velocity packet carries this share of the dash, as upstream. / 速度包携带冲刺的这一比例，与上游一致。 */
    public static final double KNIFE_DASH_PACKET_SCALE = 0.8D;
    /** How far ahead the dash sweeps for a body, in blocks. / 冲刺向前扫掠身体的距离（格）。 */
    public static final double KNIFE_DASH_REACH = 2.6D;
    /** Samples along the dash sweep. / 冲刺扫掠的采样点数。 */
    public static final int KNIFE_DASH_SAMPLES = 8;
    /** Half extents of the box each sample looks in. / 每个采样点查找范围的半径。 */
    public static final double KNIFE_DASH_HIT_HALF_WIDTH = 0.9D;
    public static final double KNIFE_DASH_HIT_HALF_HEIGHT = 1.0D;
    /** A kill costs 0.5 s; other dash hits keep 1.5 s. / 击杀冷却 0.5 秒，其他冲刺命中仍为 1.5 秒。 */
    public static final int KNIFE_COOLDOWN_TICKS = 10;
    public static final int KNIFE_DASH_HIT_COOLDOWN_TICKS = 30;

    /** How far the Outlaw Gun's shot reaches. / 亡命徒之枪的射程。 */
    public static final double GUN_HIT_RANGE = 30.0D;
    /** Length of the slowing beam from the eye (upstream {@code BEAM_LENGTH}). / 自眼睛起的减速光束长度（上游 BEAM_LENGTH）。 */
    public static final double GUN_BEAM_LENGTH = 20.0D;
    /** Players within this distance of the beam are slowed. / 距光束这么近的玩家会被减速。 */
    public static final double GUN_SLOW_RADIUS = 1.35D;
    public static final int GUN_SLOW_TICKS = 60;
    /** Slowness V: amplifier 4. / 缓慢 V：等级参数 4。 */
    public static final int GUN_SLOW_AMPLIFIER = 4;
    /** One second between shots, Wathe's derringer cooldown. / 两发之间一秒，即 Wathe 德林加的冷却。 */
    public static final int GUN_COOLDOWN_TICKS = 20;

    public static final String MOMENT_TITLE_KEY = "message.sparkwitch.lone_walker.moment_title";
    public static final String MOMENT_SUBTITLE_KEY = "message.sparkwitch.lone_walker.moment_subtitle";
    public static final String REVIVED_KEY = "message.sparkwitch.lone_walker.revived";
    public static final String MOMENT_ENDED_KEY = "message.sparkwitch.lone_walker.moment_ended";

    /**
     * Shield layers a new Lone Walker gets with {@code livingOthers} other living players (alive, in survival or
     * adventure, the Lone Walker not counted): one per six, at least one, at most three (StarRailExpress).
     * 存活的其他玩家为 {@code livingOthers} 名（存活、生存或冒险模式，不计孤行者本人）时新孤行者获得的护盾层数：每六人一层，
     * 至少一层，至多三层（StarRailExpress）。
     */
    public static int shieldLayers(int livingOthers) {
        return Math.max(MIN_SHIELD_LAYERS, Math.min(MAX_SHIELD_LAYERS, Math.max(0, livingOthers) / SHIELD_DIVISOR));
    }

    public static boolean isLoneWalker(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    private LoneWalkerRules() {
    }
}
