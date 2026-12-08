package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Random;
import java.util.UUID;

/**
 * The server half of the body conditions (owner 2026-12-01), registered once from {@code SparkDLC#registerBodyHealth}.
 * Everything here acts only on a player the conditions apply to ({@link BodyConditions#applies}: the body pool covers
 * the player, {@link BodyDamageService#applies}: health mode on for them and playing and alive, and no registered
 * exemption spares them); for anyone else the mirror effects are taken off and nothing else happens, so with health
 * mode off nothing changes (the stored state is kept, like the pool's, and resumes when it is switched on). An exempt
 * player the pool covers has the stored state cleared as well ({@link #reset}).
 *
 * <p>At the end of every server tick, after every older end-of-tick listener: first the wounds of the tick are rolled
 * ({@link BodyConditionWounds}, registered as the body pool's {@code BodyWoundListener}), then each online player is
 * ticked ({@link #tick}). Bleeding is per part: each bleeding part, in {@link BodyPart} order, first stops when it is
 * destroyed (at 0) or when its minor or moderate bleeding has run its self-stop time since that part's last bleeding
 * wound or the last lowering of its tier, else advances its own timer and, when its tier's interval is up, makes its
 * bleed tick: every non-destroyed part loses that part's tier's points, contained and asked of no rule
 * ({@link BodyDamageService#damageByCondition}), killing with {@link SparkDlcDeathReasons#BLEED_OUT} credited to that
 * part's stored player if online; while that kill runs its death cause ({@code DeathCause}, {@link #resolveDeath})
 * resolves to the part's cause as its weapon, and when the victim really died of it the part's {@link BleedOutDebt}
 * is paid, once (owner 2026-12-02, {@link #bleed}). Then pain (an impaired limb, a foot included, a destroyed stomach,
 * or a timed pain still owed, {@link BodyConditions#causePain}; not sedated), the continuous
 * pain counter, tremor (200 ticks of it, or Fear, not sedated), and last the mirror effects are reconciled: one
 * bleeding effect per tier that some part has, amplifier = the number of parts at that tier - 1, added or changed
 * only when they differ from what the player has, never re-added every tick (the one {@code broken_bone} counts the
 * arms, legs and feet that are fractured, destroyed or not, see {@link BodyConditionEffects}), and the leg, foot and
 * stomach penalties follow ({@link BodyConditionPenalties}; for anyone the pool does not cover they are taken off with
 * the mirror effects).
 * Sedated means the {@code sedation} or the {@code last_stand} effect; before pain is judged, a player whose effective
 * faction is the killers' or whose role is the Undercover is given an infinite {@code sedation} (owner 2026-12-04,
 * {@link BodyConditions#isSedatedBySide}), taken off again when that stops. Time cures only minor (15 s) and moderate
 * (60 s) bleeding of a part (owner 2026-12-01); heavy and catastrophic bleeding and fractures stay until treated
 * through {@link BodyConditions}. Wathe's {@code ResetPlayer} and a committed death clear everything.</p>
 *
 * 伤病状态的服务端部分（所有者 2026-12-01），由 {@code SparkDLC#registerBodyHealth} 注册一次。这里的一切只作用于伤病状态适用的
 * 玩家（{@link BodyConditions#applies}：部位血量池覆盖该玩家，即 {@link BodyDamageService#applies}：血量模式对其开启且在局中存活，
 * 并且没有已注册的豁免放过他）；对其他人只移除镜像效果，别的什么都不做，因此血量模式关闭时一切不变（保存的状态与血量池一样保留，
 * 开关重新打开后继续）。被血量池覆盖但被豁免的玩家，已保存的状态也会被清空（{@link #reset}）。
 *
 * <p>每个服务端刻结束时，排在所有更早的刻末监听器之后：先对本刻的伤口掷骰（{@link BodyConditionWounds}，注册为部位血量池的
 * {@code BodyWoundListener}），再逐个处理在线玩家（{@link #tick}）。出血按部位计：每个出血部位按 {@link BodyPart} 顺序，先在
 * 其已损毁（为 0）时，或其小流血 / 中等出血自该部位最近一次出血伤口或最近一次降级起已满自行止住时间时止住；否则推进它自己
 * 的计时，在其等级的间隔到时进行出血跳伤：每个未损毁的部位失去该部位等级的点数，受限写入且不询问任何规则
 * （{@link BodyDamageService#damageByCondition}），致死时以 {@link SparkDlcDeathReasons#BLEED_OUT} 击杀，记在该部位保存的
 * 玩家名下（若其在线）；该击杀执行期间其死因（{@code DeathCause}，{@link #resolveDeath}）以该部位的起因为武器，受害者真的因它而死时支付该部位的
 * {@link BleedOutDebt}，仅一次（所有者 2026-12-02，{@link #bleed}）。然后是疼痛（有受损的肢体，包括脚，或胃部损毁，或尚欠定时疼痛，{@link BodyConditions#causePain}；且未镇静）、
 * 持续疼痛计数、战栗（持续疼痛 200 刻或恐惧，且未镇静），
 * 最后核对镜像效果：每个有部位处于的等级一个出血效果，效果等级 = 处于该等级的部位数 - 1；只在与玩家现有效果不同时才添加或修改，
 * 绝不每刻重新添加（唯一的 {@code broken_bone} 统计已骨折的手臂、腿与脚（无论是否损毁），见 {@link BodyConditionEffects}），随后是
 * 腿部、脚部与胃部惩罚（{@link BodyConditionPenalties}；对血量池不覆盖的玩家，它们与镜像效果一起被移除）。
 * 镇静指拥有 {@code sedation} 或 {@code last_stand} 效果；在判断疼痛之前，有效阵营为杀手或身份为卧底的玩家会获得无限时长的
 * {@code sedation}（所有者 2026-12-04，{@link BodyConditions#isSedatedBySide}），条件不再成立时再移除。时间只会治愈部位的小流血（15 秒）与中等出血（60 秒）（所有者
 * 2026-12-01）；大出血、灾难性出血与骨折会一直保留，直到经由 {@link BodyConditions} 治疗。Wathe 的 {@code ResetPlayer} 与
 * 真正落定的死亡会清空一切。</p>
 */
public final class BodyConditionService {
    private static final BodyPart[] PARTS = BodyPart.values();
    private static final BodyConditionWounds WOUNDS = new BodyConditionWounds(new Random());
    private static boolean registered;
    /**
     * The bleed-out kill being carried out right now, or null: its victim and the cause of the part whose bleed tick
     * landed it. Server thread only. / 此刻正在执行的流血致死击杀，没有则为 null：受害者，以及落下这次出血跳伤的部位的起因。
     * 仅限服务端线程。
     */
    private static @Nullable BleedOut bleedingOut;

    private BodyConditionService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BodyDamageService.registerWoundListener(WOUNDS);
        ServerTickEvents.END_SERVER_TICK.register(BodyConditionService::endTick);
        ResetPlayer.EVENT.register(BodyConditionService::reset);
        KillPlayer.AFTER.register((victim, killer, deathReason) -> reset(victim));
    }

    private static void endTick(MinecraftServer server) {
        settleWounds();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            tick(player);
        }
    }

    /**
     * Rolls the wounds gathered since the last end of a server tick ({@link BodyConditionWounds#settle()}); the
     * first step of each end of tick.
     * 对上一个服务端刻结束以来汇总的伤口掷骰（{@link BodyConditionWounds#settle()}）；每个刻末的第一步。
     */
    public static void settleWounds() {
        WOUNDS.settle();
    }

    /**
     * One tick of {@code player}'s conditions (class comment); what the end of each server tick does for every
     * online player. / {@code player} 的伤病状态走过一刻（见类注释）；每个服务端刻结束时对每名在线玩家所做的事。
     */
    public static void tick(ServerPlayerEntity player) {
        tickConditions(player);
        // One packet for every part this tick changed (a bleed-out death has already sent its own from the reset).
        // 本刻改变的所有部位只发一个数据包（流血致死时，重置已发出它自己的数据包）。
        BodyConditionComponent.KEY.get(player).flushSync();
    }

    private static void tickConditions(ServerPlayerEntity player) {
        if (!BodyConditions.applies(player)) {
            // An exempt player the pool covers keeps nothing (BodyConditions#registerExemption); anyone else the pool
            // does not cover keeps the stored state, hidden, as before. / 被血量池覆盖但被豁免的玩家什么都不保留
            // （BodyConditions#registerExemption）；其他不被覆盖的人照旧保留已保存的状态，只是隐藏。
            if (BodyDamageService.applies(player)) {
                reset(player);
            } else {
                removeMirrorEffects(player);
            }
            return;
        }
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(player);
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        for (BodyPart part : PARTS) {
            int tier = condition.bleedingTier(part);
            if (tier <= 0) {
                continue;
            }
            // A destroyed part has nothing left to bleed; minor and moderate bleeding stop by themselves, checked
            // before the part's bleed tick of the same tick.
            // 损毁的部位已无血可流；小流血与中等出血会自行止住，在该部位同一刻的出血跳伤之前判断。
            if (body.health(part) <= 0
                    || BodyConditionRules.stopsBleeding(tier, condition.advanceBleedAge(part))) {
                condition.stopBleeding(part);
                continue;
            }
            if (condition.advanceBleedTimer(part) >= BodyConditionRules.bleedInterval(tier)) {
                condition.resetBleedTimer(part);
                bleed(player, condition, part, tier);
                if (!BodyConditions.applies(player)) {
                    removeMirrorEffects(player);
                    return;
                }
            }
        }
        reconcileSideSedation(player, condition, BodyConditions.isSedatedBySide(player));
        boolean sedated = BodyConditions.isSedated(player);
        int legs = impaired(condition, body, BodyPart.LEFT_LEG) + impaired(condition, body, BodyPart.RIGHT_LEG);
        int arms = impaired(condition, body, BodyPart.LEFT_ARM) + impaired(condition, body, BodyPart.RIGHT_ARM);
        int feet = impaired(condition, body, BodyPart.LEFT_FOOT) + impaired(condition, body, BodyPart.RIGHT_FOOT);
        // A timed pain (BodyConditions.causePain) counts down whether or not the player is sedated, so sedation only
        // hides it for its remaining ticks, as it hides the pain of a broken limb.
        // 定时疼痛（BodyConditions.causePain）无论是否镇静都会倒数，因此镇静只是在其剩余刻数内掩盖它，与掩盖骨折肢体的疼痛一样。
        boolean timedPain = condition.spendTimedPainTick();
        boolean pain = BodyConditionRules.inPain(legs + arms + feet, body.health(BodyPart.ABDOMEN) <= 0, timedPain,
                sedated);
        int painTicks = BodyConditionRules.painTicksAfter(condition.painTicks(), pain);
        condition.setPainTicks(painTicks);
        boolean tremor = BodyConditionRules.trembles(painTicks,
                player.hasStatusEffect(BodyConditionEffects.fear()), sedated);

        int[] partsAtTier = new int[BodyConditionRules.MAX_BLEEDING_TIER + 1];
        for (BodyPart part : PARTS) {
            partsAtTier[condition.bleedingTier(part)]++;
        }
        for (int each = 1; each <= BodyConditionRules.MAX_BLEEDING_TIER; each++) {
            reconcile(player, BodyConditionEffects.bleeding(each), partsAtTier[each] - 1);
        }
        reconcile(player, BodyConditionEffects.pain(), pain ? 0 : -1);
        reconcile(player, BodyConditionEffects.tremor(), tremor ? 0 : -1);
        // The fracture mirror shows fractures only, destroyed or not (owner 2026-12-05: the fracture moodle must not
        // vanish when its limb is destroyed); a destroyed limb or foot that is not fractured is shown by its part going
        // dark, like the stomach, and still counts as impaired for everything above and below. One effect for every
        // fractured arm, leg and foot (owner 2026-12-04).
        // 骨折镜像只显示骨折，无论是否损毁（所有者 2026-12-05：肢体损毁后骨折 moodle 不能消失）；未骨折的损毁肢体或脚由其部位
        // 变暗来显示（与胃部相同），在上下文的各项规则里仍算受损。骨折的手臂、腿与脚共用一个效果（所有者 2026-12-04）。
        int shownFractures = 0;
        for (BodyPart part : PARTS) {
            if (BodyConditionRules.isLimb(part)) {
                shownFractures += shownFracture(condition, part);
            }
        }
        reconcile(player, BodyConditionEffects.brokenBone(), shownFractures - 1);
        BodyConditionPenalties.tick(player, condition, legs, feet, sedated);
    }

    /**
     * The bleed tick of {@code source} at {@code tier}: every part that is not destroyed loses the tier's points,
     * credited to {@code source}'s stored player. When that leaves the pool lethal the kill is
     * {@code sparkdlc:bleed_out} (the death keeps that reason: its own Prophecy group), and it is {@code source}, the
     * part whose tick landed the lethal damage, that decides everything about it, whatever else bleeds: its credit
     * is the killer, its cause is the weapon its death cause resolves to while the kill runs ({@link #resolveDeath}, so
     * a kill listener that asks for a knife's or a gun's kill sees one), and its {@link BleedOutDebt} is paid right after,
     * only when the victim really died of this tick ({@link AttackOutcome#victimDied}) and the killer is the very
     * player who landed the hit. A kill that was taken back or turned into something else pays nothing and keeps the
     * debt for as long as the part goes on bleeding; a death clears the whole component, so nothing is paid twice.
     * {@code source} 在 {@code tier} 下的出血跳伤：每个未损毁的部位失去该等级的点数，记在 {@code source} 保存的玩家名下。血量池
     * 因此致死时，击杀为 {@code sparkdlc:bleed_out}（死因保持不变：它有自己的预言分组），并且无论还有哪些部位在出血，都由
     * {@code source}——落下致命伤害的那次跳伤所属的部位——决定这次击杀的一切：它的归属是击杀者，它的起因是击杀执行期间
     * 其死因解析出的武器（{@link #resolveDeath}，因此询问刀杀或枪杀的击杀监听器能看到），它的 {@link BleedOutDebt} 紧随其后
     * 支付，且只在受害者真的因这次跳伤而死（{@link AttackOutcome#victimDied}）、击杀者正是落下那一击的同一名玩家时支付。被
     * 取消或被转化为别的结果的击杀不支付任何后果，并在该部位继续出血期间保留这笔欠下的后果；死亡会清空整个组件，因此不会支付两次。
     */
    private static void bleed(ServerPlayerEntity player, BodyConditionComponent condition, BodyPart source, int tier) {
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        int[] points = new int[PARTS.length];
        int each = BodyConditionRules.bleedPoints(tier);
        for (BodyPart part : PARTS) {
            points[part.ordinal()] = body.health(part) > 0 ? each : 0;
        }
        // Read before the kill: a committed death clears the component. / 在击杀之前读取：落定的死亡会清空组件。
        ServerPlayerEntity killer = credited(player, condition.credit(source));
        BleedOutDebt debt = condition.debt(source);
        BleedOut outer = bleedingOut;
        bleedingOut = new BleedOut(player, condition.cause(source));
        AttackOutcome outcome;
        try {
            outcome = BodyDamageService.damageByCondition(player, points, killer, SparkDlcDeathReasons.BLEED_OUT);
        } finally {
            bleedingOut = outer;
        }
        if (debt != null && killer != null && killer == debt.attacker() && outcome.victimDied(player)) {
            debt.pay();
        }
    }

    /**
     * The death reason of the wound behind a death of {@code victim}: for the bleed-out kill being carried out right
     * now on that victim ({@code deathReason} is {@code sparkdlc:bleed_out}) the death reason of the hit whose bleeding
     * killed, when that is known; for every other death, and for a bleeding loaded from a save older than the cause,
     * {@code deathReason} itself. Read through {@link #resolveDeath}: a consumer that judges by weapon reads
     * {@code DeathCause.of(victim, reason).weapon()} (owner ruling 5, 2026-12-03).
     * {@code victim} 的一次死亡背后那处伤口的死因：对此刻正在该受害者身上执行的流血致死击杀（{@code deathReason} 为
     * {@code sparkdlc:bleed_out}），它是其出血致死的那一击的死因（已知时）；对其他任何死亡，以及从早于“起因”的存档读入的出血，它就是
     * {@code deathReason} 本身。经 {@link #resolveDeath} 读取：按武器判定的消费方读取 {@code DeathCause.of(victim, reason).weapon()}
     * （所有者裁决 5，2026-12-03）。
     */
    static Identifier woundReason(ServerPlayerEntity victim, Identifier deathReason) {
        BleedOut current = bleedingOut;
        return current != null && current.victim() == victim && current.cause() != null
                && SparkDlcDeathReasons.BLEED_OUT.equals(deathReason) ? current.cause() : deathReason;
    }

    /** See {@link BodyConditions#oweOnBleedOut(BodyHit, Runnable)}. / 见 {@link BodyConditions#oweOnBleedOut(BodyHit, Runnable)}。 */
    static void owe(BodyHit hit, Runnable consequence) {
        WOUNDS.owe(hit, consequence);
    }

    /**
     * The death cause of a condition's kill (registered with {@code attack.api.DeathCause} from
     * {@code SparkDLC#registerBodyHealth}): inside the kill of a condition's damage on {@code victim} with that
     * condition's own reason, a bleed-out resolves to the death reason of the hit whose bleeding killed (its cause,
     * {@link #woundReason}; the bleed-out itself for a cause loaded from an older save), credited to the
     * part's stored player, and any other condition to itself; null for every other death.
     * 伤病状态击杀的死因（在 {@code SparkDLC#registerBodyHealth} 中向 {@code attack.api.DeathCause} 注册）：在 {@code victim}
     * 所受伤病伤害、以该伤病自身死因执行的击杀之内，流血致死解析为其出血致死的那一击的死因（其起因，
     * {@link #woundReason}；从更早存档读入的起因则为流血致死本身），记在该部位保存的玩家名下，其他伤病解析为其自身；
     * 其余一切死亡为 null。
     */
    public static @Nullable DeathCause resolveDeath(ServerPlayerEntity victim, Identifier reason,
                                                    @Nullable Attack attack) {
        if (!(attack instanceof BodyHit hit) || !hit.condition() || hit.victim() != victim
                || !hit.deathReason().equals(reason)) {
            return null;
        }
        if (SparkDlcDeathReasons.BLEED_OUT.equals(reason)) {
            return new DeathCause(reason, woundReason(victim, reason), hit.killer(), DeathCause.Kind.BLED_OUT);
        }
        return new DeathCause(reason, reason, hit.killer(), DeathCause.Kind.CONDITION);
    }

    private record BleedOut(ServerPlayerEntity victim, @Nullable Identifier cause) {
    }

    /** The credited player while online and not the victim, else null. / 被记名的玩家（在线且不是受害者本人时），否则为 null。 */
    private static @Nullable ServerPlayerEntity credited(ServerPlayerEntity victim, @Nullable UUID credit) {
        if (credit == null || victim.getServer() == null) {
            return null;
        }
        ServerPlayerEntity killer = victim.getServer().getPlayerManager().getPlayer(credit);
        return killer == victim ? null : killer;
    }

    /** 1 when the limb is fractured or destroyed (the two count once), else 0. / 肢体骨折或损毁时为 1（两者只计一次），否则为 0。 */
    static int impaired(BodyConditionComponent condition, BodyHealthComponent body, BodyPart limb) {
        return condition.isFractured(limb) || body.health(limb) <= 0 ? 1 : 0;
    }

    /**
     * 1 when the limb's fracture is shown by its mirror effect: fractured, whether destroyed or not (owner
     * 2026-12-05; until then a destroyed limb hid its fracture until restored), else 0.
     * 肢体的骨折由镜像效果显示时为 1：已骨折，无论是否损毁（所有者 2026-12-05；此前损毁的肢体在恢复之前隐藏其骨折），否则为 0。
     */
    static int shownFracture(BodyConditionComponent condition, BodyPart limb) {
        return condition.isFractured(limb) ? 1 : 0;
    }

    /**
     * Server only: clears {@code player}'s conditions and takes the mirror effects off; Wathe's {@code ResetPlayer}
     * and a committed death call it. / 仅服务端：清空 {@code player} 的伤病状态并移除镜像效果；由 Wathe 的
     * {@code ResetPlayer} 与真正落定的死亡调用。
     */
    public static void reset(ServerPlayerEntity player) {
        BodyConditionComponent.KEY.get(player).clear();
        removeMirrorEffects(player);
    }

    /**
     * Gives {@code player} the mirror {@code effect} at {@code amplifier} (infinite, no particles, with its HUD icon),
     * or takes it off for a negative amplifier; touches nothing when the player already has exactly that. An instance
     * at the right level that lacks its icon gets it back in place (vanilla's {@code StatusEffectInstance#upgrade}),
     * sent to the client again, with no moment without the effect.
     * 给予 {@code player} 等级为 {@code amplifier} 的镜像效果 {@code effect}（无限时长、无粒子、显示 HUD 图标），等级为负时移除；
     * 玩家已经恰好拥有它时不做任何事。等级正确但缺少图标的实例会就地取回图标（原版 {@code StatusEffectInstance#upgrade}）并重新
     * 发送给客户端，期间效果不会消失。
     */
    private static void reconcile(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect, int amplifier) {
        StatusEffectInstance current = player.getStatusEffect(effect);
        if (amplifier < 0) {
            if (current != null) {
                player.removeStatusEffect(effect);
            }
            return;
        }
        boolean sameLevel = current != null && current.getAmplifier() == amplifier && current.isInfinite();
        if (sameLevel && current.shouldShowIcon()) {
            return;
        }
        if (current != null && !sameLevel) {
            // A lower amplifier would only be stored as a hidden effect under the higher one.
            // 更低的等级只会被存为更高等级之下的隐藏效果。
            player.removeStatusEffect(effect);
        }
        player.addStatusEffect(new StatusEffectInstance(effect, StatusEffectInstance.INFINITE, amplifier, false,
                false, true));
    }

    /**
     * Keeps the infinite {@code sedation} of a player whose side is always sedated (owner 2026-12-04,
     * {@link BodyConditions#isSedatedBySide}), given with no particles and its icon like a mirror effect; a shorter
     * sedation already there is replaced by it. When the side no longer grants it, only the sedation this gave is taken
     * off, and only while it is still infinite, so an item's or {@code /effect}'s sedation stays.
     * 保持始终镇静的一方的玩家身上无限时长的 {@code sedation}（所有者 2026-12-04，{@link BodyConditions#isSedatedBySide}），
     * 与镜像效果一样无粒子并显示图标；已有的较短镇静会被它取代。该方不再给予时，只移除由这里给予且仍为无限时长的镇静，因此来自
     * 物品或 {@code /effect} 的镇静会保留。
     */
    private static void reconcileSideSedation(ServerPlayerEntity player, BodyConditionComponent condition,
                                              boolean side) {
        if (side) {
            reconcile(player, BodyConditionEffects.sedation(), 0);
            condition.setSideSedation(true);
            return;
        }
        if (condition.sideSedation()) {
            condition.setSideSedation(false);
            StatusEffectInstance current = player.getStatusEffect(BodyConditionEffects.sedation());
            if (current != null && current.isInfinite()) {
                player.removeStatusEffect(BodyConditionEffects.sedation());
            }
        }
    }

    private static void removeMirrorEffects(ServerPlayerEntity player) {
        reconcileSideSedation(player, BodyConditionComponent.KEY.get(player), false);
        for (int tier = 1; tier <= BodyConditionRules.MAX_BLEEDING_TIER; tier++) {
            reconcile(player, BodyConditionEffects.bleeding(tier), -1);
        }
        reconcile(player, BodyConditionEffects.pain(), -1);
        reconcile(player, BodyConditionEffects.tremor(), -1);
        reconcile(player, BodyConditionEffects.brokenBone(), -1);
        BodyConditionPenalties.remove(player);
    }
}
