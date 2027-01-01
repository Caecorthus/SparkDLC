package dev.caecorthus.sparkdlc.gamemode.dualselect;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.command.WatheForcedRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.faction.api.FactionCategory;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.mixin.wathe.MurderGameModeAccessor;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.RoleHistoryComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import dev.doctor4t.wathe.game.rotation.RoleCategory;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The dual-select opening pick against Wathe's real role draw: the preview deal leaves nothing behind, the offers keep
 * to their rules, the real deal hands out exactly the picked roles once, and a pick is only taken while it may be.
 * The class sits in the feature's package so it reaches the package-private draw and pick members (one runtime package
 * under Knot). Every global a test touches (game mode, status, role map, profiles, forced roles, role history, trait
 * slot chance, the pick) is put back when it ends, since the game-test server is shared.
 * 双选开局抉择对照 Wathe 真实身份抽取的测试：预览发牌不留痕迹，选项遵守规则，真正发牌只按选定身份发放一次，且只在允许时接受选择。
 * 本类放在功能所在的包中，以便访问包内可见的抽取与抉择成员（Knot 下属于同一运行时包）。测试触及的每个全局状态（模式、状态、
 * 身份表、档案、强制身份、身份历史、词条槽位概率、抉择组件）都会在结束时恢复，因为游戏测试服务器是共享的。
 */
public final class DualSelectGameTest implements FabricGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    /** One RoleAssigned call seen while {@link #recording} is on. / 记录期间看到的一次 RoleAssigned 调用。 */
    private record Assigned(UUID player, @Nullable Role role) {
    }

    // Fabric events cannot be unregistered: the listener is registered once and stays inert outside a recording.
    // Fabric 事件无法注销：监听器只注册一次，记录之外不做任何事。
    private static final List<Assigned> ASSIGNED = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void previewLeavesNoTrace(TestContext test) {
        try (Table table = new Table(test)) {
            List<ServerPlayerEntity> players = table.add(12);
            ServerPlayerEntity forced = players.get(0);
            Role forcedRole = table.firstOrdinarySeat(FactionCategory.CIVILIAN);
            table.selector.addForcedRole(forcedRole, forced.getUuid());
            ServerPlayerEntity skillLocked = players.get(1);
            Identifier skill = WitchSkillRegistry.values().iterator().next().id();
            WitchPlayerComponent.KEY.get(skillLocked).setForcedSkill(skill);

            Map<UUID, Role> rolesBefore = new HashMap<>(table.game.getRoles());
            Map<UUID, GameProfile> profilesBefore = new HashMap<>(table.game.getGameProfiles());
            Map<Role, List<UUID>> forcedBefore = copy(table.selector.forcedRoles);

            DualSelectDraw.Deal deal = record(() -> DualSelectDraw.preview(table.world, table.game, players));

            require(ASSIGNED.isEmpty(), "the preview fired RoleAssigned " + ASSIGNED.size() + " times");
            require(!DualSelectDraw.isPreviewing(), "the preview flag is down again");
            require(table.game.getRoles().equals(rolesBefore), "the role map is what it was before the preview");
            require(table.game.getGameProfiles().equals(profilesBefore),
                    "the game profiles are what they were before the preview");
            require(copy(table.selector.forcedRoles).equals(forcedBefore),
                    "Wathe's forced roles are what they were before the preview: " + table.selector.forcedRoles);
            require(table.selector.getForcedRoleForPlayer(forced.getUuid()) == forcedRole,
                    "the forced role still waits for the real draw");
            require(table.pick.phase() == DualRoleSelectionComponent.Phase.IDLE, "the preview starts no pick");

            Set<UUID> everyone = uuids(players);
            require(deal.dealt().keySet().equals(everyone), "the preview dealt every player: " + deal.dealt().size());
            require(deal.offers().keySet().equals(everyone), "every dealt player has an offer");
            deal.offers().forEach((player, offer) -> require(offer.dealt() == deal.dealt().get(player),
                    "an offer starts from the dealt role"));
            require(deal.dealt().get(forced.getUuid()) == forcedRole,
                    "the forced player was dealt its forced role, got " + deal.dealt().get(forced.getUuid()));
            require(deal.offers().get(forced.getUuid()).alternative() == null, "a forced role is never offered a pick");
            require(deal.offers().get(skillLocked.getUuid()).alternative() == null,
                    "a forced skill is never offered a pick");
            require(skill.equals(WitchPlayerComponent.KEY.get(skillLocked).getForcedSkillId()),
                    "the preview does not consume a forced skill");
            for (ServerPlayerEntity player : players) {
                require(table.history.recentRoleIds(player.getUuid()).isEmpty(),
                        "the preview records no role history for " + player.getName().getString());
                require(TraitPlayerComponent.KEY.get(player).getActiveTraitIds().isEmpty(),
                        "the preview grants no traits to " + player.getName().getString());
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void crowdedReadyAreaCancelsBeforeBoarding(TestContext test) {
        try (Table table = new Table(test)) {
            List<ServerPlayerEntity> players = table.add(5);
            Vec3d at = players.getFirst().getPos();
            for (ServerPlayerEntity player : players) {
                player.setPosition(at);
            }
            table.ready();
            require(DualSelectService.holdStart(table.world), "the cancelled start reached Wathe's deal");
            require(table.pick.phase() == DualRoleSelectionComponent.Phase.IDLE
                            && table.game.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE
                            && table.game.getFade() == 0,
                    "a ready area with space for one player left the roster in the opening");
            require(players.stream().allMatch(player -> at.equals(player.getPos())), "only part of the roster moved");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void skippingBoardingReleasesTheFixedDealImmediately(TestContext test) throws CommandSyntaxException {
        var server = test.getWorld().getServer();
        var state = MapControl.state(server);
        boolean previous = state.openingAnimation();
        try (Table table = new Table(test)) {
            var dispatcher = server.getCommandManager().getDispatcher();
            var admin = server.getCommandSource().withSilent();
            dispatcher.execute("sparkdlc openingAnimation off", admin);
            require(dispatcher.execute("sparkdlc openingAnimation", admin) == 0, "the switch reads back as off");
            table.game.setGameMode(WatheGameModes.MURDER);
            List<ServerPlayerEntity> players = table.add(5);
            table.selector.addForcedRole(WatheRoles.KILLER, players.getFirst().getUuid());
            table.ready();
            require(!DualSelectService.holdStart(table.world) && table.pick.phase() == DualRoleSelectionComponent.Phase.READY,
                    "a fixed deal needs no second start attempt");
            require(table.pick.plannedRole(players.getFirst().getUuid()) == WatheRoles.KILLER,
                    "skipping the animation keeps the locked role");
        } finally {
            state.setOpeningAnimation(previous);
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void murderBoardsWithTheEffectiveFactionBeforeDealingOnce(TestContext test) {
        try (Table table = new Table(test)) {
            table.game.setGameMode(WatheGameModes.MURDER);
            table.game.getRoles().clear();
            table.traits.setTraitSlotRollChance(0.0F);
            List<ServerPlayerEntity> players = table.add(5);
            ServerPlayerEntity kind = players.getFirst();
            table.selector.addForcedRole(WatheRoles.KILLER, kind.getUuid());
            table.selector.addForcedRole(WatheRoles.KILLER, players.get(1).getUuid());
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(kind);
            boolean enabled = table.traits.isTraitEnabled(TraitIds.CONSCIENCE);
            try {
                table.traits.setTraitEnabled(TraitIds.CONSCIENCE, true);
                traits.addPendingTrait(TraitIds.CONSCIENCE);
                table.ready();
                table.game.setFade(59);
                require(!DualSelectService.holdStart(table.world), "an early direct initialization is not held");
                table.game.setFade(60);
                require(record(() -> DualSelectService.holdStart(table.world)), "ordinary murder holds at black");
                require(ASSIGNED.isEmpty() && !table.game.hasAnyRole(kind)
                                && table.history.recentRoleIds(kind.getUuid()).isEmpty()
                                && traits.hasPendingTrait(TraitIds.CONSCIENCE) && traits.getActiveTraitIds().isEmpty(),
                        "boarding gives out no role, kit, history or trait and takes no lock");
                table.pick.choose(kind.getUuid(), 0);
                DualRoleSelectionComponent view = viewFor(table, kind);
                require(view.phase() == DualRoleSelectionComponent.Phase.BOARDING && !view.isChoosing()
                                && view.ticksLeft() == 15 * 20 && view.localOptions().isEmpty() && view.localChoice() == -1
                                && FactionIds.CIVILIAN.equals(view.localBoardingFaction()),
                        "the Conscience killer sees only the civilian faction for fifteen seconds");
                require(FactionIds.KILLER.equals(viewFor(table, players.get(1)).localBoardingFaction())
                                && viewFor(table, table.fake("ds-outside")).localBoardingFaction() == null,
                        "the other killer sees their own faction and outsiders see none");
                DualSelectDraw.Deal plan = table.pick.boarding();
                require(plan.beforeCompensation().size() == 1, "one civilian makes up for Conscience");
                UUID extra = plan.beforeCompensation().keySet().iterator().next();
                traits.removePendingTrait(TraitIds.CONSCIENCE);
                table.advance(DrawPreview.FACTION_TICKS - 1);
                require(table.pick.ticksLeft() == 1 && table.pick.countDown(++table.tick),
                        "the last boarding tick releases the start without a pick");
                record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game));
                require(ASSIGNED.size() == players.size() && traits.hasActiveTrait(TraitIds.CONSCIENCE),
                        "every role is handed out once with the pinned traits, not a fresh roll");
                require(ASSIGNED.contains(new Assigned(extra, plan.dealt().get(extra))),
                        "RoleAssigned sees the preview's exact compensation role");
                require(table.pick.phase() == DualRoleSelectionComponent.Phase.IDLE
                                && viewFor(table, kind).localBoardingFaction() == null,
                        "the real deal ends the boarding display");
            } finally {
                traits.clearPendingTraits();
                table.traits.setTraitEnabled(TraitIds.CONSCIENCE, enabled);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lobbyLocksDecideBoardingAndConscienceBeforeTransfer(TestContext test) {
        try (Table table = new Table(test)) {
            table.game.setGameMode(WatheGameModes.MURDER);
            table.traits.setTraitSlotRollChance(0.0F);
            List<ServerPlayerEntity> players = table.add(18);
            ServerPlayerEntity kind = players.getFirst();
            ServerPlayerEntity savior = players.get(1);
            table.selector.addForcedRole(WatheRoles.KILLER, kind.getUuid());
            table.selector.addForcedRole(SparkDlcRoles.savior(), savior.getUuid());
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(kind);
            boolean enabled = table.traits.isTraitEnabled(TraitIds.CONSCIENCE);
            ServerWorld lobby = table.world.getServer().getWorld(World.NETHER);
            try {
                table.traits.setTraitEnabled(TraitIds.CONSCIENCE, true);
                traits.addPendingTrait(TraitIds.CONSCIENCE);
                for (ServerPlayerEntity player : players) {
                    player.teleport(lobby, player.getX(), 70, player.getZ(), 0, 0);
                }
                require(SlimeRuntimeAccess.holdsStart(table.world, players), "the lobby holds the start before transfer");
                require(FactionIds.CIVILIAN.equals(viewFor(table, kind).localBoardingFaction())
                                && FactionIds.CIVILIAN.equals(viewFor(table, savior).localBoardingFaction()),
                        "the Conscience killer and the Savior both board as civilians");
                countDownToReady(table.pick, table);
                require(table.pick.plannedRole(kind.getUuid()) == WatheRoles.KILLER
                                && table.pick.plannedRole(savior.getUuid()) == SparkDlcRoles.savior()
                                && table.pick.boarding().beforeCompensation().size() == 1 && traits.hasPendingTrait(TraitIds.CONSCIENCE),
                        "the preview honors both lobby locks and makes up for Conscience without consuming it");
                for (ServerPlayerEntity player : players) {
                    player.teleport(table.world, player.getX(), table.anchor.getY(), player.getZ(), 0, 0);
                }
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);
                require(table.game.getRole(savior) == SparkDlcRoles.savior() && table.game.getRole(kind) == WatheRoles.KILLER
                                && traits.hasActiveTrait(TraitIds.CONSCIENCE) && !traits.hasPendingTrait(TraitIds.CONSCIENCE),
                        "the real deal commits both locks and Conscience");
            } finally {
                traits.clearPendingTraits();
                table.traits.setTraitEnabled(TraitIds.CONSCIENCE, enabled);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lateSaviorLockDoesNotTradeAKillerForAnExtraPoliceSeat(TestContext test) {
        try (Table table = new Table(test)) {
            table.game.setGameMode(WatheGameModes.MURDER);
            table.traits.setTraitSlotRollChance(0.0F);
            List<ServerPlayerEntity> players = table.add(18);
            int killers = table.game.getKillerDividend();
            int police = table.game.getVigilanteDividend();
            try {
                table.game.setKillerDividend(6);
                table.game.setVigilanteDividend(7);
                for (ServerPlayerEntity player : players.subList(0, 3)) {
                    table.selector.addForcedRole(WatheRoles.KILLER, player.getUuid());
                }
                table.ready();
                require(DualSelectService.holdStart(table.world), "ordinary murder boards before the deal");
                ServerPlayerEntity changed = players.getFirst();
                require(FactionIds.KILLER.equals(viewFor(table, changed).localBoardingFaction()), "boards as a killer");
                table.selector.addForcedRole(WatheRoles.KILLER, players.get(1).getUuid());
                table.selector.addForcedRole(SparkDlcRoles.savior(), changed.getUuid());
                Identifier skill = WitchSkillRegistry.values().iterator().next().id();
                WitchPlayerComponent.KEY.get(players.get(2)).setForcedSkill(skill);
                countDownToReady(table.pick, table);
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);
                List<RoleCategory> seats = players.stream().map(table.game::getRole).map(RoleHistoryComponent::categoryOf).toList();
                require(skill.equals(WitchPlayerComponent.KEY.get(players.get(2)).getForcedSkillId()),
                        "this round's killer kit does not consume a skill queued during boarding");
                require(table.game.getRole(changed) == WatheRoles.KILLER
                                && table.selector.getForcedRoleForPlayer(changed.getUuid()) == SparkDlcRoles.savior()
                                && table.selector.getForcedRoleForPlayer(players.get(1).getUuid()) == WatheRoles.KILLER
                                && seats.stream().filter(seat -> seat == RoleCategory.KILLER).count() == 3
                                && seats.stream().filter(seat -> seat == RoleCategory.VIGILANTE).count() == 2,
                        "the Savior and repeat killer locks wait, leaving three killers and two police: " + seats);
            } finally {
                table.game.setKillerDividend(killers);
                table.game.setVigilanteDividend(police);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lockingTheCompensationPlayerStillMakesUpForConscience(TestContext test) {
        try (Table table = new Table(test)) {
            table.game.setGameMode(WatheGameModes.MURDER);
            table.traits.setTraitSlotRollChance(0.0F);
            List<ServerPlayerEntity> players = table.add(18);
            ServerPlayerEntity kind = players.getFirst();
            table.selector.addForcedRole(WatheRoles.KILLER, kind.getUuid());
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(kind);
            boolean enabled = table.traits.isTraitEnabled(TraitIds.CONSCIENCE);
            try {
                table.traits.setTraitEnabled(TraitIds.CONSCIENCE, true);
                traits.addPendingTrait(TraitIds.CONSCIENCE);
                table.ready();
                require(DualSelectService.holdStart(table.world), "ordinary murder boards before the deal");
                UUID extra = table.pick.boarding().beforeCompensation().keySet().iterator().next();
                Role planned = table.pick.boarding().dealt().get(extra);
                table.selector.addForcedRole(SparkDlcRoles.savior(), extra);
                table.advance(DrawPreview.ENTRANCE_TICKS - 1);
                require(DualSelectService.holdStart(table.world), "the common platform keeps the opening held");
                long shown = players.stream().filter(player ->
                        FactionIds.KILLER.equals(viewFor(table, player).localBoardingFaction())).count();
                countDownToReady(table.pick, table);
                int dealt = MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);
                require(table.game.getRoles().get(extra) == planned && traits.hasActiveTrait(TraitIds.CONSCIENCE)
                                && table.selector.getForcedRoleForPlayer(extra) == SparkDlcRoles.savior()
                                && shown == players.size() / table.game.getKillerDividend() && dealt == shown,
                        "the platform and the real deal still have all public killers: " + shown + " / " + dealt);
            } finally {
                traits.clearPendingTraits();
                table.traits.setTraitEnabled(TraitIds.CONSCIENCE, enabled);
            }
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void movingDioDuringBoardingDoesNotGiveHimBothKillerSeats(TestContext test) {
        try (Table table = new Table(test)) {
            table.game.setGameMode(WatheGameModes.MURDER);
            table.traits.setTraitSlotRollChance(0.0F);
            List<ServerPlayerEntity> players = table.add(2 * table.game.getKillerDividend());
            Role dio = SparkDlcRoles.dio();
            UUID first = players.getFirst().getUuid();
            UUID otherKiller = players.get(1).getUuid();
            UUID second = players.get(2).getUuid();
            table.selector.addForcedRole(dio, first);
            table.selector.addForcedRole(WatheRoles.KILLER, otherKiller);
            table.selector.addForcedRole(WatheRoles.CIVILIAN, second);
            table.ready();
            require(DualSelectService.holdStart(table.world), "ordinary murder boards before the deal");
            countDownToReady(table.pick, table);
            require(table.pick.plannedRole(first) == dio && table.pick.plannedRole(second) == WatheRoles.CIVILIAN,
                    "the preview seats Dio and the civilian before the lock moves");

            // Move the one lock, not a second forced Dio. / 改指定另一人为迪奥，而非强制指定两名迪奥。
            table.selector.removeForcedRole(first);
            table.selector.removeForcedRole(second);
            table.selector.addForcedRole(dio, second);
            int count = record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(
                    table.world, players, table.game));
            require(count == 2 && table.game.getRole(first) == dio && table.game.getRole(second) == WatheRoles.CIVILIAN
                            && table.selector.getForcedRoleForPlayer(second) == dio
                            && table.game.getRole(otherKiller) == WatheRoles.KILLER
                            && ASSIGNED.stream().filter(dealt -> dealt.role() == SparkDlcRoles.jotaro()).count() == 1,
                    "one Dio, one other killer and one Jotaro: " + ASSIGNED.stream().map(a -> id(a.role())).toList());
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void murderRestartsBoardingWhenTheOnlyKillerLeaves(TestContext test) {
        try (Table table = new Table(test)) {
            table.game.setGameMode(WatheGameModes.MURDER);
            table.game.getRoles().clear();
            table.traits.setTraitSlotRollChance(0.0F);
            List<ServerPlayerEntity> players = table.add(table.game.getKillerDividend() + 1);
            ServerPlayerEntity killer = players.removeFirst();
            table.selector.addForcedRole(WatheRoles.KILLER, killer.getUuid());
            for (ServerPlayerEntity player : players) {
                table.selector.addForcedRole(WatheRoles.CIVILIAN, player.getUuid());
            }
            table.ready();
            require(DualSelectService.holdStart(table.world), "the ordinary deal is held");
            table.advance(DrawPreview.FACTION_TICKS - 1);
            require(SlimeRuntimeAccess.holdsStart(table.world, players)
                            && table.pick.phase() == DualRoleSelectionComponent.Phase.IDLE
                            && table.selector.getForcedRoleForPlayer(killer.getUuid()) == WatheRoles.KILLER,
                    "cancel the old boarding and restore its locks instead of silently changing a faction");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void dualWithoutAlternativesBoardsWithoutAChoiceSheet(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0F);
            List<ServerPlayerEntity> players = table.add(3);
            Role locked = table.firstOrdinarySeat(FactionCategory.CIVILIAN);
            for (ServerPlayerEntity player : players) {
                table.selector.addForcedRole(locked, player.getUuid());
            }
            table.ready();
            require(DualSelectService.holdStart(table.world) && DualSelectService.holdStart(table.world),
                    "a dual deal without alternatives holds both attempts on the dispatch tick");
            DualRoleSelectionComponent view = viewFor(table, players.getFirst());
            require(view.ticksLeft() == DrawPreview.FACTION_TICKS && view.localOptions().isEmpty()
                            && FactionIds.CIVILIAN.equals(view.localBoardingFaction()),
                    "no extra choice time and no role ids when nobody can pick");
            table.selector.forcedRoles.clear();
            table.selector.addForcedRole(WatheRoles.KILLER, players.get(1).getUuid());
            countDownToReady(table.pick, table);
            record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(
                    table.world, players.subList(0, 2), table.game));
            require(ASSIGNED.equals(List.of(new Assigned(players.getFirst().getUuid(), locked),
                            new Assigned(players.get(1).getUuid(), locked)))
                            && table.selector.getForcedRoleForPlayer(players.get(1).getUuid()) == WatheRoles.KILLER
                            && table.selector.getForcedRoleForPlayer(players.get(2).getUuid()) == locked,
                    "a late lock and a leaver's unused lock both wait for the next round");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void newYearPigIsNeverAPlayerSeat(TestContext test) {
        try (Table table = new Table(test)) {
            ServerPlayerEntity player = table.add(1).getFirst();
            Role pig = SparkDlcRoles.newYearPig();
            require(pig.getFaction() == Faction.NEUTRAL && FactionIds.NEUTRAL.equals(SparkFactionApi.resolveBaseFaction(pig)),
                    "the NPC belongs to the neutral faction");
            require(!pig.shouldAppear(table.selector.createSelectionContext(table.world, table.game, List.of(player)))
                            && !DualSelectOffers.isOrdinarySeat(pig, tiedRoles()),
                    "neither the murder draw nor a dual-select offer may deal the NPC");
            require(WatheForcedRoles.findForceableRole(pig.identifier().getPath()) == null,
                    "the command and codex cannot lock the NPC");

            Role other = SparkDlcRoles.lostSoul();
            table.selector.addForcedRole(other, player.getUuid());
            table.selector.addForcedRole(pig, player.getUuid());
            require(table.selector.getForcedRoleForPlayer(player.getUuid()) == other,
                    "an invalid lock must not replace another undrawn neutral");
            table.game.addRole(player, other);
            table.game.addRole(player, pig);
            table.game.addRole(player.getUuid(), pig);
            require(table.game.getRole(player) == other, "neither direct assignment can turn a player into the NPC");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void offersStayInsideTheirGroup(TestContext test) {
        try (Table table = new Table(test)) {
            List<ServerPlayerEntity> everyone = table.add(24);
            Set<Role> tied = tiedRoles();
            Map<FactionCategory, Integer> coverage = new EnumMap<>(FactionCategory.class);
            int[] sizes = {12, 16, 20, 24};
            for (int run = 0; run < 32; run++) {
                List<ServerPlayerEntity> players = everyone.subList(0, sizes[run % sizes.length]);
                DualSelectDraw.Deal deal = DualSelectDraw.preview(table.world, table.game, players);
                Set<Role> dealtRoles = new HashSet<>(deal.dealt().values());
                Set<Role> alternatives = new HashSet<>();
                for (Map.Entry<UUID, DualRoleSelectionComponent.Offer> entry : deal.offers().entrySet()) {
                    Role dealt = entry.getValue().dealt();
                    Role alternative = entry.getValue().alternative();
                    if (alternative == null) {
                        continue;
                    }
                    String what = "run " + run + ": " + dealt.identifier() + " -> " + alternative.identifier();
                    require(alternatives.add(alternative), what + " is offered twice");
                    require(!dealtRoles.contains(alternative), what + " was already dealt");
                    require(table.game.isRoleEnabled(alternative), what + " is disabled");
                    require(DualSelectOffers.isOrdinarySeat(dealt, tied), what + " starts from no ordinary seat");
                    require(DualSelectOffers.isOrdinarySeat(alternative, tied), what + " is no ordinary seat");
                    FactionCategory category = SparkFactionApi.factionCategory(dealt);
                    require(SparkFactionApi.factionCategory(alternative) == category, what + " changes the faction");
                    require(alternative.canUseKiller() == dealt.canUseKiller(), what + " changes the killer team");
                    require(alternative.isInnocent() == dealt.isInnocent(), what + " changes the innocent count");
                    for (Role role : List.of(dealt, alternative)) {
                        require(!PoliceRoles.contains(role), what + " involves a police role");
                        require(!tied.contains(role), what + " involves a tied role");
                    }
                    for (Role other : deal.dealt().values()) {
                        require(other == dealt || !(alternative.excludes(other) || other.excludes(alternative)),
                                what + " excludes " + other.identifier() + ", which is in play");
                    }
                    coverage.merge(category, 1, Integer::sum);
                }
                for (Role alternative : alternatives) {
                    for (Role other : alternatives) {
                        require(alternative == other || !alternative.excludes(other),
                                "run " + run + ": alternatives " + alternative.identifier() + " and "
                                        + other.identifier() + " exclude each other");
                    }
                }
                require(table.game.getRoles().keySet().stream().noneMatch(uuids(players)::contains),
                        "run " + run + ": the preview leaves no role behind");
            }
            LOGGER.info("Dual-select offer coverage over 32 previews: {}", coverage);
            require(coverage.getOrDefault(FactionCategory.CIVILIAN, 0) > 0, "no civilian alternative in 32 previews");
            require(coverage.getOrDefault(FactionCategory.KILLER, 0) > 0, "no killer alternative in 32 previews");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void impostorBoardsAsKillerWithoutForcingConscience(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(18);
            ServerPlayerEntity impostor = players.getFirst();
            table.selector.addForcedRole(WatheRoles.CIVILIAN, impostor.getUuid());
            TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(impostor);
            traits.addPendingTrait(TraitIds.IMPOSTOR);
            table.ready();
            require(DualSelectService.holdStart(table.world), "dual boarding holds the start");
            DualSelectDraw.Deal deal = table.pick.boarding();
            require(FactionIds.KILLER.equals(viewFor(table, impostor).localBoardingFaction())
                            && deal.beforeCompensation().isEmpty()
                            && deal.traits().players().stream().noneMatch(deal.traits()::carriesConscience),
                    "an Impostor alone boards as a killer without forcing a Conscience or a replacement");
            countDownToReady(table.pick, table);
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);
            require(table.game.getRole(impostor) == WatheRoles.CIVILIAN && traits.hasActiveTrait(TraitIds.IMPOSTOR)
                            && FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(impostor, table.game)),
                    "the Impostor keeps a civilian role on the killer team");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void realDrawDealsThePickedRolesOnce(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(18);
            ServerPlayerEntity kind = players.getFirst();
            table.selector.addForcedRole(WatheRoles.KILLER, kind.getUuid());
            TraitPlayerComponent.KEY.get(kind).addPendingTrait(TraitIds.CONSCIENCE);
            DualSelectDraw.Deal deal = null;
            for (int attempt = 0; attempt < 20; attempt++) {
                deal = DualSelectDraw.preview(table.world, table.game, players);
                if (pickers(deal).size() >= 2 && pickers(deal).containsAll(deal.beforeCompensation().keySet())) {
                    break;
                }
            }
            List<UUID> pickers = pickers(Objects.requireNonNull(deal));
            require(deal.beforeCompensation().size() == 1, "one compensation killer before the choice");
            UUID extra = deal.beforeCompensation().keySet().iterator().next();
            require(pickers.size() >= 2 && pickers.contains(extra), "the compensation killer can pick");
            table.pick.begin(table.world, deal, players);
            Map<UUID, Identifier> shown = new LinkedHashMap<>();
            for (ServerPlayerEntity player : players) {
                DualRoleSelectionComponent view = viewFor(table, player);
                require(view.localOptions().isEmpty() && view.ticksLeft() == DrawPreview.FACTION_TICKS,
                        "boarding reveals no role choices");
                shown.put(player.getUuid(), view.localBoardingFaction());
            }
            require(FactionIds.CIVILIAN.equals(shown.get(kind.getUuid())) && FactionIds.KILLER.equals(shown.get(extra)),
                    "the Conscience holder and the compensation killer board on opposite sides");
            table.advance(DrawPreview.FACTION_TICKS);
            require(table.pick.phase() == DualRoleSelectionComponent.Phase.CHOOSING && table.pick.isChoosing(),
                    "the pick is open");
            for (UUID picker : pickers) {
                table.pick.choose(picker, 1);
            }
            UUID keeper = pickers.stream().filter(player -> !player.equals(extra)).findFirst().orElseThrow();
            table.pick.choose(keeper, 0);

            Map<UUID, Role> expected = new LinkedHashMap<>();
            for (Map.Entry<UUID, DualRoleSelectionComponent.Offer> entry : deal.offers().entrySet()) {
                DualRoleSelectionComponent.Offer offer = entry.getValue();
                boolean switched = offer.alternative() != null && !entry.getKey().equals(keeper);
                expected.put(entry.getKey(), switched ? offer.alternative() : offer.dealt());
            }
            countDownToReady(table.pick, table);
            expected.forEach((player, role) -> require(table.pick.plannedRole(player) == role,
                    "the plan holds the pick of " + player));

            record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game));

            for (ServerPlayerEntity player : players) {
                Role role = table.game.getRole(player);
                require(shown.get(player.getUuid()).equals(SparkFactionApi.resolveEffectiveFaction(player, table.game)),
                        "the boarding faction matches the final faction for " + player.getName().getString());
                require(role == expected.get(player.getUuid()), player.getName().getString() + " was dealt "
                        + id(role) + " instead of the picked " + id(expected.get(player.getUuid())));
            }
            Map<UUID, List<Role>> calls = new HashMap<>();
            for (Assigned assigned : ASSIGNED) {
                calls.computeIfAbsent(assigned.player(), ignored -> new ArrayList<>()).add(assigned.role());
            }
            require(calls.keySet().equals(uuids(players)), "RoleAssigned fired for the dealt players only");
            calls.forEach((player, roles) -> require(roles.size() == 1 && roles.getFirst() == expected.get(player),
                    "RoleAssigned fired once, with the final role, for " + player + ": " + roles.stream()
                            .map(DualSelectGameTest::id).toList()));
            require(table.pick.phase() == DualRoleSelectionComponent.Phase.IDLE, "the real deal ends the pick");
            if (table.game.getRoleHistoryWindow() > 0) {
                for (ServerPlayerEntity player : players) {
                    require(table.history.recentRoleIds(player.getUuid())
                                    .contains(expected.get(player.getUuid()).identifier().toString()),
                            "the role history holds the final role of " + player.getName().getString());
                }
            }
        }
        test.complete();
    }

    /**
     * A planned Jotaro needs a Dio at the real deal unless explicitly forced before boarding.
     * 正式发牌时计划中的承太郎需要迪奥，除非登车前已强制指定。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPlannedJotaroWithoutHisDioIsDealtAgain(TestContext test) {
        Role dio = SparkDlcRoles.dio();
        Role jotaro = SparkDlcRoles.jotaro();
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            boolean dioEnabledBefore = table.game.isRoleEnabled(dio);
            try {
                // No fresh Dio from Wathe's killer pass: the planned one is the only way to a Dio here.
                // Wathe 的杀手分配不会再抽出新的迪奥：这里只有方案能带来迪奥。
                table.game.setRoleEnabled(dio, false);
                List<ServerPlayerEntity> players = table.add(8);
                ServerPlayerEntity a = players.get(0);
                ServerPlayerEntity b = players.get(1);
                DualSelectDraw.Deal pair = new DualSelectDraw.Deal(Map.of(a.getUuid(), dio, b.getUuid(), jotaro),
                        Map.of(), new PlannedRoundTraits(Map.of()), Map.of());

                // The pair is whole: both are dealt as planned. / 搭档完整：两人都按方案发牌。
                table.pick.begin(table.world, pair, players);
                countDownToReady(table.pick, table);
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);
                require(table.game.getRole(a) == dio && table.game.getRole(b) == jotaro,
                        "the planned pair is dealt whole: " + id(table.game.getRole(a)) + ", " + id(table.game.getRole(b)));

                // Dio left before the real deal. / 迪奥在真正发牌之前离开。
                List<ServerPlayerEntity> withoutA = new ArrayList<>(players);
                withoutA.remove(a);
                table.pick.begin(table.world, pair, players);
                countDownToReady(table.pick, table);
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, withoutA, table.game);
                requireNoLoneJotaro(table, withoutA, b, "Dio left");

                // An admin's forced Jotaro stays, Dio or not. / 管理员强制指定的承太郎保留，无论有没有迪奥。
                table.selector.addForcedRole(jotaro, b.getUuid());
                table.pick.begin(table.world, pair, players);
                countDownToReady(table.pick, table);
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, withoutA, table.game);
                require(table.game.getRole(b) == jotaro, "an admin's forced Jotaro is left as forced: "
                        + id(table.game.getRole(b)));
            } finally {
                table.game.setRoleEnabled(dio, dioEnabledBefore);
            }
        }
        test.complete();
    }

    private static void requireNoLoneJotaro(Table table, List<ServerPlayerEntity> dealt, ServerPlayerEntity planned,
                                            String when) {
        Role jotaro = SparkDlcRoles.jotaro();
        for (ServerPlayerEntity player : dealt) {
            Role role = table.game.getRole(player);
            require(role != null && role != WatheRoles.NO_ROLE, when + ": everybody is seated");
            require(role != jotaro && role != SparkDlcRoles.dio(), when + ": no Jotaro without a Dio, but "
                    + player.getName().getString() + " is " + id(role));
        }
        require(table.game.getRole(planned).getFaction() == Faction.CIVILIAN,
                when + ": the planned Jotaro gets a seat of the civilian pass: " + id(table.game.getRole(planned)));
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void skippingBoardingOpensDualPicksImmediately(TestContext test) {
        var state = MapControl.state(test.getWorld().getServer());
        boolean previous = state.openingAnimation();
        try (Table table = new Table(test)) {
            state.setOpeningAnimation(false);
            ServerPlayerEntity player = table.fake("ds-skip");
            Role other = table.firstOrdinarySeat(FactionCategory.CIVILIAN);
            var offer = new DualRoleSelectionComponent.Offer(WatheRoles.CIVILIAN, other);
            var deal = new DualSelectDraw.Deal(Map.of(player.getUuid(), offer.dealt()), Map.of(player.getUuid(), offer),
                    new PlannedRoundTraits(Map.of()), Map.of());
            table.pick.begin(table.world, deal, List.of(player));
            table.pick.choose(player.getUuid(), 1);
            DualRoleSelectionComponent view = viewFor(table, player);
            require(view.isChoosing() && view.localChoice() == 1
                            && view.ticksLeft() == DualRoleSelectionComponent.CHOOSE_TICKS + DualRoleSelectionComponent.REVEAL_TICKS,
                    "the first tick accepts a choice and leaves both sheet clocks intact");
        } finally {
            state.setOpeningAnimation(previous);
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void picksAreOnlyTakenWhileOpen(TestContext test) {
        try (Table table = new Table(test)) {
            Role dealt = WatheRoles.CIVILIAN;
            Role alternative = table.firstOrdinarySeat(FactionCategory.CIVILIAN);
            ServerPlayerEntity badIndex = table.fake("ds-index");
            ServerPlayerEntity noAlternative = table.fake("ds-notice");
            ServerPlayerEntity late = table.fake("ds-late");
            ServerPlayerEntity neverChose = table.fake("ds-never");
            Map<UUID, DualRoleSelectionComponent.Offer> offers = new LinkedHashMap<>();
            offers.put(badIndex.getUuid(), new DualRoleSelectionComponent.Offer(dealt, alternative));
            offers.put(noAlternative.getUuid(), new DualRoleSelectionComponent.Offer(dealt, null));
            offers.put(late.getUuid(), new DualRoleSelectionComponent.Offer(dealt, alternative));
            offers.put(neverChose.getUuid(), new DualRoleSelectionComponent.Offer(dealt, alternative));
            table.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            table.game.setFade(60);
            Map<UUID, Role> seats = new LinkedHashMap<>();
            offers.forEach((uuid, offer) -> seats.put(uuid, offer.dealt()));
            table.pick.begin(table.world, new DualSelectDraw.Deal(seats, offers, new PlannedRoundTraits(Map.of()), Map.of()),
                    List.of(badIndex, noAlternative, late, neverChose));
            require(DualSelectService.holdStart(table.world)
                            && table.pick.ticksLeft() == DualRoleSelectionComponent.TOTAL_TICKS,
                    "another start attempt on the deal tick must not shorten the faction display");
            DualRoleSelectionComponent notice = viewFor(table, noAlternative);
            require(FactionIds.CIVILIAN.equals(notice.localBoardingFaction()) && notice.localOptions().isEmpty(),
                    "a notice player sees the faction of their own dealt role");
            table.advance(DrawPreview.FACTION_TICKS - 1);
            table.pick.choose(badIndex.getUuid(), 1);
            DualRoleSelectionComponent before = viewFor(table, badIndex);
            require(before.ticksLeft() == 1 && before.localOptions().isEmpty() && before.localChoice() == -1,
                    "a pick on the last faction tick is ignored");
            table.advance(1);
            table.pick.choose(badIndex.getUuid(), 1);
            DualRoleSelectionComponent open = viewFor(table, badIndex);
            require(open.isChoosing() && open.localChoice() == 1
                            && open.localOptions().equals(List.of(dealt.identifier(), alternative.identifier())),
                    "the first tick of the pick window accepts a choice");
            table.pick.choose(badIndex.getUuid(), 2);
            table.pick.choose(badIndex.getUuid(), -1);
            require(viewFor(table, badIndex).localChoice() == 1, "an index other than 0 or 1 is ignored");
            table.pick.choose(noAlternative.getUuid(), 1);
            table.pick.choose(noAlternative.getUuid(), 0);
            require(viewFor(table, noAlternative).localChoice() == -1, "a player without an alternative cannot pick");
            table.pick.choose(UUID.randomUUID(), 1);

            table.pick.choose(late.getUuid(), 1);
            table.advance(DualRoleSelectionComponent.CHOOSE_TICKS);
            require(!table.pick.isChoosing() && table.pick.phase() == DualRoleSelectionComponent.Phase.CHOOSING,
                    "the locked-in role is on show");
            table.pick.choose(late.getUuid(), 0);
            table.pick.choose(neverChose.getUuid(), 1);
            require(viewFor(table, late).localChoice() == 1, "a pick after the choosing time is ignored");
            require(viewFor(table, neverChose).localChoice() == -1, "a first pick after the choosing time is ignored");

            countDownToReady(table.pick, table);
            require(table.pick.plannedRole(badIndex.getUuid()) == alternative, "the valid pick stands");
            require(table.pick.plannedRole(noAlternative.getUuid()) == dealt, "the notice player keeps the dealt role");
            require(table.pick.plannedRole(late.getUuid()) == alternative, "the pick made in time stands");
            require(table.pick.plannedRole(neverChose.getUuid()) == dealt, "no pick in time keeps the dealt role");
            table.pick.choose(late.getUuid(), 0);
            require(table.pick.plannedRole(late.getUuid()) == alternative, "a pick after the end is ignored");
        }
        test.complete();
    }

    /**
     * The view the server would send to this player, read back through a client-side copy of the component.
     * 服务端会发给该玩家的视图，通过组件的客户端副本读回。
     */
    private static DualRoleSelectionComponent viewFor(Table table, ServerPlayerEntity player) {
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), table.world.getRegistryManager());
        try {
            table.pick.writeSyncPacket(buf, player);
            DualRoleSelectionComponent view = new DualRoleSelectionComponent(table.world.getScoreboard(), null);
            view.applySyncPacket(buf);
            return view;
        } finally {
            buf.release();
        }
    }

    private static void countDownToReady(DualRoleSelectionComponent pick, Table table) {
        int attempts = 0;
        while (!pick.countDown(++table.tick)) {
            require(++attempts < DualRoleSelectionComponent.TOTAL_TICKS, "the pick ends within its time");
        }
        require(pick.phase() == DualRoleSelectionComponent.Phase.READY, "the ended pick is ready");
    }

    private static List<UUID> pickers(DualSelectDraw.Deal deal) {
        return deal.offers().entrySet().stream()
                .filter(entry -> entry.getValue().alternative() != null)
                .map(Map.Entry::getKey)
                .toList();
    }

    private static <T> T record(java.util.function.Supplier<T> action) {
        if (!listening) {
            listening = true;
            RoleAssigned.EVENT.register((player, role) -> {
                if (recording) {
                    ASSIGNED.add(new Assigned(player.getUuid(), role));
                }
            });
        }
        ASSIGNED.clear();
        recording = true;
        try {
            return action.get();
        } finally {
            recording = false;
        }
    }

    /** The same roles {@code DualSelectOffers} keeps out of a switch. / 与 {@code DualSelectOffers} 排除在换选之外的身份相同。 */
    private static Set<Role> tiedRoles() {
        return Set.of(
                SparkDlcRoles.hunter(),
                SparkDlcRoles.orthopedist(),
                Noellesroles.SERIAL_KILLER,
                Noellesroles.BODYGUARD,
                SparkDlcRoles.murderousWitch(),
                SparkDlcRoles.dio(),
                SparkDlcRoles.jotaro()
        );
    }

    private static Map<Role, List<UUID>> copy(Map<Role, List<UUID>> forced) {
        Map<Role, List<UUID>> copy = new LinkedHashMap<>();
        forced.forEach((role, players) -> copy.put(role, new ArrayList<>(players)));
        return copy;
    }

    private static Set<UUID> uuids(List<ServerPlayerEntity> players) {
        Set<UUID> uuids = new LinkedHashSet<>();
        players.forEach(player -> uuids.add(player.getUuid()));
        return uuids;
    }

    private static String id(@Nullable Role role) {
        return role == null ? "nothing" : role.identifier().toString();
    }

    private static void require(boolean value, String description) {
        if (!value) {
            throw new GameTestException(description);
        }
    }

    /**
     * A dual-select table: the mode switched on, fake players in the world, and every global the draw and the pick
     * touch remembered so that {@link #close} puts it back.
     * 一张双选牌桌：开启双选模式、世界中的假玩家，并记住抽取与抉择会触及的每个全局状态，由 {@link #close} 恢复。
     */
    private static final class Table implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final ScoreboardRoleSelectorComponent selector;
        final RoleHistoryComponent history;
        final TraitWorldComponent traits;
        final DualRoleSelectionComponent pick;
        final BlockPos anchor;
        private final GameMode previousMode;
        private final GameWorldComponent.GameStatus previousStatus;
        private final int previousFade;
        private final Box previousReadyArea;
        private final Map<UUID, Role> previousRoles;
        private final Map<UUID, GameProfile> previousProfiles;
        private final Map<Role, List<UUID>> previousForced;
        private final NbtCompound previousHistory = new NbtCompound();
        private final float previousTraitChance;
        private final List<ServerPlayerEntity> players = new ArrayList<>();
        private final List<ServerPlayerEntity> connected = new ArrayList<>();
        private int tick;

        Table(TestContext test) {
            world = test.getWorld();
            tick = world.getServer().getTicks();
            game = GameWorldComponent.KEY.get(world);
            selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
            history = RoleHistoryComponent.KEY.get(world.getScoreboard());
            traits = TraitWorldComponent.KEY.get(world);
            pick = DualRoleSelectionComponent.KEY.get(world.getServer().getScoreboard());
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            previousMode = game.getGameMode();
            previousStatus = game.getGameStatus();
            previousFade = game.getFade();
            previousReadyArea = MapVariablesWorldComponent.KEY.get(world).getReadyArea();
            previousRoles = new HashMap<>(game.getRoles());
            previousProfiles = new HashMap<>(game.getGameProfiles());
            previousForced = copy(selector.forcedRoles);
            history.writeToNbt(previousHistory, world.getRegistryManager());
            previousTraitChance = traits.getTraitSlotRollChance();
            require(pick.phase() == DualRoleSelectionComponent.Phase.IDLE, "no other pick is running");
            GameMode dual = WatheGameModes.GAME_MODES.get(DualSelectService.MODE_ID);
            require(dual instanceof DualRoleGameMode, "the dual-select mode is registered");
            game.setGameMode(dual);
            require(DualSelectService.isDualSelectRound(game), "the table plays the dual-select mode");
        }

        void ready() {
            Box area = connected.getFirst().getBoundingBox();
            for (ServerPlayerEntity player : connected) {
                area = area.union(player.getBoundingBox());
            }
            MapVariablesWorldComponent.KEY.get(world).setReadyArea(area.expand(0.25D));
            game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            game.setFade(60);
        }

        void advance(int ticks) {
            for (int i = 0; i < ticks; i++) {
                require(!pick.countDown(++tick), "the pick ended early");
            }
        }

        /** A fake player outside the world. / 不在世界中的假玩家。 */
        ServerPlayerEntity fake(String name) {
            ServerPlayerEntity player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name));
            players.add(player);
            return player;
        }

        /** Fake players standing in the world, where Wathe's forced roles find them. / 站在世界中的假玩家，Wathe 的强制身份能找到他们。 */
        List<ServerPlayerEntity> add(int count) {
            List<ServerPlayerEntity> added = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                ServerPlayerEntity player = fake("ds-" + connected.size());
                Vec3d at = Vec3d.ofBottomCenter(anchor.add(i % 4, 0, i / 4));
                player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
                player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
                world.onPlayerConnected(player);
                connected.add(player);
                added.add(player);
            }
            return added;
        }

        /** The first enabled ordinary seat of a group, in registry order. / 某组中按注册顺序第一个已启用的普通座位。 */
        Role firstOrdinarySeat(FactionCategory category) {
            Set<Role> tied = tiedRoles();
            for (Role role : WatheRoles.ROLES) {
                if (DualSelectOffers.isOrdinarySeat(role, tied)
                        && SparkFactionApi.factionCategory(role) == category
                        && game.isRoleEnabled(role)) {
                    return role;
                }
            }
            throw new GameTestException("no enabled ordinary " + category.id() + " seat");
        }

        @Override
        public void close() {
            recording = false;
            pick.reset();
            for (ServerPlayerEntity player : players) {
                WitchPlayerComponent.KEY.get(player).clearForcedSkill();
            }
            for (ServerPlayerEntity player : connected) {
                player.getServerWorld().removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.getRoles().clear();
            game.getRoles().putAll(previousRoles);
            game.getGameProfiles().clear();
            game.getGameProfiles().putAll(previousProfiles);
            selector.forcedRoles.clear();
            selector.forcedRoles.putAll(copy(previousForced));
            history.readFromNbt(previousHistory, world.getRegistryManager());
            traits.setTraitSlotRollChance(previousTraitChance);
            game.setFade(previousFade);
            MapVariablesWorldComponent.KEY.get(world).setReadyArea(previousReadyArea);
            if (game.getGameStatus() != previousStatus) {
                game.setGameStatus(previousStatus);
            }
            game.setGameMode(previousMode);
        }
    }
}
