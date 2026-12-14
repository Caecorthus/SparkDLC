package dev.caecorthus.sparkdlc.role.neutral.pathogen;

import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Pure rules for the Pathogen buff (owner decisions 2026-10-06) and its 2026-12-13 rework: task money, the Virus /
 * T-Virus shop, carriers, the antidote cure, revives, outline colours, the win (everyone carries the shop Virus, owner
 * 2026-12-14) and the Pathogen Moment (its start, quota, cooldown, buffs and what the ability key does in it). Inputs
 * in, values out, no world access.
 * 病原体增强（所有者 2026-10-06 决定）及其 2026-12-13 改版的纯规则：任务金币、病毒 / T病毒商店、带毒者、解毒剂治疗、复活、
 * 描边颜色、胜利（所有人都携带商店病毒，所有者 2026-12-14）以及病原时刻（开始条件、名额、冷却、增益与时刻中技能键的作用）。
 * 只接收输入、返回结果，不访问世界。
 */
public final class PathogenRules {
    public static final Identifier PATHOGEN_ID = Identifier.of("noellesroles", "pathogen");

    /** +50 coins per completed task. / 每完成一个任务 +50 金币。 */
    public static final int TASK_MONEY_REWARD = 50;

    public static final String VIRUS_ENTRY_ID = "sparkdlc_virus";
    public static final String T_VIRUS_ENTRY_ID = "sparkdlc_t_virus";
    public static final int VIRUS_PRICE = 50;
    public static final int T_VIRUS_PRICE = 150;
    /** Q4: one T-Virus per round. / Q4：每局限购 1 支 T病毒。 */
    public static final int T_VIRUS_STOCK = 1;

    /** Virus reach: eye to the target's hitbox, like vanilla's 3-block entity reach. / 病毒距离：眼睛到目标碰撞箱，同原版 3 格实体交互距离。 */
    public static final double VIRUS_RANGE = 3.0;
    /** Carrier spread radius, centre to centre like NoellesRoles' own infection. / 带毒者传播半径，与 NoellesRoles 感染一样按中心距离。 */
    public static final double SPREAD_RANGE = 3.0;
    public static final int SPREAD_INTERVAL_TICKS = 30 * 20;
    /**
     * The Pathogen's ability range, centre to centre and strictly less, as NoellesRoles' own infect (3 blocks).
     * 病原体技能距离，按中心距离且严格小于，与 NoellesRoles 自身的感染相同（3 格）。
     */
    public static final double ABILITY_RANGE = 3.0;
    /**
     * Pathogen Moment (owner 2026-12-13): the ability cooldown, fixed at 6 s whatever the player count.
     * 病原时刻（所有者 2026-12-13）：技能冷却固定为 6 秒，与人数无关。
     */
    public static final int MOMENT_COOLDOWN_TICKS = 6 * 20;
    /** Pathogen Moment: permanent Speed II (amplifier 1). / 病原时刻：永久速度 II（等级参数 1）。 */
    public static final int MOMENT_SPEED_AMPLIFIER = 1;
    /** Pathogen Moment: one round-long whiskey shield layer, once. / 病原时刻：一层整局有效的威士忌护盾，只给一次。 */
    public static final int MOMENT_SHIELD_LAYERS = 1;
    /** One player in this many of the round's roster is the moment's quota. / 本局总人数中每这么多人计一个名额。 */
    public static final int MOMENT_QUOTA_DIVISOR = 6;
    /**
     * The moment's check and progress resync run this often (ticks); the HUD numbers lag at most this much.
     * 病原时刻的判定与进度同步间隔（tick）；HUD 数字最多滞后这么多。
     */
    public static final int MOMENT_CHECK_INTERVAL_TICKS = 10;
    /** Carriers re-sync this often so a Toxicologist or Pathogen who appears mid-round learns the state. / 带毒状态的重同步间隔。 */
    public static final int CARRIER_RESYNC_INTERVAL_TICKS = 40;

    /** NoellesRoles' own sneeze: {@code ENTITY_PANDA_SNEEZE} at volume 2.0, pitch 0.8. / 与 NoellesRoles 相同的喷嚏音效参数。 */
    public static final float SNEEZE_VOLUME = 2.0F;
    public static final float SNEEZE_PITCH = 0.8F;

    /** Q10 colours. / Q10 颜色。 */
    public static final int CARRIER_COLOR_FOR_PATHOGEN = 0x1E8C1E;
    public static final int TEAMMATE_COLOR = 0x00E5A0;
    public static final int CARRIER_COLOR_FOR_TOXICOLOGIST = 0x3CC850;
    public static final int POISONED_CARRIER_COLOR = 0x9B4DFF;
    /**
     * Green dust over a virus-laced platter, seen by the Toxicologist alone (the Toxicologist's carrier green).
     * 放了病毒的餐盘上方的绿色微粒，只有毒理学家看得到（毒理学家眼中带毒者的绿色）。
     */
    public static final int LACED_PLATTER_COLOR = CARRIER_COLOR_FOR_TOXICOLOGIST;

    private PathogenRules() {
    }

    public static boolean isPathogen(@Nullable Role role) {
        return role != null && PATHOGEN_ID.equals(role.identifier());
    }

    /**
     * Task pay: an active, living, participating Pathogen that is neither spectating nor in creative.
     * 任务收入：处于 ACTIVE、存活且参与对局、非旁观/创造的病原体。
     */
    public static boolean earnsTaskMoney(boolean active, boolean playingAndAlive, @Nullable Role role,
                                         boolean spectator, boolean creative) {
        return active && playingAndAlive && isPathogen(role) && !spectator && !creative;
    }

    /**
     * Money visibility for the exact Pathogen role: {@code TRUE} (ALLOW) while not dead, {@code FALSE} (DENY) once
     * dead, {@code null} (no answer) for every other role. Deliberately no running-state check: the Task Master trait
     * is offered to FAKE-mood roles during STARTING only when this answers ALLOW, and a dead Pathogen must not keep the
     * counter through Wathe's {@code canAccessShop} fallback.
     * 精确病原体身份的金币可见性：未死亡为 {@code TRUE}（ALLOW），死亡后为 {@code FALSE}（DENY），其他身份为
     * {@code null}（不作答）。刻意不检查对局运行状态：任务大师词条只在此处于 STARTING 阶段答 ALLOW 时才提供给假理智职
     * 业；死亡的病原体也不能经由 Wathe 的 {@code canAccessShop} 兜底继续看到金币。
     */
    public static @Nullable Boolean moneyVisible(@Nullable Role role, boolean dead) {
        if (!isPathogen(role)) {
            return null;
        }
        return !dead;
    }

    /** Shop order: Virus, then T-Virus for an original (not converted) Pathogen. / 商店顺序：病毒；原生病原体再加 T病毒。 */
    public static List<String> shopEntryIds(boolean converted) {
        return converted ? List.of(VIRUS_ENTRY_ID) : List.of(VIRUS_ENTRY_ID, T_VIRUS_ENTRY_ID);
    }

    /**
     * Hard cap behind {@code stock(1)}: stock is cached only for roles held at round start.
     * stock(1) 之外的硬上限：库存只为开局时的身份缓存。
     */
    public static boolean canBuyTVirus(boolean converted, int purchasedThisRound) {
        return !converted && purchasedThisRound < T_VIRUS_STOCK;
    }

    public enum VirusVerdict {
        OK,
        UNAVAILABLE,
        PATHOGEN_TARGET,
        ALREADY_CARRIER,
        OUT_OF_RANGE
    }

    /**
     * Virus use on a player. The user must be a living participant of an active round and not swallowed, whatever the
     * role (owner 2026-11-30: use never reads the role; whoever holds the Virus can use it); the target a living
     * participant. Pathogens and existing carriers are refused (Q9: not consumed). An infected non-carrier is
     * upgraded (Q9). Range is eye-to-hitbox with line of sight.
     * 对玩家使用病毒。使用者须为对局中存活且未被吞下的参与者，不论身份（所有者 2026-11-30：使用从不读取身份，谁持有病毒
     * 谁能用）；目标须为存活参与者。病原体与已带毒者被拒绝（Q9：不消耗）。已感染但未带毒的玩家可被升级（Q9）。距离按眼睛
     * 到碰撞箱计算，并需要视线。
     */
    public static VirusVerdict virusVerdict(boolean userIsLivingParticipant, boolean userSwallowed,
                                            boolean targetIsLivingParticipant, boolean targetSwallowed,
                                            boolean targetIsPathogen, boolean targetIsCarrier,
                                            double eyeToHitboxSquared, boolean lineOfSight,
                                            boolean factionAllows) {
        if (!userIsLivingParticipant || userSwallowed || !targetIsLivingParticipant || targetSwallowed
                || !factionAllows) {
            return VirusVerdict.UNAVAILABLE;
        }
        if (targetIsPathogen) {
            return VirusVerdict.PATHOGEN_TARGET;
        }
        if (targetIsCarrier) {
            return VirusVerdict.ALREADY_CARRIER;
        }
        if (eyeToHitboxSquared > VIRUS_RANGE * VIRUS_RANGE || !lineOfSight) {
            return VirusVerdict.OUT_OF_RANGE;
        }
        return VirusVerdict.OK;
    }

    /**
     * The Virus's sneeze sounds only when it gives the infection to someone who was not infected yet (owner
     * 2026-12-12: 「病原体商店购买的病毒应该只有传染到没有被传染的人才会发出喷嚏声」): upgrading an infected player into a
     * carrier is silent.
     * 病毒只在把感染带给尚未感染的人时才发出喷嚏声（所有者 2026-12-12）：把已感染的人升级为带毒者时不出声。
     */
    public static boolean sneezesOnInfection(boolean wasInfected) {
        return !wasInfected;
    }

    public enum PlatterVerdict {
        OK,
        UNAVAILABLE,
        EMPTY,
        ALREADY_LACED
    }

    /**
     * Virus on a food platter or drink tray (owner 2026-12-12: 「病毒现在可以放进餐盘里」). The user must be a living
     * participant of an active round and not swallowed, whatever the role (as for the Virus on a player); the platter
     * must hold something (as for Wathe's poison vial) and must not already carry a Virus.
     * 把病毒放进餐盘或饮品托盘（所有者 2026-12-12）。使用者须为对局中存活且未被吞下的参与者，不论身份（与对玩家使用相同）；
     * 餐盘里须有东西（与 Wathe 的毒药瓶相同），且尚未放过病毒。
     */
    public static PlatterVerdict platterVerdict(boolean userIsLivingParticipant, boolean userSwallowed,
                                                boolean platterEmpty, boolean alreadyLaced) {
        if (!userIsLivingParticipant || userSwallowed) {
            return PlatterVerdict.UNAVAILABLE;
        }
        if (platterEmpty) {
            return PlatterVerdict.EMPTY;
        }
        if (alreadyLaced) {
            return PlatterVerdict.ALREADY_LACED;
        }
        return PlatterVerdict.OK;
    }

    /**
     * Whether eating or drinking a virus-laced item makes the eater a carrier, as the Virus used on them would: an
     * active round, a living participant not swallowed, not a Pathogen and not already a carrier. Otherwise the virus on
     * the item is simply spent.
     * 吃喝带病毒的物品是否让食用者成为带毒者（与对其使用病毒相同）：对局进行中，食用者是存活且未被吞下的参与者，不是病原体，
     * 也尚未带毒。否则物品上的病毒直接失效。
     */
    public static boolean foodInfects(boolean active, boolean eaterIsLivingParticipant, boolean eaterSwallowed,
                                      boolean eaterIsPathogen, boolean eaterIsCarrier) {
        return active && eaterIsLivingParticipant && !eaterSwallowed && !eaterIsPathogen && !eaterIsCarrier;
    }

    /** One player the carrier could infect this check. / 本次判定中带毒者可能感染的一名玩家。 */
    public record SpreadCandidate(UUID id, double distanceSquared, boolean eligible, boolean visible) {
    }

    /**
     * Q2: the nearest eligible (living, uninfected, non-Pathogen, not swallowed) player in line of sight within
     * {@link #SPREAD_RANGE}, strictly closer like NoellesRoles' own infect; {@code null} when none (the check misses).
     * Ties go to the smaller UUID.
     * Q2：{@link #SPREAD_RANGE} 内、视线中最近的一名合格玩家（存活、未感染、非病原体、未被吞下），与 NoellesRoles 感染一样
     * 使用严格小于；没有时返回 {@code null}（本次落空）。距离相同时取较小的 UUID。
     */
    public static @Nullable UUID pickSpreadTarget(List<SpreadCandidate> candidates) {
        return pickNearest(candidates, SPREAD_RANGE);
    }

    /**
     * The Pathogen ability's target in the Pathogen Moment within one group of candidates (the players without the
     * Virus, or the carriers): the nearest eligible candidate in line of sight strictly within {@link #ABILITY_RANGE},
     * centre to centre, exactly as NoellesRoles' own infect picks; {@code null} when none. Ties go to the smaller UUID.
     * 病原时刻中病原体技能在一组候选者（未携带病毒者，或带毒者）里的目标：{@link #ABILITY_RANGE} 内（严格小于，按中心距离）视线中
     * 最近的一名合格者，与 NoellesRoles 自身的感染选取方式完全相同；没有时返回 {@code null}。距离相同时取较小的 UUID。
     */
    public static @Nullable UUID pickAbilityTarget(List<SpreadCandidate> candidates) {
        return pickNearest(candidates, ABILITY_RANGE);
    }

    /** What the ability key does to its target in the Pathogen Moment. / 病原时刻中技能键对目标做的事。 */
    public enum MomentAction {
        /** The target gets the shop Virus (becomes a carrier). / 目标获得商店病毒（成为带毒者）。 */
        GIVE_VIRUS,
        /** The carrier's Virus is detonated. / 引爆带毒者身上的病毒。 */
        DETONATE
    }

    /** One player in reach of the ability key in the Pathogen Moment. / 病原时刻中技能键够得到的一名玩家。 */
    public record MomentCandidate(UUID id, double distanceSquared, boolean eligible, boolean visible,
                                  boolean carrier) {
    }

    /** The ability key's target in the Pathogen Moment and what happens to it. / 病原时刻中技能键的目标及其结果。 */
    public record MomentTarget(UUID id, MomentAction action) {
    }

    /**
     * The ability key in the Pathogen Moment (owner 2026-12-14: 「会先给没有商店买的病毒的人上商店买的病毒，然后再引爆」):
     * first the nearest eligible player in sight and in range who does not carry the Virus gets it; only with no such
     * player in range is the nearest carrier detonated. Each group is picked by {@link #pickAbilityTarget}; {@code null}
     * when neither has anyone. The server and the client prompt both ask here, so they name the same player.
     * 病原时刻中的技能键（所有者 2026-12-14）：先让范围内视线中最近的一名未携带病毒的合格玩家带上病毒；范围内没有这样的玩家时才引爆
     * 最近的带毒者。两组各自按 {@link #pickAbilityTarget} 选取；两组都没有人时返回 {@code null}。服务端与客户端提示都在这里询问，
     * 因此指向同一名玩家。
     */
    public static @Nullable MomentTarget pickMomentTarget(List<MomentCandidate> candidates) {
        UUID uncarrying = pickAbilityTarget(momentGroup(candidates, false));
        if (uncarrying != null) {
            return new MomentTarget(uncarrying, MomentAction.GIVE_VIRUS);
        }
        UUID carrier = pickAbilityTarget(momentGroup(candidates, true));
        return carrier == null ? null : new MomentTarget(carrier, MomentAction.DETONATE);
    }

    private static List<SpreadCandidate> momentGroup(List<MomentCandidate> candidates, boolean carriers) {
        return candidates.stream()
                .filter(candidate -> candidate.carrier() == carriers)
                .map(candidate -> new SpreadCandidate(candidate.id(), candidate.distanceSquared(),
                        candidate.eligible(), candidate.visible()))
                .toList();
    }

    /**
     * The Pathogen's win, asked per other living player (owner 2026-12-14: 「胜利条件应该是让所有人感染商店买的病毒」): the
     * player counts once it carries the shop Virus; a plain infection (the ability's, or one a carrier passed on) does
     * not. A fellow Pathogen always counts, as it always counted as infected.
     * 病原体的胜利，对其他每名存活玩家逐一询问（所有者 2026-12-14）：该玩家携带商店病毒才算数；普通感染（技能造成的，或带毒者传染的）
     * 不算。病原体同伴始终算数，与此前始终视为已感染相同。
     */
    public static boolean countsTowardWin(boolean isPathogen, boolean isCarrier) {
        return isPathogen || isCarrier;
    }

    /**
     * Whether the Pathogen's compass passes over a player: outside the moment NoellesRoles' own answer (the infected),
     * in the moment (owner 2026-12-14: 「追踪改为追踪没有商店买的病毒的人」) whoever already counts toward the win.
     * 病原体的指针是否跳过某名玩家：时刻之外沿用 NoellesRoles 自己的回答（已感染者）；时刻中（所有者 2026-12-14）跳过已计入胜利的人。
     */
    public static boolean compassSkips(boolean moment, boolean infected, boolean isPathogen, boolean isCarrier) {
        return moment ? countsTowardWin(isPathogen, isCarrier) : infected;
    }

    private static @Nullable UUID pickNearest(List<SpreadCandidate> candidates, double range) {
        double best = range * range;
        UUID chosen = null;
        for (SpreadCandidate candidate : candidates) {
            if (!candidate.eligible() || !candidate.visible()) {
                continue;
            }
            // Equal distances go to the smaller UUID, so the client prompt and the server pick agree whatever order
            // their player lists come in. / 距离相同时取较小的 UUID，使客户端提示与服务端选择不受各自玩家列表顺序影响而一致。
            if (candidate.distanceSquared() < best
                    || (chosen != null && candidate.distanceSquared() == best && candidate.id().compareTo(chosen) < 0)) {
                best = candidate.distanceSquared();
                chosen = candidate.id();
            }
        }
        return chosen;
    }

    /** Countdown after one tick; at 0 the carrier checks and restarts at the full interval. / 每刻倒计时；归零时判定并重置。 */
    public static int nextSpreadCountdown(int countdown) {
        return countdown <= 1 ? SPREAD_INTERVAL_TICKS : countdown - 1;
    }

    public static boolean spreadsThisTick(int countdown) {
        return countdown <= 1;
    }

    public enum ReviveVerdict {
        OK,
        UNAVAILABLE,
        INVALID_BODY
    }

    /**
     * T-Virus on a corpse (Q5). The user must be a living participant of an active round and not swallowed, whatever
     * the role (owner 2026-12-01: use never reads the role; whoever holds the T-Virus can use it). The body must be a
     * real, visible, newest corpse of an online player who is in this round, dead, spectating (an active Wraith is dead
     * but not spectating) and not the user, and no Last Stand may own the death.
     * 对尸体使用 T病毒（Q5）。使用者须为对局中存活且未被吞下的参与者，不论身份（所有者 2026-12-01：使用从不读取身份，谁持有
     * T病毒谁能用）。尸体须为本局在线玩家的真实、可见、最新的尸体；该玩家已死亡、处于旁观（活跃冤魂虽已死亡但不在旁观）、
     * 不是使用者本人，且其死亡未被背水一战接管。
     */
    public static ReviveVerdict reviveVerdict(boolean userIsLivingParticipant, boolean userSwallowed,
                                              boolean ownerOnline, boolean ownerInRound, boolean ownerDead,
                                              boolean ownerSpectating, boolean ownerIsUser, boolean newestBody,
                                              boolean fakeBody, boolean hiddenBody, boolean lastStandOwnsDeath) {
        if (!userIsLivingParticipant || userSwallowed) {
            return ReviveVerdict.UNAVAILABLE;
        }
        if (!ownerOnline || !ownerInRound || !ownerDead || !ownerSpectating || ownerIsUser || !newestBody
                || fakeBody || hiddenBody || lastStandOwnsDeath) {
            return ReviveVerdict.INVALID_BODY;
        }
        return ReviveVerdict.OK;
    }

    /**
     * Colour a living Pathogen sees on a target, or {@code null} for no answer: a fellow Pathogen through walls at any
     * distance; a carrier in dark green with line of sight (plain infected keep NoellesRoles' lime).
     * 存活病原体看到目标的颜色，{@code null} 表示不作答：病原体同伴无视距离穿墙；带毒者需视线、深绿（普通感染者沿用
     * NoellesRoles 的亮绿）。
     */
    public static @Nullable Integer pathogenViewColor(boolean targetIsPathogen, boolean targetIsCarrier,
                                                      boolean lineOfSight) {
        if (targetIsPathogen) {
            return TEAMMATE_COLOR;
        }
        if (targetIsCarrier && lineOfSight) {
            return CARRIER_COLOR_FOR_PATHOGEN;
        }
        return null;
    }

    /**
     * Colour a living Toxicologist sees on a carrier with line of sight: purple when also poisoned, else green;
     * {@code null} otherwise (plain poison keeps NoellesRoles' Toxicologist colour).
     * 存活毒理学家在视线内看到带毒者的颜色：同时中毒为紫色，否则为绿色；其余情况为 {@code null}（单纯中毒沿用
     * NoellesRoles 毒理学家颜色）。
     */
    public static @Nullable Integer toxicologistViewColor(boolean targetIsCarrier, boolean targetPoisoned,
                                                          boolean lineOfSight) {
        if (!targetIsCarrier || !lineOfSight) {
            return null;
        }
        return targetPoisoned ? POISONED_CARRIER_COLOR : CARRIER_COLOR_FOR_TOXICOLOGIST;
    }

    /**
     * The Pathogen Moment quota (owner 2026-12-13, 「本局人数/6」): the round's roster size divided by 6, rounded down.
     * 病原时刻的名额（所有者 2026-12-13，「本局人数/6」）：本局总人数除以 6，向下取整。
     */
    public static int momentQuota(int rosterSize) {
        return Math.max(0, rosterSize) / MOMENT_QUOTA_DIVISOR;
    }

    /**
     * How many of the living non-Pathogens must be infected (「存活玩家人数-（本局人数/6）」), never below 0.
     * 存活的非病原体中需要被感染的人数（「存活玩家人数-（本局人数/6）」），不小于 0。
     */
    public static int momentInfectionGoal(int alive, int quota) {
        return Math.max(0, alive - quota);
    }

    /**
     * Whether the Pathogen Moment starts (owner 2026-12-13): at least {@code alive - quota} of the living non-Pathogens
     * are infected AND at least {@code quota} of them carry the shop Virus. Both counts are over the same living
     * non-Pathogens; the caller asks only during an ACTIVE round with a living Pathogen, once per round.
     * 病原时刻是否开始（所有者 2026-12-13）：存活的非病原体中至少 {@code alive - quota} 人被感染，并且至少 {@code quota}
     * 人携带商店病毒。两个计数都针对同一批存活的非病原体；调用方只在 ACTIVE 对局且有存活病原体时询问，每局一次。
     */
    public static boolean momentStarts(int alive, int infected, int carriers, int quota) {
        return infected >= alive - quota && carriers >= quota;
    }

    /**
     * The ability cooldown after a use: fixed {@link #MOMENT_COOLDOWN_TICKS} during the moment, else NoellesRoles'
     * player-count base.
     * 使用技能后的冷却：病原时刻中固定为 {@link #MOMENT_COOLDOWN_TICKS}，否则为 NoellesRoles 按人数给出的基础冷却。
     */
    public static int abilityCooldownTicks(boolean moment, int baseTicks) {
        return moment ? MOMENT_COOLDOWN_TICKS : baseTicks;
    }

    /**
     * The antidote may start on a target that is poisoned or carries the virus (Q3).
     * 解毒剂可以对中毒或带毒的目标使用（Q3）。
     */
    public static boolean antidoteCanTreat(boolean poisoned, boolean carrier) {
        return poisoned || carrier;
    }
}
