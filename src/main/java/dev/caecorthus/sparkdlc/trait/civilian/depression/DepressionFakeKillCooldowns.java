package dev.caecorthus.sparkdlc.trait.civilian.depression;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.condition.WoundFacts;
import dev.caecorthus.sparkdlc.trait.effective.death.EffectiveDeathConsequenceRules;
import dev.caecorthus.sparkdlc.mixin.cooldown.ItemCooldownEntryAccessor;
import dev.caecorthus.sparkdlc.mixin.cooldown.ItemCooldownManagerAccessor;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.game.GameConstants;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * A weapon whose hit starts a Depression fake death keeps at most 20% of its original cooldown.
 * Only item cooldowns count; skill cooldowns are out of scope. Weapons with their own cooldown state
 * (the ceremonial sword) apply the same rule through SparkTraitsApi.
 * 击中后触发抑郁假死的武器最多只保留原本冷却的 20%。只处理物品冷却，技能冷却不算；
 * 自带冷却状态的武器（仪礼剑）通过 SparkTraitsApi 套用同一规则。
 */
public final class DepressionFakeKillCooldowns {
    public static final int COOLDOWN_PERCENT = 20;
    private static final Identifier FLUSH_PHASE = SparkDLC.id("depression_fake_kill_cooldowns");
    /**
     * Weapons whose cooldown started before a tick-time kill (thrown, marked, pushed or injected earlier), by death reason
     * (the death cause's weapon: for a bleed-out, the reason of the hit that wounded, when the wound's item is unknown).
     * Wathe grenades, Niko repeat shots and fire-poker falls name their weapon through {@link #withWeaponHint};
     * a fall alone names nothing, since Wathe credits any last attacker.
     * tick 中发生的击杀所对应、冷却更早就已开始的武器（投掷、标记、推击或注射），按死亡原因查找（死因的武器：流血致死在伤口的物品
     * 未知时，取造成伤口那一击的死因）；
     * Wathe 手雷、Niko 连射和烧火棍坠车通过 {@link #withWeaponHint} 直接指明武器；
     * 单纯坠车不指明武器，因为 Wathe 会把任意最后攻击者记为凶手。
     * The weapons are the mod's own items, read through their getters when a kill is handled (this map is built at
     * class load, which may precede item registration).
     * 这些武器都是本模组自己的物品，在处理击杀时才经其 getter 读取（此表在类加载时构建，可能早于物品注册）。
     */
    private static final Map<Identifier, List<Supplier<Item>>> DELAYED_WEAPONS = Map.of(
            GameConstants.DeathReasons.GRENADE, List.of(SparkDlcItems::m67),
            GameConstants.DeathReasons.KNIFE, List.of(SparkDlcItems::featherBlade),
            Identifier.of("noellesroles", "bodyguard_sacrifice"), List.of(SparkDlcItems::featherBlade),
            SparkDlcDeathReasons.NINJA_SHURIKEN_KILL, List.of(SparkDlcItems::ninjaShuriken),
            // The Witch Maiden's crimson skull kills in its own tick; the Gohei's cooldown started at the left click.
            // 巫女的赤色凋灵之首在自身 tick 中击杀；凋灵御币的冷却在左键时就已开始。
            SparkDlcDeathReasons.CRIMSON_WITHER_SKULL, List.of(SparkDlcItems::witherGohei)
    );
    private static final Identifier POISON_NEEDLE = Identifier.of("noellesroles", "poison_needle");
    private static final ThreadLocal<Item> WEAPON_HINT = new ThreadLocal<>();
    private static final ThreadLocal<ThreatWeapon> THREAT_WEAPON_HINT = new ThreadLocal<>();
    private static final Map<UUID, FakeKills> pendingFakeKills = new HashMap<>();
    /** Length of each item's latest ordinary cooldown write; exact rewrites keep it. 每件物品最近一次普通冷却写入的时长；精确改写不改变它。 */
    private static final Map<UUID, Map<Item, OriginalCooldown>> originalCooldowns = new HashMap<>();
    /**
     * Server phase: the world/player tick and every server task (one packet) each get their own number,
     * so a write only counts when it happens after the fake death within the same phase.
     * 服务器阶段编号：世界/玩家 tick 与每个服务器任务（一个数据包）各自独立，
     * 只有在同一阶段内、假死之后发生的冷却写入才会被计入。
     */
    private static long phase;
    private static int taskDepth;
    private static boolean registered;
    /**
     * The weapon item of each wound on the pool, judged when it was dealt ({@link #weaponAtWound}), for a kill that
     * comes later than its attack (a bleed-out): the hand that wounded is long empty or busy by then.
     * 血量池上每处伤口的武器物品，在伤口落下时判定（{@link #weaponAtWound}），供晚于其攻击的击杀（流血致死）使用：届时造成伤口
     * 的那只手早已空了或在做别的事。
     */
    private static @Nullable WoundFacts<Item> woundWeapons;

    private DepressionFakeKillCooldowns() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // A wound listener only records; its place among the wound listeners does not matter.
        // 伤口监听器只做记录；它在伤口监听器中的位置无关紧要。
        woundWeapons = WoundFacts.register(DepressionFakeKillCooldowns::weaponAtWound);
        ServerTickEvents.START_SERVER_TICK.register(server -> phase++);
        // After every default-phase listener, so END-tick kills (e.g. role dashes) are applied in the same tick.
        // 排在所有默认阶段监听之后，使 END tick 中的击杀（如职业冲刺）在同一 tick 内生效。
        ServerTickEvents.END_SERVER_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, FLUSH_PHASE);
        ServerTickEvents.END_SERVER_TICK.register(FLUSH_PHASE, server -> {
            flushAll(server);
            phase++;
        });
    }

    /** Rounds up so any real cooldown keeps at least one tick. 向上取整，原本有冷却时至少保留 1 tick。 */
    public static int discountedTicks(int originalTicks) {
        if (originalTicks <= 0) {
            return 0;
        }
        return (int) (((long) originalTicks * COOLDOWN_PERCENT + 99L) / 100L);
    }

    /**
     * The weapon may be ready at most 20% of its original cooldown after the kill tick; never lengthened.
     * 武器最迟在击杀 tick 后原冷却的 20% 时就绪；只缩短，不延长。
     */
    public static int shortenedEndTick(int startTick, int endTick, int killTick, int originalTicks) {
        return Math.min(endTick, Math.max(startTick, killTick) + discountedTicks(originalTicks));
    }

    /**
     * A kill site that names its weapon wins. A kill from the attacker's own action counts only the cooldown that
     * action wrote to a held item; a kill during the tick used its weapon earlier, so the death reason names it.
     * 击杀处直接指明的武器优先；攻击者自身操作造成的击杀只计该操作写给手持物品的冷却；
     * tick 中发生的击杀说明武器更早已使用，按死亡原因确定。
     */
    public static <T> Set<T> weaponsForKill(@Nullable T hint, boolean direct, Set<T> written, Set<T> held, Set<T> delayed) {
        if (hint != null) {
            return Set.of(hint);
        }
        if (!direct) {
            return delayed;
        }
        Set<T> struck = new LinkedHashSet<>(written);
        struck.retainAll(held);
        return struck;
    }

    /**
     * The original length survives exact rewrites (Last Escape halving, earlier discounts) of the same cooldown.
     * 同一段冷却经过精确改写（绝处逢生减半、先前的缩短）后仍保留原时长。
     */
    public static int originalTicks(int startTick, int endTick, int recordedStart, int recordedLength) {
        return isWithin(new OriginalCooldown(recordedStart, recordedLength), startTick, endTick)
                ? recordedLength : endTick - startTick;
    }

    private static boolean isWithin(OriginalCooldown original, int startTick, int endTick) {
        return original.lengthTicks() > 0
                && original.startTick() <= startTick
                && endTick <= original.startTick() + original.lengthTicks();
    }

    /**
     * Names the weapon for a kill that happens away from the attacker's hands (a landing grenade, a scheduled shot).
     * 为不在攻击者手中发生的击杀（手雷落地、延迟射击）指明武器。
     */
    public static void withWeaponHint(Item weapon, Runnable kill) {
        Item previous = WEAPON_HINT.get();
        WEAPON_HINT.set(weapon);
        try {
            kill.run();
        } finally {
            if (previous == null) WEAPON_HINT.remove();
            else WEAPON_HINT.set(previous);
        }
    }

    /** Adds an exact source for threat settlement while preserving existing fake-death attribution.
     *  为威胁击杀结算记录确切武器，并保留既有假死归因。 */
    public static void withThreatWeaponHint(Item weapon, ServerPlayerEntity actor, ServerPlayerEntity victim,
                                            Runnable kill) {
        ThreatWeapon previous = THREAT_WEAPON_HINT.get();
        THREAT_WEAPON_HINT.set(new ThreatWeapon(weapon, actor, victim));
        try {
            kill.run();
        } finally {
            if (previous == null) THREAT_WEAPON_HINT.remove();
            else THREAT_WEAPON_HINT.set(previous);
        }
    }

    /**
     * Called inside the kill ({@code KillPlayer.BEFORE}). The death is judged by its cause ({@link DeathCause}): a
     * bleed-out is the kill of the weapon that wounded, whose item is the one the wound was dealt with.
     * 在击杀之内调用（{@code KillPlayer.BEFORE}）。按死因评判这次死亡（{@link DeathCause}）：流血致死是造成伤口的武器的击杀，其物品
     * 就是落下那处伤口时所用的物品。
     */
    public static void onFakeDeathStarted(ServerPlayerEntity attacker, ServerPlayerEntity victim, Identifier deathReason) {
        DeathCause cause = DeathCause.of(victim, deathReason);
        Identifier weapon = cause.weapon();
        boolean poisonedByNeedle = GameConstants.DeathReasons.POISON.equals(weapon)
                && Noellesroles.POISON_SOURCE_NEEDLE.equals(EffectiveDeathConsequenceRules.peekPoisonSource(victim.getUuid()));
        Item hint = WEAPON_HINT.get();
        if (hint == null) {
            hint = woundWeapon(victim, cause);
        }
        queueKill(attacker, weapon, poisonedByNeedle, false, hint, cause.ofCondition());
    }

    /** Track the actual weapon through the same attack scope, then halve its remaining cooldown. Called inside the
     *  kill (its TAIL); a bleed-out is judged as the kill of the weapon that wounded ({@link DeathCause}).
     *  在同一攻击作用域追踪实际使用的武器，随后将其剩余冷却减半。在击杀之内（其 TAIL）调用；流血致死按造成伤口的武器的击杀
     *  评判（{@link DeathCause}）。 */
    public static void onThreatKilled(ServerPlayerEntity attacker, ServerPlayerEntity victim, Identifier deathReason,
                                      boolean poisonedByNeedle) {
        DeathCause cause = DeathCause.of(victim, deathReason);
        queueKill(attacker, cause.weapon(), poisonedByNeedle, true, weaponHint(attacker, victim, cause),
                cause.ofCondition());
    }

    /** Only an explicit weapon or the wound's item, never a later held stack. / 只看明确指定的武器或伤口记录，不猜测事后手持物。 */
    public static @Nullable Item weaponHint(ServerPlayerEntity attacker, ServerPlayerEntity victim, DeathCause cause) {
        Item hint = WEAPON_HINT.get();
        ThreatWeapon weapon = THREAT_WEAPON_HINT.get();
        if (hint == null && weapon != null && weapon.actor() == attacker && weapon.victim() == victim) {
            hint = weapon.item();
        }
        if (hint == null) {
            hint = woundWeapon(victim, cause);
        }
        if (hint == null && GameConstants.DeathReasons.GUN.equals(cause.weapon())) {
            hint = dev.caecorthus.sparkdlc.trait.civilian.police.GunShotCycles.currentWeapon(attacker);
        }
        return hint;
    }

    /**
     * The item a wound on the pool was dealt with, as the kill sites name it (a named weapon, a threat weapon of this
     * attacker and victim, the gun of the shot cycle running), else the attacker's main hand when the attacker struck
     * with it himself (the damage source is the attacker, not a projectile); null when none is known.
     * 血量池上一处伤口所用的物品，按击杀处指明武器的方式确定（指明的武器、该攻击者对该受害者的威胁武器、正在进行的射击循环的枪），
     * 否则在攻击者亲手出击时（伤害来源就是攻击者本人，而非投射物）取其主手物品；都不知道时为 null。
     */
    private static @Nullable Item weaponAtWound(BodyHit hit) {
        ServerPlayerEntity attacker = hit.killer();
        if (attacker == null) {
            return null;
        }
        Item hint = WEAPON_HINT.get();
        ThreatWeapon threat = THREAT_WEAPON_HINT.get();
        if (hint == null && threat != null && threat.actor() == attacker && threat.victim() == hit.victim()) {
            hint = threat.item();
        }
        if (hint == null) {
            hint = dev.caecorthus.sparkdlc.trait.civilian.police.GunShotCycles.currentWeapon(attacker);
        }
        if (hint == null && hit.source().getSource() == attacker && !attacker.getMainHandStack().isEmpty()) {
            hint = attacker.getMainHandStack().getItem();
        }
        return hint;
    }

    /** The weapon item of the wound behind a later death, else null. / 晚于攻击的死亡背后那处伤口的武器物品，否则为 null。 */
    private static @Nullable Item woundWeapon(ServerPlayerEntity victim, DeathCause cause) {
        WoundFacts<Item> facts = woundWeapons;
        return facts == null ? null : facts.atAttack(victim, cause);
    }

    private static void queueKill(ServerPlayerEntity attacker, Identifier deathReason, boolean poisonedByNeedle,
                                  boolean threat, @Nullable Item hint, boolean afterItsAttack) {
        FakeKills fakeKills = pendingFakeKills.get(attacker.getUuid());
        if (fakeKills != null && fakeKills.phase != phase) {
            pendingFakeKills.remove(attacker.getUuid());
            apply(attacker, fakeKills);
            fakeKills = null;
        }
        if (fakeKills == null) {
            fakeKills = new FakeKills(phase);
            pendingFakeKills.put(attacker.getUuid(), fakeKills);
        }
        // A kill later than its attack (a bleed-out) is never the attacker's own action of this phase: its weapon is
        // the wound's, or the one its reason names. / 晚于其攻击的击杀（流血致死）绝不是攻击者本阶段的操作：其武器是伤口的
        // 武器，或由其死因指明的武器。
        fakeKills.kills.add(new FakeKill(deathReason, hint, heldItems(attacker), poisonedByNeedle,
                taskDepth > 0 && !afterItsAttack, managerTick(attacker), threat));
    }

    /**
     * Called for every ordinary server cooldown write (exact rewrites excluded).
     * 每次普通的服务端冷却写入都会调用（不含精确改写）。
     */
    public static void recordWrite(ServerPlayerEntity owner, Item item) {
        ItemCooldownManagerAccessor manager = (ItemCooldownManagerAccessor) owner.getItemCooldownManager();
        if (manager.sparkdlc$getEntries().get(item) instanceof ItemCooldownEntryAccessor cooldown) {
            int start = cooldown.sparkdlc$getStartTick();
            int end = cooldown.sparkdlc$getEndTick();
            Map<Item, OriginalCooldown> originals = originalCooldowns.computeIfAbsent(owner.getUuid(), uuid -> new HashMap<>());
            OriginalCooldown previous = originals.get(item);
            // A write that only shortens the running cooldown (e.g. NoellesRoles vodka) keeps its original length.
            // 仅缩短当前冷却的写入（如 NoellesRoles 伏特加）保留原冷却时长。
            if (previous == null || !isWithin(previous, start, end)) {
                originals.put(item, new OriginalCooldown(start, end - start));
            }
        }
        FakeKills fakeKills = pendingFakeKills.get(owner.getUuid());
        if (fakeKills != null && fakeKills.phase == phase) {
            fakeKills.written.add(item);
        }
    }

    /** Each server task (one received packet) is its own phase. 每个服务器任务（一个收到的数据包）是独立阶段。 */
    public static void beginServerTask() {
        taskDepth++;
        phase++;
    }

    /**
     * Applies the fake deaths this packet caused as soon as it has been handled, before anything else can write.
     * 数据包处理完毕后立即处理其造成的假死，避免之后的其他写入混入。
     */
    public static void endServerTask(MinecraftServer server) {
        try {
            // Runs after every received packet; there is almost never a pending fake kill to settle.
            // 每个收到的数据包后都会执行；几乎总是没有待结算的假死。
            if (pendingFakeKills.isEmpty()) {
                return;
            }
            for (UUID uuid : Set.copyOf(pendingFakeKills.keySet())) {
                FakeKills fakeKills = pendingFakeKills.get(uuid);
                if (fakeKills.phase == phase) {
                    pendingFakeKills.remove(uuid);
                    ServerPlayerEntity attacker = server.getPlayerManager().getPlayer(uuid);
                    if (attacker != null) {
                        safelyApply(attacker, fakeKills);
                    }
                }
            }
        } finally {
            phase++;
            taskDepth = Math.max(0, taskDepth - 1);
        }
    }

    /** Opaque marker of the attacker's pending fake kills, taken before a known attack handler runs. */
    public static @Nullable Object pendingFakeKill(ServerPlayerEntity attacker) {
        FakeKills pending = pendingFakeKills.get(attacker.getUuid());
        return pending == null ? null : new Pending(pending, pending.kills.size());
    }

    /**
     * Applies right after the gun handler when it started a fake death, so gun-cycle listeners see the discount.
     * 枪械处理触发假死时在其结束后立即生效，使枪械循环监听者读到缩短后的冷却。
     */
    public static void flushStartedSince(ServerPlayerEntity attacker, @Nullable Object before) {
        FakeKills fakeKills = pendingFakeKills.get(attacker.getUuid());
        if (fakeKills != null && (!(before instanceof Pending pending)
                || pending.kills() != fakeKills || pending.count() != fakeKills.kills.size())) {
            pendingFakeKills.remove(attacker.getUuid());
            apply(attacker, fakeKills);
        }
    }

    public static void flushAll(MinecraftServer server) {
        if (pendingFakeKills.isEmpty()) {
            return;
        }
        for (UUID uuid : Set.copyOf(pendingFakeKills.keySet())) {
            FakeKills fakeKills = pendingFakeKills.remove(uuid);
            ServerPlayerEntity attacker = server.getPlayerManager().getPlayer(uuid);
            if (attacker != null) {
                safelyApply(attacker, fakeKills);
            }
        }
    }

    public static void clear() {
        pendingFakeKills.clear();
        originalCooldowns.clear();
    }

    /**
     * Runs outside vanilla's per-task error handling, so a failure must not take the server tick down with it.
     * 在原版逐任务的异常处理之外运行，失败不能拖垮服务器 tick。
     */
    private static void safelyApply(ServerPlayerEntity attacker, FakeKills fakeKills) {
        try {
            apply(attacker, fakeKills);
        } catch (RuntimeException | LinkageError exception) {
            SparkDLC.LOGGER.warn("Failed to shorten Depression fake-kill weapon cooldowns", exception);
        }
    }

    private static void apply(ServerPlayerEntity attacker, FakeKills fakeKills) {
        Map<Item, Integer> killTicks = new LinkedHashMap<>();
        Map<Item, Integer> threatKills = new LinkedHashMap<>();
        for (FakeKill kill : fakeKills.kills) {
            Set<Item> delayed = delayedWeapons(kill);
            boolean direct = kill.direct() && !(kill.threat() && kill.poisonedByNeedle());
            Set<Item> weapons = weaponsForKill(kill.hint(), direct, fakeKills.written, kill.held(), delayed);
            for (Item weapon : weapons) {
                if (kill.threat()) threatKills.merge(weapon, 1, Integer::sum);
                else killTicks.merge(weapon, kill.killTick(), Math::min);
            }
        }
        // The ceremonial sword keeps its own kill cooldown through the API; its item cooldown is the dash.
        // 仪礼剑通过 API 自管击杀冷却；其物品冷却是冲刺。
        killTicks.remove(SparkDlcItems.ceremonialSword());
        threatKills.remove(SparkDlcItems.ceremonialSword());
        ItemCooldownManagerAccessor manager = (ItemCooldownManagerAccessor) attacker.getItemCooldownManager();
        Map<Item, OriginalCooldown> originals = originalCooldowns.getOrDefault(attacker.getUuid(), Map.of());
        int now = manager.sparkdlc$getTick();
        for (Map.Entry<Item, Integer> weapon : killTicks.entrySet()) {
            if (!(manager.sparkdlc$getEntries().get(weapon.getKey()) instanceof ItemCooldownEntryAccessor cooldown)) {
                continue;
            }
            int startTick = cooldown.sparkdlc$getStartTick();
            int endTick = cooldown.sparkdlc$getEndTick();
            OriginalCooldown original = originals.get(weapon.getKey());
            int originalTicks = original == null
                    ? endTick - startTick
                    : originalTicks(startTick, endTick, original.startTick(), original.lengthTicks());
            int shortenedEnd = shortenedEndTick(startTick, endTick, weapon.getValue(), originalTicks);
            if (shortenedEnd < endTick) {
                ExactItemCooldowns.setPastModifiers(attacker, weapon.getKey(), Math.max(0, shortenedEnd - now));
            }
        }
        for (var reward : threatKills.entrySet()) {
            Item weapon = reward.getKey();
            int remaining = ExactItemCooldowns.remainingTicks(attacker, weapon);
            int shortened = remaining;
            for (int count = 0; count < reward.getValue() && shortened > 1; count++) {
                shortened = shortened / 2 + shortened % 2;
            }
            if (shortened < remaining) ExactItemCooldowns.setPastModifiers(attacker, weapon, shortened);
        }
    }

    private static Set<Item> delayedWeapons(FakeKill kill) {
        if (kill.threat() && dev.caecorthus.sparkdlc.role.killer.dream.DreamRole.AXE_DEATH.equals(kill.deathReason())) {
            return Set.of(SparkDlcItems.dreamAxe());
        }
        if (kill.threat() && dev.caecorthus.sparkdlc.role.killer.dream.DreamRole.ARROW_DEATH.equals(kill.deathReason())) {
            return Set.of(SparkDlcItems.dreamBow());
        }
        Set<Item> weapons = new LinkedHashSet<>();
        for (Supplier<Item> weapon : DELAYED_WEAPONS.getOrDefault(kill.deathReason(), List.of())) {
            weapons.add(weapon.get());
        }
        if (kill.poisonedByNeedle()) {
            Registries.ITEM.getOrEmpty(POISON_NEEDLE).ifPresent(weapons::add);
        }
        return weapons;
    }

    private static Set<Item> heldItems(ServerPlayerEntity player) {
        Set<Item> held = new LinkedHashSet<>();
        for (ItemStack stack : List.of(player.getMainHandStack(), player.getOffHandStack())) {
            if (!stack.isEmpty()) {
                held.add(stack.getItem());
            }
        }
        return held;
    }

    private static int managerTick(ServerPlayerEntity player) {
        return ((ItemCooldownManagerAccessor) player.getItemCooldownManager()).sparkdlc$getTick();
    }

    /** One attacker's fake deaths within a single phase. 同一攻击者在同一阶段内造成的假死。 */
    private static final class FakeKills {
        private final long phase;
        private final List<FakeKill> kills = new ArrayList<>();
        private final Set<Item> written = new LinkedHashSet<>();

        private FakeKills(long phase) {
            this.phase = phase;
        }
    }

    private record FakeKill(
            Identifier deathReason,
            @Nullable Item hint,
            Set<Item> held,
            boolean poisonedByNeedle,
            boolean direct,
            int killTick,
            boolean threat
    ) {
    }

    private record ThreatWeapon(Item item, ServerPlayerEntity actor, ServerPlayerEntity victim) {}

    private record Pending(FakeKills kills, int count) {}

    private record OriginalCooldown(int startTick, int lengthTicks) {
    }
}
