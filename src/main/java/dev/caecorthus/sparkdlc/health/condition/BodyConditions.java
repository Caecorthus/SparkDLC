package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * The public face of the body conditions, for the features that apply their penalties and for the features that
 * give or heal them (the Hunter's trap, the Orthopedist, Last Stand, the Depression role, the medical items). The
 * numbers of those penalties are {@link BodyConditionRules}; the effects are {@link BodyConditionEffects}.
 *
 * <p>Reads are side-agnostic but answer from what that side knows: the server knows everything; the owner's client
 * knows its own fractures and body pool (synced to the owner only); every client knows every player's bleeding tier
 * of each part ({@link #bleedingTier(PlayerEntity, BodyPart)}, synced to everyone, bleeding being per part). With
 * health mode off for a player ({@link BodyPoolCoverage#healthModeFor}) every read about that player answers
 * "nothing" (no impaired limb, tier 0, not destroyed) and every write does nothing, so a consumer needs no check of
 * its own. Outside a round the state is empty anyway (Wathe's {@code ResetPlayer} clears it). Writes are server only
 * and act only on a player the conditions apply to ({@link #applies}: the body pool covers the player and no
 * registered exemption spares them); the mirror effects follow at the next end of a server tick.</p>
 *
 * <p>Exemptions ({@link #registerExemption}): a feature may spare some players every condition while the pool still
 * covers them (their pool takes damage, they bleed, break and hurt from nothing). For an exempt player every read
 * answers "nothing", every write does nothing, no wound is rolled, no penalty, strain or mirror effect applies, and at
 * the next end of a server tick whatever was stored is cleared ({@link BodyConditionService}); {@link #clearAll} clears
 * it at once. This class names no feature that registers one.</p>
 *
 * 伤病状态的公开接口，供施加其惩罚的功能以及造成或治疗伤病的功能使用（猎人的陷阱、骨科大夫、背水一战、抑郁症职业、医疗
 * 物品）。这些惩罚的数值见 {@link BodyConditionRules}；效果见 {@link BodyConditionEffects}。
 *
 * <p>读取两端通用，但按该端所知作答：服务端知道一切；拥有者的客户端知道自己的骨折与部位血量池（只同步给本人）；每个客户端都
 * 知道每名玩家各部位的出血等级（{@link #bleedingTier(PlayerEntity, BodyPart)}，同步给所有人，出血按部位计）。血量模式对某玩家
 * 关闭时（{@link BodyPoolCoverage#healthModeFor}），关于该玩家的每个读取都回答“没有”（无受损肢体、等级 0、未损毁），每个写入都
 * 不做任何事，因此调用方不必自行检查。对局之外状态本来就是空的（Wathe 的 {@code ResetPlayer} 会清空它）。写入仅限服务端，且只作用
 * 于伤病状态适用的玩家（{@link #applies}：部位血量池覆盖该玩家，且没有已注册的豁免放过他）；镜像效果在下一个服务端刻结束时跟进。</p>
 *
 * <p>豁免（{@link #registerExemption}）：某功能可以让部分玩家在仍被血量池覆盖时免除一切伤病状态（血量池照常受伤，但不会出血、
 * 骨折或疼痛）。对被豁免的玩家，每个读取都回答“没有”，每个写入都不做任何事，不掷伤口骰，不施加任何惩罚、劳损或镜像效果，并在下一个
 * 服务端刻结束时清空已保存的一切（{@link BodyConditionService}）；{@link #clearAll} 立即清空。本类不点名任何注册豁免的功能。</p>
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
    private static final List<Exemption> EXEMPTIONS = new CopyOnWriteArrayList<>();

    private BodyConditions() {
    }

    /**
     * Adds an exemption under {@code id}, once, at start-up on both sides (common initialisation): a player for whom
     * {@code exempt} is true gets no condition at all while it holds (see the class comment). {@code exempt} is read on
     * both sides and often (every hit, every tick, every HUD frame): it must be cheap, must not throw, and must read
     * only synced state, so that a client's reads (the sprint stop, the blood drawn, the HUD marks) agree with the
     * server. The order does not matter. A second registration of the same id throws.
     * 以 {@code id} 添加一项豁免，只注册一次，在启动时两端都执行（通用初始化）：{@code exempt} 为真的玩家在其成立期间完全没有
     * 伤病状态（见类注释）。{@code exempt} 两端都会频繁读取（每次受击、每刻、每帧 HUD）：必须开销小、不抛出异常，且只读取已同步
     * 的状态，使客户端的读取（停止疾跑、绘制的血滴、HUD 标记）与服务端一致。顺序无关。同一 id 第二次注册会抛出异常。
     */
    public static synchronized void registerExemption(Identifier id, Predicate<PlayerEntity> exempt) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(exempt, "exempt");
        for (Exemption exemption : EXEMPTIONS) {
            if (exemption.id().equals(id)) {
                throw new IllegalStateException("body condition exemption registered twice: " + id);
            }
        }
        EXEMPTIONS.add(new Exemption(id, exempt));
    }

    /** Both sides: whether a registered exemption spares {@code player}. / 两端通用：是否有已注册的豁免放过 {@code player}。 */
    public static boolean isExempt(PlayerEntity player) {
        for (Exemption exemption : EXEMPTIONS) {
            if (exemption.exempt().test(player)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Both sides: whether the body conditions act on {@code player}: the body pool covers the player
     * ({@link BodyPoolCoverage#covers}) and no exemption spares them ({@link #isExempt}). The one gate of every
     * condition write, roll, tick, penalty and strain.
     * 两端通用：伤病状态是否作用于 {@code player}：部位血量池覆盖该玩家（{@link BodyPoolCoverage#covers}），且没有豁免放过他
     * （{@link #isExempt}）。所有伤病状态写入、掷骰、逐刻处理、惩罚与劳损的唯一关口。
     */
    public static boolean applies(PlayerEntity player) {
        return BodyPoolCoverage.covers(player) && !isExempt(player);
    }

    /**
     * Server only: clears every condition of {@code player} at once (bleeding, fractures, pain, the debts of a
     * bleed-out) and takes the mirror effects and penalties off, as Wathe's {@code ResetPlayer} does
     * ({@link BodyConditionService#reset}). For a feature whose exemption starts, so nothing stored shows again when it
     * ends; the end of the next server tick would clear an exempt player anyway.
     * 仅服务端：立即清空 {@code player} 的全部伤病状态（出血、骨折、疼痛、流血致死欠下的后果），并移除镜像效果与惩罚，与 Wathe
     * 的 {@code ResetPlayer} 相同（{@link BodyConditionService#reset}）。供豁免开始的功能调用，使已保存的东西在豁免结束后不会再次
     * 出现；被豁免的玩家在下一个服务端刻结束时本来也会被清空。
     */
    public static void clearAll(ServerPlayerEntity player) {
        BodyConditionService.reset(player);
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

    /**
     * Server only: whether {@code player}'s side keeps it sedated for as long as the body pool covers it (owner
     * 2026-12-04): its effective faction is the killers' (the Impostor trait included, a killer turned by Conscience
     * not) or its real role is the Undercover. {@link BodyConditionService} turns this into an infinite
     * {@code sedation} effect, so {@link #isSedated} and every other reader see it without asking this.
     * 仅服务端：{@code player} 所属的一方是否使其在部位血量池覆盖期间始终镇静（所有者 2026-12-04）：有效阵营为杀手（含内鬼词条，
     * 被善良翻为好人的杀手不算），或真实身份为卧底。{@link BodyConditionService} 把它转为无限时长的 {@code sedation} 效果，
     * 因此 {@link #isSedated} 与其他读取方无需询问这里即可看到。
     */
    public static boolean isSedatedBySide(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(player, game))
                || UndercoverRoles.isUndercover(game.getRole(player));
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
        if (!applies(player)) {
            return false;
        }
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        boolean changed = condition.lowerBleedingTier(part, tier);
        condition.flushSync();
        return changed;
    }

    /**
     * Server only: RAISES the bleeding of {@code part} to at least {@code minTier} (clamped to {@code 1..4}), as a
     * positive bleed roll would (2026-12-04, 夏目安安's Mischief pencil: a guaranteed minor bleeding where it struck).
     * A part already bleeding at {@code minTier} or worse is left exactly as it is (tier, timer, age, credit, cause and
     * debt). Otherwise it is raised by the missing tiers through the same writer as the end-of-tick roll
     * ({@link BodyConditionComponent#applyBleedRoll}): its age restarts, and its credit ({@code credit}, the player
     * credited with a death by that bleeding, null for nobody) and cause ({@code cause}, the death reason of the hit)
     * move to this call, with no debt. A part at 0 (destroyed) has nothing to bleed. Synced to everyone at once; the
     * mirror effects follow at the next end of a server tick. Returns whether it changed: nothing for a player the
     * pool does not cover. The wound roll of the same hit still runs at the end of the tick and may raise it further.
     * 仅服务端：把 {@code part} 的出血<b>提高</b>到至少 {@code minTier}（限制在 {@code 1..4}），与一次为正的出血骰相同
     * （2026-12-04，夏目安安的捣蛋鬼：在其击中处必定造成小流血）。已在 {@code minTier} 或更重等级出血的部位完全保持原样
     * （等级、计时、时长、归属、起因与欠下的后果）。否则经与刻末掷骰相同的写入方法（{@link BodyConditionComponent#applyBleedRoll}）
     * 补足所差的等级：时长重新计，归属（{@code credit}，该出血致死时记在谁名下，null 为无人）与起因（{@code cause}，这一击的死因）
     * 改为本次调用，不欠任何后果。为 0（已损毁）的部位无血可流。立即同步给所有人；镜像效果在下一个服务端刻结束时跟进。返回是否有
     * 变化：血量池不覆盖的玩家不做任何事。同一击的伤口掷骰仍在刻末进行，可能使其进一步加重。
     */
    public static boolean ensureBleeding(ServerPlayerEntity player, BodyPart part, int minTier, @Nullable UUID credit,
                                         @Nullable Identifier cause) {
        if (!applies(player) || BodyHealthComponent.KEY.get(player).health(part) <= 0) {
            return false;
        }
        int floor = Math.max(1, BodyConditionRules.clampTier(minTier));
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        int tier = condition.bleedingTier(part);
        if (tier >= floor) {
            return false;
        }
        boolean changed = condition.applyBleedRoll(part, floor - tier, credit, cause, null);
        condition.flushSync();
        return changed;
    }

    /**
     * Server only: a timed source of Pain (2026-12-04, 夏目安安's Mischief pencil): {@code player} is in pain for at
     * least the next {@code ticks} ticks, as an impaired limb would put them, also with no limb impaired. Start or
     * extend, never shorten; sedation hides it like any pain while the ticks keep running out; it feeds the continuous
     * pain counter (Tremor) like any pain. Saved, never synced (the Pain mirror effect shows it, from the next end of a
     * server tick). Cleared with every other condition by {@code ResetPlayer} and a committed death. Returns false and
     * does nothing for a player the pool does not cover or {@code ticks <= 0}.
     * 仅服务端：疼痛的定时来源（2026-12-04，夏目安安的捣蛋鬼）：{@code player} 在接下来至少 {@code ticks} 刻内处于疼痛，
     * 与肢体受损时相同，即使没有肢体受损。开始或延长，绝不缩短；镇静与对任何疼痛一样掩盖它，刻数照样流逝；它与任何疼痛一样
     * 计入持续疼痛计数（战栗）。保存、从不同步（疼痛镜像效果从下一个服务端刻结束起显示它）。与其他伤病状态一起由
     * {@code ResetPlayer} 与真正落定的死亡清空。血量池不覆盖的玩家或 {@code ticks <= 0} 时返回 false 且不做任何事。
     */
    public static boolean causePain(ServerPlayerEntity player, int ticks) {
        if (ticks <= 0 || !applies(player)) {
            return false;
        }
        BodyConditionComponent.KEY.get(player).extendTimedPain(ticks);
        return true;
    }

    /**
     * Server only: every part of {@code player} stops bleeding; fractures are kept. Returns whether any part bled;
     * false for a player the pool does not cover.
     * 仅服务端：{@code player} 的所有部位停止出血；骨折保留。返回是否有部位曾在出血；血量池不覆盖的玩家返回 false。
     */
    public static boolean stopAllBleeding(ServerPlayerEntity player) {
        if (!applies(player)) {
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
        if (!BodyConditionRules.isLimb(limb) || !applies(player)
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
        if (!applies(player)) {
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
        if (!BodyConditionRules.isLimb(limb) || points <= 0 || !applies(player)) {
            return AttackOutcome.VOIDED;
        }
        int[] each = new int[BodyPart.values().length];
        each[limb.ordinal()] = points;
        return BodyDamageService.damageByCondition(player, each, null, GameConstants.DeathReasons.GENERIC);
    }

    /**
     * Server only: hands over what {@code hit} owes if its victim, only wounded by it, later dies of the bleeding this
     * very hit caused (owner 2026-12-02: a bleed-out credited to an attacker costs what the kill would have cost;
     * {@link BleedOutDebt}). {@code BodyHit#settledOnPool} calls it for the consequences declared on the hit's builder
     * ({@link BodyHit.Builder#whenVictimDies}, {@link BodyHit.Builder#whenKillIsPaid}, {@link BodyHit.Builder#punishment}),
     * so a weapon never calls it itself. The debt is attached to the wound this hit left (matched by the hit), credited
     * to its killer; nothing is kept for a hit nobody answers for, for one that left no wound, or when that wound's roll
     * starts no bleeding. {@code consequence} runs at most once, on the server thread, right after the bleed-out kill
     * committed, and must stand being late: the attacker may be dead or hold something else by then. It is dropped
     * when the bleeding it caused stops, is taken over by another hit, or the victim dies of anything else. Several
     * calls for one hit run in order. Nothing happens with health mode off (no hit lands there).
     * 仅服务端：交出 {@code hit} 在其受害者（只被它造成伤势）之后因这一击本身引发的出血而死时欠下的后果（所有者 2026-12-02：记在
     * 攻击者名下的流血致死付出这次击杀本应付出的代价；{@link BleedOutDebt}）。由 {@code BodyHit#settledOnPool} 为该受击构造器上声明的
     * 后果（{@link BodyHit.Builder#whenVictimDies}、{@link BodyHit.Builder#whenKillIsPaid}、{@link BodyHit.Builder#punishment}）调用，
     * 因此武器从不自己调用它。欠下的后果挂在这一击留下的伤口上（按受击本身匹配），记在其凶手名下；无人负责的受击、没有留下伤口的
     * 受击，或该伤口的掷骰没有引发出血时，什么都不保留。{@code consequence} 至多执行一次，在服务端线程上、流血致死的击杀落定之后
     * 立即执行，并且必须经得起迟到：届时攻击者可能已死或手持别的物品。它引发的出血止住、被另一击接手，或受害者死于别的原因时，它被
     * 丢弃。针对同一击的多次调用按顺序执行。血量模式关闭时什么都不会发生（那里没有受击落下）。
     */
    public static void oweOnBleedOut(BodyHit hit, Runnable consequence) {
        BodyConditionService.owe(hit, consequence);
    }

    private static boolean setFractured(ServerPlayerEntity player, BodyPart limb, boolean fractured) {
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        boolean changed = condition.setFractured(limb, fractured);
        condition.flushSync();
        return changed;
    }

    /**
     * The gate of the reads: health mode is on for {@code player} ({@link BodyPoolCoverage#healthModeFor}) and no
     * exemption spares them. Not the round: outside a round the state is empty anyway.
     * 读取的关口：血量模式对 {@code player} 开启（{@link BodyPoolCoverage#healthModeFor}），且没有豁免放过他。不看对局：对局之外
     * 状态本来就是空的。
     */
    private static boolean on(PlayerEntity player) {
        return BodyPoolCoverage.healthModeFor(player) && !isExempt(player);
    }

    private record Exemption(Identifier id, Predicate<PlayerEntity> exempt) {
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
