package dev.caecorthus.sparkdlc.gamemode.selfselect;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import dev.caecorthus.sparkdlc.faction.api.FactionCategory;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Mate;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectOpening.Group;
import dev.caecorthus.sparkdlc.mixin.wathe.MurderGameModeAccessor;
import dev.caecorthus.sparkdlc.role.special.wraith.progression.WraithPromotionAccess;
import dev.caecorthus.sparkdlc.role.witch.accomplice.variant.AccompliceVariantRoundComponent;
import dev.caecorthus.sparkdlc.role.witch.accomplice.variant.AccompliceVariants;
import dev.caecorthus.sparkdlc.role.witch.bewitched.BewitchedPromotionAccess;
import dev.caecorthus.sparkdlc.role.witch.bewitched.BewitchedPromotionService;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.RoleHistoryComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The self-select opening against Wathe's real role draw: the preview (roles and traits) leaves nothing behind, the
 * seats, offers and the lottery keep to the owner's rules, nobody is sent more than their own view, the real start
 * deals the final roles once with the traits that were shown, a witch's pick becomes the Bewitched promotion lock, and
 * the admin promotion locks do nothing in this mode. The class sits in the feature's package so it reaches the
 * package-private opening (one runtime package under Knot). Every global a test touches is put back when it ends,
 * since the game-test server is shared.
 * 自选开局对照 Wathe 真实身份抽取的测试：预览（身份与词条）不留痕迹，分组、选项与抽签遵守所有者的规则，任何人收到的都只有自己的
 * 视图，真正开局只按最终身份发放一次并使用展示过的词条，魔女的选择成为魔化使的晋升锁定，管理员的晋升锁定在本模式下不起作用。
 * 本类放在功能所在的包中，以便访问包内可见的开局阶段（Knot 下属于同一运行时包）。测试触及的每个全局状态都会在结束时恢复，因为
 * 游戏测试服务器是共享的。
 */
public final class SelfSelectGameTest implements FabricGameTest {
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
            List<ServerPlayerEntity> players = table.add(16);
            ServerPlayerEntity forced = players.get(0);
            table.selector.addForcedRole(WatheRoles.KILLER, forced.getUuid());
            ServerPlayerEntity skillLocked = players.get(1);
            Identifier skill = WitchSkillRegistry.values().iterator().next().id();
            WitchPlayerComponent.KEY.get(skillLocked).setForcedSkill(skill);
            ServerPlayerEntity traitLocked = players.get(2);
            TraitPlayerComponent.KEY.get(traitLocked).addPendingTrait(TraitIds.CHILDISH);

            Map<UUID, Role> rolesBefore = new HashMap<>(table.game.getRoles());
            Map<UUID, GameProfile> profilesBefore = new HashMap<>(table.game.getGameProfiles());
            Map<Role, List<UUID>> forcedBefore = copy(table.selector.forcedRoles);
            Set<Identifier> uniqueBefore = usedUniqueTraits(table);

            SelfSelectOpening opening = record(() -> SelfSelectDraw.preview(table.world, table.game, players));

            require(ASSIGNED.isEmpty(), "the preview fired RoleAssigned " + ASSIGNED.size() + " times");
            require(!DrawPreview.isPreviewing() && !DrawPreview.plansTraits() && DrawPreview.plannedTraits() == null,
                    "the preview flag is down again");
            require(table.game.getRoles().equals(rolesBefore), "the role map is what it was before the preview");
            require(table.game.getGameProfiles().equals(profilesBefore),
                    "the game profiles are what they were before the preview");
            require(copy(table.selector.forcedRoles).equals(forcedBefore),
                    "Wathe's forced roles are what they were before the preview: " + table.selector.forcedRoles);
            require(usedUniqueTraits(table).equals(uniqueBefore), "the preview marks no unique trait as used");
            require(table.board.phase() == Phase.IDLE && SelfSelectService.opening(table.world.getServer()) == null,
                    "the preview opens nothing by itself");

            Set<UUID> everyone = uuids(players);
            require(opening.dealt.keySet().equals(everyone), "the preview dealt every player: " + opening.dealt.size());
            require(opening.seats.keySet().equals(everyone), "every dealt player has a seat");
            require(opening.traits.players().equals(everyone), "the preview planned traits for every player");
            require(opening.dealt.get(forced.getUuid()) == WatheRoles.KILLER
                            && opening.seats.get(forced.getUuid()) == Seat.VIEWER,
                    "a player with a forced killer role keeps it and only reads: "
                            + id(opening.dealt.get(forced.getUuid())) + " " + opening.seats.get(forced.getUuid()));
            require(opening.seats.get(skillLocked.getUuid()) == Seat.VIEWER, "a forced skill is never offered a pick");
            require(skill.equals(WitchPlayerComponent.KEY.get(skillLocked).getForcedSkillId()),
                    "the preview does not consume a forced skill");
            for (ServerPlayerEntity player : players) {
                require(table.history.recentRoleIds(player.getUuid()).isEmpty(),
                        "the preview records no role history for " + player.getName().getString());
                require(TraitPlayerComponent.KEY.get(player).getActiveTraitIds().isEmpty(),
                        "the preview commits no traits to " + player.getName().getString());
                require(table.traits.getRoundTraitSnapshot(player.getUuid()).isEmpty(),
                        "the preview snapshots no traits of " + player.getName().getString());
            }

            // The one thing the plan takes: pending trait locks. It keeps them and can give them back.
            // 方案唯一取走的东西：待生效词条锁定。它保存着它们，并且可以归还。
            TraitPlayerComponent lockedTraits = TraitPlayerComponent.KEY.get(traitLocked);
            require(lockedTraits.getPendingTraitIds().isEmpty(), "the plan consumed the pending trait lock");
            PlannedRoundTraits.Entry entry = opening.traits.entry(traitLocked.getUuid());
            require(entry != null && entry.consumedLocks().equals(List.of(TraitIds.CHILDISH)),
                    "the plan keeps the lock it consumed");
            opening.traits.giveBackConsumedLocks(table.world.getServer());
            require(List.copyOf(lockedTraits.getPendingTraitIds()).equals(List.of(TraitIds.CHILDISH)),
                    "a plan that is dropped gives the lock back: " + lockedTraits.getPendingTraitIds());
        }
        test.complete();
    }

    /**
     * Seats and offers of the real draw, over many previews: every seat follows the rule, and every group's offer has
     * the right size, the blank role last, and only roles that group may take.
     * 多次预览下真实抽取的分组与选项：每个分组都符合规则，每个分组的选项数量正确、白板身份在最后，且只含该分组可以拿的身份。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void seatsAndOffersFollowTheRules(TestContext test) {
        try (Table table = new Table(test)) {
            List<ServerPlayerEntity> everyone = table.add(24);
            Map<String, Integer> coverage = new LinkedHashMap<>();
            int[] sizes = {12, 16, 20, 24};
            for (int run = 0; run < 32; run++) {
                List<ServerPlayerEntity> players = everyone.subList(0, sizes[run % sizes.length]);
                ServerPlayerEntity forced = players.get(run % players.size());
                table.selector.addForcedRole(WatheRoles.KILLER, forced.getUuid());
                SelfSelectOpening opening = SelfSelectDraw.preview(table.world, table.game, players);
                table.selector.removeForcedRole(forced.getUuid());
                String at = "run " + run + ": ";

                Set<Role> staying = new HashSet<>();
                for (ServerPlayerEntity player : players) {
                    UUID uuid = player.getUuid();
                    Role role = opening.dealt.get(uuid);
                    Seat faction = SelfSelectDraw.factionSeat(role);
                    boolean conscience = opening.traits.carriesConscience(uuid);
                    Seat expected = faction;
                    if (player == forced) {
                        expected = Seat.VIEWER;
                    } else if (faction == Seat.KILLER && (conscience || isTied(role))) {
                        expected = Seat.VIEWER;
                    }
                    require(opening.seats.get(uuid) == expected, at + id(role) + (conscience ? " with Conscience" : "")
                            + " sits as " + opening.seats.get(uuid) + " instead of " + expected);
                    if (expected == Seat.VIEWER && !(faction == Seat.KILLER && conscience)) {
                        staying.add(role);
                    }
                    coverage.merge(expected.name(), 1, Integer::sum);
                    if (faction == Seat.KILLER && conscience) {
                        coverage.merge("conscience killers", 1, Integer::sum);
                    }
                }
                for (Seat seat : Seat.values()) {
                    Group group = opening.groups.get(seat);
                    List<UUID> pickers = opening.seats.entrySet().stream()
                            .filter(entry -> entry.getValue() == seat && seat.picks()).map(Map.Entry::getKey).toList();
                    if (pickers.isEmpty()) {
                        require(group == null, at + "a group without pickers has no offer");
                        continue;
                    }
                    require(group != null && group.pickers().equals(pickers), at + seat + " has its pickers");
                    requireOffer(table, at + seat + ": ", seat, group, staying);
                }
                require(table.game.getRoles().keySet().stream().noneMatch(uuids(players)::contains),
                        at + "the preview leaves no role behind");
            }
            LOGGER.info("Self-select seat coverage over 32 previews: {}", coverage);
            require(coverage.getOrDefault(Seat.KILLER.name(), 0) > 0, "no picking killer in 32 previews");
            require(coverage.getOrDefault(Seat.VIEWER.name(), 0) > 0, "no viewer in 32 previews");
        }
        test.complete();
    }

    private static void requireOffer(Table table, String at, Seat seat, Group group, Set<Role> staying) {
        List<Role> offered = group.offered();
        int pickers = group.pickers().size();
        int expectedSize = Math.min(group.specials().size() + 1, (int) Math.ceil(1.5 * pickers));
        require(offered.size() == expectedSize, at + pickers + " pickers and " + group.specials().size()
                + " special roles are offered " + offered.size() + " roles instead of " + expectedSize);
        require(new HashSet<>(offered).size() == offered.size(), at + "a role is offered twice");
        require(offered.getLast() == SelfSelectDraw.blank(seat) && group.blank() == SelfSelectDraw.blank(seat),
                at + "the blank role is offered last: " + id(offered.getLast()));
        require(group.specials().containsAll(offered.subList(0, offered.size() - 1)),
                at + "everything but the blank role is a special role of the group");
        require(!group.specials().contains(group.blank()), at + "the blank role is no special role");
        for (Role special : group.specials()) {
            String what = at + id(special);
            require(table.game.isRoleEnabled(special), what + " is disabled");
            require(SelfSelectDraw.factionSeat(special) == seat, what + " belongs to another group");
            require(!staying.contains(special), what + " is held by a player who keeps it");
            for (Role other : staying) {
                require(!(special.excludes(other) || other.excludes(special)),
                        what + " excludes " + id(other) + ", which stays in play");
            }
            if (seat == Seat.KILLER) {
                require(!isTied(special) && !WatheRoles.VANILLA_ROLES.contains(special)
                        && !WatheRoles.SPECIAL_ROLES.contains(special), what + " is no ordinary special killer");
            }
        }
        Role leader = seat == Seat.WITCH ? SparkDlcRoles.grandWitch()
                : seat == Seat.JIAHAO ? Noellesroles.CORRUPT_COP : null;
        if (leader != null && offered.size() > 1 && group.specials().contains(leader)) {
            require(offered.getFirst() == leader, at + id(leader) + " is always offered");
        }
        if (seat == Seat.WITCH) {
            require(!offered.contains(SparkDlcRoles.bewitched()) && !offered.contains(SparkDlcRoles.curser()),
                    at + "neither the Bewitched nor the Curser is ever offered");
        }
    }

    /**
     * A table dealt by hand, with every kind of seat: who picks, what each group is offered, and what each player is
     * sent. Nobody is sent more than their own view.
     * 手工发牌的一桌，包含每一种分组：谁自选、各分组能选什么，以及每名玩家收到什么。任何人收到的都只有自己的视图。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void seatsOffersAndViewsOfADealtTable(TestContext test) {
        try (Table table = new Table(test)) {
            List<ServerPlayerEntity> players = table.add(16);
            List<Role> fixed = List.of(SparkDlcRoles.dio(), SparkDlcRoles.jotaro(), Noellesroles.SERIAL_KILLER,
                    SparkDlcRoles.hunter(), Noellesroles.UNDERCOVER, WatheRoles.CIVILIAN, table.neutral());
            List<Role> specials = table.specialKillers(players, fixed);
            require(specials.size() >= 4, "the test needs four special killers, found " + specials.size());
            Role x = specials.get(0);
            Role y = specials.get(1);
            Role z = specials.get(2);

            ServerPlayerEntity killer = players.get(0);
            ServerPlayerEntity conscience = players.get(1);
            ServerPlayerEntity dio = players.get(2);
            ServerPlayerEntity jotaro = players.get(3);
            ServerPlayerEntity serialKiller = players.get(4);
            ServerPlayerEntity lockedKiller = players.get(5);
            ServerPlayerEntity grandWitch = players.get(6);
            ServerPlayerEntity bewitched = players.get(7);
            ServerPlayerEntity lockedWitch = players.get(8);
            ServerPlayerEntity corruptCop = players.get(9);
            ServerPlayerEntity insider = players.get(10);
            ServerPlayerEntity civilian = players.get(11);
            ServerPlayerEntity undercover = players.get(12);
            ServerPlayerEntity neutral = players.get(13);
            ServerPlayerEntity hunter = players.get(14);
            ServerPlayerEntity plainKiller = players.get(15);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(killer, x);
            dealt.put(conscience, y);
            dealt.put(dio, SparkDlcRoles.dio());
            dealt.put(jotaro, SparkDlcRoles.jotaro());
            dealt.put(serialKiller, Noellesroles.SERIAL_KILLER);
            dealt.put(lockedKiller, z);
            dealt.put(grandWitch, SparkDlcRoles.grandWitch());
            dealt.put(bewitched, SparkDlcRoles.bewitched());
            dealt.put(lockedWitch, SparkDlcRoles.bewitched());
            dealt.put(corruptCop, Noellesroles.CORRUPT_COP);
            dealt.put(insider, SparkDlcRoles.insider());
            dealt.put(civilian, WatheRoles.CIVILIAN);
            dealt.put(undercover, Noellesroles.UNDERCOVER);
            dealt.put(neutral, table.neutral());
            dealt.put(hunter, SparkDlcRoles.hunter());
            dealt.put(plainKiller, WatheRoles.KILLER);
            Map<UUID, List<Identifier>> traits = Map.of(conscience.getUuid(), List.of(TraitIds.CONSCIENCE));
            SelfSelectOpening opening = table.deal(dealt, traits,
                    Set.of(lockedKiller.getUuid(), lockedWitch.getUuid()), 7L);

            Map<ServerPlayerEntity, Seat> expected = new LinkedHashMap<>();
            dealt.keySet().forEach(player -> expected.put(player, Seat.VIEWER));
            expected.put(killer, Seat.KILLER);
            expected.put(plainKiller, Seat.KILLER);
            expected.put(grandWitch, Seat.WITCH);
            expected.put(bewitched, Seat.WITCH);
            expected.put(corruptCop, Seat.JIAHAO);
            expected.put(insider, Seat.JIAHAO);
            expected.forEach((player, seat) -> require(opening.seats.get(player.getUuid()) == seat,
                    id(dealt.get(player)) + " sits as " + opening.seats.get(player.getUuid()) + " instead of " + seat));

            Group killers = opening.groups.get(Seat.KILLER);
            Group witches = opening.groups.get(Seat.WITCH);
            Group jiahao = opening.groups.get(Seat.JIAHAO);
            require(killers != null && witches != null && jiahao != null, "the three groups have an offer");
            require(killers.offered().size() == 3 && killers.offered().getLast() == WatheRoles.KILLER,
                    "two killers are offered three roles, the plain Killer last: " + ids(killers.offered()));
            require(killers.specials().contains(x), "a picker's dealt role is an ordinary member of the pool");
            require(killers.specials().contains(y),
                    "a real killer may take the role a Conscience killer holds: " + id(y));
            require(!killers.specials().contains(z), "the role a locked killer keeps is out of the pool");
            require(!killers.specials().contains(SparkDlcRoles.dio()) && !killers.specials().contains(SparkDlcRoles.hunter())
                    && !killers.specials().contains(Noellesroles.SERIAL_KILLER), "tied roles are never in the pool");
            require(witches.offered().size() == 3 && witches.offered().getFirst() == SparkDlcRoles.grandWitch()
                            && witches.offered().getLast() == SparkDlcRoles.accomplice()
                            && AccompliceVariants.isVariant(witches.offered().get(1)),
                    "two witches are offered the Grand Witch, a special accomplice and the Accomplice: "
                            + ids(witches.offered()));
            require(jiahao.offered().size() == 3 && jiahao.offered().getFirst() == Noellesroles.CORRUPT_COP
                            && jiahao.offered().getLast() == SparkDlcRoles.insider(),
                    "two of Team Jiahao are offered the Corrupt Cop, one more and the Insider: " + ids(jiahao.offered()));
            require(opening.factions.get(Seat.WITCH).equals(List.of(grandWitch.getUuid(), bewitched.getUuid(),
                    lockedWitch.getUuid())), "the Witch faction counts its locked member");

            SelfSelectService.open(table.world, opening);
            require(table.board.phase() == Phase.CHOOSING && table.board.ticksLeft() == SelfSelectComponent.TOTAL_TICKS,
                    "the opening starts with picks open and the whole time left");

            View killerView = seenBy(table, killer);
            require(killerView.seat() == Seat.KILLER && killerView.options().equals(killers.offeredIds())
                            && killerView.choice() == -1 && killerView.role() == null && killerView.traits().isEmpty(),
                    "a killer sees the killers' options and no role yet: " + killerView);
            require(killerView.mates().isEmpty() && killerView.killerOptions().isEmpty(),
                    "a killer learns neither who the other killers are nor what they pick");
            View conscienceView = seenBy(table, conscience);
            require(conscienceView.seat() == Seat.VIEWER && y.identifier().equals(conscienceView.role())
                            && conscienceView.options().isEmpty() && conscienceView.mates().isEmpty()
                            && conscienceView.traits().equals(opening.traits.shownTraitsOf(conscience.getUuid())),
                    "a Conscience killer reads the dealt role and traits and picks nothing: " + conscienceView);
            for (ServerPlayerEntity viewer : List.of(dio, jotaro, serialKiller, lockedKiller, lockedWitch, civilian,
                    undercover, neutral, hunter)) {
                View view = seenBy(table, viewer);
                require(view.seat() == Seat.VIEWER && dealt.get(viewer).identifier().equals(view.role())
                                && view.startsAs() == null && view.options().isEmpty() && view.choice() == -1
                                && view.mates().isEmpty(),
                        "a viewer reads the dealt role from the first tick and nothing else: " + view);
            }
            View witchView = seenBy(table, grandWitch);
            require(witchView.seat() == Seat.WITCH && witchView.options().equals(witches.offeredIds())
                    && witchView.role() == null, "a witch sees the witches' options and no role yet: " + witchView);
            require(witchView.mates().stream().map(Mate::id).toList().equals(opening.factions.get(Seat.WITCH)),
                    "a witch sees the whole faction, herself and the locked member included");
            for (Mate mate : witchView.mates()) {
                boolean locked = mate.id().equals(lockedWitch.getUuid());
                require(mate.choice() == -1 && (locked
                                ? SparkDlcRoles.bewitched().identifier().equals(mate.role()) : mate.role() == null),
                        "while picks are open a mate shows no role, except the locked member: " + mate);
                require(mate.name().equals(table.name(mate.id())), "a mate is shown by name: " + mate.name());
            }
            require(seenBy(table, corruptCop).mates().stream().map(Mate::id).toList()
                    .equals(List.of(corruptCop.getUuid(), insider.getUuid())), "Team Jiahao sees its two members");
            for (ServerPlayerEntity player : players) {
                List<Identifier> killerOptions = seenBy(table, player).killerOptions();
                require(player == undercover ? killerOptions.equals(killers.offeredIds()) : killerOptions.isEmpty(),
                        "only the Undercover is told what the killers may pick: " + id(dealt.get(player)));
            }
            require(!seenBy(table, table.fake("ss-outsider")).concerns(), "a player outside the opening is sent nothing");

            // A pick is seen by the faction at once, and by no killer. / 选择立即被本阵营看到，杀手之间则看不到。
            SelfSelectService.choose(bewitched, 1);
            SelfSelectService.choose(killer, 0);
            require(seenBy(table, bewitched).choice() == 1, "the picker sees their own pick");
            require(seenBy(table, grandWitch).mates().get(1).choice() == 1, "the faction sees the pick at once");
            require(seenBy(table, killer).choice() == 0 && seenBy(table, plainKiller).choice() == -1
                    && seenBy(table, plainKiller).mates().isEmpty(), "a killer's pick is shown to nobody else");
        }
        test.complete();
    }

    /** The pure rules, with fixed seeds. / 固定种子下的纯规则。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void offerSizeAndLotteryRules(TestContext test) {
        require(SelfSelectRules.offerSize(1, 10) == 2 && SelfSelectRules.offerSize(2, 10) == 3
                        && SelfSelectRules.offerSize(3, 10) == 5 && SelfSelectRules.offerSize(4, 10) == 6,
                "the offer is 1.5 roles a picker, rounded up");
        require(SelfSelectRules.offerSize(4, 3) == 3 && SelfSelectRules.offerSize(0, 5) == 0,
                "a smaller pool is offered whole; no pickers, no offer");
        for (long seed = 0; seed < 50; seed++) {
            List<String> offer = SelfSelectRules.offer(2, List.of("a", "b", "lead", "d"), "lead", "blank",
                    new Random(seed));
            require(offer.size() == 3 && offer.getFirst().equals("lead") && offer.getLast().equals("blank")
                    && List.of("a", "b", "d").contains(offer.get(1)), "seed " + seed + ": " + offer);
        }
        require(SelfSelectRules.offer(1, List.of(), null, "blank", new Random(1)).equals(List.of("blank")),
                "a group without special roles is offered the blank role");
        require(SelfSelectRules.offer(1, List.of("lead"), "lead", "blank", new Random(1))
                .equals(List.of("lead", "blank")), "one picker is offered the leading role and the blank role");
        require(SelfSelectRules.offer(1, List.of("a", "lead"), "lead", "blank", new Random(1))
                .equals(List.of("lead", "blank")), "the leading role is offered whenever a special role fits");

        List<String> pickers = List.of("p1", "p2", "p3", "p4");
        Map<String, Integer> wins = new HashMap<>();
        // Seeds from one stream, as in play (the world's random seeds each lottery): consecutive small seeds give
        // java.util.Random correlated first draws. / 种子取自同一随机流，与实际游戏一致（每次抽签由世界随机数播种）：
        // 连续的小种子会让 java.util.Random 的首次取值相互关联。
        Random seeds = new Random(20261214L);
        for (int run = 0; run < 400; run++) {
            long seed = seeds.nextLong();
            // Everyone wants the same role: one gets it, the others get the other special roles, nobody is blank.
            // 所有人都想要同一个身份：一人得到，其余人得到其他特殊身份，没有人是白板。
            Map<String, String> all = SelfSelectRules.draw(pickers,
                    Map.of("p1", "a", "p2", "a", "p3", "a", "p4", "a"),
                    List.of("a", "b", "blank"), List.of("a", "b", "c", "d"), "blank", (r, o) -> false,
                    new Random(seed));
            require(new HashSet<>(all.values()).equals(Set.of("a", "b", "c", "d")),
                    "seed " + seed + ": four pickers of one role take the four special roles: " + all);
            all.forEach((picker, role) -> {
                if (role.equals("a")) {
                    wins.merge(picker, 1, Integer::sum);
                }
            });
            // Fewer special roles than pickers: the blank role only once no special role is left.
            // 特殊身份少于人数：只有一个特殊身份都不剩时才发白板。
            Map<String, String> few = SelfSelectRules.draw(pickers,
                    Map.of("p1", "a", "p2", "a", "p3", "a"),
                    List.of("a", "b", "blank"), List.of("a", "b"), "blank", (r, o) -> false, new Random(seed));
            require(Collections.frequency(few.values(), "a") == 1 && Collections.frequency(few.values(), "b") == 1
                    && Collections.frequency(few.values(), "blank") == 2, "seed " + seed + ": " + few);
            // Offered special roles go before the ones that were not offered. / 已提供的特殊身份先于未提供的。
            Map<String, String> order = SelfSelectRules.draw(List.of("p1", "p2"), Map.of("p1", "a"),
                    List.of("a", "b", "blank"), List.of("a", "b", "c", "d"), "blank", (r, o) -> false,
                    new Random(seed));
            require(order.equals(Map.of("p1", "a", "p2", "b")), "seed " + seed + ": " + order);
            // The blank role is never limited. / 白板身份不限人数。
            Map<String, String> blanks = SelfSelectRules.draw(pickers,
                    Map.of("p1", "blank", "p2", "blank", "p3", "blank", "p4", "b"),
                    List.of("a", "b", "blank"), List.of("a", "b"), "blank", (r, o) -> false, new Random(seed));
            require(blanks.equals(Map.of("p1", "blank", "p2", "blank", "p3", "blank", "p4", "b")),
                    "seed " + seed + ": " + blanks);
            // A role that excludes one already won counts as taken. / 与已被赢得的身份互斥的身份视为已被占用。
            Map<String, String> clash = SelfSelectRules.draw(List.of("p1", "p2"), Map.of("p1", "a", "p2", "b"),
                    List.of("a", "b", "blank"), List.of("a", "b", "c"), "blank",
                    (r, o) -> r.equals("a") && o.equals("b"), new Random(seed));
            require(clash.containsValue("c") && (clash.containsValue("a") != clash.containsValue("b")),
                    "seed " + seed + ": " + clash);
            // A pick that was not offered is no pick. / 不在选项中的选择不算选择。
            Map<String, String> stray = SelfSelectRules.draw(List.of("p1"), Map.of("p1", "d"),
                    List.of("a", "blank"), List.of("a", "d"), "blank", (r, o) -> false, new Random(seed));
            require(stray.equals(Map.of("p1", "a")), "seed " + seed + ": " + stray);
        }
        for (String picker : pickers) {
            require(wins.getOrDefault(picker, 0) > 60, "each picker of a role wins it about as often: " + wins);
        }
        test.complete();
    }

    /**
     * The whole opening of a killer table dealt by hand: the timeline, the lottery, a real killer holding the role a
     * Conscience killer holds, the traits fitted to the drawn role, and the real start dealing the final roles once.
     * 手工发牌的杀手一桌的完整开局阶段：时间线、抽签、真正的杀手持有带【善良】杀手所持的身份、词条按抽到的身份校验，以及真正开局
     * 只按最终身份发放一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void killersDrawAndTheRoundStartsWithTheFinalRoles(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(16);
            List<Role> pool = table.specialKillers(players, List.of(WatheRoles.CIVILIAN));
            Role required = pool.stream().filter(SparkTraitsApi::hasRoleRequiredTrait).findFirst().orElse(null);
            List<Role> plain = pool.stream().filter(role -> !SparkTraitsApi.hasRoleRequiredTrait(role)).toList();
            require(required != null && plain.size() >= 2, "the test needs a killer with a required trait and two more");
            Role shared = plain.get(0);
            Role spare = plain.get(1);
            // Only three special killers exist this round, so the offer and the lottery are fully known.
            // 本局只存在三个特殊杀手，因此选项与抽签完全可知。
            table.enableOnly(pool, List.of(shared, required, spare));

            List<ServerPlayerEntity> killers = players.subList(0, 4);
            ServerPlayerEntity conscience = players.get(4);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            killers.forEach(player -> dealt.put(player, WatheRoles.KILLER));
            dealt.put(conscience, shared);
            players.subList(5, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            ServerPlayerEntity civilian = players.get(5);
            Map<UUID, List<Identifier>> traits = Map.of(
                    conscience.getUuid(), List.of(TraitIds.CONSCIENCE),
                    civilian.getUuid(), List.of(TraitIds.CHILDISH));
            SelfSelectOpening opening = table.deal(dealt, traits, Set.of(), 11L);
            Group group = opening.groups.get(Seat.KILLER);
            require(group != null && group.pickers().equals(List.copyOf(uuids(killers))), "the four killers pick");
            require(group.offered().size() == 4 && new HashSet<>(group.offered()).equals(
                            Set.of(shared, required, spare, WatheRoles.KILLER)),
                    "the whole pool is offered when it is smaller than 1.5 roles a picker: " + ids(group.offered()));

            SelfSelectService.open(table.world, opening);
            SelfSelectService.choose(killers.get(0), group.offered().indexOf(shared));
            for (ServerPlayerEntity other : killers.subList(1, 4)) {
                SelfSelectService.choose(other, group.offered().indexOf(required));
            }
            Map<UUID, Role> rolesBefore = new HashMap<>(table.game.getRoles());

            // A second self-select round in another dimension waits and does not move this opening.
            // 其他维度的第二个自选局等待，且不推进本次开局阶段。
            ServerWorld elsewhere = table.world.getServer().getWorld(World.NETHER);
            if (elsewhere != null) {
                GameWorldComponent other = GameWorldComponent.KEY.get(elsewhere);
                GameMode otherMode = other.getGameMode();
                other.setGameMode(table.game.getGameMode());
                try {
                    require(SelfSelectService.holdStart(elsewhere), "a second self-select round waits");
                    require(table.board.ticksLeft() == SelfSelectComponent.TOTAL_TICKS, "and does not move this one");
                } finally {
                    other.setGameMode(otherMode);
                }
            }

            hold(table, SelfSelectComponent.CHOOSE_TICKS - 1);
            require(table.board.phase() == Phase.CHOOSING && opening.drawn.isEmpty(), "picks are open for 20 s");
            hold(table, 1);
            require(table.board.phase() == Phase.READING && table.board.ticksLeft() == SelfSelectComponent.READ_TICKS,
                    "then the lottery settles them and the roles are read");
            require(table.game.getRoles().equals(rolesBefore), "the lottery leaves the role map alone");

            require(opening.drawn.get(killers.get(0).getUuid()) == shared,
                    "the only picker of a role gets it, even though a Conscience killer holds it");
            List<Role> others = killers.subList(1, 4).stream().map(player -> opening.drawn.get(player.getUuid())).toList();
            require(Collections.frequency(others, required) == 1 && Collections.frequency(others, spare) == 1
                            && Collections.frequency(others, WatheRoles.KILLER) == 1,
                    "one of three wins the role, one loser takes the last special role, the last is blank: " + ids(others));
            ServerPlayerEntity winner = killers.subList(1, 4).stream()
                    .filter(player -> opening.drawn.get(player.getUuid()) == required).findFirst().orElseThrow();
            require(!opening.traits.traitsOf(winner.getUuid()).isEmpty(),
                    "the winner of a role with a required trait is planned that trait");
            require(opening.traits.traitsOf(conscience.getUuid()).equals(List.of(TraitIds.CONSCIENCE))
                            && opening.traits.traitsOf(civilian.getUuid()).equals(List.of(TraitIds.CHILDISH)),
                    "a viewer's plan never changes");
            for (ServerPlayerEntity killer : killers) {
                View view = seenBy(table, killer);
                Role drawn = opening.drawn.get(killer.getUuid());
                require(drawn.identifier().equals(view.role()) && view.startsAs() == null && view.mates().isEmpty()
                                && view.traits().equals(opening.traits.shownTraitsOf(killer.getUuid())),
                        "once drawn, a killer reads the final role and traits: " + view);
            }

            // Picks are closed now. / 此刻选择已截止。
            SelfSelectService.choose(killers.get(0), group.offered().indexOf(WatheRoles.KILLER));
            require(seenBy(table, killers.get(0)).choice() == group.offered().indexOf(shared)
                    && opening.drawn.get(killers.get(0).getUuid()) == shared, "a pick after the lottery is ignored");

            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(table.board.phase() == Phase.READING, "the roles are read for 10 s");
            require(!SelfSelectService.holdStart(table.world) && table.board.phase() == Phase.READY,
                    "then the start is let through");
            require(!seenBy(table, killers.get(0)).concerns(), "and the opening screen closes");
            require(!SelfSelectService.holdStart(table.world), "the start stays open until it has run");
            SelfSelectService.choose(killers.get(0), 0);

            Map<UUID, Role> expected = new LinkedHashMap<>();
            players.forEach(player -> expected.put(player.getUuid(), opening.startRole(player.getUuid())));
            Map<UUID, List<Identifier>> shown = new LinkedHashMap<>();
            players.forEach(player -> shown.put(player.getUuid(), opening.traits.traitsOf(player.getUuid())));

            record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game));

            requireStarted(table, players, expected, shown);
            require(table.game.getRole(conscience) == shared && table.game.getRole(killers.get(0)) == shared,
                    "the Conscience killer and a real killer hold the same role");
        }
        test.complete();
    }

    /**
     * A whole opening over Wathe's real draw and the real trait plan: what was shown is what the round starts with.
     * 基于 Wathe 真实抽取与真实词条规划的完整开局阶段：展示过的内容就是开局时的内容。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRoundStartsWithTheTraitsThatWereShown(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(1.0f);
            List<ServerPlayerEntity> players = table.add(20);
            SelfSelectOpening opening = SelfSelectDraw.preview(table.world, table.game, players);
            Map<UUID, List<Identifier>> previewed = new LinkedHashMap<>();
            players.forEach(player -> previewed.put(player.getUuid(), opening.traits.traitsOf(player.getUuid())));
            require(previewed.values().stream().anyMatch(traits -> !traits.isEmpty()), "the preview planned traits");

            SelfSelectService.open(table.world, opening);
            for (ServerPlayerEntity player : players) {
                View view = seenBy(table, player);
                UUID uuid = player.getUuid();
                if (opening.seats.get(uuid) == Seat.VIEWER) {
                    require(opening.dealt.get(uuid).identifier().equals(view.role())
                                    && view.traits().equals(opening.traits.shownTraitsOf(uuid)),
                            "a viewer reads role and traits from the first tick: " + view);
                } else {
                    require(view.role() == null && view.traits().isEmpty(), "a picker reads neither yet: " + view);
                    SelfSelectService.choose(player, 0);
                }
            }
            hold(table, SelfSelectComponent.CHOOSE_TICKS);
            Map<UUID, List<Identifier>> shown = new LinkedHashMap<>();
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                View view = seenBy(table, player);
                shown.put(uuid, opening.traits.traitsOf(uuid));
                require(opening.finalRole(uuid).identifier().equals(view.role())
                                && view.traits().equals(opening.traits.shownTraitsOf(uuid)),
                        "after the lottery everyone reads their final role and traits: " + view);
                if (opening.seats.get(uuid) == Seat.VIEWER) {
                    require(shown.get(uuid).equals(previewed.get(uuid)), "a viewer's traits are the previewed ones");
                }
            }
            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(!SelfSelectService.holdStart(table.world), "the start is let through after 30 s");

            Map<UUID, Role> expected = new LinkedHashMap<>();
            players.forEach(player -> expected.put(player.getUuid(), opening.startRole(player.getUuid())));
            record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game));
            requireStarted(table, players, expected, shown);
            LOGGER.info("Self-select natural opening: seats {}, traits {}", opening.seats.values(), shown.values());
        }
        test.complete();
    }

    /** The real start dealt exactly these roles, once, with exactly these traits, and ended the opening. / 真正开局恰好发放了这些身份（各一次）与这些词条，并结束了开局阶段。 */
    private static void requireStarted(Table table, List<ServerPlayerEntity> players, Map<UUID, Role> expected,
                                       Map<UUID, List<Identifier>> traits) {
        for (ServerPlayerEntity player : players) {
            Role role = table.game.getRole(player);
            require(role == expected.get(player.getUuid()), player.getName().getString() + " was dealt " + id(role)
                    + " instead of " + id(expected.get(player.getUuid())));
            List<Identifier> active = List.copyOf(TraitPlayerComponent.KEY.get(player).getActiveTraitIds());
            require(new HashSet<>(active).equals(new HashSet<>(traits.get(player.getUuid())))
                            && active.size() == traits.get(player.getUuid()).size(),
                    player.getName().getString() + " (" + id(role) + ") starts with " + active + " instead of the shown "
                            + traits.get(player.getUuid()));
        }
        Map<UUID, List<Role>> calls = new HashMap<>();
        for (Assigned assigned : ASSIGNED) {
            calls.computeIfAbsent(assigned.player(), ignored -> new ArrayList<>()).add(assigned.role());
        }
        require(calls.keySet().equals(uuids(players)), "RoleAssigned fired for the dealt players only");
        calls.forEach((player, roles) -> require(roles.size() == 1 && roles.getFirst() == expected.get(player),
                "RoleAssigned fired once, with the starting role, for " + player + ": " + ids(roles)));
        require(table.board.phase() == Phase.IDLE && SelfSelectService.opening(table.world.getServer()) == null,
                "the real start ends the opening");
        require(SelfSelectService.takePinnedTraits(table.world) == null, "the pinned trait plan was taken by the start");
        if (table.game.getRoleHistoryWindow() > 0) {
            for (ServerPlayerEntity player : players) {
                require(table.history.recentRoleIds(player.getUuid())
                                .contains(expected.get(player.getUuid()).identifier().toString()),
                        "the role history holds the starting role of " + player.getName().getString());
            }
        }
    }

    /**
     * Witch picks: the Grand Witch is whoever picked her; everyone else starts as the Bewitched with the promotion
     * locked to the pick, admin locks set before the round are gone, and the Bewitched promotes into the pick.
     * 魔女的选择：选了大魔女的人就是大魔女；其余人以魔化使开局，晋升锁定为所选身份，开局前设置的管理员锁定作废，魔化使晋升后成为
     * 所选身份。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void witchPicksStartAsTheBewitchedAndPromoteIntoThePick(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(10);
            ServerPlayerEntity dealtGrandWitch = players.get(0);
            ServerPlayerEntity second = players.get(1);
            ServerPlayerEntity third = players.get(2);
            ServerPlayerEntity civilian = players.get(3);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(dealtGrandWitch, SparkDlcRoles.grandWitch());
            dealt.put(second, SparkDlcRoles.bewitched());
            dealt.put(third, SparkDlcRoles.bewitched());
            players.subList(3, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(), 3L);
            Group witches = opening.groups.get(Seat.WITCH);
            Role riftwalker = SparkDlcRoles.riftwalker();
            require(witches != null && witches.offered().size() == 5
                            && witches.offered().getFirst() == SparkDlcRoles.grandWitch()
                            && witches.offered().getLast() == SparkDlcRoles.accomplice()
                            && witches.offered().containsAll(AccompliceVariants.variants()),
                    "three witches are offered the whole pool: " + (witches == null ? null : ids(witches.offered())));

            // Admin locks set before the round. / 开局前设置的管理员锁定。
            table.witchWorld.setPendingForcedAccompliceRole(second.getUuid(), SparkDlcRoles.abyssListener().identifier());
            table.witchWorld.setPendingForcedAccompliceRole(civilian.getUuid(), SparkDlcRoles.accomplice().identifier());

            SelfSelectService.open(table.world, opening);
            SelfSelectService.choose(dealtGrandWitch, witches.offered().indexOf(riftwalker));
            SelfSelectService.choose(second, 0);
            SelfSelectService.choose(third, witches.offered().size() - 1);
            hold(table, SelfSelectComponent.CHOOSE_TICKS);

            Identifier bewitchedId = SparkDlcRoles.bewitched().identifier();
            View riftView = seenBy(table, dealtGrandWitch);
            require(riftwalker.identifier().equals(riftView.role()) && bewitchedId.equals(riftView.startsAs()),
                    "a witch who picked a promoted role reads it and starts as the Bewitched: " + riftView);
            View grandView = seenBy(table, second);
            require(SparkDlcRoles.grandWitch().identifier().equals(grandView.role()) && grandView.startsAs() == null,
                    "the witch who picked the Grand Witch is the Grand Witch: " + grandView);
            View accompliceView = seenBy(table, third);
            require(SparkDlcRoles.accomplice().identifier().equals(accompliceView.role())
                    && bewitchedId.equals(accompliceView.startsAs()), "the Accomplice too starts as the Bewitched");
            require(riftView.mates().stream().map(Mate::role).toList().equals(List.of(riftwalker.identifier(),
                            SparkDlcRoles.grandWitch().identifier(), SparkDlcRoles.accomplice().identifier())),
                    "after the lottery the faction sees everyone's role: " + riftView.mates());

            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(!SelfSelectService.holdStart(table.world), "the start is let through");
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);

            require(table.game.getRole(dealtGrandWitch) == SparkDlcRoles.bewitched()
                            && table.game.getRole(second) == SparkDlcRoles.grandWitch()
                            && table.game.getRole(third) == SparkDlcRoles.bewitched(),
                    "the witches start as Bewitched, Grand Witch, Bewitched: " + id(table.game.getRole(dealtGrandWitch))
                            + ", " + id(table.game.getRole(second)) + ", " + id(table.game.getRole(third)));
            Map<UUID, Identifier> picks = Map.of(dealtGrandWitch.getUuid(), riftwalker.identifier(),
                    third.getUuid(), SparkDlcRoles.accomplice().identifier());
            require(table.witchWorld.getPendingForcedAccompliceRoles().equals(picks),
                    "the picks are the only promotion locks left: " + table.witchWorld.getPendingForcedAccompliceRoles());

            // What the finish-initialize step does next, then the promotions. / 初始化完成步骤接下来所做的事，然后是晋升。
            table.witchWorld.armPendingForcedAccompliceRoles(
                    uuid -> BewitchedPromotionService.isLivingBewitched(table.game, uuid));
            require(table.witchWorld.getForcedAccompliceRoles().equals(picks), "both Bewitched keep their lock");
            BewitchedPromotionAccess.promote(dealtGrandWitch);
            BewitchedPromotionAccess.promote(third);
            require(table.game.getRole(dealtGrandWitch) == riftwalker,
                    "the Bewitched who picked the Riftwalker promotes into it: " + id(table.game.getRole(dealtGrandWitch)));
            require(table.game.getRole(third) == SparkDlcRoles.accomplice(),
                    "the Bewitched who picked the Accomplice promotes into it: " + id(table.game.getRole(third)));
        }
        test.complete();
    }

    /**
     * {@code /sparkdlc forceAccompliceRole} and {@code /sparkdlc forcePromotion} are refused while a self-select round
     * starts or runs and not otherwise, and the Wraith queue ignores a promotion lock in a self-select round only.
     * {@code /sparkdlc forceAccompliceRole} 与 {@code /sparkdlc forcePromotion} 在自选局开局或进行期间被拒绝，其他时候不会；
     * 冤魂晋升队列只在自选局中忽略晋升锁定。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void adminPromotionLocksDoNothingInASelfSelectRound(TestContext test) {
        try (Table table = new Table(test)) {
            ServerPlayerEntity player = table.add(1).getFirst();
            ServerCommandSource source = table.world.getServer().getCommandSource().withWorld(table.world)
                    .withPosition(player.getPos()).withLevel(4).withSilent();
            Map<String, String> commands = new LinkedHashMap<>();
            commands.put("sparkdlc forceAccompliceRole accomplice @a[distance=..8]",
                    "command.sparkdlc.force_accomplice_role.self_select_round");
            commands.put("sparkdlc forcePromotion curser @a[distance=..8]",
                    "command.sparkdlc.force_promotion.self_select_round");
            commands.put("sparkdlc:forceAccompliceRole accomplice @a[distance=..8]",
                    "command.sparkdlc.force_accomplice_role.self_select_round");
            commands.put("sparkdlc:forcePromotion curser @a[distance=..8]",
                    "command.sparkdlc.force_promotion.self_select_round");

            require(!SelfSelectService.isRoundInProgress(table.world.getServer()),
                    "a lobby that only has the mode selected is no round in progress");
            commands.forEach((command, key) -> require(refusal(table, source, command) == null,
                    "outside a round " + command + " is not refused: " + refusal(table, source, command)));

            for (GameWorldComponent.GameStatus status : List.of(GameWorldComponent.GameStatus.STARTING,
                    GameWorldComponent.GameStatus.ACTIVE)) {
                table.game.setGameStatus(status);
                require(SelfSelectService.isRoundInProgress(table.world.getServer()), status + " is a round in progress");
                commands.forEach((command, key) -> require(key.equals(refusal(table, source, command)),
                        "in a self-select round (" + status + ") " + command + " is refused with its own message: "
                                + refusal(table, source, command)));
                table.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            require(table.witchWorld.getPendingForcedAccompliceRoles().get(player.getUuid()) == null
                            && table.witchWorld.getForcedWraithPromotion(player.getUuid()) == null,
                    "a refused command locks nothing");

            // The same round in another mode: not refused by this rule. / 其他模式下的同一局：不受本规则拒绝。
            GameMode selfSelect = table.game.getGameMode();
            table.game.setGameMode(WatheGameModes.MURDER);
            table.game.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            try {
                require(!SelfSelectService.isRoundInProgress(table.world.getServer()), "a murder round is none");
                commands.forEach((command, key) -> require(!key.equals(refusal(table, source, command)),
                        "in another mode " + command + " is not refused by the self-select rule"));
            } finally {
                table.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
                table.game.setGameMode(selfSelect);
            }

            // The Wraith queue. / 冤魂晋升队列。
            table.witchWorld.setForcedWraithPromotion(player.getUuid(), SparkDlcRoles.CURSER_ID);
            require(WraithPromotionAccess.forcedPromotion(player) == null,
                    "in a self-select round the Wraith queue ignores the promotion lock");
            require(SparkDlcRoles.CURSER_ID.equals(table.witchWorld.getForcedWraithPromotion(player.getUuid())),
                    "and leaves the lock in place");
            table.game.setGameMode(WatheGameModes.MURDER);
            try {
                require(SparkDlcRoles.CURSER_ID.equals(WraithPromotionAccess.forcedPromotion(player)),
                        "in another mode the Wraith queue applies the lock");
            } finally {
                table.game.setGameMode(selfSelect);
            }
        }
        test.complete();
    }

    /** Picks are taken only from a picker, for an offered index, while picks are open. / 只在选择开放期间接受自选玩家对已提供下标的选择。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void picksAreOnlyTakenWhileOpen(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(8);
            ServerPlayerEntity first = players.get(0);
            ServerPlayerEntity second = players.get(1);
            ServerPlayerEntity civilian = players.get(2);
            ServerPlayerEntity outsider = table.fake("ss-out");
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(first, WatheRoles.KILLER);
            dealt.put(second, WatheRoles.KILLER);
            players.subList(2, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(), 5L);
            Group group = opening.groups.get(Seat.KILLER);
            require(group != null && group.offered().size() == 3, "two killers are offered three roles");

            SelfSelectService.choose(first, 0);
            require(opening.picks.isEmpty(), "no pick is taken before the opening is open");
            SelfSelectService.open(table.world, opening);
            SelfSelectService.choose(first, -1);
            SelfSelectService.choose(first, 3);
            SelfSelectService.choose(civilian, 0);
            SelfSelectService.choose(outsider, 0);
            require(opening.picks.isEmpty(), "a bad index, a viewer and an outsider pick nothing: " + opening.picks);
            SelfSelectService.choose(first, 2);
            SelfSelectService.choose(first, 1);
            require(seenBy(table, first).choice() == 1, "the last pick counts");

            hold(table, SelfSelectComponent.CHOOSE_TICKS);
            SelfSelectService.choose(first, 0);
            SelfSelectService.choose(second, 2);
            require(opening.picks.equals(Map.of(first.getUuid(), 1)), "a pick after the lottery is ignored");
            require(opening.drawn.get(first.getUuid()) == group.offered().get(1), "the pick made in time stands");
            Role drawn = opening.drawn.get(second.getUuid());
            require(drawn != WatheRoles.KILLER && drawn != group.offered().get(1) && group.specials().contains(drawn),
                    "no pick in time draws a special role that is left, not the blank role: " + id(drawn));
        }
        test.complete();
    }

    /**
     * At the real start a role an admin forced during the opening wins over the pick (and the traits follow the role),
     * and a player who joined during the opening is dealt by Wathe's draw as in any round.
     * 真正开局时，管理员在开局阶段期间强制的身份优先于自选结果（词条随身份校验），开局阶段期间加入的玩家与任何对局一样由 Wathe 的
     * 抽取发牌。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aForcedRoleWinsOverThePickAndALateJoinerIsDealt(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> everyone = table.add(9);
            List<ServerPlayerEntity> players = everyone.subList(0, 8);
            ServerPlayerEntity late = everyone.get(8);
            ServerPlayerEntity first = players.get(0);
            ServerPlayerEntity second = players.get(1);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(first, WatheRoles.KILLER);
            dealt.put(second, WatheRoles.KILLER);
            players.subList(2, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(first.getUuid(), List.of(TraitIds.TEAM_FIRST)),
                    Set.of(), 9L);
            SelfSelectService.open(table.world, opening);
            SelfSelectService.choose(first, 0);
            SelfSelectService.choose(second, 1);
            hold(table, SelfSelectComponent.TOTAL_TICKS - 1);
            require(!SelfSelectService.holdStart(table.world), "the start is let through");
            Role picked = opening.drawn.get(second.getUuid());
            require(opening.traits.traitsOf(first.getUuid()).contains(TraitIds.TEAM_FIRST),
                    "a killer trait stays with a killer who picked another killer role");

            table.selector.addForcedRole(WatheRoles.CIVILIAN, first.getUuid());
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, everyone, table.game);

            require(table.game.getRole(first) == WatheRoles.CIVILIAN,
                    "an admin's forced role wins over the pick: " + id(table.game.getRole(first)));
            require(!TraitPlayerComponent.KEY.get(first).getActiveTraitIds().contains(TraitIds.TEAM_FIRST),
                    "and the shown traits are fitted to the forced role: "
                            + TraitPlayerComponent.KEY.get(first).getActiveTraitIds());
            require(table.game.getRole(second) == picked && picked != WatheRoles.KILLER,
                    "the other picker starts as picked: " + id(table.game.getRole(second)));
            require(table.game.hasAnyRole(late), "a player who joined during the opening is dealt by the draw");
            require(table.board.phase() == Phase.IDLE, "the real start ends the opening");
        }
        test.complete();
    }

    /**
     * An opening Wathe no longer tries to start is dropped: the board closes, nothing is dealt, and the consumed trait
     * locks go back.
     * Wathe 不再尝试开局的开局阶段会被丢弃：告示板关闭，不发放任何东西，被消耗的词条锁定归还。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAbandonedOpeningIsDropped(TestContext test) {
        try (Table table = new Table(test)) {
            List<ServerPlayerEntity> players = table.add(12);
            ServerPlayerEntity traitLocked = players.get(0);
            TraitPlayerComponent.KEY.get(traitLocked).addPendingTrait(TraitIds.CHILDISH);
            SelfSelectOpening opening = SelfSelectDraw.preview(table.world, table.game, players);
            SelfSelectService.open(table.world, opening);
            hold(table, 5);

            SelfSelectService.dropAbandonedOpening(table.world.getServer());
            require(SelfSelectService.opening(table.world.getServer()) == opening && table.board.isOpen(),
                    "an opening whose start was just attempted goes on");
            opening.lastHoldTick -= 2;
            SelfSelectService.dropAbandonedOpening(table.world.getServer());
            require(SelfSelectService.opening(table.world.getServer()) == null && table.board.phase() == Phase.IDLE,
                    "an opening whose start is no longer attempted is dropped");
            require(!seenBy(table, traitLocked).concerns(), "the opening screen closes");
            require(List.copyOf(TraitPlayerComponent.KEY.get(traitLocked).getPendingTraitIds())
                    .equals(List.of(TraitIds.CHILDISH)), "the consumed trait lock goes back");
            require(table.game.getRoles().keySet().stream().noneMatch(uuids(players)::contains), "nothing was dealt");
            require(SelfSelectService.takePinnedTraits(table.world) == null, "no trait plan waits for a start");
            SelfSelectService.choose(players.get(1), 0);
        }
        test.complete();
    }

    /** {@code attempts} held start attempts, each of which must be held. / {@code attempts} 次被按住的开局尝试，每一次都必须被按住。 */
    private static void hold(Table table, int attempts) {
        for (int attempt = 0; attempt < attempts; attempt++) {
            require(SelfSelectService.holdStart(table.world), "the start is held while the opening runs ("
                    + table.board.phase() + ", " + table.board.ticksLeft() + " ticks left)");
        }
    }

    /** The translation key a command is refused with, or null when it runs. / 命令被拒绝时的翻译键；能运行时为 null。 */
    private static @Nullable String refusal(Table table, ServerCommandSource source, String command) {
        try {
            table.world.getServer().getCommandManager().getDispatcher().execute(command, source);
            return null;
        } catch (CommandSyntaxException exception) {
            return exception.getRawMessage() instanceof net.minecraft.text.Text text
                    && text.getContent() instanceof TranslatableTextContent content
                    ? content.getKey() : String.valueOf(exception.getMessage());
        }
    }

    /**
     * What the server would send this player, read back through a client-side copy of the board.
     * 服务端会发给该玩家的内容，通过告示板的客户端副本读回。
     */
    private static View seenBy(Table table, ServerPlayerEntity player) {
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), table.world.getRegistryManager());
        try {
            table.board.writeSyncPacket(buf, player);
            SelfSelectComponent copy = new SelfSelectComponent(table.world.getScoreboard(), null);
            copy.applySyncPacket(buf);
            return copy.localView();
        } finally {
            buf.release();
        }
    }

    /** The killer roles a pick may never leave or take (they are dealt together with another player's role). / 自选永远不能换出或换入的杀手身份（它们与其他玩家的身份一同发放）。 */
    private static boolean isTied(Role role) {
        return role == SparkDlcRoles.dio() || role == SparkDlcRoles.hunter() || role == Noellesroles.SERIAL_KILLER
                || role.getSpawnGroupSize() > 1 || role.getSlotCost() > 1;
    }

    private static Set<Identifier> usedUniqueTraits(Table table) {
        Set<Identifier> used = new LinkedHashSet<>();
        dev.caecorthus.sparkdlc.trait.api.TraitRegistry.values().forEach(trait -> {
            if (table.traits.isUniqueTraitUsed(trait.id())) {
                used.add(trait.id());
            }
        });
        return used;
    }

    private static <T> T record(Supplier<T> action) {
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

    private static List<String> ids(List<Role> roles) {
        return roles.stream().map(SelfSelectGameTest::id).toList();
    }

    private static void require(boolean value, String description) {
        if (!value) {
            throw new GameTestException(description);
        }
    }

    /**
     * A self-select table: the mode switched on, fake players in the world, and every global the opening, the draw and
     * the tests touch remembered so that {@link #close} puts it back.
     * 一张自选牌桌：开启自选模式、世界中的假玩家，并记住开局阶段、抽取与测试会触及的每个全局状态，由 {@link #close} 恢复。
     */
    private static final class Table implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final ScoreboardRoleSelectorComponent selector;
        final RoleHistoryComponent history;
        final TraitWorldComponent traits;
        final WitchWorldComponent witchWorld;
        final SelfSelectComponent board;
        final BlockPos anchor;
        private final GameMode previousMode;
        private final GameWorldComponent.GameStatus previousStatus;
        private final Map<UUID, Role> previousRoles;
        private final Map<UUID, GameProfile> previousProfiles;
        private final Map<Role, List<UUID>> previousForced;
        private final Map<UUID, Identifier> previousPendingLocks;
        private final NbtCompound previousHistory = new NbtCompound();
        private final float previousTraitChance;
        private final Map<Role, Boolean> previousEnabled = new LinkedHashMap<>();
        private final List<ServerPlayerEntity> players = new ArrayList<>();
        private final List<ServerPlayerEntity> connected = new ArrayList<>();

        Table(TestContext test) {
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
            history = RoleHistoryComponent.KEY.get(world.getScoreboard());
            traits = TraitWorldComponent.KEY.get(world);
            witchWorld = WitchWorldComponent.KEY.get(world.getServer().getOverworld());
            board = SelfSelectService.board(world.getServer());
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            previousMode = game.getGameMode();
            previousStatus = game.getGameStatus();
            previousRoles = new HashMap<>(game.getRoles());
            previousProfiles = new HashMap<>(game.getGameProfiles());
            previousForced = copy(selector.forcedRoles);
            previousPendingLocks = new LinkedHashMap<>(witchWorld.getPendingForcedAccompliceRoles());
            history.writeToNbt(previousHistory, world.getRegistryManager());
            previousTraitChance = traits.getTraitSlotRollChance();
            require(board.phase() == Phase.IDLE && SelfSelectService.opening(world.getServer()) == null,
                    "no other opening is running");
            GameMode selfSelect = WatheGameModes.GAME_MODES.get(SelfSelectService.MODE_ID);
            require(selfSelect instanceof SelfSelectGameMode, "the self-select mode is registered");
            game.setGameMode(selfSelect);
            require(SelfSelectService.isSelfSelectRound(game), "the table plays the self-select mode");
            AccompliceVariantRoundComponent.KEY.get(world).clearRound();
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
                ServerPlayerEntity player = fake("ss-" + connected.size());
                Vec3d at = Vec3d.ofBottomCenter(anchor.add(i % 4, 0, i / 4));
                player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
                player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
                world.onPlayerConnected(player);
                connected.add(player);
                added.add(player);
            }
            return added;
        }

        String name(UUID uuid) {
            for (ServerPlayerEntity player : players) {
                if (player.getUuid().equals(uuid)) {
                    return player.getGameProfile().getName();
                }
            }
            throw new GameTestException("no such player");
        }

        /** The first enabled neutral role, in registry order. / 按注册顺序第一个已启用的中立身份。 */
        Role neutral() {
            for (Role role : WatheRoles.ROLES) {
                if (SparkFactionApi.factionCategory(role) == FactionCategory.NEUTRAL && game.isRoleEnabled(role)
                        && SelfSelectDraw.factionSeat(role) == Seat.VIEWER) {
                    return role;
                }
            }
            throw new GameTestException("no enabled neutral role");
        }

        /**
         * The special killers a table of these players could pick, compatible with {@code staying} and with each
         * other, in registry order.
         * 这些玩家组成的一桌可以自选的特殊杀手（与 {@code staying} 以及彼此相容），按注册顺序。
         */
        List<Role> specialKillers(List<ServerPlayerEntity> table, List<Role> staying) {
            RoleSelectionContext context = selector.createSelectionContext(world, game, table);
            List<Role> found = new ArrayList<>();
            for (Role role : WatheRoles.ROLES) {
                if (SelfSelectDraw.factionSeat(role) != Seat.KILLER || !role.canUseKiller()
                        || WatheRoles.VANILLA_ROLES.contains(role) || WatheRoles.SPECIAL_ROLES.contains(role)
                        || isTied(role) || !game.isRoleEnabled(role) || !role.shouldAppear(context)) {
                    continue;
                }
                List<Role> others = new ArrayList<>(staying);
                others.addAll(found);
                if (others.stream().noneMatch(other -> role.excludes(other) || other.excludes(role))) {
                    found.add(role);
                }
            }
            return found;
        }

        /** Disables every role of {@code pool} but {@code kept} until the table closes. / 在牌桌关闭之前，禁用 {@code pool} 中除 {@code kept} 之外的全部身份。 */
        void enableOnly(List<Role> pool, List<Role> kept) {
            for (Role role : WatheRoles.ROLES) {
                boolean special = SelfSelectDraw.factionSeat(role) == Seat.KILLER
                        && !WatheRoles.VANILLA_ROLES.contains(role) && !WatheRoles.SPECIAL_ROLES.contains(role);
                if ((pool.contains(role) || special) && !kept.contains(role) && game.isRoleEnabled(role)) {
                    previousEnabled.put(role, true);
                    game.setRoleEnabled(role, false);
                }
            }
        }

        /**
         * The opening of a table dealt by hand: the roles are in the role map while the seats and offers are settled,
         * as in the preview draw, and every player has a plan (the given traits, or none).
         * 手工发牌一桌的开局阶段：与预览抽取一样，确定分组与选项时身份位于身份表中，且每名玩家都有方案（给定的词条，或没有）。
         */
        SelfSelectOpening deal(Map<ServerPlayerEntity, Role> dealt, Map<UUID, List<Identifier>> plannedTraits,
                               Set<UUID> locked, long seed) {
            List<ServerPlayerEntity> table = new ArrayList<>(dealt.keySet());
            Map<UUID, Role> before = new HashMap<>(game.getRoles());
            try {
                Map<UUID, PlannedRoundTraits.Entry> entries = new LinkedHashMap<>();
                dealt.forEach((player, role) -> {
                    game.getRoles().put(player.getUuid(), role);
                    entries.put(player.getUuid(), new PlannedRoundTraits.Entry(List.of(),
                            plannedTraits.getOrDefault(player.getUuid(), List.of()), List.of(), role.identifier()));
                });
                return SelfSelectDraw.seated(world, game, table, new PlannedRoundTraits(entries), locked,
                        selector.createSelectionContext(world, game, table), new Random(seed));
            } finally {
                game.getRoles().clear();
                game.getRoles().putAll(before);
            }
        }

        @Override
        public void close() {
            recording = false;
            SelfSelectOpening running = SelfSelectService.opening(world.getServer());
            if (running != null) {
                running.lastHoldTick = world.getServer().getTicks() - 10;
                SelfSelectService.dropAbandonedOpening(world.getServer());
            }
            board.clear();
            SelfSelectService.takePinnedTraits(world);
            AccompliceVariantRoundComponent.KEY.get(world).clearRound();
            witchWorld.clearPendingForcedAccompliceRoles();
            previousPendingLocks.forEach(witchWorld::setPendingForcedAccompliceRole);
            for (ServerPlayerEntity player : players) {
                WitchPlayerComponent.KEY.get(player).clearForcedSkill();
                witchWorld.clearForcedAccompliceRole(player.getUuid());
                witchWorld.clearForcedWraithPromotion(player.getUuid());
            }
            for (ServerPlayerEntity player : connected) {
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            previousEnabled.forEach(game::setRoleEnabled);
            game.getRoles().clear();
            game.getRoles().putAll(previousRoles);
            game.getGameProfiles().clear();
            game.getGameProfiles().putAll(previousProfiles);
            selector.forcedRoles.clear();
            selector.forcedRoles.putAll(copy(previousForced));
            history.readFromNbt(previousHistory, world.getRegistryManager());
            traits.setTraitSlotRollChance(previousTraitChance);
            if (game.getGameStatus() != previousStatus) {
                game.setGameStatus(previousStatus);
            }
            game.setGameMode(previousMode);
        }
    }
}
