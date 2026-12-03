package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Set;

/**
 * The public face of the body conditions, for the features that apply their penalties and for the features that
 * give or heal them (the Hunter's trap, the Orthopedist, Last Stand, the Depression role, the medical items). The
 * numbers of those penalties are {@link BodyConditionRules}; the effects are {@link BodyConditionEffects}.
 *
 * <p>Reads are side-agnostic but answer from what that side knows: the server knows everything; the owner's client
 * knows its own fractures and body pool (synced to the owner only); every client knows every player's bleeding tier
 * of each part ({@link #bleedingTier(PlayerEntity, BodyPart)}, synced to everyone, bleeding being per part). With
 * health mode off every read answers "nothing" (no impaired limb, tier 0, not destroyed) and every write does nothing,
 * so a consumer needs no check of its own. Outside a round the state is empty anyway (Wathe's {@code ResetPlayer}
 * clears it). Writes are server only and act only on a player the body pool covers ({@link BodyDamageService#applies});
 * the mirror effects follow at the next end of a server tick.</p>
 *
 * 伤病状态的公开接口，供施加其惩罚的功能以及造成或治疗伤病的功能使用（猎人的陷阱、骨科大夫、背水一战、抑郁症职业、医疗
 * 物品）。这些惩罚的数值见 {@link BodyConditionRules}；效果见 {@link BodyConditionEffects}。
 *
 * <p>读取两端通用，但按该端所知作答：服务端知道一切；拥有者的客户端知道自己的骨折与部位血量池（只同步给本人）；每个客户端都
 * 知道每名玩家各部位的出血等级（{@link #bleedingTier(PlayerEntity, BodyPart)}，同步给所有人，出血按部位计）。血量模式关闭时
 * 每个读取都回答“没有”（无受损肢体、等级 0、未损毁），每个写入都不做任何事，因此调用方不必自行检查。对局之外状态本来就是空的
 * （Wathe 的 {@code ResetPlayer} 会清空它）。写入仅限服务端，且只作用于部位血量池覆盖的玩家（{@link BodyDamageService#applies}）；
 * 镜像效果在下一个服务端刻结束时跟进。</p>
 */
public final class BodyConditions {
    /**
     * Limbs in the order {@link #healOneFracture} heals them: legs, then feet (they came 2026-12-01 and slow less than
     * a leg), then arms, left before right. / {@link #healOneFracture} 治疗的顺序：先腿，再脚（2026-12-01 加入，减速比腿轻），
     * 再手臂，先左后右。
     */
    private static final BodyPart[] HEALING_ORDER = {
            BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT, BodyPart.LEFT_ARM,
            BodyPart.RIGHT_ARM
    };
    private static final BodyPart[] LEGS = {BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG};
    private static final BodyPart[] FEET = {BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT};
    private static final BodyPart[] ARMS = {BodyPart.LEFT_ARM, BodyPart.RIGHT_ARM};

    private BodyConditions() {
    }

    /**
     * Whether {@code player} is sedated: it has the {@code sedation} or the {@code last_stand} effect. Sedation cancels
     * pain, tremor and the leg, foot and stomach penalties. Read on whichever side has the player's effects.
     * {@code player} 是否处于镇静：拥有 {@code sedation} 或 {@code last_stand} 效果。镇静会取消疼痛、战栗以及腿部、脚部与胃部的惩罚。
     * 在拥有该玩家效果信息的一端读取。
     */
    public static boolean isSedated(LivingEntity player) {
        return player.hasStatusEffect(BodyConditionEffects.sedation())
                || player.hasStatusEffect(BodyConditionEffects.lastStand());
    }

    /** The impaired legs (fractured or destroyed) of {@code player}; a new set. / {@code player} 受损（骨折或损毁）的腿；新集合。 */
    public static Set<BodyPart> impairedLegs(PlayerEntity player) {
        return impaired(player, LEGS);
    }

    /** How many legs of {@code player} are impaired, 0..2. / {@code player} 受损的腿的数量，0..2。 */
    public static int impairedLegCount(PlayerEntity player) {
        return count(player, LEGS);
    }

    /** The impaired feet (fractured or destroyed) of {@code player}; a new set. / {@code player} 受损（骨折或损毁）的脚；新集合。 */
    public static Set<BodyPart> impairedFeet(PlayerEntity player) {
        return impaired(player, FEET);
    }

    /** How many feet of {@code player} are impaired, 0..2. / {@code player} 受损的脚的数量，0..2。 */
    public static int impairedFootCount(PlayerEntity player) {
        return count(player, FEET);
    }

    /**
     * Whether {@code player} may neither sprint nor jump for its legs and feet: an impaired leg or foot and not sedated
     * ({@link BodyConditionRules#grounded}). Read on both sides, like the rest; false with health mode off.
     * {@code player} 是否因腿与脚而不能疾跑与跳跃：有受损的腿或脚且未镇静（{@link BodyConditionRules#grounded}）。两端皆可读取；
     * 血量模式关闭时为 false。
     */
    public static boolean isGrounded(PlayerEntity player) {
        return BodyConditionRules.grounded(impairedLegCount(player), impairedFootCount(player), isSedated(player));
    }

    /** The impaired arms (fractured or destroyed) of {@code player}; a new set. / {@code player} 受损（骨折或损毁）的手臂；新集合。 */
    public static Set<BodyPart> impairedArms(PlayerEntity player) {
        return impaired(player, ARMS);
    }

    /** How many arms of {@code player} are impaired, 0..2. / {@code player} 受损的手臂的数量，0..2。 */
    public static int impairedArmCount(PlayerEntity player) {
        return count(player, ARMS);
    }

    /**
     * Whether the limb is impaired: fractured or destroyed, which count once; false for a part that is no limb.
     * 该肢体是否受损：骨折或损毁，两者只计一次；不是肢体的部位为 false。
     */
    public static boolean isImpaired(PlayerEntity player, BodyPart limb) {
        if (!BodyConditionRules.isLimb(limb) || !on(player)) {
            return false;
        }
        return BodyConditionService.impaired(BodyConditionComponent.KEY.get(player),
                BodyHealthComponent.KEY.get(player), limb) > 0;
    }

    /** Whether the limb is fractured (destroyed limbs are not fractured unless they also are). / 该肢体是否骨折。 */
    public static boolean isFractured(PlayerEntity player, BodyPart limb) {
        return on(player) && BodyConditionComponent.KEY.get(player).isFractured(limb);
    }

    /** Whether {@code player}'s stomach (abdomen) is destroyed, at 0. / {@code player} 的胃部（腹部）是否损毁（为 0）。 */
    public static boolean isStomachDestroyed(PlayerEntity player) {
        return on(player) && BodyHealthComponent.KEY.get(player).health(BodyPart.ABDOMEN) <= 0;
    }

    /**
     * {@code player}'s worst bleeding tier over every part, 0 (none) to 4 (catastrophic); known on every client.
     * {@code player} 所有部位中最严重的出血等级，0（无）到 4（灾难性）；所有客户端都知道。
     */
    public static int bleedingTier(PlayerEntity player) {
        return on(player) ? BodyConditionComponent.KEY.get(player).bleedingTier() : 0;
    }

    /**
     * The bleeding tier of {@code part} of {@code player}, 0 (none) to 4; 0 when health mode is off. Known on every
     * client, so the blood drawn at each bleeding part of another player can read it.
     * {@code player} 的 {@code part} 的出血等级，0（无）到 4；血量模式关闭时为 0。所有客户端都知道，因此在其他玩家每个出血部位
     * 绘制血滴时可以读取。
     */
    public static int bleedingTier(PlayerEntity player, BodyPart part) {
        return on(player) ? BodyConditionComponent.KEY.get(player).bleedingTier(part) : 0;
    }

    /** Whether {@code part} of {@code player} bleeds (any client). / {@code player} 的 {@code part} 是否在出血（任意客户端）。 */
    public static boolean isBleeding(PlayerEntity player, BodyPart part) {
        return on(player) && BodyConditionComponent.KEY.get(player).isBleeding(part);
    }

    /**
     * Server only: LOWERS the bleeding of {@code part} to {@code tier} (clamped to {@code 0..4}; 0 stops it); never
     * raises it. A part still bleeding keeps its timer and credit, and its age restarts, so the self-stop time of the
     * lower tier counts from now (one step of an old heavy bleeding never stops it outright); a part brought to 0
     * loses timer, age and credit. Synced to everyone at once. Returns whether it changed: nothing for a tier not
     * below the part's, or a player the pool does not cover. The medical items call it; the mirror effects follow at
     * the next end of a server tick.
     * 仅服务端：把 {@code part} 的出血降到 {@code tier}（限制在 {@code 0..4}；0 为止血）；绝不提高。仍在出血的部位保留计时与
     * 归属，时长重新计，因此较低等级的自行止住时间从此刻起算（较久的大出血降一级不会直接止住）；降到 0 的部位清空计时、时长与归属。
     * 立即同步给所有人。返回是否有变化：等级不低于该部位当前等级，或血量池不覆盖的玩家，均不做任何事。由医疗物品调用；
     * 镜像效果在下一个服务端刻结束时跟进。
     */
    public static boolean setBleedingTier(ServerPlayerEntity player, BodyPart part, int tier) {
        if (!BodyDamageService.applies(player)) {
            return false;
        }
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        boolean changed = condition.lowerBleedingTier(part, tier);
        condition.flushSync();
        return changed;
    }

    /**
     * Server only: every part of {@code player} stops bleeding; fractures are kept. Returns whether any part bled;
     * false for a player the pool does not cover.
     * 仅服务端：{@code player} 的所有部位停止出血；骨折保留。返回是否有部位曾在出血；血量池不覆盖的玩家返回 false。
     */
    public static boolean stopAllBleeding(ServerPlayerEntity player) {
        if (!BodyDamageService.applies(player)) {
            return false;
        }
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        boolean changed = condition.stopAllBleeding();
        condition.flushSync();
        return changed;
    }

    /**
     * Server only: fractures {@code limb} (an arm, a leg or a foot) of {@code player} (the Hunter's trap). Returns whether it changed anything:
     * nothing for a part that is no limb, a limb already fractured or destroyed, or a player the pool does not cover.
     * 仅服务端：让 {@code player} 的 {@code limb}（手臂、腿或脚）骨折（猎人的陷阱）。返回是否有变化：不是肢体的部位、已骨折或已损毁的肢体，或
     * 血量池不覆盖的玩家，均不做任何事。
     */
    public static boolean fracture(ServerPlayerEntity player, BodyPart limb) {
        if (!BodyConditionRules.isLimb(limb) || !BodyDamageService.applies(player)
                || BodyHealthComponent.KEY.get(player).health(limb) <= 0) {
            return false;
        }
        return setFractured(player, limb, true);
    }

    /**
     * Server only: heals the fracture of {@code limb} (the Orthopedist). A destroyed limb stays destroyed. Returns
     * whether a fracture was healed. / 仅服务端：治愈 {@code limb} 的骨折（骨科大夫）。损毁的肢体仍然损毁。返回是否治愈了骨折。
     */
    public static boolean healFracture(ServerPlayerEntity player, BodyPart limb) {
        if (!BodyDamageService.applies(player)) {
            return false;
        }
        return setFractured(player, limb, false);
    }

    /**
     * Server only: heals one fracture of {@code player}, legs, then feet, then arms, left before right; returns the limb
     * healed, or null when none was fractured. Destroyed limbs are not healed.
     * 仅服务端：治愈 {@code player} 的一处骨折，先腿、再脚、后臂，先左后右；返回被治愈的肢体，没有骨折时为 null。损毁的肢体不会被治愈。
     */
    public static @Nullable BodyPart healOneFracture(ServerPlayerEntity player) {
        for (BodyPart limb : HEALING_ORDER) {
            if (healFracture(player, limb)) {
                return limb;
            }
        }
        return null;
    }

    /**
     * Server only: the strain of a broken limb: {@code points} body points on {@code limb} alone, down to zero and no
     * further (nothing overflows to another part when the limb is at 0), no armour, asked of no rule, never a wound
     * ({@link BodyDamageService#damageByCondition}). The arm strain of a hand action and the sedated sprint's and
     * sedated jump's leg and foot strain call it with {@link BodyConditionRules}' numbers. {@link AttackOutcome#VOIDED} for a part that is no
     * limb, no points or a player the pool does not cover.
     * 仅服务端：骨折肢体的劳损：只对 {@code limb} 造成 {@code points} 点部位伤害，扣到零为止（肢体为 0 时不会溢出到其他部位），
     * 不计护甲，不询问任何规则，绝不算作伤口（{@link BodyDamageService#damageByCondition}）。手部动作的手臂劳损，以及镇静疾跑与
     * 镇静跳跃的腿部、脚部劳损，以 {@link BodyConditionRules} 的数值调用它。不是肢体的部位、点数为零或血量池不覆盖的玩家返回 {@link AttackOutcome#VOIDED}。
     */
    public static AttackOutcome strain(ServerPlayerEntity player, BodyPart limb, int points) {
        if (!BodyConditionRules.isLimb(limb) || points <= 0 || !BodyDamageService.applies(player)) {
            return AttackOutcome.VOIDED;
        }
        int[] each = new int[BodyPart.values().length];
        each[limb.ordinal()] = points;
        return BodyDamageService.damageByCondition(player, each, null, GameConstants.DeathReasons.GENERIC);
    }

    /**
     * Server only: hands over what {@code attacker}'s hit on {@code victim} owes if the victim, only wounded by it,
     * later dies of the bleeding it caused (owner 2026-12-02: a bleed-out credited to an attacker costs what the
     * kill would have cost; {@link BleedOutDebt}). A weapon calls it where it would have run {@code consequence} had
     * the hit killed, right after its hit returned having landed without that consequence being run:
     * <ul>
     *     <li>what it does only for a real death ({@link AttackOutcome#victimDied}: a friendly-fire punishment, a
     *     kill reward) for a hit that {@link AttackOutcome#landed()} and whose victim did not die;</li>
     *     <li>what it pays for a kill ({@link AttackOutcome#costsAKill()}: a cooldown, a counted use) for a hit that
     *     is {@link AttackOutcome#WOUNDED}.</li>
     * </ul>
     * {@code consequence} is the weapon's own code with what it decided at the hit; it runs at most once, on the
     * server thread, right after the bleed-out kill committed, and must stand being late: the attacker may be dead
     * or hold something else by then (check what a death or a missing item makes meaningless, as the instant path
     * does). It is dropped when the bleeding it caused stops, is taken over by another hit, or the victim dies of
     * anything else; and it is kept only if the hit's own bleed roll at the end of this tick starts or worsens a
     * bleeding. Several calls for one hit run in order. Nothing happens with health mode off (no hit lands there).
     * 仅服务端：交出 {@code attacker} 对 {@code victim} 的一击在受害者（只被它造成伤势）之后因其引发的出血而死时欠下的后果
     * （所有者 2026-12-02：记在攻击者名下的流血致死付出这次击杀本应付出的代价；{@link BleedOutDebt}）。武器在其受击返回之后、
     * 本应在击杀时执行 {@code consequence} 的位置调用它，前提是这一击已落下而该后果尚未执行：
     * <ul>
     *     <li>只在真正死亡时才做的事（{@link AttackOutcome#victimDied}：误杀惩罚、击杀奖励）：针对
     *     {@link AttackOutcome#landed()} 且受害者没有死的受击；</li>
     *     <li>为一次击杀付出的代价（{@link AttackOutcome#costsAKill()}：冷却、计次）：针对
     *     {@link AttackOutcome#WOUNDED} 的受击。</li>
     * </ul>
     * {@code consequence} 是武器自己的代码，带着它在命中时作出的判定；它至多执行一次，在服务端线程上、流血致死的击杀落定之后
     * 立即执行，并且必须经得起迟到：届时攻击者可能已死或手持别的物品（像即时路径那样检查死亡或缺失物品会使之失去意义的部分）。
     * 它引发的出血止住、被另一击接手，或受害者死于别的原因时，它被丢弃；并且只有这一击自身在本刻结束时的出血骰引发或加重了出血，
     * 它才会被保留。针对同一击的多次调用按顺序执行。血量模式关闭时什么都不会发生（那里没有受击落下）。
     */
    public static void oweOnBleedOut(ServerPlayerEntity attacker, ServerPlayerEntity victim, Runnable consequence) {
        BodyConditionService.owe(attacker, victim, consequence);
    }

    /**
     * Server only: {@link #oweOnBleedOut(ServerPlayerEntity, ServerPlayerEntity, Runnable)} for this very {@code hit},
     * which {@link BodyHit#settled} calls for the consequences declared on the hit's builder, so a weapon never calls
     * it itself: the debt is attached to the wound this hit left (matched by the hit, not by "the latest wound of that
     * attacker"), credited to its killer; nothing is kept for a hit nobody answers for, for one that left no wound, or
     * when that wound's roll starts no bleeding.
     * 仅服务端：针对这一击本身的 {@link #oweOnBleedOut(ServerPlayerEntity, ServerPlayerEntity, Runnable)}，由
     * {@link BodyHit#settled} 为该受击构造器上声明的后果调用，因此武器从不自己调用它：欠下的后果挂在这一击留下的伤口上（按受击
     * 本身匹配，而非“该攻击者最近的伤口”），记在其凶手名下；无人负责的受击、没有留下伤口的受击，或该伤口的掷骰没有引发出血时，
     * 什么都不保留。
     */
    public static void oweOnBleedOut(BodyHit hit, Runnable consequence) {
        BodyConditionService.owe(hit, consequence);
    }

    /**
     * Server only (kept for the weapons that do not declare their consequences on their attack yet,
     * {@link BodyHit.Builder#whenVictimDies}, which carries them by itself): what a weapon does only when its hit's
     * {@code victim} really died of it, for a hit that was settled on the pool: {@code consequence} runs at once when {@link AttackOutcome#victimDied}; for a hit that
     * {@link AttackOutcome#landed()} and left the victim alive it is handed over for a later bleed-out
     * ({@link #oweOnBleedOut}); a voided or an absorbed hit never runs it.
     * 仅服务端（为尚未在攻击上声明后果的武器保留；{@link BodyHit.Builder#whenVictimDies} 会自行带过去）：武器只在其受击的
     * {@code victim} 真的因它而死时才做的事，用于在血量池上结算的受击：
     * {@link AttackOutcome#victimDied} 时立即执行 {@code consequence}；这一击 {@link AttackOutcome#landed()} 而受害者存活时，
     * 把它交出以备之后的流血致死（{@link #oweOnBleedOut}）；被判无效或被吸收的受击永不执行它。
     */
    public static void whenVictimDies(AttackOutcome outcome, ServerPlayerEntity attacker, ServerPlayerEntity victim,
                                      Runnable consequence) {
        if (outcome.victimDied(victim)) {
            consequence.run();
        } else if (outcome.landed()) {
            oweOnBleedOut(attacker, victim, consequence);
        }
    }

    /**
     * Server only (kept for the weapons that do not declare their consequences on their attack yet,
     * {@link BodyHit.Builder#whenKillIsPaid}, which carries them by itself): what a weapon pays for a kill (its
     * cooldown, a counted use), for a hit that was settled on the pool: {@code cost} runs at once when the hit {@link AttackOutcome#costsAKill()} (the kill ran, or a shield
     * took it whole); for a {@link AttackOutcome#WOUNDED} one it is handed over for a later bleed-out
     * ({@link #oweOnBleedOut}); a voided hit never pays it.
     * 仅服务端（为尚未在攻击上声明后果的武器保留；{@link BodyHit.Builder#whenKillIsPaid} 会自行带过去）：武器为一次击杀付出的
     * 代价（冷却、计次），用于在血量池上结算的受击：这一击
     * {@link AttackOutcome#costsAKill()}（击杀已执行，或被护盾整个接下）时立即执行 {@code cost}；
     * {@link AttackOutcome#WOUNDED} 时把它交出以备之后的流血致死（{@link #oweOnBleedOut}）；被判无效的受击永不付出它。
     */
    public static void whenKillIsPaid(AttackOutcome outcome, ServerPlayerEntity attacker, ServerPlayerEntity victim,
                                      Runnable cost) {
        if (outcome.costsAKill()) {
            cost.run();
        } else if (outcome == AttackOutcome.WOUNDED) {
            oweOnBleedOut(attacker, victim, cost);
        }
    }

    /**
     * Server only: the death reason of the wound behind a death of {@code victim}. For the bleed-out kill being
     * carried out right now on that victim ({@code deathReason} is {@code sparkdlc:bleed_out}) it is the death reason
     * of the hit whose bleeding killed ({@code wathe:knife_stab} for a knife wound), when that is known; for every
     * other death, and for a bleeding loaded from a save older than the cause, it is {@code deathReason} itself. A
     * {@code KillPlayer} listener that does something for a kill by one weapon and is asked about a bleed-out reads
     * the reason through this, so that a victim who bleeds out from that weapon's wound counts as its kill; the death
     * itself stays a bleed-out for everything else (the body, the record, the Prophecy group).
     * 仅服务端：{@code victim} 的一次死亡背后那处伤口的死因。对此刻正在该受害者身上执行的流血致死击杀（{@code deathReason} 为
     * {@code sparkdlc:bleed_out}），它是其出血致死的那一击的死因（刀伤为 {@code wathe:knife_stab}），前提是该死因已知；对其他
     * 任何死亡，以及从早于“起因”的存档读入的出血，它就是 {@code deathReason} 本身。为某种武器的击杀做某件事、又被问到流血致死的
     * {@code KillPlayer} 监听器通过它读取死因，使因该武器的伤口流血而死的受害者算作它的击杀；对其他一切（尸体、记录、预言分组）
     * 而言，这次死亡本身仍是流血致死。
     */
    public static Identifier woundReason(ServerPlayerEntity victim, Identifier deathReason) {
        return BodyConditionService.woundReason(victim, deathReason);
    }

    private static boolean setFractured(ServerPlayerEntity player, BodyPart limb, boolean fractured) {
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        boolean changed = condition.setFractured(limb, fractured);
        condition.flushSync();
        return changed;
    }

    private static boolean on(PlayerEntity player) {
        return HealthModeComponent.isEnabled(player.getWorld());
    }

    private static Set<BodyPart> impaired(PlayerEntity player, BodyPart[] limbs) {
        Set<BodyPart> parts = EnumSet.noneOf(BodyPart.class);
        for (BodyPart limb : limbs) {
            if (isImpaired(player, limb)) {
                parts.add(limb);
            }
        }
        return parts;
    }

    private static int count(PlayerEntity player, BodyPart[] limbs) {
        int count = 0;
        for (BodyPart limb : limbs) {
            if (isImpaired(player, limb)) {
                count++;
            }
        }
        return count;
    }
}
