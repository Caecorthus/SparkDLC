package dev.caecorthus.sparkdlc.trait.assignment;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.DioJotaroPairingService;
import dev.caecorthus.sparkdlc.role.HunterOrthopedistPairingService;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.api.TraitSelectionContext;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.RoleHistoryComponent;
import dev.doctor4t.wathe.game.rotation.RoleCategory;
import dev.doctor4t.wathe.game.rotation.RoleRotation;
import dev.doctor4t.wathe.game.rotation.RotationStrength;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Collection;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitService;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitEligibility;
import dev.caecorthus.sparkdlc.trait.selection.TraitRoleEligibility;
import dev.caecorthus.sparkdlc.trait.selection.TraitRules;
import dev.caecorthus.sparkdlc.trait.selection.TraitSelector;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceSerialKillerService;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceTrait;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraits;
import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionRules;
import dev.caecorthus.sparkdlc.trait.civilian.godsmission.GodsMissionTrait;
import dev.caecorthus.sparkdlc.trait.civilian.CivilianTraits;
import dev.caecorthus.sparkdlc.trait.civilian.impostor.ImpostorTrait;
import dev.caecorthus.sparkdlc.trait.civilian.police.PoliceRoleCategory;
import dev.caecorthus.sparkdlc.trait.global.pig.PigTrait;
import dev.caecorthus.sparkdlc.trait.global.pig.PigTraitService;

/**
 * Plans round traits once Wathe has picked every role but before RoleAssigned announces them, then commits the
 * plan after RoleAssigned and before the welcome screen. Conscience compensation rewrites a civilian's role inside
 * the planning step, so RoleAssigned, every role kit and the role history only ever see the final killer role.
 * 在 Wathe 选定全部身份之后、RoleAssigned 公布之前规划本局天赋，并在 RoleAssigned 之后、开局欢迎信息之前提交方案。
 * 善良补偿在规划阶段改写好人身份，因此 RoleAssigned、各职业开局道具与身份历史都只会看到最终的杀手身份。
 */
public final class TraitAssignmentService {
    private static final Set<Identifier> CONSCIENCE_COMPENSATION_REROLL_EXCLUSIONS =
            Set.of(ConscienceTrait.ID, ImpostorTrait.ID);
    /** Slot limit for re-filtering traits a player already owns. / 复核玩家已拥有天赋时不设槽位上限。 */
    static final int UNCAPPED = Integer.MAX_VALUE;

    private TraitAssignmentService() {
    }

    /**
     * Must run before Wathe's RoleAssigned loop: the compensation civilian becomes a killer here, so it never
     * receives the civilian kit (from any mod) and Wathe hands out the killer kit exactly once.
     * 必须在 Wathe 的 RoleAssigned 循环之前运行：补偿好人在此转为杀手，因此不会领到任何模组的原好人道具，
     * Wathe 也只发放一次杀手道具。
     */
    public static RoundPlan planBeforeRoleAssigned(
            ServerWorld world,
            GameWorldComponent gameComponent,
            List<ServerPlayerEntity> players,
            int publicKillerCount,
            Set<UUID> lockedRolePlayers
    ) {
        TraitWorldComponent.KEY.get(world).clearRoundState();
        return plan(world, gameComponent, players, publicKillerCount, lockedRolePlayers, true);
    }

    /**
     * The same plan made ahead of the round, for a mode that shows it before the roles are dealt (the self-select
     * opening). It runs inside that mode's preview draw, so the role map holds the previewed roles; the Conscience
     * compensation role it writes there is taken back with the rest of the preview. Unlike the round start it leaves
     * the trait world's round state alone (the last round's snapshots stay until a round really starts; unique traits
     * are planned as if none were used) and it takes nothing from the players: a pending trait lock is read for the
     * plan and stays on its player until the real start commits the plan ({@link #planFromPinned}), so a round that
     * never starts, a player who leaves and a server that stops lose no lock.
     * 在对局开始之前制定同样的方案，供在发放身份前就展示它的模式使用（自选开局）。它在该模式的预览抽取内部运行，因此身份表中是预览
     * 身份；善良补偿写入其中的身份会随预览的其余部分一并收回。与真正开局不同，它不触碰词条世界组件的本局状态（上一局的快照保留到真正
     * 开局；规划时视作没有任何唯一词条被使用），也不从玩家身上取走任何东西：待生效词条锁定只被读取用于规划，并留在玩家身上，直到
     * 真正开局提交方案（{@link #planFromPinned}）。因此没能开始的对局、中途离开的玩家与停止的服务器都不会丢失锁定。
     */
    public static PlannedRoundTraits planAhead(
            ServerWorld world,
            GameWorldComponent gameComponent,
            List<ServerPlayerEntity> players,
            int publicKillerCount,
            Set<UUID> lockedRolePlayers
    ) {
        Map<UUID, List<PlannedRoundTraits.PendingLock>> locksBefore = new HashMap<>();
        for (ServerPlayerEntity player : players) {
            TraitPlayerComponent playerTraits = TraitPlayerComponent.KEY.get(player);
            List<PlannedRoundTraits.PendingLock> read = new ArrayList<>();
            for (Identifier traitId : playerTraits.getPendingTraitIds()) {
                read.add(new PlannedRoundTraits.PendingLock(traitId, playerTraits.pendingTraitStamp(traitId)));
            }
            locksBefore.put(player.getUuid(), read);
        }
        RoundPlan roundPlan = TraitWorldComponent.KEY.get(world).planningAhead(
                () -> plan(world, gameComponent, players, publicKillerCount, lockedRolePlayers, false));
        Map<UUID, PlannedRoundTraits.Entry> entries = new LinkedHashMap<>();
        for (PlayerPlan playerPlan : roundPlan.plans()) {
            UUID uuid = playerPlan.player().getUuid();
            entries.put(uuid, new PlannedRoundTraits.Entry(playerPlan.lockedTraits(), playerPlan.randomTraits(),
                    locksBefore.getOrDefault(uuid, List.of()), roleId(gameComponent.getRole(playerPlan.player()))));
        }
        return new PlannedRoundTraits(entries);
    }

    /**
     * The round start of a round whose plan was made ahead ({@link #planAhead}): rebuilds the plan for the player
     * entities of the real start instead of planning again. A player whose role is no longer the one their traits were
     * checked against (an admin forced another role meanwhile) is fitted to it first; a player the plan does not know
     * (they joined after it was made) is planned alone, by their pending locks or a fresh roll that leaves out
     * Conscience and Impostor, whose killer compensation was settled with the plan. Clears the trait world's round
     * state like any round start, and only now takes the pending trait locks the plan was made from: exactly the
     * locks the plan read, told by their stamp ({@code TraitPlayerComponent.pendingTraitStamp}). A lock an admin set
     * meanwhile (another trait, or the same trait removed and set again) stays for the next round, and a lock the
     * admin removed is simply gone.
     * 方案已提前制定（{@link #planAhead}）的对局的真正开局：为真正开局时的玩家实体重建方案，而不是重新规划。身份已不是其词条校验时
     * 所对应身份的玩家（期间被管理员强制了其他身份）会先按新身份校验；方案不认识的玩家（在方案制定之后加入）单独规划：按其待生效锁定，
     * 或重新抽取（不含善良与内鬼，它们的杀手补偿已随方案确定）。与任何开局一样清空词条世界组件的本局状态，并且直到此刻才取走方案
     * 所依据的待生效词条锁定：只取走方案读取过的那些锁定，凭戳记辨认（{@code TraitPlayerComponent.pendingTraitStamp}）。管理员
     * 在此期间设置的锁定（其他词条，或同一词条被移除后重新设置）留给下一局，被管理员移除的锁定则不再存在。
     */
    public static RoundPlan planFromPinned(
            ServerWorld world,
            GameWorldComponent gameComponent,
            List<ServerPlayerEntity> players,
            int publicKillerCount,
            PlannedRoundTraits pinned
    ) {
        TraitWorldComponent traitWorld = TraitWorldComponent.KEY.get(world);
        traitWorld.clearRoundState();
        List<PlayerPlan> plans = new ArrayList<>();
        List<ServerPlayerEntity> unplanned = new ArrayList<>();
        for (ServerPlayerEntity player : players) {
            PlannedRoundTraits.Entry entry = pinned.entry(player.getUuid());
            if (entry == null) {
                unplanned.add(player);
                continue;
            }
            if (!Objects.equals(entry.role(), roleId(gameComponent.getRole(player)))) {
                fitPinnedToCurrentRole(pinned, world, gameComponent, player);
                entry = pinned.entry(player.getUuid());
            }
            plans.add(new PlayerPlan(player, entry.locked(), entry.random()));
            // Exactly the locks the plan read: a lock set since (another trait, or the same trait removed and set
            // again) was not part of the plan and waits for the next round.
            // 只取走方案读取过的那些锁定：此后才设置的锁定（其他词条，或同一词条被移除后重新设置）不在方案之内，留给下一局。
            TraitPlayerComponent playerTraits = TraitPlayerComponent.KEY.get(player);
            for (PlannedRoundTraits.PendingLock read : entry.readLocks()) {
                if (playerTraits.pendingTraitStamp(read.trait()) == read.stamp()) {
                    playerTraits.removePendingTrait(read.trait());
                }
            }
        }
        if (!unplanned.isEmpty()) {
            Random random = new Random(world.getRandom().nextLong());
            int lastEscapeCap = LastEscapeService.holderCap(publicKillerCount);
            LinkedHashSet<Identifier> reservations = new LinkedHashSet<>();
            for (ServerPlayerEntity player : unplanned) {
                TraitPlayerComponent playerTraits = TraitPlayerComponent.KEY.get(player);
                List<Identifier> pendingTraits = new ArrayList<>(playerTraits.getPendingTraitIds());
                if (!pendingTraits.isEmpty()) {
                    plans.add(new PlayerPlan(player,
                            applyPendingLocks(world, gameComponent, player, pendingTraits), List.of()));
                    playerTraits.clearPendingTraits();
                    continue;
                }
                rebuildUniqueTraitReservations(reservations, plans);
                plans.add(new PlayerPlan(player, List.of(), TraitSelector.selectRandomTraits(
                        world, gameComponent, traitWorld, player, random, players.size(), reservations,
                        excludeLastEscapeAtCap(CONSCIENCE_COMPENSATION_REROLL_EXCLUSIONS, plans, lastEscapeCap))));
            }
        }
        return new RoundPlan(plans);
    }

    /**
     * {@link PlannedRoundTraits#fitToCurrentRole}: the locked traits pass the pending-lock rule for the role the role
     * map now holds, the others the role-change rule on top of them (nothing is rolled in place of a dropped trait),
     * then the Pig God's Pig and the role-required traits land as at the round start.
     * {@link PlannedRoundTraits#fitToCurrentRole}：锁定词条按身份表中此刻的身份过一遍待生效锁定规则，其余词条在其基础上过一遍
     * 换身份规则（被移除的词条不补抽），随后猪神的猪与职业必备词条像开局时一样落地。
     */
    public static void fitPinnedToCurrentRole(
            PlannedRoundTraits pinned,
            ServerWorld world,
            GameWorldComponent gameComponent,
            ServerPlayerEntity player
    ) {
        PlannedRoundTraits.Entry entry = pinned.entry(player.getUuid());
        if (entry == null) {
            return;
        }
        Role role = gameComponent.getRole(player);
        TraitWorldComponent traitWorld = TraitWorldComponent.KEY.get(world);
        List<Identifier> locked = applyPendingLocks(world, gameComponent, player, role, entry.locked());
        List<Identifier> candidates = new ArrayList<>(locked);
        candidates.addAll(entry.random());
        List<Identifier> kept = retainTraitsEligibleForRole(world, gameComponent, player, role, candidates, UNCAPPED);
        PlayerPlan plan = new PlayerPlan(player, locked,
                kept.stream().filter(traitId -> !locked.contains(traitId)).toList());
        if (shouldForcePigOntoPigGod(role)) {
            forcePigOntoPigGod(gameComponent, traitWorld, List.of(plan));
        }
        forceRoleRequiredTraits(gameComponent, traitWorld, List.of(plan));
        pinned.replace(player.getUuid(), new PlannedRoundTraits.Entry(
                plan.lockedTraits(), plan.randomTraits(), entry.readLocks(), roleId(role)));
    }

    private static Identifier roleId(Role role) {
        return role == null ? null : role.identifier();
    }

    private static RoundPlan plan(
            ServerWorld world,
            GameWorldComponent gameComponent,
            List<ServerPlayerEntity> players,
            int publicKillerCount,
            Set<UUID> lockedRolePlayers,
            boolean takePendingLocks
    ) {
        Set<UUID> protectedLockedRolePlayers = lockedRolePlayers == null ? Set.of() : lockedRolePlayers;
        TraitWorldComponent traitWorld = TraitWorldComponent.KEY.get(world);
        Random random = new Random(world.getRandom().nextLong());
        List<PlayerPlan> plans = new ArrayList<>();
        List<ServerPlayerEntity> randomPlayers = new ArrayList<>();
        LinkedHashSet<Identifier> randomUniqueTraitReservations = new LinkedHashSet<>();
        int lastEscapeCap = LastEscapeService.holderCap(publicKillerCount);

        for (ServerPlayerEntity player : players) {
            TraitPlayerComponent playerTraits = TraitPlayerComponent.KEY.get(player);
            List<Identifier> pendingTraits = new ArrayList<>(playerTraits.getPendingTraitIds());
            if (!pendingTraits.isEmpty()) {
                plans.add(new PlayerPlan(player, applyPendingLocks(world, gameComponent, player, pendingTraits), List.of()));
                // A plan made ahead only reads the locks: its round may never start (planFromPinned takes them).
                // 提前制定的方案只读取锁定：它的对局可能不会开始（由 planFromPinned 取走）。
                if (takePendingLocks) {
                    playerTraits.clearPendingTraits();
                }
                continue;
            }
            randomPlayers.add(player);
        }

        Collections.shuffle(randomPlayers, random);
        for (ServerPlayerEntity player : randomPlayers) {

            List<Identifier> randomTraits = TraitSelector.selectRandomTraits(
                    world,
                    gameComponent,
                    traitWorld,
                    player,
                    random,
                    players.size(),
                    randomUniqueTraitReservations,
                    excludeLastEscapeAtCap(Set.of(), plans, lastEscapeCap)
            );
            reserveUniqueTraits(randomUniqueTraitReservations, randomTraits);
            plans.add(new PlayerPlan(player, List.of(), randomTraits));
        }

        enforceUniqueTraitLimits(plans);
        if (containsTrait(plans, ImpostorTrait.ID) && !containsTrait(plans, ConscienceTrait.ID)) {
            forceConscienceOntoEligibleKiller(gameComponent, traitWorld, plans, random);
        }
        recalibrateUniqueTraitReservations(randomUniqueTraitReservations, plans);

        addExtraKillersForConscience(
                world,
                gameComponent,
                traitWorld,
                players,
                plans,
                publicKillerCount,
                protectedLockedRolePlayers,
                random,
                randomUniqueTraitReservations,
                lastEscapeCap
        );
        forcePigOntoPigGod(gameComponent, traitWorld, plans);
        forceRoleRequiredTraits(gameComponent, traitWorld, plans);
        enforceRandomDepressionCap(plans, players.size());
        // Last, so its two draws change no other trait's roll. / 放在最后，它的两次随机数不改变其他词条的抽取。
        rollGodsMission(world, gameComponent, traitWorld, plans, random, players.size());
        return new RoundPlan(plans);
    }

    /**
     * Commits after RoleAssigned so trait hooks such as Conscience's walkie-talkie strip see the kits it handed out.
     * 在 RoleAssigned 之后提交，使善良收走对讲机等天赋钩子能处理它发放的道具。
     */
    public static int applyAfterRoleAssigned(
            ServerWorld world,
            GameWorldComponent gameComponent,
            List<ServerPlayerEntity> players,
            RoundPlan roundPlan
    ) {
        TraitWorldComponent traitWorld = TraitWorldComponent.KEY.get(world);
        for (PlayerPlan plan : conscienceFirst(roundPlan.plans())) {
            markUniqueTraits(traitWorld, plan.traits());
            TraitAssignmentReason reason = plan.hasLocks() ? TraitAssignmentReason.PENDING_LOCK : TraitAssignmentReason.RANDOM;
            TraitPlayerComponent playerTraits = TraitPlayerComponent.KEY.get(plan.player());
            playerTraits.setActiveTraits(plan.traits(), reason);
            traitWorld.snapshotRoundTraits(plan.player().getUuid(), playerTraits.getActiveTraitIds());
        }
        ConscienceSerialKillerService.normalizeTargets(world, gameComponent, players);
        return EffectiveTraitEligibility.publicKillerCount(gameComponent, players);
    }

    private static List<Identifier> applyPendingLocks(
            ServerWorld world,
            GameWorldComponent gameComponent,
            ServerPlayerEntity player,
            List<Identifier> pendingTraits
    ) {
        return applyPendingLocks(world, gameComponent, player, gameComponent.getRole(player), pendingTraits);
    }

    static List<Identifier> applyPendingLocks(
            ServerWorld world,
            GameWorldComponent gameComponent,
            ServerPlayerEntity player,
            Role role,
            List<Identifier> pendingTraits
    ) {
        return retainTraitsEligibleForRole(world, gameComponent, player, role, pendingTraits, TraitPlayerComponent.MAX_TRAITS);
    }

    /**
     * Shared per-trait rule of pending locks and role-change revalidation: keeps, in order, every trait that is
     * registered, allowed for {@code role}, compatible with the traits kept before it, passes its own selection gate,
     * and keeps the tentative set valid. Keeps at most {@code maxTraits} slot-occupying traits (free traits such as Well
     * Supplied are not counted); unique-per-game limits are never applied here.
     * 待应用锁定与换身份复核共用的逐天赋规则：按原顺序保留已注册、{@code role} 可获得、与先前保留天赋兼容、
     * 通过自身选择条件且整组仍有效的天赋；最多保留 {@code maxTraits} 个占用槽位的天赋（物资充沛等免费天赋不计入），
     * 此处从不套用每局唯一限制。
     */
    static List<Identifier> retainTraitsEligibleForRole(
            ServerWorld world,
            GameWorldComponent gameComponent,
            ServerPlayerEntity player,
            Role role,
            List<Identifier> candidateTraits,
            int maxTraits
    ) {
        LinkedHashSet<Identifier> accepted = new LinkedHashSet<>();
        for (Identifier traitId : candidateTraits) {
            if (TraitRules.occupiesTraitSlot(traitId) && TraitRules.occupiedTraitSlots(accepted) >= maxTraits) {
                continue;
            }
            Trait trait = TraitRegistry.get(traitId);
            if (trait == null || !TraitRoleEligibility.canReceiveTrait(role, trait)) {
                continue;
            }
            if (!TraitRules.isCompatibleWithAll(trait, accepted)) {
                continue;
            }
            if (!trait.canApply(new TraitSelectionContext(world, gameComponent, player, role, accepted))) {
                continue;
            }
            LinkedHashSet<Identifier> tentative = new LinkedHashSet<>(accepted);
            tentative.add(traitId);
            if (!TraitRules.canApplyAll(world, gameComponent, player, role, tentative)) {
                continue;
            }
            accepted.add(traitId);
        }
        return List.copyOf(accepted);
    }

    private static void forceConscienceOntoEligibleKiller(
            GameWorldComponent gameComponent,
            TraitWorldComponent traitWorld,
            List<PlayerPlan> plans,
            Random random
    ) {
        if (!traitWorld.isTraitEnabled(ConscienceTrait.ID)) {
            SparkDLC.LOGGER.warn("Skipping forced Conscience because sparkdlc:conscience is disabled.");
            return;
        }

        List<PlayerPlan> eligiblePlans = new ArrayList<>();
        for (PlayerPlan plan : plans) {
            Role role = gameComponent.getRole(plan.player());
            if (!EffectiveTraitEligibility.canSelectConscience(role, gameComponent, plan.traits())) {
                continue;
            }
            if (plan.canAcceptForcedRandomTrait(ConscienceTrait.ID)) {
                eligiblePlans.add(plan);
            }
        }
        if (!eligiblePlans.isEmpty()) {
            eligiblePlans.get(pickForcedConscienceCandidateIndex(eligiblePlans.size(), random))
                    .addForcedRandomTrait(ConscienceTrait.ID);
            return;
        }

        SparkDLC.LOGGER.warn("Skipping forced Conscience because every eligible killer has locked trait slots.");
    }

    static int pickForcedConscienceCandidateIndex(int eligibleCount, Random random) {
        return random.nextInt(eligibleCount);
    }

    private static void addExtraKillersForConscience(
            ServerWorld world,
            GameWorldComponent gameComponent,
            TraitWorldComponent traitWorld,
            List<ServerPlayerEntity> players,
            List<PlayerPlan> plans,
            int publicKillerCount,
            Set<UUID> lockedRolePlayers,
            Random random,
            Collection<Identifier> randomUniqueTraitReservations,
            int lastEscapeCap
    ) {
        int originalKillerCount = EffectiveTraitEligibility.originalKillerCount(gameComponent);
        int conscienceCount = countTrait(plans, ConscienceTrait.ID);
        int extraKillers = EffectiveTraitEligibility.requiredExtraKillersForConscience(publicKillerCount, originalKillerCount, conscienceCount);
        RoleSelectionContext selectionContext = createRoleSelectionContext(world, gameComponent, players);
        RoleHistoryComponent roleHistory = RoleHistoryComponent.KEY.get(world.getScoreboard());
        // Fixed for the whole loop: a compensation killer is never given Conscience (reroll exclusions below).
        // 整个循环内不变：补偿杀手不会抽到善良（见下方重抽排除项）。
        Set<UUID> conscienceHolders = conscienceHolders(plans);

        for (int i = 0; i < extraKillers; i++) {
            PlayerPlan extraKiller = chooseExtraKiller(gameComponent, roleHistory, plans, lockedRolePlayers, random);
            if (extraKiller == null) {
                SparkDLC.LOGGER.warn("Could not add an extra killer for Conscience compensation.");
                return;
            }
            Role compensationRole = chooseConscienceCompensationKillerRole(
                    gameComponent, selectionContext, conscienceHolders, random);
            if (compensationRole == null) {
                SparkDLC.LOGGER.warn("Could not add an extra killer for Conscience compensation because no enabled killer role is available.");
                return;
            }
            replaceRandomTraitsForConscienceCompensation(
                    extraKiller,
                    randomUniqueTraitReservations,
                    List.of()
            );
            // RoleAssigned has not fired yet: Wathe announces, equips and records this player only as the killer.
            // RoleAssigned 尚未触发：Wathe 只会以杀手身份公布、发放道具并记录该玩家。
            gameComponent.addRole(extraKiller.player(), compensationRole);
            rebuildUniqueTraitReservations(randomUniqueTraitReservations, plans);
            List<Identifier> rerolledTraits = TraitSelector.selectRandomTraits(
                    world,
                    gameComponent,
                    traitWorld,
                    extraKiller.player(),
                    random,
                    players.size(),
                    extraKiller.lockedTraits(),
                    randomUniqueTraitReservations,
                    excludeLastEscapeAtCap(CONSCIENCE_COMPENSATION_REROLL_EXCLUSIONS, plans, lastEscapeCap)
            );
            extraKiller.replaceRandomTraits(rerolledTraits);
            rebuildUniqueTraitReservations(randomUniqueTraitReservations, plans);
        }
    }

    private static PlayerPlan chooseExtraKiller(
            GameWorldComponent gameComponent,
            RoleHistoryComponent roleHistory,
            List<PlayerPlan> plans,
            Set<UUID> lockedRolePlayers,
            Random random
    ) {
        // The last Orthopedist of a Hunter stays: the compensation runs after the pairing, so nothing would deal the
        // Hunter another partner (HunterOrthopedistPairingService.isLastOrthopedistOfAHunter).
        // 猎人的最后一名骨科大夫不动：补偿在配对之后执行，没有任何步骤会再给猎人发一名搭档
        //（HunterOrthopedistPairingService.isLastOrthopedistOfAHunter）。
        List<ServerPlayerEntity> dealtPlayers = plans.stream().map(PlayerPlan::player).toList();
        List<PlayerPlan> eligiblePlans = plans.stream()
                .filter(plan -> canBecomeExtraKiller(gameComponent, plan, lockedRolePlayers))
                .filter(plan -> !HunterOrthopedistPairingService.isLastOrthopedistOfAHunter(
                        gameComponent, dealtPlayers, plan.player()))
                .toList();
        return pickWeightedConscienceCompensationCandidate(
                eligiblePlans,
                List.of(
                        plan -> gameComponent.isRole(plan.player(), WatheRoles.CIVILIAN) && plan.isUnlocked(),
                        plan -> gameComponent.isRole(plan.player(), WatheRoles.CIVILIAN) && !plan.hasLocks(),
                        PlayerPlan::isUnlocked,
                        plan -> !plan.hasLocks()
                ),
                plan -> roleHistory.debt(plan.player().getUuid(), RoleCategory.KILLER),
                gameComponent.getRoleRotationStrength(),
                random
        );
    }

    /** Keeps existing priority buckets, but lets Wathe's role-rotation debt choose within each bucket.
     *  保留原有候选优先级，只在同一优先级内交给 Wathe 的身份轮换债务加权抽选。 */
    static <T> T pickWeightedConscienceCompensationCandidate(
            List<T> candidates,
            List<Predicate<T>> priorityBuckets,
            ToDoubleFunction<T> killerDebtProvider,
            RotationStrength rotationStrength,
            Random random
    ) {
        for (Predicate<T> priorityBucket : priorityBuckets) {
            List<T> bucketCandidates = candidates.stream()
                    .filter(priorityBucket)
                    .toList();
            T selected = pickWeightedConscienceCompensationCandidate(
                    bucketCandidates,
                    killerDebtProvider,
                    rotationStrength,
                    random
            );
            if (selected != null) {
                return selected;
            }
        }
        return null;
    }

    private static <T> T pickWeightedConscienceCompensationCandidate(
            List<T> candidates,
            ToDoubleFunction<T> killerDebtProvider,
            RotationStrength rotationStrength,
            Random random
    ) {
        if (candidates.isEmpty()) {
            return null;
        }
        RotationStrength safeRotationStrength = rotationStrength == null ? RotationStrength.OFF : rotationStrength;
        return RoleRotation.selectWeighted(
                        candidates,
                        candidate -> RoleRotation.weight(killerDebtProvider.applyAsDouble(candidate), safeRotationStrength),
                        1,
                        random::nextDouble
                ).stream()
                .findFirst()
                .orElse(null);
    }

    private static boolean canBecomeExtraKiller(
            GameWorldComponent gameComponent,
            PlayerPlan plan,
            Set<UUID> lockedRolePlayers
    ) {
        Role role = gameComponent.getRole(plan.player());
        return canUseAsConscienceCompensationTarget(
                role,
                plan.traits(),
                lockedRolePlayers.contains(plan.player().getUuid()),
                plan.hasLocks()
        );
    }

    /** Police-category roles are never drafted as compensation killers, so none keeps a police weapon.
     *  警职类别身份永不被选为补偿杀手，避免其带着警用武器转为杀手。 */
    static boolean canUseAsConscienceCompensationTarget(
            Role role,
            Collection<Identifier> traits,
            boolean roleLocked,
            boolean traitLocked
    ) {
        return role != null
                && !roleLocked
                && !traitLocked
                && EffectiveTraitService.isOriginalCivilian(role)
                && !PoliceRoleCategory.isPolice(role)
                && !traits.contains(ImpostorTrait.ID)
                && !traits.contains(ConscienceTrait.ID);
    }

    /** The players whose plan holds Conscience. / 方案中带有善良的玩家。 */
    private static Set<UUID> conscienceHolders(List<PlayerPlan> plans) {
        Set<UUID> holders = new HashSet<>();
        for (PlayerPlan plan : plans) {
            if (plan.traits().contains(ConscienceTrait.ID)) {
                holders.add(plan.player().getUuid());
            }
        }
        return holders;
    }

    /**
     * The killer role a compensation civilian becomes: a random special killer the round start could still deal
     * (enabled, appearance condition met, held by no real killer), the plain killer when none is left. A role held only
     * by {@code conscienceHolders} is still free (owner 2026-12-14: "善良可以变成任何支持善良的杀手而不受本局已出现杀手的限制"):
     * the Conscience killer plays for the innocents, so the killer that makes up for them may repeat their role, while
     * the real killers keep roles that differ from each other. Dio is left out, see below.
     * 补偿平民变成的杀手职业：开局仍可发放的随机特殊杀手（已启用、满足出现条件、没有真杀手担任），一个都不剩时为普通杀手。只被
     * {@code conscienceHolders} 担任的职业仍算空缺（所有者 2026-12-14）：善良杀手为好人而战，补上的杀手可以与其职业相同，而真杀手
     * 之间的职业仍互不相同。迪奥被排除，见下。
     */
    static Role chooseConscienceCompensationKillerRole(
            GameWorldComponent gameComponent,
            RoleSelectionContext selectionContext,
            Set<UUID> conscienceHolders,
            Random random
    ) {
        Role basicKillerFallback = null;
        List<Role> specialKillerCandidates = new ArrayList<>();
        for (Role role : WatheRoles.ROLES) {
            // Dio is dealt only together with a Jotaro, and this pick runs after that pairing: a compensation Dio
            // would have none. / 迪奥只会与承太郎一同发放，而这里的选取在配对之后执行：补偿得到的迪奥不会有承太郎。
            if (DioJotaroPairingService.bringsPartnerAtDeal(role)) {
                continue;
            }
            if (!canUseAsConscienceCompensationKiller(
                    role,
                    gameComponent.isRoleEnabled(role),
                    isHeldOutside(gameComponent.getAllWithRole(role), conscienceHolders),
                    role.shouldAppear(selectionContext)
            )) {
                continue;
            }
            if (role == WatheRoles.KILLER) {
                basicKillerFallback = role;
                continue;
            }
            specialKillerCandidates.add(role);
        }
        return pickShuffledConscienceCompensationKillerRole(specialKillerCandidates, basicKillerFallback, random);
    }

    /** True when someone outside {@code exempt} is among {@code holders}. / {@code holders} 中有不在 {@code exempt} 内的人时为 true。 */
    static boolean isHeldOutside(Collection<UUID> holders, Set<UUID> exempt) {
        for (UUID holder : holders) {
            if (!exempt.contains(holder)) {
                return true;
            }
        }
        return false;
    }

    static Role pickShuffledConscienceCompensationKillerRole(
            List<Role> specialKillerCandidates,
            Role basicKillerFallback,
            Random random
    ) {
        if (!specialKillerCandidates.isEmpty()) {
            Collections.shuffle(specialKillerCandidates, random);
            return specialKillerCandidates.getFirst();
        }
        return basicKillerFallback;
    }

    /** {@code alreadyAssigned}: held by somebody who is no Conscience holder. / {@code alreadyAssigned}：被不是善良持有者的人担任。 */
    static boolean canUseAsConscienceCompensationKiller(
            Role role,
            boolean roleEnabled,
            boolean alreadyAssigned,
            boolean shouldAppear
    ) {
        return role != null
                && role.canUseKiller()
                && roleEnabled
                && shouldAppear
                && (role == WatheRoles.KILLER || (!WatheRoles.VANILLA_ROLES.contains(role) && !alreadyAssigned));
    }

    private static RoleSelectionContext createRoleSelectionContext(
            ServerWorld world,
            GameWorldComponent gameComponent,
            List<ServerPlayerEntity> players
    ) {
        int totalPlayerCount = players.size();
        return new RoleSelectionContext(
                world,
                gameComponent,
                Collections.unmodifiableList(players),
                totalPlayerCount,
                targetRoleCount(totalPlayerCount, gameComponent.getKillerDividend()),
                targetRoleCount(totalPlayerCount, gameComponent.getNeutralDividend()),
                targetRoleCount(totalPlayerCount, gameComponent.getVigilanteDividend())
        );
    }

    private static int targetRoleCount(int playerCount, int dividend) {
        if (dividend <= 0) {
            return 0;
        }
        return (int) Math.floor((double) playerCount / dividend);
    }

    private static boolean containsTrait(List<PlayerPlan> plans, Identifier traitId) {
        return countTrait(plans, traitId) > 0;
    }

    private static int countTrait(List<PlayerPlan> plans, Identifier traitId) {
        int count = 0;
        for (PlayerPlan plan : plans) {
            if (plan.traits().contains(traitId)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Gives Pig God its required public Pig trait after role-changing assignment steps settle.
     * 在所有可能改写身份的分配步骤完成后，为 Pig God 补上必定拥有的猪天赋。
     */
    private static void forcePigOntoPigGod(
            GameWorldComponent gameComponent,
            TraitWorldComponent traitWorld,
            List<PlayerPlan> plans
    ) {
        if (!traitWorld.isTraitEnabled(PigTrait.ID)) {
            SparkDLC.LOGGER.warn("Skipping forced Pig because sparkdlc:pig is disabled.");
            return;
        }
        for (PlayerPlan plan : plans) {
            Role role = gameComponent.getRole(plan.player());
            if (shouldForcePigOntoPigGod(role)) {
                plan.forceRequiredTrait(PigTrait.ID);
            }
        }
    }

    /**
     * Applies the role → trait rules registered through {@code SparkTraitsApi.registerRoleRequiredTrait}, after the
     * role-changing steps like the Pig. Unlike the Pig, a rule's trait never removes an admin-locked trait: it lands as
     * a forced random trait, and is skipped when the locked traits leave it no room or conflict with it.
     * 应用通过 {@code SparkTraitsApi.registerRoleRequiredTrait} 登记的“职业 → 天赋”规则，与猪一样位于改写身份的步骤之后。
     * 与猪不同，规则的天赋绝不移除管理员锁定的天赋：它以强制随机天赋落地，锁定天赋不留空位或与之冲突时跳过。
     */
    static void forceRoleRequiredTraits(
            GameWorldComponent gameComponent,
            TraitWorldComponent traitWorld,
            List<PlayerPlan> plans
    ) {
        for (RoleRequiredTraits.Rule rule : RoleRequiredTraits.rules()) {
            boolean enabled = traitWorld.isTraitEnabled(rule.traitId());
            for (PlayerPlan plan : plans) {
                if (!rule.appliesTo(gameComponent.getRole(plan.player()))) {
                    continue;
                }
                if (!enabled) {
                    SparkDLC.LOGGER.warn("Skipping required trait {} for {} because it is disabled.",
                            rule.traitId(), plan.player().getName().getString());
                } else if (!plan.addForcedRandomTrait(rule.traitId())) {
                    SparkDLC.LOGGER.warn("Skipping required trait {} for {} because their locked traits leave no room.",
                            rule.traitId(), plan.player().getName().getString());
                }
            }
        }
    }

    /**
     * God's Mission (神的使命) is no slot trait (roll weight 0): it is rolled here, once per round, with StarRailExpress's
     * numbers. Nothing happens, and no random number is drawn, when the trait is disabled, a plan already holds it (an
     * admin lock), the round started with fewer than {@code GodsMissionTrait.MIN_STARTING_PLAYERS} players, or no plan
     * is an eligible Time Keeper that can still take it. Otherwise one {@code GodsMissionTrait.ROLL_CHANCE} roll
     * decides, and a second draw picks the holder among the eligible plans. It lands as a forced random trait: it
     * spends no slot and removes nothing.
     * 神的使命不是槽位词条（抽取权重为 0）：在这里每局掷一次，沿用 StarRailExpress 的数值。词条被禁用、已有方案持有它（管理员
     * 锁定）、开局人数少于 {@code GodsMissionTrait.MIN_STARTING_PLAYERS}，或没有仍可接收它的合格计时员时，什么都不做，也不消耗
     * 随机数。否则掷一次 {@code GodsMissionTrait.ROLL_CHANCE}，再用第二个随机数在合格方案中选出持有者。它以强制随机词条落地：
     * 不占槽位，也不移除任何词条。
     */
    static void rollGodsMission(
            ServerWorld world,
            GameWorldComponent gameComponent,
            TraitWorldComponent traitWorld,
            List<PlayerPlan> plans,
            java.util.random.RandomGenerator random,
            int startingPlayerCount
    ) {
        Identifier traitId = GodsMissionTrait.ID;
        Trait trait = TraitRegistry.get(traitId);
        if (trait == null
                || !traitWorld.isTraitEnabled(traitId)
                || containsTrait(plans, traitId)
                || !GodsMissionTrait.rollsWith(startingPlayerCount)) {
            return;
        }
        List<PlayerPlan> eligible = new ArrayList<>();
        for (PlayerPlan plan : plans) {
            Role role = gameComponent.getRole(plan.player());
            if (!TraitRoleEligibility.canReceiveTrait(role, trait)) {
                continue;
            }
            Set<Identifier> selected = new LinkedHashSet<>(plan.traits());
            if (TraitRules.isCompatibleWithAll(trait, selected)
                    && trait.canApply(new TraitSelectionContext(world, gameComponent, plan.player(), role,
                            selected, startingPlayerCount, true))) {
                eligible.add(plan);
            }
        }
        if (eligible.isEmpty() || random.nextFloat() >= GodsMissionTrait.ROLL_CHANCE) {
            return;
        }
        eligible.get(random.nextInt(eligible.size())).addForcedRandomTrait(traitId);
    }

    static boolean shouldForcePigOntoPigGod(Role role) {
        return PigTraitService.canSelectRequiredPig(role);
    }

    static ForcedTraitPlan forceRequiredTraitPlan(
            Collection<Identifier> lockedTraits,
            Collection<Identifier> randomTraits,
            Identifier requiredTrait
    ) {
        List<Identifier> locked = new ArrayList<>(lockedTraits);
        List<Identifier> random = new ArrayList<>(randomTraits);
        if (requiredTrait == null) {
            return new ForcedTraitPlan(List.copyOf(locked), List.copyOf(random));
        }
        Trait required = TraitRegistry.get(requiredTrait);
        if (required != null) {
            random.removeIf(randomTraitId -> {
                Trait randomTrait = TraitRegistry.get(randomTraitId);
                return randomTrait != null && TraitRules.areIncompatible(required, randomTrait);
            });
        }
        if (locked.contains(requiredTrait) || random.contains(requiredTrait)) {
            return new ForcedTraitPlan(List.copyOf(locked), List.copyOf(random));
        }
        while (TraitRules.occupiesTraitSlot(requiredTrait)
                && occupiedTraitSlots(locked, random) >= TraitPlayerComponent.MAX_TRAITS) {
            if (removeLastSlotTrait(random) || removeLastSlotTrait(locked)) {
                continue;
            }
            break;
        }
        random.add(requiredTrait);
        return new ForcedTraitPlan(List.copyOf(locked), List.copyOf(random));
    }

    private static int occupiedTraitSlots(Collection<Identifier> lockedTraits, Collection<Identifier> randomTraits) {
        return TraitRules.occupiedTraitSlots(lockedTraits) + TraitRules.occupiedTraitSlots(randomTraits);
    }

    /** Dropping a free trait frees no slot, so only the last slot-occupying trait is removed.
     *  移除免费天赋腾不出槽位，因此只移除最后一个占用槽位的天赋。 */
    private static boolean removeLastSlotTrait(List<Identifier> traits) {
        for (int i = traits.size() - 1; i >= 0; i--) {
            if (TraitRules.occupiesTraitSlot(traits.get(i))) {
                traits.remove(i);
                return true;
            }
        }
        return false;
    }

    record ForcedTraitPlan(List<Identifier> lockedTraits, List<Identifier> randomTraits) {
    }

    /**
     * Every setActiveTraits call syncs at once, so Conscience must land before Impostor: otherwise a killer about to
     * turn civilian would still count as an effective killer and receive the Impostor instinct flag. The per-tick
     * recipient watcher cannot repair this, because roles and traits land in the same tick.
     * 每次 setActiveTraits 都会立即同步，因此善良必须先于内鬼落地；否则即将转为好人的杀手仍被视为有效杀手，
     * 会收到内鬼的本能标记。职业与天赋在同一 tick 内落地，逐 tick 的接收者监视无法事后补救。
     */
    static List<PlayerPlan> conscienceFirst(List<PlayerPlan> plans) {
        List<PlayerPlan> ordered = new ArrayList<>(plans.size());
        for (PlayerPlan plan : plans) {
            if (plan.traits().contains(ConscienceTrait.ID)) {
                ordered.add(plan);
            }
        }
        for (PlayerPlan plan : plans) {
            if (!plan.traits().contains(ConscienceTrait.ID)) {
                ordered.add(plan);
            }
        }
        return ordered;
    }

    static void markUniqueTraits(TraitWorldComponent traitWorld, Collection<Identifier> traits) {
        for (Identifier traitId : traits) {
            Trait trait = TraitRegistry.get(traitId);
            if (trait != null && trait.uniquePerGame()) {
                traitWorld.markUniqueTraitUsed(traitId);
            }
        }
    }

    static void reserveUniqueTraits(Collection<Identifier> reservedUniqueTraits, Collection<Identifier> traits) {
        for (Identifier traitId : traits) {
            if (isUniqueTrait(traitId)) {
                reservedUniqueTraits.add(traitId);
            }
        }
    }

    static void rebuildUniqueTraitReservations(
            Collection<Identifier> reservedUniqueTraits,
            Collection<PlayerPlan> plans
    ) {
        reservedUniqueTraits.clear();
        for (PlayerPlan plan : plans) {
            reserveUniqueTraits(reservedUniqueTraits, plan.traits());
        }
    }

    static void recalibrateUniqueTraitReservations(
            Collection<Identifier> reservedUniqueTraits,
            Collection<PlayerPlan> plans
    ) {
        rebuildUniqueTraitReservations(reservedUniqueTraits, plans);
    }

    static void replaceRandomTraitsForConscienceCompensation(
            PlayerPlan plan,
            Collection<Identifier> reservedUniqueTraits,
            Collection<Identifier> replacementTraits
    ) {
        for (Identifier traitId : plan.randomTraits()) {
            if (isUniqueTrait(traitId)) {
                reservedUniqueTraits.remove(traitId);
            }
        }
        plan.replaceRandomTraits(replacementTraits);
        reserveUniqueTraits(reservedUniqueTraits, plan.randomTraits());
    }

    private static void enforceUniqueTraitLimits(List<PlayerPlan> plans) {
        LinkedHashSet<Identifier> usedUniqueTraits = new LinkedHashSet<>();
        for (PlayerPlan plan : plans) {
            plan.removeDuplicateUniqueLocks(usedUniqueTraits);
        }
        for (PlayerPlan plan : plans) {
            plan.removeDuplicateUniqueRandomTraits(usedUniqueTraits);
        }
    }

    /**
     * Keeps Last Escape out of a random draw once the plans already hold {@code cap} of it, so that slot rolls another
     * trait instead. Locked copies count toward the cap but are never removed.
     * 计划中的绝处逢生已达 {@code cap} 个时，将其排除出本次随机抽取，使该槽位改抽其他天赋。锁定的绝处逢生计入上限，
     * 但永不移除。
     */
    static Set<Identifier> excludeLastEscapeAtCap(Set<Identifier> exclusions, List<PlayerPlan> plans, int cap) {
        if (countTrait(plans, KillerTraits.LAST_ESCAPE) < cap) {
            return exclusions;
        }
        LinkedHashSet<Identifier> capped = new LinkedHashSet<>(exclusions);
        capped.add(KillerTraits.LAST_ESCAPE);
        return Set.copyOf(capped);
    }

    /**
     * Trims randomly rolled Depression traits over the cap; pending/admin locks are never removed but count toward it.
     * 移除超出上限的随机抑郁天赋；管理员/待应用锁定永不移除，但计入上限。
     */
    static void enforceRandomDepressionCap(List<PlayerPlan> plans, int startingPlayerCount) {
        int cap = DepressionRules.randomDepressionCap(startingPlayerCount);
        int keptDepressions = 0;
        for (PlayerPlan plan : plans) {
            if (plan.lockedTraits().contains(CivilianTraits.DEPRESSION)) {
                keptDepressions++;
            }
        }
        for (PlayerPlan plan : plans) {
            keptDepressions = plan.removeRandomDepressionsOverLimit(cap, keptDepressions);
        }
    }

    private static boolean isUniqueTrait(Identifier traitId) {
        Trait trait = TraitRegistry.get(traitId);
        return trait != null && trait.uniquePerGame();
    }

    /** Opaque hand-off from {@link #planBeforeRoleAssigned} to {@link #applyAfterRoleAssigned}.
     *  从 {@link #planBeforeRoleAssigned} 交给 {@link #applyAfterRoleAssigned} 的不透明方案。 */
    public static final class RoundPlan {
        private final List<PlayerPlan> plans;

        private RoundPlan(List<PlayerPlan> plans) {
            this.plans = List.copyOf(plans);
        }

        List<PlayerPlan> plans() {
            return plans;
        }
    }

    static final class PlayerPlan {
        private final ServerPlayerEntity player;
        private final List<Identifier> lockedTraits;
        private final List<Identifier> randomTraits;

        PlayerPlan(ServerPlayerEntity player, List<Identifier> lockedTraits, List<Identifier> randomTraits) {
            this.player = player;
            this.lockedTraits = new ArrayList<>(lockedTraits);
            this.randomTraits = new ArrayList<>(randomTraits);
        }

        ServerPlayerEntity player() {
            return player;
        }

        boolean hasLocks() {
            return !lockedTraits.isEmpty();
        }

        boolean isUnlocked() {
            return lockedTraits.isEmpty() && randomTraits.isEmpty();
        }

        List<Identifier> lockedTraits() {
            return List.copyOf(lockedTraits);
        }

        List<Identifier> randomTraits() {
            return List.copyOf(randomTraits);
        }

        List<Identifier> traits() {
            LinkedHashSet<Identifier> traits = new LinkedHashSet<>();
            traits.addAll(lockedTraits);
            traits.addAll(randomTraits);
            return List.copyOf(traits);
        }

        boolean addForcedRandomTrait(Identifier traitId) {
            if (lockedTraits.contains(traitId) || randomTraits.contains(traitId)) {
                return true;
            }
            Trait trait = TraitRegistry.get(traitId);
            if (trait == null || !isCompatibleWithLockedTraits(trait)) {
                return false;
            }
            randomTraits.removeIf(randomTraitId -> {
                Trait randomTrait = TraitRegistry.get(randomTraitId);
                return randomTrait != null && TraitRules.areIncompatible(trait, randomTrait);
            });
            if (trait.occupiesTraitSlot()) {
                if (TraitRules.occupiedTraitSlots(lockedTraits) >= TraitPlayerComponent.MAX_TRAITS) {
                    return false;
                }
                if (occupiedTraitSlots(lockedTraits, randomTraits) >= TraitPlayerComponent.MAX_TRAITS) {
                    removeLastSlotTrait(randomTraits);
                }
            }
            randomTraits.add(traitId);
            return true;
        }

        boolean canAcceptForcedRandomTrait(Identifier traitId) {
            if (lockedTraits.contains(traitId) || randomTraits.contains(traitId)) {
                return true;
            }
            Trait trait = TraitRegistry.get(traitId);
            return trait != null
                    && (!trait.occupiesTraitSlot()
                            || TraitRules.occupiedTraitSlots(lockedTraits) < TraitPlayerComponent.MAX_TRAITS)
                    && isCompatibleWithLockedTraits(trait);
        }

        void replaceRandomTraits(Collection<Identifier> replacementTraits) {
            randomTraits.clear();
            if (replacementTraits == null) {
                return;
            }
            for (Identifier traitId : replacementTraits) {
                if (TraitRules.occupiesTraitSlot(traitId)
                        && occupiedTraitSlots(lockedTraits, randomTraits) >= TraitPlayerComponent.MAX_TRAITS) {
                    continue;
                }
                if (!lockedTraits.contains(traitId) && !randomTraits.contains(traitId)) {
                    randomTraits.add(traitId);
                }
            }
        }

        void forceRequiredTrait(Identifier traitId) {
            ForcedTraitPlan plan = forceRequiredTraitPlan(lockedTraits, randomTraits, traitId);
            lockedTraits.clear();
            lockedTraits.addAll(plan.lockedTraits());
            randomTraits.clear();
            randomTraits.addAll(plan.randomTraits());
        }

        int removeRandomDepressionsOverLimit(int cap, int alreadyKept) {
            int kept = alreadyKept;
            for (int i = 0; i < randomTraits.size(); ) {
                if (!CivilianTraits.DEPRESSION.equals(randomTraits.get(i))) {
                    i++;
                    continue;
                }
                if (kept >= cap) {
                    randomTraits.remove(i);
                    continue;
                }
                kept++;
                i++;
            }
            return kept;
        }

        private boolean isCompatibleWithLockedTraits(Trait trait) {
            for (Identifier lockedTraitId : lockedTraits) {
                Trait lockedTrait = TraitRegistry.get(lockedTraitId);
                if (lockedTrait != null && TraitRules.areIncompatible(trait, lockedTrait)) {
                    return false;
                }
            }
            return true;
        }

        void removeDuplicateUniqueLocks(Collection<Identifier> usedUniqueTraits) {
            lockedTraits.removeIf(traitId -> {
                if (!isUniqueTrait(traitId)) {
                    return false;
                }
                if (usedUniqueTraits.contains(traitId)) {
                    return true;
                }
                usedUniqueTraits.add(traitId);
                return false;
            });
        }

        void removeDuplicateUniqueRandomTraits(Collection<Identifier> usedUniqueTraits) {
            randomTraits.removeIf(traitId -> {
                if (!isUniqueTrait(traitId)) {
                    return false;
                }
                if (usedUniqueTraits.contains(traitId)) {
                    return true;
                }
                usedUniqueTraits.add(traitId);
                return false;
            });
        }
    }
}
