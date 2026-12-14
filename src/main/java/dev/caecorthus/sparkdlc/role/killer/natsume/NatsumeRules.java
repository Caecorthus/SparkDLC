package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

/**
 * 夏目安安 Natsume Anan — killer hypnotist (PR #194, reworked in PR #21 and again on 2026-12-04). Every number and
 * every pure gate lives here.
 * <p>Her special tasks ({@link NatsumeTasks}) earn hypnosis charges (every two completions, at most
 * {@link #MAX_CHARGES}). Skill 1 (ability key) needs a charge and a ready cooldown and spends one charge: it hypnotises
 * the player under her crosshair (client raycast up to {@link #AIM_RANGE}) or the one picked in her inventory target
 * list, herself included; the server applies no range or sight limit. A hypnotised player is blinded, loses
 * {@link #SANITY_PER_SECOND} real sanity per second (a breakdown is credited to her) and cannot use items, attacks or
 * role skills, whatever their faction. Non-police civilians stay hypnotised 12 s, everyone else 8 s
 * ({@link #durationTicks}). Cooldown: 60 s at role assignment, 90 s after each cast. Skill 2 (Book Fangs, second skill
 * key, {@link #FANGS_MANA_COST} mana) bites along a line in front of her; its victims get a 15 s hypnosis with only
 * 3 s of blindness and, when that window runs out, her purple tasks. A skill-1 cast on a player with real sanity and
 * an unfinished task also marks that player ({@link NatsumeTaskMarks}): pink in her instinct view, and
 * {@link #TASK_MARK_REWARD} coins for her unless the player finishes a task within {@link #TASK_MARK_TICKS}.
 * 夏目安安——杀手阵营的催眠师（PR #194，PR #21 与 2026-12-04 两次重做）。所有数值与纯规则门槛都在这里。
 * <p>她的特殊任务（{@link NatsumeTasks}）获得催眠次数（每完成两项一次，至多 {@link #MAX_CHARGES} 次）。技能一（技能键）需要
 * 一次催眠次数且冷却就绪，施放消耗一次：催眠准星所指的玩家（客户端射线，至多 {@link #AIM_RANGE} 格）或在背包目标名单中选中的
 * 玩家（包括她自己）；服务端不设距离或视线限制。被催眠者失明、每秒失去 {@link #SANITY_PER_SECOND} 真实理智（崩溃死亡记在她
 * 名下），且无论阵营都无法使用道具、攻击与职业技能。非警察平民被催眠 12 秒，其余所有人 8 秒（{@link #durationTicks}）。冷却：
 * 分配职业时 60 秒，每次施放后 90 秒。技能二（书页尖牙，第二技能键，{@link #FANGS_MANA_COST} 点魔力）沿她面前的直线撕咬；
 * 被咬者被催眠 15 秒但只失明 3 秒，该窗口自然结束时获得她的紫色任务。技能一施放在拥有真实理智且有未完成任务的玩家身上时，
 * 还会标记该玩家（{@link NatsumeTaskMarks}）：在她的本能视野中显示粉色；若该玩家未在 {@link #TASK_MARK_TICKS} 内完成任务，
 * 她获得 {@link #TASK_MARK_REWARD} 金币。
 */
public final class NatsumeRules {

    public static final Identifier ROLE_ID = SparkDLC.id("natsume_anan");

    /**
     * Stable id of the hypnosis skill: the id of its role-skill cooldown store and the
     * {@code canAffectPlayer} action id (Wraith, Vendetta and Rift occupant policies answer it).
     * 催眠技能的稳定 id：职业技能冷却存储的 id，同时也是 {@code canAffectPlayer} 的行为 id
     * （冤魂、复仇者与裂隙门内玩家策略据此作答）。
     */
    public static final Identifier HYPNOSIS_SKILL_ID = SparkDLC.id("natsume_hypnosis");

    /**
     * Stable id of Book Fangs: its forced-cooldown store id, its {@code canAffectPlayer} action id and the death reason
     * of a health-mode kill by the fangs.
     * 书页尖牙的稳定 id：其强制冷却存储 id、{@code canAffectPlayer} 行为 id，以及血量模式下尖牙击杀的死亡原因。
     */
    public static final Identifier FANGS_SKILL_ID = SparkDLC.id("natsume_book_fangs");

    /** Wathe's 亡命徒 (Loose End); always the short hypnosis. / Wathe 的亡命徒；始终为短催眠。 */
    static final Identifier LOOSE_END_ROLE_ID = Identifier.of("wathe", "loose_end");

    /** Identity colour C5B4FF. 身份色 C5B4FF。 */
    public static final int COLOR = 0xC5B4FF;

    /** Hypnosis charges she can hold. / 她最多持有的催眠次数。 */
    public static final int MAX_CHARGES = 2;

    /** Skill 1 cooldowns: 60 s at role assignment, 90 s after each cast. 技能一冷却：分配职业时 60 秒，每次施放后 90 秒。 */
    public static final int INITIAL_COOLDOWN_TICKS = 60 * TickTime.TICKS_PER_SECOND;
    public static final int COOLDOWN_TICKS = 90 * TickTime.TICKS_PER_SECOND;

    /** Hypnosis on a non-police civilian: 12 s. 非警察平民的催眠时长：12 秒。 */
    public static final int HYPNOSIS_TICKS = 12 * TickTime.TICKS_PER_SECOND;
    /** Hypnosis on everyone else (police, killers, Loose End, neutrals, witches, Jiahao): 8 s. 其余所有人：8 秒。 */
    public static final int SHORT_HYPNOSIS_TICKS = 8 * TickTime.TICKS_PER_SECOND;

    /**
     * Client crosshair raycast reach of the ability key, in blocks (stops at blocks). The server checks no range.
     * 技能键在客户端的准星射线距离（格，遇方块即止）。服务端不检查距离。
     */
    public static final double AIM_RANGE = 64.0D;

    /** Real sanity drained per whole second of hypnosis (4% of the bar). 催眠期间每整秒扣除的真实理智（4%）。 */
    public static final float SANITY_PER_SECOND = 0.04F;
    /** Ticks between the victim-only warden roars, counted down from the window's end. 只有受害者能听到的监守者咆哮的间隔刻数，自窗口结束点倒数。 */
    static final int ROAR_INTERVAL_TICKS = 2 * TickTime.TICKS_PER_SECOND;
    /** Wathe's sanity floor; a REAL-mood player at or below it breaks down. Wathe 的理智下限；真实理智到达即崩溃。 */
    static final float MOOD_FLOOR = -1.0F;

    /** Book Fangs cooldowns: 90 s at role assignment, 30 s after each cast. 书页尖牙冷却：分配职业时 90 秒，每次施放后 30 秒。 */
    public static final int FANGS_INITIAL_COOLDOWN_TICKS = 90 * TickTime.TICKS_PER_SECOND;
    public static final int FANGS_COOLDOWN_TICKS = 30 * TickTime.TICKS_PER_SECOND;
    /** Mana spent per Book Fangs cast. 每次书页尖牙消耗的魔力。 */
    public static final int FANGS_MANA_COST = 60;
    /** Line length in blocks (one row per block). 直线长度（格，每格一排）。 */
    public static final int FANGS_LENGTH = 15;
    /** Half the line's width in blocks (3 blocks wide). 直线宽度的一半（格，总宽 3 格）。 */
    public static final double FANGS_HALF_WIDTH = 1.5D;
    /** Health-mode damage to each leg and foot. 血量模式下对每条腿与每只脚的伤害。 */
    public static final int FANGS_PART_DAMAGE = 20;
    /** Book Fangs hypnosis window: 15 s. 书页尖牙的催眠窗口：15 秒。 */
    public static final int FANGS_HYPNOSIS_TICKS = 15 * TickTime.TICKS_PER_SECOND;
    /** Slowness III for 8 s. 缓慢 III，8 秒。 */
    public static final int FANGS_SLOWNESS_TICKS = 8 * TickTime.TICKS_PER_SECOND;
    public static final int FANGS_SLOWNESS_AMPLIFIER = 2;
    /** Blindness of a Book Fangs hit: 3 s (the window does not refresh it). 书页尖牙命中的失明：3 秒（窗口不会刷新它）。 */
    public static final int FANGS_BLINDNESS_TICKS = 3 * TickTime.TICKS_PER_SECOND;

    /** Sanity drain of a pending purple task, as a multiple of Wathe's per-task drain. 每项未完成紫色任务的理智消耗倍率。 */
    public static final float PURPLE_DRAIN_MULTIPLIER = 1.25F;
    /** Sanity reward of a completed purple task (half of Wathe's 0.5). 完成一项紫色任务的理智奖励（Wathe 0.5 的一半）。 */
    public static final float PURPLE_SANITY_REWARD = 0.25F;

    /**
     * Task mark of a skill-1 cast (owner 2026-12-14): how long the marked player has to finish a task, 45 s from the
     * cast (a new cast on the same player starts it again). / 技能一施放的任务标记（所有者 2026-12-14）：被标记者完成一项任务
     * 的时限，自施放起 45 秒（对同一玩家再次施放会重新计时）。
     */
    public static final int TASK_MARK_TICKS = 45 * TickTime.TICKS_PER_SECOND;
    /** Coins she gets when a marked player finishes no task in time. / 被标记者未按时完成任务时她获得的金币。 */
    public static final int TASK_MARK_REWARD = 50;
    /** Pink of a marked player in her instinct view. / 她本能视野中被标记者的粉色。 */
    public static final int TASK_MARK_COLOR = 0xFF6EC7;

    private NatsumeRules() {
    }

    /**
     * Whether a skill-1 cast marks its target: never herself; only a player with real sanity (so real Wathe tasks,
     * not a killer's fake ones) who holds at least one unfinished task at the cast.
     * 技能一的施放是否标记目标：绝不标记她自己；只标记拥有真实理智（因而是真正的 Wathe 任务，而非杀手的假任务）、且施放时
     * 至少持有一项未完成任务的玩家。
     */
    public static boolean marksTaskTarget(boolean self, boolean realMood, boolean holdsTask) {
        return !self && realMood && holdsTask;
    }

    public static boolean isNatsume(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * Her next-task interval from Wathe's: halved, so Wathe's random 30–60 s + 10 s per held task (her active special
     * tasks counted) becomes 15–30 s + 5 s per held task (owner 2026-12-04). Wathe's floor of 2 ticks still applies.
     * 由 Wathe 的间隔得到她的下一个任务间隔：减半，使 Wathe 的随机 30–60 秒 + 每个持有任务 10 秒（计入她进行中的特殊任务）变为
     * 15–30 秒 + 每个持有任务 5 秒（所有者 2026-12-04）。Wathe 的 2 刻下限仍然生效。
     */
    public static int taskInterval(int watheInterval) {
        return watheInterval / 2;
    }

    /** How a target is classified for the hypnosis length. / 按催眠时长对目标的分类。 */
    public enum TargetClass {
        /** A non-police civilian. / 非警察平民。 */
        CIVILIAN,
        /** A {@code PoliceRoles} police role whose base faction is civilian. / 基础阵营为平民的 {@code PoliceRoles} 警职。 */
        POLICE,
        /** Effective faction killer. / 有效阵营为杀手。 */
        KILLER,
        /** Wathe's {@code wathe:loose_end}. / Wathe 的亡命徒。 */
        LOOSE_END,
        /** Any other effective faction: neutral, witch, Jiahao or a custom faction. / 其他有效阵营：中立、魔女、嘉豪或自定义阵营。 */
        OTHER_FACTION
    }

    /**
     * Pure classification, in this order: Loose End by id; police (PoliceRoles membership on a role whose base faction
     * is civilian, the police traits' rule, so the Jiahao Insider and Corrupt Cop never count); then the effective
     * faction: civilian, killer, anything else.
     * 纯分类，依次为：按 id 判定亡命徒；警察（在 PoliceRoles 中登记且基础阵营为平民的职业，与警察词条的规则相同，
     * 因此嘉豪阵营的内应与黑警不算）；然后看有效阵营：平民、杀手、其他。
     */
    public static TargetClass classify(@Nullable Identifier roleId, boolean police,
                                       @Nullable Identifier effectiveFaction) {
        if (LOOSE_END_ROLE_ID.equals(roleId)) {
            return TargetClass.LOOSE_END;
        }
        if (police) {
            return TargetClass.POLICE;
        }
        if (FactionIds.CIVILIAN.equals(effectiveFaction)) {
            return TargetClass.CIVILIAN;
        }
        if (FactionIds.KILLER.equals(effectiveFaction)) {
            return TargetClass.KILLER;
        }
        return TargetClass.OTHER_FACTION;
    }

    /**
     * The single duration switch. Owner: non-police civilians 12 s; police, killers and Loose End 8 s. Neutrals,
     * witches and Jiahao take 8 s as the coordinator default; change that here only.
     * 唯一的时长开关。所有者：非警察平民 12 秒；警察、杀手与亡命徒 8 秒。中立、魔女与嘉豪取协调者默认的 8 秒；只在此处修改。
     */
    public static int durationTicks(TargetClass target) {
        return switch (target) {
            case CIVILIAN -> HYPNOSIS_TICKS;
            case POLICE, KILLER, LOOSE_END, OTHER_FACTION -> SHORT_HYPNOSIS_TICKS;
        };
    }

    /**
     * Live hypnosis length for {@code target}: the raw role for Loose End and police, the faction core's effective
     * faction for the rest (so a civilian with the Impostor trait counts as a killer). No role reads as
     * {@link TargetClass#OTHER_FACTION}.
     * {@code target} 的实时催眠时长：亡命徒与警察读取真实职业，其余读取阵营核心的有效阵营（因此带内鬼词条的平民
     * 视为杀手）。没有职业时视为 {@link TargetClass#OTHER_FACTION}。
     */
    public static int durationTicksFor(PlayerEntity target, GameWorldComponent game) {
        Role role = game.getRole(target);
        Identifier roleId = role == null ? null : role.identifier();
        boolean police = role != null && PoliceRoles.contains(role)
                && FactionIds.CIVILIAN.equals(SparkFactionApi.resolveBaseFaction(role));
        Identifier effective = role == null ? null : SparkFactionApi.resolveEffectiveFaction(target, game);
        return durationTicks(classify(roleId, police, effective));
    }

    /** Outcome of a cast request. / 施放请求的结果。 */
    public enum CastVerdict {
        /** Proceed. / 继续。 */
        USE,
        /** Refused silently; costs nothing. / 静默拒绝，不消耗任何东西。 */
        REFUSE,
        /** Refused by Grand Witch Fear; the caster is told why. / 被大魔女恐惧拒绝，并提示原因。 */
        FEARED
    }

    /**
     * Caster gate of both skills, in the Dominator's order: the raw role in an exactly ACTIVE round; alive, not
     * spectating and not swallowed; not held by another mechanic (Ninja hook, Control Expert stun); not
     * NoellesRoles-silenced; not role-skill blocked by a trait; not hypnotised herself; ready (the skill's own cooldown,
     * and for skill 1 a charge; for Book Fangs the mana is checked by its service after this gate). Fear is checked
     * last, so its message only appears when the skill would otherwise run.
     * 两个技能共用的施放者门槛，顺序同支配者：对局恰为 ACTIVE 且真实职业为夏目安安；存活、非旁观、未被吞下；未被其他机制持有
     * （忍者钩索、控场专家眩晕）；未被 NoellesRoles 沉默；未被词条封锁职业技能；自己未被催眠；已就绪（该技能自己的冷却，技能一
     * 还需一次催眠次数；书页尖牙的魔力由其服务在本门槛之后检查）。恐惧最后检查，使其提示只在技能本可生效时出现。
     */
    public static CastVerdict casterVerdict(boolean natsume, boolean roundActive, boolean activeCaster, boolean held,
                                            boolean silenced, boolean roleSkillBlocked, boolean hypnotised,
                                            boolean ready, boolean feared) {
        if (!natsume || !roundActive || !activeCaster || held || silenced || roleSkillBlocked || hypnotised
                || !ready) {
            return CastVerdict.REFUSE;
        }
        return feared ? CastVerdict.FEARED : CastVerdict.USE;
    }

    /**
     * Skill-1 target gate, shared by the client's target list and the server's cast. The caster herself always passes
     * (owner: self-target allowed; her own gates already ran). Anyone else must be a living participant, not
     * spectating, in her world, not swallowed and not inside a Rift Gate; the direct-targeting rules and the faction
     * core's {@code canAffectPlayer} are asked last and only then.
     * 技能一的目标门槛，客户端目标名单与服务端施放共用。施放者本人始终通过（所有者：允许以自己为目标；她自己的门槛已经检查过）。
     * 其他人必须是存活参与者、非旁观、与她同一世界、未被吞下且不在裂隙门内；最后且仅在此时才询问直接指向规则与阵营核心的
     * {@code canAffectPlayer}。
     */
    public static boolean isTargetable(boolean self, boolean playingAndAlive, boolean spectator, boolean sameWorld,
                                       boolean swallowed, boolean riftOccupant, BooleanSupplier factionAllows) {
        if (self) {
            return true;
        }
        return playingAndAlive && !spectator && sameWorld && !swallowed && !riftOccupant
                && factionAllows.getAsBoolean();
    }

    /**
     * Whether the drain lands on this tick: once each time the shown second drops, the last one on the expiry tick, so
     * a 12 s window drains exactly 12 times whatever tick the cast arrived on.
     * 本刻是否扣除理智：显示秒数每下降一次扣一次，最后一次在到期刻，因此无论施放落在哪一刻，12 秒窗口恰好扣 12 次。
     */
    static boolean drainsOn(int shownBefore, int shownNow) {
        return shownNow < shownBefore;
    }

    /** Whether the victim-only roar plays on this tick. / 本刻是否播放只给受害者的咆哮。 */
    static boolean roarsAt(long leftTicks) {
        return leftTicks > 0 && leftTicks % ROAR_INTERVAL_TICKS == 0;
    }

    /** Whole seconds from {@code now} to {@code tick}, rounded up; 0 once reached. / 由 now 到 tick 的整秒（向上取整），到达后为 0。 */
    static int secondsLeft(long tick, long now) {
        return (int) Math.min(Integer.MAX_VALUE, TickTime.ceilSeconds(tick - now));
    }

    /** Sanity after one drain, floored at Wathe's -1. / 一次扣除后的理智，下限为 Wathe 的 -1。 */
    static float drained(float mood) {
        return Math.max(MOOD_FLOOR, mood - SANITY_PER_SECOND);
    }

    /** Whether a REAL-mood sanity value is a breakdown. / 真实理智值是否已崩溃。 */
    static boolean breaksDown(float mood) {
        return mood <= MOOD_FLOOR;
    }
}
