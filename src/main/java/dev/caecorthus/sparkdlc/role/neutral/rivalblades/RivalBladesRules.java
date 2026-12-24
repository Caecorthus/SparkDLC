/*
 * Derived from StarRailExpress RivalBladesRules, RivalBladeCombat, RivalBladeClashManager and RivalBladesRole at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Rival Blades rules (对立双刃, owner 2026-12-08), a crossover neutral adapted from StarRailExpress's {@code rival_blades}:
 * two players dealt together, sworn rivals who duel on the train with a longblade until one falls; the winner then picks
 * the side it wins with. Every id, colour and number of the role and of its duel lives here, as named constants, with the
 * pure decisions built on them, so they can be tested without a round. Safe on both sides.
 *
 * <p>Numbers are StarRailExpress's (spec §2–§4) unless a constant says otherwise. HP numbers are StarRailExpress's
 * virtual damage; the combat code lands them on SparkDLC's body-part pool (lead's call: one virtual point = one vanilla
 * point = {@code BodyHit.on(part, amount)} on the struck part). Ticks are server ticks (20 per second).</p>
 *
 * 对立双刃规则（所有者 2026-12-08），改编自 StarRailExpress {@code rival_blades} 的联动中立职业：两名玩家一同发放，互为宿敌，
 * 在列车上以长刀决斗直到一方倒下；胜者随后选择与哪一方一同获胜。职业及其决斗的全部 id、颜色与数值都以具名常量放在这里，并附上
 * 基于它们的纯判定，因此无需对局即可测试。两端可用。
 *
 * <p>除非常量另有说明，数值均取自 StarRailExpress（规格 §2–§4）。血量数值是 StarRailExpress 的虚拟伤害；战斗代码把它们落在
 * SparkDLC 的部位血量池上（负责人决定：一点虚拟伤害 = 一点原版伤害 = 对被击中部位的 {@code BodyHit.on(part, amount)}）。
 * 刻为服务端刻（每秒 20 刻）。</p>
 */
public final class RivalBladesRules {
    // ---- Ids (published forever) / 标识符（一经发布永不更改） ----
    public static final Identifier ROLE_ID = SparkDLC.id("rival_blades");
    /** The longblade item ({@code item.rivallongblade}). / 长刀物品。 */
    public static final Identifier LONGBLADE_ID = SparkDLC.id("rival_longblade");
    /**
     * Replay role-change cause: a plain Civilian seat turned into the second Rival Blades because the first had no
     * partner. / 回放身份变更原因：因第一名对立双刃没有搭档，一个普通平民座位被转为第二名对立双刃。
     */
    public static final Identifier PARTNER_SEAT_CAUSE = SparkDLC.id("rival_blades_partner");
    /** The 「角争」 skill id (cooldown store, policy actions). / 「角争」技能 id。 */
    public static final Identifier JIAO_ZHENG_SKILL_ID = SparkDLC.id("rival_blades_jiao_zheng");
    /** The dodge skill id. / 闪避技能 id。 */
    public static final Identifier DODGE_SKILL_ID = SparkDLC.id("rival_blades_dodge");
    /** The 破阵重击 heavy-strike skill id. / 破阵重击技能 id。 */
    public static final Identifier HEAVY_SKILL_ID = SparkDLC.id("rival_blades_heavy");

    // ---- Colours / 颜色 ----
    /**
     * StarRailExpress's own crimson (230, 57, 70) = #E63946. A crossover role keeps its StarRailExpress identity colour
     * (owner 2026-12-08), even though it is ΔE00 7.9 from Wathe's Killer; it was #DC624E before that ruling.
     * StarRailExpress 原版绯红 (230, 57, 70) = #E63946。联动职业保留其残月身份色（所有者 2026-12-08），即使与 Wathe 杀手只相差
     * ΔE00 7.9；该决定之前曾是 #DC624E。
     */
    public static final int COLOR = 0xE63946;
    /** Side 0, 红刃 Crimson (outline, cloak trim). / 0 号方红刃（轮廓、披风饰边）。 */
    public static final int CRIMSON = 0xFF3344;
    /** Side 1, 蓝刃 Azure. / 1 号方蓝刃。 */
    public static final int AZURE = 0x3399FF;
    /** After the duel (any non-DUELING phase). / 决斗结束后（任何非决斗阶段）。 */
    public static final int GOLD = 0xFFD166;

    // ---- Dealing / 发放 ----
    /** Appears only with at least this many players (StarRailExpress). / 至少这么多玩家时才会出现（StarRailExpress）。 */
    public static final int MIN_PLAYERS = 12;
    /** Wathe deals the role as a group of two in one neutral slot. / Wathe 以一个中立名额发放两人一组。 */
    public static final int SPAWN_GROUP_SIZE = 2;
    public static final int SIDE_CRIMSON = 0;
    public static final int SIDE_AZURE = 1;
    /** Unpaired / not a duellist. / 未配对或不是决斗者。 */
    public static final int NO_SIDE = -1;

    // ---- Shields / 护盾 ----
    /** The duel winner keeps one shield (owner text). / 决斗胜者保留一层护盾（所有者原文）。 */
    public static final int WINNER_SHIELDS = 1;
    /** Every pick but killer adds one shield. / 除杀手外，选定阵营后额外获得一层护盾。 */
    public static final int CHOICE_BONUS_SHIELDS = 1;
    /** Shields a fall off the train costs (free at 0). / 坠出列车扣除的护盾层数（0 层时免费）。 */
    public static final int FALL_SHIELD_COST = 1;
    /**
     * Owner decision 2026-12-08: during the duel every part's maximum is base × 5 (first ×10, then ×1.5, then ×5 the
     * same day), rounded half up. The scaling itself
     * is the health feature's seam; this is the role's number.
     * 所有者决定 2026-12-08：决斗期间每个部位的上限为基础值 × 5（当天先定 ×10，又改 ×1.5，最后定为 ×5），
     * 四舍五入。缩放本身是血量功能的接口；这里是职业的数值。
     */
    public static final int DUEL_POOL_SCALE_PERCENT = 500;

    // ---- Duel clock and tiers (spec §2.10) / 决斗时钟与阶位 ----
    /** Duel time at which tiers I..V unlock. / 阶位 I..V 解锁时的决斗时间。 */
    public static final int[] TIER_UNLOCK_TICKS = {800, 1600, 2400, 3200, 4200};
    public static final int MAX_TIER = 5;
    public static final int DODGE_MIN_TIER = 1;
    public static final int ATTACK_SPEED_MIN_TIER = 2;
    public static final int IRON_HEART_MIN_TIER = 3;
    public static final int HEAVY_MIN_TIER = 4;
    public static final int PEAK_TIER = 5;
    /** Attack-speed bonus (ADD_MULTIPLIED_BASE) at tiers 2–4 and at tier 5. / 阶位 2–4 与阶位 5 的攻速加成。 */
    public static final double ATTACK_SPEED_BONUS = 0.35;
    public static final double PEAK_ATTACK_SPEED_BONUS = 0.50;
    /** Longblade base attack speed modifier: 4.0 − 2.2 = 1.8 swings a second. / 长刀攻速修正：每秒 1.8 次。 */
    public static final double LONGBLADE_ATTACK_SPEED = -2.2;

    // ---- Combo (spec §2.3) / 连招 ----
    public static final int COMBO_STEPS = 4;
    /** 横斩, 逆撩, 突进刺, 终结劈. / 四段连招各段伤害。 */
    public static final int[] COMBO_DAMAGE = {6, 7, 8, 10};
    /** Extra damage on every step, the lunge at tier 5. / 阶位 5 每段与突进的额外伤害。 */
    public static final int PEAK_DAMAGE_BONUS = 2;
    public static final double[] COMBO_KNOCKBACK = {0.45, 0.50, 0.65, 1.05};
    public static final float[] COMBO_SHAKE = {0.20F, 0.25F, 0.45F, 0.65F};
    /** A landed step keeps the combo open this long. / 命中一段后连招保持的时间。 */
    public static final int COMBO_WINDOW_TICKS = 60;
    /** Minimum attack strength for an awakened strike. / 觉醒长刀出招所需的最低攻击蓄力。 */
    public static final float STRIKE_MIN_CHARGE = 0.85F;
    /** Minimum gap between two air swings. / 两次空挥的最小间隔。 */
    public static final int AIR_SWING_MIN_GAP_TICKS = 2;

    // ---- Lunge thrust, step 2 (spec §2.4) / 突进刺 ----
    public static final int LUNGE_DAMAGE = 8;
    public static final double LUNGE_KNOCKBACK = 0.65;
    public static final double LUNGE_SPEED = 0.95;
    public static final double LUNGE_MIN_VERTICAL = 0.08;
    public static final int LUNGE_NO_COLLIDE_TICKS = 10;
    public static final int LUNGE_ACTIVE_TICKS = 8;
    /** A real hit at step 2 resolves at once within this range. / 第 2 段真实命中且在此距离内立即结算。 */
    public static final double LUNGE_IMMEDIATE_RANGE = 3.8;
    public static final double LUNGE_HIT_INFLATE = 0.85;
    public static final double LUNGE_WALL_CHECK = 0.55;

    // ---- Parry (spec §2.5) / 格挡 ----
    public static final int PARRY_WINDOW_TICKS = 16;
    public static final int PARRY_PERFECT_TICKS = 8;
    public static final int PARRY_INPUT_BUFFER_TICKS = 6;
    public static final int PARRY_REPRESS_GRACE_TICKS = 6;
    public static final int PARRY_COOLDOWN_TICKS = 24;
    public static final int IRON_HEART_PARRY_COOLDOWN_TICKS = 14;
    /** Right-click use duration of the awakened blade. / 觉醒长刀的右键使用时长。 */
    public static final int PARRY_USE_TICKS = 14;

    // ---- Clash 拼刀角力 (spec §2.6) / 拼刀角力 ----
    public static final int CLASH_DURATION_TICKS = 50;
    public static final int CLASH_GAUGE_MAX = 100;
    public static final int CLASH_INITIAL_GAUGE_CLAMP = 85;
    /** Gauge start when the defender parried perfectly / normally (in the defender's favour). / 完美 / 普通格挡时的初值。 */
    public static final int CLASH_FAVOR_PERFECT_PARRY = -15;
    public static final int CLASH_FAVOR_PARRY = -8;
    /** Gauge start when a heavy strike meets an open parry (in the striker's favour). / 重击撞上格挡时的初值。 */
    public static final int CLASH_FAVOR_HEAVY = 12;
    /** The defender swung within this many ticks: a mutual clash. / 防守方在此刻数内挥过刀：互拼。 */
    public static final int CLASH_MUTUAL_SWING_TICKS = 6;
    public static final double CLASH_AIR_SWING_RANGE = 4.2;
    public static final double CLASH_AIR_SWING_MIN_DOT = 0.35;
    /** Gauge per correct press: 11 + min(streak, 4). / 每次正确按键：11 + min(连击, 4)。 */
    public static final int CLASH_CORRECT_STEP = 11;
    public static final int CLASH_STREAK_CAP = 4;
    public static final int CLASH_WRONG_STEP = 4;
    /** |gauge| below this at the end is a tie. / 结束时 |gauge| 低于此值为平局。 */
    public static final int CLASH_TIE_THRESHOLD = 8;
    public static final int CLASH_INPUT_RATE_TICKS = 2;
    public static final double CLASH_SEPARATION = 1.7;
    public static final double CLASH_PULL_FACTOR = 0.25;
    public static final double CLASH_PULL_MAX_DISTANCE = 8.0;
    public static final double CLASH_LOSER_PUSH = 1.35;
    public static final double CLASH_WINNER_PUSH = 0.35;
    public static final double CLASH_TIE_PUSH = 0.9;
    public static final double CLASH_PUSH_VERTICAL = 0.34;
    public static final int CLASH_COOLDOWN_TICKS = 160;
    public static final int CLASH_WIN_DAMAGE = 14;
    public static final int CLASH_LOSS_STAGGER_TICKS = 24;
    /** Clash input codes (wire). / 拼刀输入码（线路）。 */
    public static final int CLASH_INPUT_A = 0;
    public static final int CLASH_INPUT_B = 1;

    // ---- Dodge (spec §2.8) / 闪避 ----
    public static final double DODGE_SPEED = 1.15;
    public static final double DODGE_MIN_VERTICAL = 0.14;
    public static final int DODGE_NO_COLLIDE_TICKS = 8;
    public static final int DODGE_IFRAME_TICKS = 7;
    public static final int PEAK_DODGE_IFRAME_TICKS = 9;
    public static final int DODGE_COOLDOWN_TICKS = 80;
    public static final int PEAK_DODGE_COOLDOWN_TICKS = 50;

    // ---- Heavy strike 破阵重击 (spec §2.9) / 破阵重击 ----
    public static final int HEAVY_DAMAGE = 16;
    public static final int PEAK_HEAVY_DAMAGE = 20;
    public static final double HEAVY_KNOCKBACK = 1.2;
    public static final int HEAVY_STAGGER_TICKS = 14;
    public static final int HEAVY_COOLDOWN_TICKS = 6 * 20;
    public static final double HEAVY_RANGE = 5.0;
    public static final double HEAVY_MIN_DOT = 0.15;

    // ---- Guns / 枪械 ----
    /** A rival's gun hit (virtual damage). / 宿敌的枪击（虚拟伤害）。 */
    public static final int GUN_DAMAGE = 10;
    /** Owner text: switching a gun to the main hand adds a 0.3 s cooldown. / 所有者原文：把枪切到主手进入 0.3 秒冷却。 */
    public static final int GUN_SWAP_COOLDOWN_TICKS = 6;

    // ---- Combat state, clocks, out-of-combat drain (spec §4.4, lead's call) / 战斗状态、时钟、脱战惩罚 ----
    /**
     * StarRailExpress's "in combat" window after the last exchange; drives the tactical-item clock (spec §3.1).
     * StarRailExpress 最后一次交锋后的“交战中”窗口；驱动战术道具计时（规格 §3.1）。
     */
    public static final int COMBAT_ENGAGE_WINDOW_TICKS = 300;
    /** No drain in the first 2 min of duel time (owner text). / 决斗前 2 分钟不会因脱战受罚（所有者原文）。 */
    public static final int DRAIN_GRACE_TICKS = 2400;
    /**
     * Lead's call from the owner text: the drain starts once 30 s have passed without combat between the pair.
     * 负责人依据所有者原文的决定：双方连续 30 秒没有交战后开始脱战惩罚。
     */
    public static final int DRAIN_AFTER_TICKS = 600;
    /** Then every 10 s. / 之后每 10 秒一次。 */
    public static final int DRAIN_INTERVAL_TICKS = 200;
    /** Each drain costs two shields; with fewer it kills. / 每次扣两层护盾；不足两层则死亡。 */
    public static final int DRAIN_SHIELDS = 2;
    /** Each drain also lands 40 points (owner text). / 每次同时造成 40 点伤害（所有者原文）。 */
    public static final int DRAIN_DAMAGE = 40;
    /** Action-bar warning this long before the first drain. / 第一次惩罚前多久在动作栏警告。 */
    public static final int DRAIN_WARNING_TICKS = 200;

    // ---- Tactical items (spec §3.1) / 战术道具 ----
    /** Combat time at which stages 0→1 .. 3→4 grant. / 阶段 0→1 至 3→4 发放时的交战时间。 */
    public static final int[] ITEM_GRANT_TICKS = {400, 900, 1500, 2100};
    /** After stage 4: one missing item every 45 s of further combat. / 第 4 阶段之后：每再交战 45 秒补一件缺少的道具。 */
    public static final int ITEM_REPLENISH_TICKS = 900;
    /** StarRailExpress's GrenadeItem reads grenadeCooldown in ticks. / 残月的手雷直接按刻读取 grenadeCooldown。 */
    public static final int GRENADE_COOLDOWN_TICKS = 15 * 20;

    // ---- After the duel (spec §8) / 决斗之后 ----
    public static final int JIAO_ZHENG_COOLDOWN_TICKS = 45 * 20;
    public static final int JIAO_ZHENG_GLOW_TICKS = 100;
    /** Balance set on the killer choice. / 选择杀手阵营时设置的余额。 */
    public static final int KILLER_CHOICE_COINS = 150;
    public static final int CHOICE_ESCAPE_TICKS = 10 * 20;
    public static final int CHOICE_SPEED_AMPLIFIER = 2; // Speed III / 速度 III
    /** Blank longblade melee hit (virtual damage). / 白板长刀近战命中（虚拟伤害）。 */
    public static final int BLANK_DAMAGE = 7;
    public static final float BLANK_MIN_CHARGE = 0.9F;
    /** Item cooldown after a kill with the blank longblade. / 白板长刀击杀后的物品冷却。 */
    public static final int BLANK_KILL_COOLDOWN_TICKS = 600;
    /** A lone Rival Blades with no partner wins after this (StarRailExpress solo grace). / 无搭档时的胜出宽限。 */
    public static final int SOLO_GRACE_TICKS = 100;

    // ---- Presentation numbers the server sets / 服务端设置的表现数值 ----
    /** Glowing duration, refreshed every {@link #GLOW_REFRESH_TICKS} while DUELING. / 决斗中发光的时长与刷新间隔。 */
    public static final int GLOW_TICKS = 40;
    public static final int GLOW_REFRESH_TICKS = 20;
    /** Opening camera length. / 开场镜头时长。 */
    public static final int INTRO_TICKS = 96;

    private RivalBladesRules() {
    }

    public static boolean isRivalBlades(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * Starting shields: the round's starting player count, no cap (owner decision 5; StarRailExpress used a curve
     * clamped to 10). / 开局护盾：本局开局人数，无上限（所有者决定 5；StarRailExpress 用一条曲线并限制为 10）。
     */
    public static int startingShields(int startingPlayers) {
        return Math.max(0, startingPlayers);
    }

    /** Side of the i-th duellist in pairing order. / 配对顺序中第 i 名决斗者的阵营方。 */
    public static int sideOf(int pairingIndex) {
        return pairingIndex % 2 == 0 ? SIDE_CRIMSON : SIDE_AZURE;
    }

    /** Side colour: crimson / azure while DUELING, gold after. / 阵营方颜色：决斗中红 / 蓝，之后为金。 */
    public static int sideColor(int side, boolean dueling) {
        if (!dueling) {
            return GOLD;
        }
        return side == SIDE_AZURE ? AZURE : CRIMSON;
    }

    /** Combat tier reached after {@code duelElapsedTicks} of unpaused duel time. / 决斗时间对应的战斗阶位。 */
    public static int tierAt(int duelElapsedTicks) {
        int tier = 0;
        for (int unlock : TIER_UNLOCK_TICKS) {
            if (duelElapsedTicks >= unlock) {
                tier++;
            }
        }
        return tier;
    }

    /** Stagger after the tier's 铁心 / 剑意巅峰 scaling (min 1). / 经阶位缩放后的僵直（至少 1）。 */
    public static int scaledStaggerTicks(int base, int tier) {
        if (tier >= PEAK_TIER) {
            return Math.max(1, (int) Math.round(base * 0.35));
        }
        if (tier >= IRON_HEART_MIN_TIER) {
            return Math.max(1, (int) Math.round(base * 0.5));
        }
        return base;
    }

    public static int parryCooldownTicks(int tier) {
        return tier >= IRON_HEART_MIN_TIER ? IRON_HEART_PARRY_COOLDOWN_TICKS : PARRY_COOLDOWN_TICKS;
    }

    public static int dodgeIFrameTicks(int tier) {
        return tier >= PEAK_TIER ? PEAK_DODGE_IFRAME_TICKS : DODGE_IFRAME_TICKS;
    }

    public static int dodgeCooldownTicks(int tier) {
        return tier >= PEAK_TIER ? PEAK_DODGE_COOLDOWN_TICKS : DODGE_COOLDOWN_TICKS;
    }

    /** Attack-speed bonus of the tier, 0 below tier 2. / 阶位的攻速加成，阶位 2 以下为 0。 */
    public static double attackSpeedBonus(int tier) {
        if (tier >= PEAK_TIER) {
            return PEAK_ATTACK_SPEED_BONUS;
        }
        return tier >= ATTACK_SPEED_MIN_TIER ? ATTACK_SPEED_BONUS : 0.0;
    }

    /** Damage of combo step {@code step} (0..3) at the tier. / 连招第 step 段（0..3）在该阶位的伤害。 */
    public static int comboDamage(int step, int tier) {
        int base = COMBO_DAMAGE[Math.floorMod(step, COMBO_STEPS)];
        return tier >= PEAK_TIER ? base + PEAK_DAMAGE_BONUS : base;
    }

    public static int lungeDamage(int tier) {
        return tier >= PEAK_TIER ? LUNGE_DAMAGE + PEAK_DAMAGE_BONUS : LUNGE_DAMAGE;
    }

    public static int heavyDamage(int tier) {
        return tier >= PEAK_TIER ? PEAK_HEAVY_DAMAGE : HEAVY_DAMAGE;
    }

    /** Clash gauge step of a correct press with the streak before it. / 正确按键时的角力值变化。 */
    public static int clashCorrectStep(int streak) {
        return CLASH_CORRECT_STEP + Math.min(Math.max(0, streak), CLASH_STREAK_CAP);
    }

    /**
     * Combat time at which the next tactical item is due for {@code stage}, or -1 past the scripted stages (then the
     * replenish clock runs). / 该阶段下一件战术道具到期的交战时间；超出脚本阶段时为 -1（之后由补给计时接管）。
     */
    public static int nextItemGrantTicks(int stage) {
        return stage >= 0 && stage < ITEM_GRANT_TICKS.length ? ITEM_GRANT_TICKS[stage] : -1;
    }

    /**
     * Whether a drain lands on this tick: past the 2 min grace and exactly at 30 s, 40 s, 50 s … without combat.
     * 本刻是否扣罚：已过 2 分钟宽限，且恰在连续脱战 30 秒、40 秒、50 秒……时。
     */
    public static boolean drainsNow(int duelElapsedTicks, int outOfCombatTicks) {
        return duelElapsedTicks >= DRAIN_GRACE_TICKS && outOfCombatTicks >= DRAIN_AFTER_TICKS
                && (outOfCombatTicks - DRAIN_AFTER_TICKS) % DRAIN_INTERVAL_TICKS == 0;
    }

    /** Whether the out-of-combat warning shows on this tick. / 本刻是否发出脱战警告。 */
    public static boolean drainWarningNow(int duelElapsedTicks, int outOfCombatTicks) {
        return duelElapsedTicks >= DRAIN_GRACE_TICKS && outOfCombatTicks == DRAIN_AFTER_TICKS - DRAIN_WARNING_TICKS;
    }
}
