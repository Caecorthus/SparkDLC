/*
 * Derived from StarRailExpress SackGhostRules, MaChenXuRoleData and SackGhostRole at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The Sack Ghost (布袋鬼, StarRailExpress's {@code noellesroles:ma_chen_xu}) rules, owner 2026-12-09: a crossover killer
 * that kills through sanity. Its presence erodes the mood of enemies around it; the SAN it really removed ("fear")
 * raises its stage (1..4), which widens the pool of ghost arts it draws with the ability key, and from stage 3 lets it
 * open the realm (Role Skill 2), where a melee hit drains or marks and the marked die when the realm ends by itself.
 * An enemy at 15 SAN or less can be devoured in melee outside the realm, and once per 150 s a lethal hit is answered by
 * a 12 s shade instead of a death. The companion role 诡客 and its relic are not ported, so no ward exists.
 *
 * <p>Every id, number and pure formula of the role lives here; safe on both sides, no registry or world access.
 * "SAN" is Wathe mood x 100 (15 SAN = mood 0.15); every duration and cooldown is in ticks unless its name says
 * seconds. The eight arts are {@link GhostArt}.</p>
 *
 * 布袋鬼（残月的 {@code noellesroles:ma_chen_xu}）规则，所有者 2026-12-09：靠心情值杀人的联动杀手。它的存在会侵蚀周围敌人的心情值；
 * 它实际削掉的心情值（“恐惧”）提升它的阶段（1..4），阶段扩大技能键抽取诡物的池子，3 阶段起可以开启里世界（职业技能 2）：里世界中
 * 近战命中会削心情值或打上标记，里世界自然结束时被标记者死亡。里世界之外，心情值不高于 15 的敌人可被近战魂噬；每 150 秒一次，
 * 致命一击会换来 12 秒的鬼影而不是死亡。伴生职业诡客与其法器没有联动，因此不存在护心。
 *
 * <p>职业的全部 id、数值与纯公式都在这里；两端可用，不访问注册表与世界。“SAN” = Wathe 心情值 x 100（15 SAN = 心情值 0.15）；
 * 名称未注明“秒”的时长与冷却都以刻为单位。八种诡物见 {@link GhostArt}。</p>
 */
public final class SackGhostRules {
    public static final Identifier ROLE_ID = SparkDLC.id("sack_ghost");
    /**
     * StarRailExpress's own colour (75, 0, 130) = #4B0082; a crossover role keeps its StarRailExpress colour (owner
     * 2026-12-08), so the ΔE00 ≥ 10 rule does not apply.
     * StarRailExpress 原版颜色 (75, 0, 130) = #4B0082；联动职业保留残月身份色（所有者 2026-12-08），不适用 ΔE00 ≥ 10 规则。
     */
    public static final int ROLE_COLOR = 0x4B0082;

    // ---- Ids / 标识 ----

    /**
     * Forced-cooldown store ids of the two key skills ({@code cooldown.provider.RoleForcedCooldowns}): the draw on
     * the shared ability key and the realm on Role Skill 2. Not saved, not on the wire.
     * 两个按键技能的强制冷却存储 id（{@code cooldown.provider.RoleForcedCooldowns}）：共享技能键上的抽取与职业技能 2 上的里世界。
     * 不保存，也不上线路。
     */
    public static final Identifier DRAW_SKILL_ID = SparkDLC.id("sack_ghost_draw");
    public static final Identifier REALM_SKILL_ID = SparkDLC.id("sack_ghost_realm");
    /** Stable wire ids of the role's payloads. / 职业数据包的稳定线路 id。 */
    public static final Identifier USE_DRAW_PAYLOAD_ID = SparkDLC.id("use_sack_ghost_draw");
    public static final Identifier USE_REALM_PAYLOAD_ID = SparkDLC.id("use_sack_ghost_realm");
    public static final Identifier REALM_PAYLOAD_ID = SparkDLC.id("sack_ghost_realm");
    public static final Identifier EFFECT_PAYLOAD_ID = SparkDLC.id("sack_ghost_effect");
    /** Stable CCA component ids. / 稳定的 CCA 组件 id。 */
    public static final Identifier PLAYER_COMPONENT_ID = SparkDLC.id("sack_ghost_player");
    public static final Identifier FORM_COMPONENT_ID = SparkDLC.id("sack_ghost_form");
    public static final Identifier VICTIM_COMPONENT_ID = SparkDLC.id("sack_ghost_victim");
    /** The Effigy art's decoy entity. / 替身草人诡物的诱饵实体。 */
    public static final Identifier EFFIGY_ENTITY_ID = SparkDLC.id("sack_ghost_effigy");
    /**
     * The immunity of the realm ghost form and the shade ({@code SparkDLC#registerProtections}); not saved, not on the
     * wire. / 里世界鬼形态与鬼影的免疫（{@code SparkDLC#registerProtections}）；不保存，也不上线路。
     */
    public static final Identifier FORM_PROTECTION_ID = SparkDLC.id("sack_ghost_form");
    /** Movement-speed attribute modifier ids (ADD_MULTIPLIED_TOTAL). / 移动速度属性修饰符 id（ADD_MULTIPLIED_TOTAL）。 */
    public static final Identifier REALM_SPEED_MODIFIER_ID = SparkDLC.id("sack_ghost_realm_speed");
    public static final Identifier SHADE_SPEED_MODIFIER_ID = SparkDLC.id("sack_ghost_shade_speed");
    public static final Identifier REALM_FLEE_MODIFIER_ID = SparkDLC.id("sack_ghost_realm_flee");
    /** Replay: the global line "the Sack Ghost opened the realm"; stable replay contract. / 回放：全局记录“布袋鬼开启了里世界”。 */
    public static final Identifier REALM_OPENED_EVENT = SparkDLC.id("sack_ghost_realm_opened");

    // ---- Draw / 抽取 ----

    /**
     * Drawn only from 24 players up (owner 2026-12-12: 「布袋鬼应该仅在24人及以上局刷新」).
     * 24 人起才抽取（所有者 2026-12-12：「布袋鬼应该仅在24人及以上局刷新」）。
     */
    public static final int MIN_PLAYERS = 24;

    /**
     * Whether the random draw may offer the Sack Ghost: from {@link #MIN_PLAYERS} players, and never while a Specter or
     * a Bell Ringer is already in the round (owner 2026-12-12: the Sack Ghost is mutually exclusive with both; the
     * Specter and the Bell Ringer may still appear together). Within one draw the exclusion is Wathe's own
     * {@code Role.addMutualExclusion}, wired in {@code SparkDlcRoleRegistry}; this check covers a role that was forced
     * before the draw.
     * 随机抽取能否给出布袋鬼：{@link #MIN_PLAYERS} 人起，且本局已有幽魂或敲钟人时绝不给出（所有者 2026-12-12：布袋鬼与两者互斥；
     * 幽魂与敲钟人仍可同局）。同一次抽取之内的互斥由 Wathe 自己的 {@code Role.addMutualExclusion} 处理，在
     * {@code SparkDlcRoleRegistry} 中接上；这里的判定覆盖抽取前被强制指定的职业。
     */
    public static boolean canRandomSackGhostAppear(int totalPlayers, boolean specterInRound, boolean bellRingerInRound) {
        return totalPlayers >= MIN_PLAYERS && !specterInRound && !bellRingerInRound;
    }

    // ---- Stages and fear / 阶段与恐惧 ----

    /** A component's stage before the round started it. / 组件在本局启动之前的阶段。 */
    public static final int STAGE_NOT_STARTED = 0;
    public static final int MIN_STAGE = 1;
    public static final int MAX_STAGE = 4;
    /** The realm (and Wail, Parasite) unlock here. / 里世界（以及怨声、寄生）在此阶段解锁。 */
    public static final int REALM_STAGE = 3;
    /** The starting player count is clamped to this range for the thresholds. / 计算门槛时开局人数钳制到此范围。 */
    public static final int MIN_POPULATION = 1;
    public static final int MAX_POPULATION = 128;

    // ---- Sanity drain / 心情值削减 ----

    /** 15 SAN: at or below it an enemy can be devoured. / 15 SAN：不高于它的敌人可被魂噬。 */
    public static final float DEVOUR_MOOD_THRESHOLD = 0.15F;
    /** Every drain is multiplied by this. / 每次削减都乘以它。 */
    public static final double SAN_DRAIN_MULTIPLIER = 1.3D;
    /** And by this while the source's realm is open. / 来源的里世界开启时再乘以它。 */
    public static final double REALM_SAN_DRAIN_MULTIPLIER = 1.25D;
    /** The erosion's own multiplier, on top of {@link #SAN_DRAIN_MULTIPLIER}. / 侵蚀自身的倍率，叠加在上面的倍率之上。 */
    public static final double EROSION_MULTIPLIER = 1.3D;
    /** A target with line of sight to the ghost loses this much more. / 能看到鬼的目标多损失这么多。 */
    public static final double EROSION_GAZE_MULTIPLIER = 1.8D;
    /** {@code proximity = max(0, 1 - distance / range) ^ 1.5}. */
    public static final double EROSION_PROXIMITY_EXPONENT = 1.5D;
    /** In the realm the erosion is world-wide with this proximity floor. / 里世界中侵蚀覆盖全图，接近度不低于此值。 */
    public static final double REALM_EROSION_PROXIMITY_FLOOR = 0.5D;
    /** Erosion range in blocks by stage (index 0 unused). / 各阶段的侵蚀范围（格；下标 0 不用）。 */
    private static final double[] EROSION_RANGE = {0.0D, 30.0D, 40.0D, 50.0D, 50.0D};
    /** Erosion base, mood per tick, by stage (index 0 unused). / 各阶段每刻的侵蚀基础心情值（下标 0 不用）。 */
    private static final double[] EROSION_BASE_MOOD = {0.0D, 0.00032D, 0.00052D, 0.00072D, 0.00092D};

    // ---- Draw and arts / 抽取与诡物 ----

    /** Arts counted over the whole inventory and the cursor. / 诡物上限，计入整个背包与鼠标上的物品。 */
    public static final int MAX_ART_ITEMS = 4;
    /** The 25 s vanilla item cooldown of every art but Shroud after a cast. / 除隐身外每种诡物施放后的 25 秒物品冷却。 */
    public static final int ART_COOLDOWN_TICKS = 25 * 20;
    /** A successful cast outside the realm destroys the art with this chance. / 里世界之外施放成功后诡物以此概率消耗。 */
    public static final float ART_CONSUME_CHANCE = 0.5F;
    public static final int DRAW_COOLDOWN_BASE_SECONDS = 50;
    public static final int DRAW_COOLDOWN_MIN_SECONDS = 20;
    /**
     * Nominal of the draw's forced-cooldown store: the formula at 20 players (30 s). The store has no player to ask,
     * so one number stands for the per-round value (lead's call).
     * 抽取的强制冷却存储的标准值：按 20 人代入公式（30 秒）。存储没有可询问的玩家，因此用一个数字代表每局的实际值（负责人的决定）。
     */
    public static final int DRAW_COOLDOWN_NOMINAL_TICKS = drawCooldownTicks(20);
    public static final int SHROUD_DURATION_TICKS = 15 * 20;
    /** Starts when the Shroud ends or breaks. / 从隐身结束或被打破时开始。 */
    public static final int SHROUD_COOLDOWN_TICKS = 30 * 20;
    /** The Echo's return window. / 回响的返回窗口。 */
    public static final int ECHO_WINDOW_TICKS = 8 * 20;
    public static final int VEIL_DURATION_TICKS = 3 * 20;
    public static final int WAIL_DURATION_TICKS = 5 * 20;
    /** A Wail pulse every this many ticks (5 pulses). / 怨声每隔这么多刻一次脉冲（共 5 次）。 */
    public static final int WAIL_PULSE_INTERVAL_TICKS = 20;
    /** The Wail renews its slow on exposure ticks 1, 11, 21, … for this long. / 怨声在暴露第 1、11、21…刻刷新减速，持续这么久。 */
    public static final int WAIL_SLOW_INTERVAL_TICKS = 10;
    public static final int WAIL_SLOW_TICKS = 25;
    public static final int PARASITE_DURATION_TICKS = 15 * 20;
    /** A Parasite pulse every this many ticks (15 pulses). / 寄生每隔这么多刻一次脉冲（共 15 次）。 */
    public static final int PARASITE_PULSE_INTERVAL_TICKS = 20;
    /** Root after an Effigy pounce or a Seize, and the realm's opening freeze. / 草人扑中或夺魄后的定身，以及里世界开启时的冻结。 */
    public static final int ROOT_TICKS = 40;
    public static final int EFFIGY_LIFETIME_TICKS = 30 * 20;
    public static final int EFFIGY_REPATH_TICKS = 10;
    public static final double EFFIGY_SIGHT_RANGE = 15.0D;
    public static final double EFFIGY_POUNCE_RANGE = 1.5D;
    /** StarRailExpress's movement speed attribute of the effigy. / StarRailExpress 的草人移动速度属性。 */
    public static final double EFFIGY_SPEED = 0.32D;
    public static final double EFFIGY_SPAWN_RANGE = 4.0D;
    public static final double VEIL_RANGE = 12.0D;
    public static final double VEIL_RADIUS = 5.0D;
    public static final double PUSH_RADIUS = 7.0D;
    public static final double PUSH_DISTANCE = 9.0D;
    public static final int PUSH_MOTION_TICKS = 6;
    public static final double ECHO_DISTANCE = 12.0D;
    public static final double ECHO_MIN_DISTANCE = 1.0D;
    public static final double ECHO_RADIUS = 4.0D;
    public static final double WAIL_RADIUS = 10.0D;
    public static final double PARASITE_RANGE = 12.0D;
    public static final double SEIZE_RANGE = 15.0D;
    /** The seized target lands this far in front of the holder. / 被夺魄的目标落在持有者身前这么远处。 */
    public static final double SEIZE_PULL_DISTANCE = 2.0D;
    public static final int SEIZE_MOTION_TICKS = 8;
    /** Push, Echo and Seize walk their paths in steps of this length. / 推走、回响与夺魄按此步长检查路径。 */
    public static final double MOTION_STEP = 0.25D;

    // ---- Melee, realm, substitute death / 近战、里世界、替死 ----

    /** One melee hit per second, shared by the soul devour and the realm melee. / 每秒一次近战，魂噬与里世界近战共用。 */
    public static final int HIT_INTERVAL_TICKS = 20;
    public static final double MELEE_REACH = 3.3D;
    /**
     * Coins for a soul devour: all the ghost earns for that kill (owner, 2026-12-09: "严格 +50"); see
     * {@link #replacesKillMoney}.
     * 魂噬的金币奖励：布袋鬼这次击杀的全部所得（所有者 2026-12-09：“严格 +50”）；见 {@link #replacesKillMoney}。
     */
    public static final int DEVOUR_REWARD = 50;

    /**
     * Whether a death of {@code deathReason} pays its own price in place of Wathe's kill money for the killer: true
     * for the soul devour alone. Read by {@code GameFunctionsSackGhostDevourRewardMixin}.
     * 死因为 {@code deathReason} 的死亡是否以自己的价码取代 Wathe 给击杀者的击杀奖金：仅魂噬为 true。
     * 由 {@code GameFunctionsSackGhostDevourRewardMixin} 读取。
     */
    public static boolean replacesKillMoney(@org.jetbrains.annotations.Nullable net.minecraft.util.Identifier deathReason) {
        return dev.caecorthus.sparkdlc.SparkDlcDeathReasons.SOUL_DEVOUR.equals(deathReason);
    }
    public static final int REALM_DURATION_STAGE_3_TICKS = 600;
    public static final int REALM_DURATION_STAGE_4_TICKS = 800;
    /** Starts when the realm ends, whatever ended it. / 从里世界结束时开始，无论因何结束。 */
    public static final int REALM_COOLDOWN_TICKS = 120 * 20;
    /** No realm melee during the first ticks of a realm. / 里世界开启后的最初这些刻内不能近战。 */
    public static final int REALM_OPENING_LOCK_TICKS = 40;
    /** Darkness for everyone at the opening. / 开启时所有人的黑暗效果。 */
    public static final int REALM_OPENING_DARKNESS_TICKS = 60;
    public static final int REALM_MELEE_SAN_STAGE_3 = 50;
    public static final int REALM_MELEE_SAN_STAGE_4 = 70;
    /**
     * Targets without real mood take the realm melee on a per-realm counter instead (lead's call 4): this pool, no
     * regeneration, reset when the realm ends.
     * 没有真实心情值的目标改由每次里世界各自的计数承受近战（负责人决定 4）：池子这么大，不回复，里世界结束时重置。
     */
    public static final int VIRTUAL_HEALTH = 20;
    /**
     * Body points a weapon that says no damage of its own takes from a ghost whose life is one number
     * ({@code health.vitality}) through its lying body: between the pistols (85) and the AXMC (200).
     * 不自带伤害数值的武器经由躺卧的本体，从生命为单一数值（{@code health.vitality}）的布袋鬼身上扣除的部位伤害点：介于手枪（85）与
     * AXMC（200）之间。
     */
    public static final int BODY_HIT_POINTS = 150;
    public static final double REALM_PRESSURE_RANGE = 15.0D;
    public static final int REALM_PRESSURE_INTERVAL_TICKS = 5;
    public static final int REALM_PRESSURE_EFFECT_TICKS = 30;
    public static final int REALM_GLOW_INTERVAL_TICKS = 15 * 20;
    public static final int REALM_GLOW_TICKS = 80;
    /** The realm payload and the counters are resent this often. / 里世界数据包与计数每隔这么多刻重发一次。 */
    public static final int SYNC_INTERVAL_TICKS = 20;
    public static final int MAX_MARKS = 128;
    /** {@code targetMoods} holds at most this many enemies, within this range. / targetMoods 至多这么多名敌人、这么远。 */
    public static final int MAX_TARGET_MOODS = 64;
    public static final double TARGET_MOOD_RANGE = 64.0D;
    /** ADD_MULTIPLIED_TOTAL amounts: the realm ghost x2.75, the shade and fleeing enemies x1.75. */
    public static final double REALM_SPEED_BONUS = 1.75D;
    public static final double SHADE_SPEED_BONUS = 0.75D;
    public static final double REALM_FLEE_SPEED_BONUS = 0.75D;
    /** The shade after a substitute death. / 替死后的鬼影时长。 */
    public static final int ESCAPE_DURATION_TICKS = 12 * 20;
    /** Counted from the trigger. / 从触发时起算。 */
    public static final int ESCAPE_COOLDOWN_TICKS = 150 * 20;
    public static final double THREAT_RANGE = 15.0D;
    public static final int THREAT_INTERVAL_TICKS = 5;
    public static final int THREAT_NONE = 0;
    public static final int THREAT_CARRIED = 1;
    public static final int THREAT_HELD = 2;
    /** Bed search for the body: head parts within this many blocks. / 为本体找床：这么多格内的床头。 */
    public static final int BODY_BED_RANGE = 6;

    // ---- Start and shop / 开局与商店 ----

    public static final int START_BALANCE = 50;

    private SackGhostRules() {
    }

    public static boolean isSackGhostId(@Nullable Identifier roleId) {
        return ROLE_ID.equals(roleId);
    }

    public static boolean isSackGhost(@Nullable Role role) {
        return role != null && isSackGhostId(role.identifier());
    }

    /** The starting player count as the thresholds read it: 1..128. / 门槛所用的开局人数：1..128。 */
    public static int clampPopulation(int population) {
        return Math.clamp(population, MIN_POPULATION, MAX_POPULATION);
    }

    /**
     * Fear needed to reach {@code stage}: {@code max(180, 16N)}, {@code max(440, 36N)}, {@code max(800, 64N)} for
     * stages 2..4 with N the clamped starting player count; 0 for any other stage.
     * 到达 {@code stage} 所需的恐惧：2..4 阶段分别为 max(180, 16N)、max(440, 36N)、max(800, 64N)，N 为钳制后的开局人数；
     * 其他阶段为 0。
     */
    public static int stageThreshold(int stage, int population) {
        int n = clampPopulation(population);
        return switch (stage) {
            case 2 -> Math.max(180, 16 * n);
            case 3 -> Math.max(440, 36 * n);
            case 4 -> Math.max(800, 64 * n);
            default -> 0;
        };
    }

    /**
     * The stage {@code fear} (real SAN removed this round) earns: thresholds are inclusive, a NaN or negative fear is
     * stage 1. The caller never lowers a stage.
     * 恐惧（本局实际削掉的心情值）对应的阶段：门槛含等号，NaN 或负数为 1 阶段。调用方从不降低阶段。
     */
    public static int stageForFear(double fear, int population) {
        if (!Double.isFinite(fear) || fear < 0.0D) {
            return MIN_STAGE;
        }
        for (int stage = MAX_STAGE; stage > MIN_STAGE; stage--) {
            if (fear >= stageThreshold(stage, population)) {
                return stage;
            }
        }
        return MIN_STAGE;
    }

    /**
     * Progress toward the next stage in 0..1 (1 at the last stage), for the HUD bar.
     * 距下一阶段的进度 0..1（最后阶段为 1），供 HUD 进度条使用。
     */
    public static float stageProgress(int stage, double fear, int population) {
        if (stage >= MAX_STAGE) {
            return 1.0F;
        }
        int current = Math.max(MIN_STAGE, stage);
        double from = stageThreshold(current, population);
        double to = stageThreshold(current + 1, population);
        if (!Double.isFinite(fear) || to <= from) {
            return 0.0F;
        }
        return (float) Math.clamp((fear - from) / (to - from), 0.0D, 1.0D);
    }

    /** Erosion range in blocks at {@code stage} (clamped to 1..4). / 该阶段的侵蚀范围（格；阶段钳制到 1..4）。 */
    public static double erosionRange(int stage) {
        return EROSION_RANGE[Math.clamp(stage, MIN_STAGE, MAX_STAGE)];
    }

    /** Erosion base, mood per tick, at {@code stage} (clamped to 1..4). / 该阶段每刻的侵蚀基础心情值（阶段钳制到 1..4）。 */
    public static double erosionBaseMood(int stage) {
        return EROSION_BASE_MOOD[Math.clamp(stage, MIN_STAGE, MAX_STAGE)];
    }

    /**
     * {@code max(0, 1 - distance / range) ^ 1.5}, floored at 0.5 in the realm. 1 at distance 0, 0 at the range edge.
     * {@code max(0, 1 - 距离 / 范围) ^ 1.5}，里世界中不低于 0.5。距离 0 时为 1，范围边缘为 0。
     */
    public static double erosionProximity(double distance, double range, boolean inRealm) {
        double proximity = range > 0.0D && Double.isFinite(distance)
                ? Math.pow(Math.max(0.0D, 1.0D - Math.max(0.0D, distance) / range), EROSION_PROXIMITY_EXPONENT)
                : 0.0D;
        return inRealm ? Math.max(REALM_EROSION_PROXIMITY_FLOOR, proximity) : proximity;
    }

    /** 1.8 when the target has line of sight to the ghost, else 1. / 目标能看到鬼时为 1.8，否则为 1。 */
    public static double erosionGaze(boolean targetSeesGhost) {
        return targetSeesGhost ? EROSION_GAZE_MULTIPLIER : 1.0D;
    }

    /**
     * The SAN points one erosion tick asks {@link SackGhostMood#drain} for (the drain then applies its own x1.3, and
     * x1.25 in the realm): {@code base x 100 x 1.3 x proximity x gaze}; 0 outside the realm at or beyond the range.
     * 一刻侵蚀向 {@link SackGhostMood#drain} 请求的 SAN 点数（drain 自己再乘 1.3，里世界中再乘 1.25）：
     * {@code 基础值 x 100 x 1.3 x 接近度 x 注视}；里世界之外、距离达到或超过范围时为 0。
     */
    public static float erosionSanPoints(int stage, double distance, boolean targetSeesGhost, boolean inRealm) {
        double range = erosionRange(stage);
        if (!inRealm && !(distance < range)) {
            return 0.0F;
        }
        return (float) (erosionBaseMood(stage) * 100.0D * EROSION_MULTIPLIER
                * erosionProximity(distance, range, inRealm) * erosionGaze(targetSeesGhost));
    }

    /**
     * The mood a drain of {@code sanPoints} asks to remove: {@code points x 1.3 x (inRealm ? 1.25 : 1) / 100}.
     * 削减 {@code sanPoints} 时请求移除的心情值：{@code 点数 x 1.3 x（里世界中 1.25，否则 1）/ 100}。
     */
    public static float requestedMoodLoss(float sanPoints, boolean inRealm) {
        return (float) (boostedSanDrain(sanPoints, inRealm) / 100.0D);
    }

    /** {@code points x 1.3 x (inRealm ? 1.25 : 1)}, in SAN. / 以 SAN 计的加成后削减量。 */
    public static double boostedSanDrain(double sanPoints, boolean inRealm) {
        return sanPoints * SAN_DRAIN_MULTIPLIER * (inRealm ? REALM_SAN_DRAIN_MULTIPLIER : 1.0D);
    }

    /**
     * The mood left after a drain: never below 0 (lead's call 3: the ghost causes no breakdown, which Wathe-Spark
     * commits at -1). / 削减后剩余的心情值：绝不低于 0（负责人决定 3：布袋鬼不造成精神崩溃，Wathe-Spark 在 -1 时触发崩溃）。
     */
    public static float moodAfterDrain(float before, float sanPoints, boolean inRealm) {
        return Math.max(0.0F, before - requestedMoodLoss(sanPoints, inRealm));
    }

    /**
     * SAN really removed between two mood readings: only loss above 0 counts, a non-finite reading counts nothing.
     * 两次心情值读数之间实际削掉的 SAN：只计 0 以上的损失，读数非有限值时不计。
     */
    public static float actualSanLoss(float before, float after) {
        if (!Float.isFinite(before) || !Float.isFinite(after)) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.max(0.0F, before) - Math.max(0.0F, after)) * 100.0F;
    }

    /** Raw mood as the SAN number the HUD shows, 0..100 rounded up. / 原始心情值换算为 HUD 显示的 SAN 数（0..100，向上取整）。 */
    public static int sanOf(float mood) {
        return Float.isFinite(mood) ? Math.clamp((int) Math.ceil(mood * 100.0F - 1.0E-4F), 0, 100) : 0;
    }

    /** Whether a real mood allows the soul devour: {@code <= 0.15}. / 真实心情值是否允许魂噬：{@code <= 0.15}。 */
    public static boolean canDevour(float mood) {
        return Float.isFinite(mood) && mood <= DEVOUR_MOOD_THRESHOLD;
    }

    /** Whether a real mood is empty: a realm hit marks, the Parasite executes. / 真实心情值是否归零：里世界近战标记、寄生处决。 */
    public static boolean isEmptyMood(float mood) {
        return Float.isFinite(mood) && mood <= 0.0F;
    }

    /** {@code max(20, 50 - N)} seconds, N the starting player count. / {@code max(20, 50 - N)} 秒，N 为开局人数。 */
    public static int drawCooldownSeconds(int population) {
        return Math.max(DRAW_COOLDOWN_MIN_SECONDS, DRAW_COOLDOWN_BASE_SECONDS - Math.max(0, population));
    }

    public static int drawCooldownTicks(int population) {
        return drawCooldownSeconds(population) * 20;
    }

    /**
     * The arts a draw at {@code stage} picks from, uniformly: every art whose stage is reached, minus Shroud once a
     * Shroud was drawn this round. / {@code stage} 阶段抽取时均匀选取的诡物：已达到阶段的全部诡物，本局抽到过隐身后不再含隐身。
     */
    public static List<GhostArt> drawPool(int stage, boolean shroudDrawn) {
        return GhostArt.drawPool(stage, shroudDrawn);
    }

    /** Whether {@code owned} arts leave room for {@code incoming} more under the cap of 4. / 现有诡物数是否还容得下新诡物。 */
    public static boolean canReceiveArts(int owned, int incoming) {
        return owned >= 0 && incoming > 0 && incoming <= MAX_ART_ITEMS && owned <= MAX_ART_ITEMS - incoming;
    }

    /**
     * Whether a successful cast destroys the art: never Shroud, never while the holder's realm is open, otherwise
     * the 50 % roll. / 一次成功施放是否消耗诡物：隐身从不、持有者的里世界开启时从不，否则看 50% 的掷骰。
     */
    public static boolean consumesOnCast(GhostArt art, boolean realmOpen, boolean consumeRoll) {
        return art != GhostArt.SHROUD && !realmOpen && consumeRoll;
    }

    /** The vanilla item cooldown an art starts: 25 s after a cast, Shroud 30 s after it ends. / 诡物开始的物品冷却。 */
    public static int artCooldownTicks(GhostArt art) {
        return art == GhostArt.SHROUD ? SHROUD_COOLDOWN_TICKS : ART_COOLDOWN_TICKS;
    }

    /** Slowness amplifier of the Wail by continuous exposure: 0, then 1 from 2 s, 2 from 4 s. / 怨声按持续暴露时间的减速等级。 */
    public static int wailSlowAmplifier(int exposureTicks) {
        return Math.clamp(exposureTicks / 40, 0, 2);
    }

    /** 600 ticks at stage 3, 800 at stage 4; fixed at the opening. / 3 阶段 600 刻，4 阶段 800 刻；开启时确定。 */
    public static int realmDurationTicks(int stage) {
        return stage >= MAX_STAGE ? REALM_DURATION_STAGE_4_TICKS : REALM_DURATION_STAGE_3_TICKS;
    }

    /** Whether the stage lets the realm open. / 该阶段能否开启里世界。 */
    public static boolean realmUnlocked(int stage) {
        return stage >= REALM_STAGE;
    }

    /** Base SAN of a realm melee hit: 50, or 70 at stage 4. / 里世界近战的基础 SAN：50，4 阶段为 70。 */
    public static int realmMeleeSan(int stage) {
        return stage >= MAX_STAGE ? REALM_MELEE_SAN_STAGE_4 : REALM_MELEE_SAN_STAGE_3;
    }

    /** {@code max(1, san x 2 / 10)}: 50 SAN is 10, 70 SAN is 14. / {@code max(1, san x 2 / 10)}：50 为 10，70 为 14。 */
    public static int toVirtualDamage(int sanDamage) {
        return Math.max(1, sanDamage * 2 / 10);
    }

    /** A realm melee hit on the virtual-health pool: 10, or 14 at stage 4. / 里世界近战对虚拟血量的伤害：10，4 阶段为 14。 */
    public static int realmMeleeVirtualDamage(int stage) {
        return toVirtualDamage(realmMeleeSan(stage));
    }

    /** Whether realm time {@code elapsedTicks} is past the opening lock. / 里世界已过时间是否超过开启锁定。 */
    public static boolean realmMeleeUnlocked(int elapsedTicks) {
        return elapsedTicks >= REALM_OPENING_LOCK_TICKS;
    }

    /** Whether a squared distance is inside the 15-block pressure aura (inclusive). / 距离平方是否在 15 格压迫范围内（含边界）。 */
    public static boolean inRealmPressureRange(double distanceSquared) {
        return Double.isFinite(distanceSquared) && distanceSquared >= 0.0D
                && distanceSquared <= REALM_PRESSURE_RANGE * REALM_PRESSURE_RANGE;
    }

    /**
     * One enemy's gun threat: 0 when not eligible or beyond 15 blocks (inclusive), else 2 holding a gun, 1 carrying
     * one. The ghost's threat is the maximum over its enemies.
     * 一名敌人的枪械威胁：不符合条件或超出 15 格（含边界）为 0，否则手持枪为 2、携带枪为 1。布袋鬼的威胁取所有敌人中的最大值。
     */
    public static int gunThreat(boolean eligible, double distanceSquared, boolean carried, boolean held) {
        if (!eligible || !Double.isFinite(distanceSquared) || distanceSquared < 0.0D
                || distanceSquared > THREAT_RANGE * THREAT_RANGE) {
            return THREAT_NONE;
        }
        return held ? THREAT_HELD : carried ? THREAT_CARRIED : THREAT_NONE;
    }
}
