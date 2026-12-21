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
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.MinecraftServer;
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
import java.util.Collection;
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
import java.util.function.BiPredicate;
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
            require(table.board.phase() == Phase.IDLE && SelfSelectService.current(table.world.getServer()) == null,
                    "the preview opens nothing by itself");

            Set<UUID> everyone = uuids(players);
            require(opening.dealt.keySet().equals(everyone), "the preview dealt every player: " + opening.dealt.size());
            require(opening.seats.keySet().equals(everyone), "every dealt player has a seat");
            require(opening.traits.players().equals(everyone), "the preview planned traits for every player");
            require(opening.dealt.get(forced.getUuid()) == WatheRoles.KILLER && !opening.picks(forced.getUuid())
                            && opening.seats.get(forced.getUuid())
                            == (opening.traits.carriesConscience(forced.getUuid()) ? Seat.VIEWER : Seat.KILLER),
                    "a player with a forced killer role keeps it, sits with the killers and only reads: "
                            + id(opening.dealt.get(forced.getUuid())) + " " + opening.seats.get(forced.getUuid()));
            require(!opening.picks(skillLocked.getUuid()), "a forced skill is never offered a pick");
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

            // A pending trait lock is read for the plan and stays on its player: nothing is lost if the round
            // never starts. / 待生效词条锁定只被读取用于规划，并留在玩家身上：对局没有开始也不会丢失任何东西。
            TraitPlayerComponent lockedTraits = TraitPlayerComponent.KEY.get(traitLocked);
            require(List.copyOf(lockedTraits.getPendingTraitIds()).equals(List.of(TraitIds.CHILDISH)),
                    "the preview leaves the pending trait lock on its player: " + lockedTraits.getPendingTraitIds());
            PlannedRoundTraits.Entry entry = opening.traits.entry(traitLocked.getUuid());
            require(entry != null && entry.pendingLocks().equals(List.of(TraitIds.CHILDISH)),
                    "the plan remembers the lock it was made from");
            for (ServerPlayerEntity player : players) {
                if (player != traitLocked) {
                    require(opening.traits.entry(player.getUuid()).pendingLocks().isEmpty(),
                            "a player without a lock has none in the plan");
                }
            }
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

                Map<UUID, Role> staying = new LinkedHashMap<>();
                for (ServerPlayerEntity player : players) {
                    UUID uuid = player.getUuid();
                    Role role = opening.dealt.get(uuid);
                    Seat faction = SelfSelectDraw.factionSeat(role);
                    boolean conscience = opening.traits.carriesConscience(uuid);
                    // The seat is the faction's, whoever picks; only a Conscience killer is seated apart. Who picks is
                    // a second fact: not the forced player, not a Conscience killer, not a tied killer with a partner.
                    // 分组就是阵营的分组，与谁自选无关；只有带【善良】的杀手另坐。谁自选是另一件事：被强制的玩家、带【善良】的杀手、
                    // 有搭档的绑定杀手都不自选。
                    Seat expected = faction == Seat.KILLER && conscience ? Seat.VIEWER : faction;
                    boolean picks = player != forced && faction.picks() && !(faction == Seat.KILLER
                            && (conscience || isTied(role) && !lacksPartner(role, opening.dealt.values())));
                    require(opening.seats.get(uuid) == expected, at + id(role) + (conscience ? " with Conscience" : "")
                            + " sits as " + opening.seats.get(uuid) + " instead of " + expected);
                    require(opening.picks(uuid) == picks, at + id(role) + (conscience ? " with Conscience" : "")
                            + (picks ? " does not pick" : " picks"));
                    require(opening.killerNumbers.containsKey(uuid) == (expected == Seat.KILLER),
                            at + id(role) + ": exactly the members of the killers' seat are numbered");
                    if (!picks && !(faction == Seat.KILLER && conscience)) {
                        staying.put(uuid, role);
                    }
                    coverage.merge(expected.name(), 1, Integer::sum);
                    if (faction == Seat.KILLER && conscience) {
                        coverage.merge("conscience killers", 1, Integer::sum);
                    }
                    if (expected == Seat.KILLER) {
                        coverage.merge(picks ? "picking killers" : "killers who keep their role", 1, Integer::sum);
                    }
                }
                for (Seat seat : Seat.values()) {
                    Group group = opening.groups.get(seat);
                    List<UUID> pickers = opening.seats.entrySet().stream()
                            .filter(entry -> entry.getValue() == seat && opening.picks(entry.getKey()))
                            .map(Map.Entry::getKey).toList();
                    if (pickers.isEmpty()) {
                        require(group == null, at + "a group without pickers has no offer");
                        continue;
                    }
                    require(group != null && group.pickers().equals(pickers), at + seat + " has its pickers");
                    requireOffer(table, at + seat + ": ", seat, group, players, staying,
                            opening.factions.getOrDefault(seat, List.of()).size());
                }
                require(table.game.getRoles().keySet().stream().noneMatch(uuids(players)::contains),
                        at + "the preview leaves no role behind");
            }
            LOGGER.info("Self-select seat coverage over 32 previews: {}", coverage);
            require(coverage.getOrDefault("picking killers", 0) > 0, "no picking killer in 32 previews");
            require(coverage.getOrDefault("killers who keep their role", 0) > 0,
                    "no killer who keeps the dealt role in 32 previews");
            require(coverage.getOrDefault(Seat.VIEWER.name(), 0) > 0, "no viewer in 32 previews");
        }
        test.complete();
    }

    /**
     * The offer of one group against the pool the rules give, which is worked out here and not read off the group:
     * every enabled special role of the group that may appear beside the roles that stay, is held by none of them and
     * excludes none of them.
     * 对照规则给出的身份池检查某个分组的选项。身份池在这里独立算出，而不是从分组里读取：该分组中已启用、在“会留下的身份”旁边可以
     * 出现、未被其中任何人持有、且不与其中任何身份互斥的全部特殊身份。
     */
    private static void requireOffer(Table table, String at, Seat seat, Group group, List<ServerPlayerEntity> players,
                                     Map<UUID, Role> stayingRoles, int factionSize) {
        Set<Role> staying = new HashSet<>(stayingRoles.values());
        Set<Role> pool = table.pool(seat, players, stayingRoles);
        require(new HashSet<>(group.specials()).equals(pool) && group.specials().size() == pool.size(),
                at + "the pool is " + ids(group.specials()) + " instead of " + ids(List.copyOf(pool)));
        List<Role> offered = group.offered();
        int pickers = group.pickers().size();
        Role only = seat == Seat.WITCH ? SparkDlcRoles.grandWitch()
                : seat == Seat.JIAHAO ? Noellesroles.CORRUPT_COP : null;
        if (only != null && factionSize == 1 && pool.contains(only)) {
            // Owner 2026-12-14: a faction of one member is its leading role, with no other choice.
            // 所有者 2026-12-14：只有一名成员的阵营必为核心身份，没有别的选择。
            require(offered.equals(List.of(only)) && group.blank() == SelfSelectDraw.blank(seat),
                    at + "a faction of one is offered " + ids(offered) + " instead of " + id(only) + " alone");
            return;
        }
        int expectedSize = Math.min(pool.size() + 1, (int) Math.ceil(1.5 * pickers));
        require(offered.size() == expectedSize, at + pickers + " pickers and " + pool.size()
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
     * sent. Nobody is sent more than their own view. A member of the Witch faction or of Team Jiahao an admin decided
     * for keeps the faction seat (roster, talk group) but picks nothing and reads the dealt role from the first tick; a
     * locked or tied killer likewise keeps the killers' seat (number, numbered roster) and picks nothing. Only the
     * Conscience killer is a plain viewer.
     * 手工发牌的一桌，包含每一种分组：谁自选、各分组能选什么，以及每名玩家收到什么。任何人收到的都只有自己的视图。管理员已替其
     * 决定的魔女阵营或嘉豪阵营成员保留阵营分组（名单、交流分组），但不自选，并从第一刻起阅读发到的身份；被锁定或绑定身份的
     * 杀手同样保留杀手分组（编号、编号名单）而不自选。只有带【善良】的杀手是单纯的观看者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void seatsOffersAndViewsOfADealtTable(TestContext test) {
        try (Table table = new Table(test)) {
            List<ServerPlayerEntity> players = table.add(18);
            List<Role> fixed = List.of(SparkDlcRoles.dio(), SparkDlcRoles.jotaro(), Noellesroles.SERIAL_KILLER,
                    SparkDlcRoles.hunter(), SparkDlcRoles.orthopedist(), Noellesroles.UNDERCOVER, WatheRoles.CIVILIAN,
                    table.neutral());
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
            ServerPlayerEntity lockedInsider = players.get(16);
            ServerPlayerEntity orthopedist = players.get(17);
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
            dealt.put(lockedInsider, SparkDlcRoles.insider());
            dealt.put(orthopedist, SparkDlcRoles.orthopedist());
            Map<UUID, List<Identifier>> traits = Map.of(conscience.getUuid(), List.of(TraitIds.CONSCIENCE),
                    lockedWitch.getUuid(), List.of(TraitIds.CHILDISH));
            SelfSelectOpening opening = table.deal(dealt, traits,
                    Set.of(lockedKiller.getUuid(), lockedWitch.getUuid(), lockedInsider.getUuid()), 7L);

            Map<ServerPlayerEntity, Seat> expected = new LinkedHashMap<>();
            dealt.keySet().forEach(player -> expected.put(player, Seat.VIEWER));
            expected.put(killer, Seat.KILLER);
            expected.put(plainKiller, Seat.KILLER);
            // Killers who keep the dealt role: tied to a partner, or decided by an admin. / 保留发到身份的杀手：与搭档绑定，或由管理员决定。
            List<ServerPlayerEntity> keptKillers = List.of(dio, serialKiller, hunter, lockedKiller);
            keptKillers.forEach(kept -> expected.put(kept, Seat.KILLER));
            expected.put(grandWitch, Seat.WITCH);
            expected.put(bewitched, Seat.WITCH);
            expected.put(lockedWitch, Seat.WITCH);
            expected.put(corruptCop, Seat.JIAHAO);
            expected.put(insider, Seat.JIAHAO);
            expected.put(lockedInsider, Seat.JIAHAO);
            expected.forEach((player, seat) -> require(opening.seats.get(player.getUuid()) == seat,
                    id(dealt.get(player)) + " sits as " + opening.seats.get(player.getUuid()) + " instead of " + seat));
            Set<UUID> pickers = new LinkedHashSet<>();
            for (ServerPlayerEntity picker : List.of(killer, grandWitch, bewitched, corruptCop, insider, plainKiller)) {
                pickers.add(picker.getUuid());
            }
            require(opening.pickers.equals(pickers), "exactly the open seats pick: " + opening.pickers);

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
            require(witches.pickers().equals(List.of(grandWitch.getUuid(), bewitched.getUuid()))
                            && jiahao.pickers().equals(List.of(corruptCop.getUuid(), insider.getUuid())),
                    "a locked member is in no draw: " + witches.pickers() + " / " + jiahao.pickers());

            openForPicks(table, opening);
            require(table.board.phase() == Phase.CHOOSING && table.board.ticksLeft() == SelfSelectComponent.SHEET_TICKS,
                    "the sheet opens with the full pick and reading time left");

            View killerView = seenBy(table, killer);
            require(killerView.seat() == Seat.KILLER && killerView.options().equals(killers.offeredIds())
                            && killerView.choice() == -1 && killerView.role() == null && killerView.traits().isEmpty(),
                    "a killer sees the killers' options and no role yet: " + killerView);
            // Owner 2026-12-14: "杀手也是可以看到队友的（但只会显示 1、2、3、4 这种数字）". The roster lists the whole team
            // by number and nothing else: the two who pick and the four who keep the dealt role (locked, or tied to
            // a partner). Only the Conscience killer is a viewer and is not on it.
            // 所有者 2026-12-14：“杀手也是可以看到队友的（但只会显示 1、2、3、4 这种数字）”。名单只按编号列出整支队伍：两名自选
            // 的杀手，以及四名保留发到身份的杀手（被锁定，或与搭档绑定）。只有带【善良】的杀手是观看者，不在名单上。
            List<ServerPlayerEntity> team = List.of(killer, plainKiller, dio, serialKiller, hunter, lockedKiller);
            require(opening.killerNumbers.keySet().equals(uuids(team))
                            && Set.copyOf(opening.killerNumbers.values()).equals(Set.of(1, 2, 3, 4, 5, 6)),
                    "exactly the six members of the killers' seat are numbered 1 to 6: " + opening.killerNumbers);
            require(killerView.mates().stream().map(Mate::number).toList().equals(List.of(1, 2, 3, 4, 5, 6))
                            && killerView.mates().stream().allMatch(mate -> mate.name().isEmpty() && mate.choice() == -1
                            && mate.id().equals(Mate.numberedId(mate.number())))
                            && killerView.selfNumber() == opening.killerNumbers.get(killer.getUuid())
                            && killerView.killerOptions().isEmpty(),
                    "a killer sees the killers as numbers, without a name or a player's id: " + killerView);
            // As in a faction that talks: while picks are open a picker's entry shows no role, and the entry of a
            // member who keeps the dealt role shows that role from the first tick.
            // 与可交流的阵营相同：选择开放期间，自选者的记录不显示身份，保留发到身份的成员的记录从第一刻起就显示该身份。
            for (ServerPlayerEntity member : team) {
                Mate entry = killerView.mates().get(opening.killerNumbers.get(member.getUuid()) - 1);
                require(keptKillers.contains(member) ? dealt.get(member).identifier().equals(entry.role())
                        : entry.role() == null, "the roster shows the role of " + id(dealt.get(member)) + " only if kept: " + entry);
            }
            for (ServerPlayerEntity member : team) {
                View view = seenBy(table, member);
                require(view.seat() == Seat.KILLER && view.mates().equals(killerView.mates())
                                && view.selfNumber() == opening.killerNumbers.get(member.getUuid())
                                && view.killerOptions().isEmpty(),
                        "every member of the team sees the same roster and knows the own number: " + view);
            }
            for (ServerPlayerEntity kept : keptKillers) {
                View view = seenBy(table, kept);
                require(!view.picks() && view.options().isEmpty() && view.choice() == -1 && view.startsAs() == null
                                && dealt.get(kept).identifier().equals(view.role())
                                && view.traits().equals(opening.traits.shownTraitsOf(kept.getUuid())),
                        "a killer who keeps the dealt role reads it from the first tick and is offered nothing: " + view);
            }
            View conscienceView = seenBy(table, conscience);
            require(conscienceView.seat() == Seat.VIEWER && y.identifier().equals(conscienceView.role())
                            && conscienceView.options().isEmpty() && conscienceView.mates().isEmpty()
                            && conscienceView.traits().equals(opening.traits.shownTraitsOf(conscience.getUuid())),
                    "a Conscience killer reads the dealt role and traits and picks nothing: " + conscienceView);
            require(conscienceView.selfNumber() == 0 && !opening.killerNumbers.containsKey(conscience.getUuid()),
                    "and has no number");
            for (ServerPlayerEntity viewer : List.of(jotaro, civilian, undercover, neutral, orthopedist)) {
                View view = seenBy(table, viewer);
                require(view.seat() == Seat.VIEWER && dealt.get(viewer).identifier().equals(view.role())
                                && view.startsAs() == null && view.options().isEmpty() && view.choice() == -1
                                && view.mates().isEmpty() && view.selfNumber() == 0,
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
                            .equals(List.of(corruptCop.getUuid(), insider.getUuid(), lockedInsider.getUuid())),
                    "Team Jiahao sees its three members");

            // Owner: "嘉豪 + 魔女阵营：开局知道己方阵营的玩家；期间可以交流". A locked member belongs to the faction: the
            // same roster, the talk group, the dealt role and its traits from the first tick, and nothing to pick.
            // 所有者：“嘉豪 + 魔女阵营：开局知道己方阵营的玩家；期间可以交流”。被锁定的成员属于本阵营：同一份名单、交流分组、
            // 从第一刻起就有的发到身份与词条，且没有可选的内容。
            View lockedWitchView = seenBy(table, lockedWitch);
            require(lockedWitchView.seat() == Seat.WITCH && !lockedWitchView.picks() && witchView.picks()
                            && lockedWitchView.options().isEmpty() && lockedWitchView.choice() == -1,
                    "a locked witch keeps the faction seat and picks nothing: " + lockedWitchView);
            require(SparkDlcRoles.bewitched().identifier().equals(lockedWitchView.role())
                            && lockedWitchView.startsAs() == null
                            && lockedWitchView.traits().equals(List.of(TraitIds.CHILDISH)),
                    "she reads the dealt role and its traits from the first tick: " + lockedWitchView);
            require(lockedWitchView.mates().equals(witchView.mates()) && lockedWitchView.killerOptions().isEmpty(),
                    "and sees the faction as the others do: " + lockedWitchView.mates());
            View lockedInsiderView = seenBy(table, lockedInsider);
            require(lockedInsiderView.seat() == Seat.JIAHAO && !lockedInsiderView.picks()
                            && lockedInsiderView.options().isEmpty()
                            && SparkDlcRoles.insider().identifier().equals(lockedInsiderView.role())
                            && lockedInsiderView.mates().equals(seenBy(table, corruptCop).mates()),
                    "a locked member of Team Jiahao likewise: " + lockedInsiderView);
            require(SelfSelectComms.talkGroupOf(lockedWitch.getUuid()) == Seat.WITCH
                            && SelfSelectComms.talkGroupOf(lockedInsider.getUuid()) == Seat.JIAHAO
                            && !SelfSelectFlowAccess.silenced(lockedWitch.getUuid())
                            && SelfSelectComms.mayHear(grandWitch.getUuid(), lockedWitch.getUuid())
                            && SelfSelectComms.mayHear(lockedWitch.getUuid(), bewitched.getUuid()),
                    "the locked members are in their faction's talk group");
            for (ServerPlayerEntity kept : keptKillers) {
                require(SelfSelectComms.talkGroupOf(kept.getUuid()) == null
                                && SelfSelectComms.signalGroupOf(kept.getUuid()) == Seat.KILLER
                                && SelfSelectFlowAccess.silenced(kept.getUuid())
                                && SelfSelectComms.voiceRecipients(kept.getUuid()).isEmpty(),
                        "a killer who keeps the dealt role is silent like every killer, and may send emotes");
            }
            require(SelfSelectComms.signalGroupOf(conscience.getUuid()) == null
                            && SelfSelectFlowAccess.silenced(conscience.getUuid())
                            && !SelfSelectComms.mayHear(lockedWitch.getUuid(), lockedInsider.getUuid()),
                    "a Conscience killer is silent and sends no emotes, and the two factions do not hear each other");
            for (ServerPlayerEntity player : players) {
                List<Identifier> killerOptions = seenBy(table, player).killerOptions();
                require(player == undercover ? killerOptions.equals(killers.offeredIds()) : killerOptions.isEmpty(),
                        "only the Undercover is told what the killers may pick: " + id(dealt.get(player)));
            }
            require(!seenBy(table, table.fake("ss-outsider")).concerns(), "a player outside the opening is sent nothing");

            // A pick is seen by the faction with the next held tick; a killer's by the killers, under the number.
            // 选择随下一个被按住的刻被本阵营看到；杀手的选择则以编号的形式被杀手们看到。
            SelfSelectService.choose(bewitched, 1);
            SelfSelectService.choose(killer, 0);
            hold(table, 1);
            require(seenBy(table, bewitched).choice() == 1, "the picker sees their own pick");
            require(seenBy(table, grandWitch).mates().get(1).choice() == 1, "the faction sees the pick");
            int killerNumber = opening.killerNumbers.get(killer.getUuid());
            require(seenBy(table, killer).choice() == 0 && seenBy(table, plainKiller).choice() == -1,
                    "only the picker's own pick changed");
            for (ServerPlayerEntity member : team) {
                for (Mate mate : seenBy(table, member).mates()) {
                    require(mate.choice() == (mate.number() == killerNumber ? 0 : -1),
                            "every member of the team sees the pick under the picker's number: " + mate);
                }
            }
            for (ServerPlayerEntity other : List.of(conscience, jotaro, undercover, grandWitch, corruptCop)) {
                require(seenBy(table, other).mates().stream().noneMatch(Mate::numbered),
                        "nobody outside the killers' seat is shown a numbered roster: " + id(dealt.get(other)));
            }
            require(seenBy(table, lockedWitch).mates().get(1).choice() == 1,
                    "the locked member's roster follows the picks too");

            // A locked member's pick is refused, and the draw leaves them as dealt, with their traits.
            // 被锁定成员的选择会被拒绝；抽签让其保持发到的身份与词条。
            SelfSelectService.choose(lockedWitch, 0);
            SelfSelectService.choose(lockedInsider, 0);
            keptKillers.forEach(kept -> SelfSelectService.choose(kept, 0));
            require(seenBy(table, lockedWitch).choice() == -1 && !opening.picks.containsKey(lockedWitch.getUuid())
                    && !opening.picks.containsKey(lockedInsider.getUuid()), "a locked member cannot pick");
            require(keptKillers.stream().noneMatch(kept -> opening.picks.containsKey(kept.getUuid())
                    || seenBy(table, kept).choice() != -1), "nor can a killer who keeps the dealt role");
            hold(table, SelfSelectComponent.CHOOSE_TICKS - 1);
            require(table.board.phase() == Phase.READING, "picks are closed");
            require(!opening.drawn.containsKey(lockedWitch.getUuid())
                            && !opening.drawn.containsKey(lockedInsider.getUuid())
                            && opening.startRole(lockedWitch.getUuid()) == SparkDlcRoles.bewitched()
                            && opening.finalRole(lockedInsider.getUuid()) == SparkDlcRoles.insider(),
                    "the draw leaves the locked members as dealt");
            View afterDraw = seenBy(table, lockedWitch);
            require(SparkDlcRoles.bewitched().identifier().equals(afterDraw.role()) && afterDraw.startsAs() == null
                            && afterDraw.traits().equals(List.of(TraitIds.CHILDISH)) && !afterDraw.picks(),
                    "and what she reads does not change: " + afterDraw);
            require(afterDraw.mates().stream().allMatch(mate -> mate.role() != null),
                    "after the draw the roster shows every member's role: " + afterDraw.mates());
            require(SparkDlcRoles.bewitched().identifier().equals(afterDraw.mates().get(2).role()),
                    "her own row keeps the dealt role");
            for (ServerPlayerEntity kept : keptKillers) {
                View view = seenBy(table, kept);
                require(!opening.drawn.containsKey(kept.getUuid()) && opening.finalRole(kept.getUuid()) == dealt.get(kept)
                                && dealt.get(kept).identifier().equals(view.role()) && !view.picks()
                                && dealt.get(kept).identifier().equals(view.mates().get(view.selfNumber() - 1).role())
                                && view.mates().stream().allMatch(mate -> mate.role() != null),
                        "the draw leaves a killer who keeps the dealt role as dealt, on a roster of roles: " + view);
            }
            require(Set.copyOf(opening.drawn.keySet().stream()
                            .filter(player -> opening.seats.get(player) == Seat.KILLER).toList())
                            .equals(Set.of(killer.getUuid(), plainKiller.getUuid()))
                            && opening.drawn.values().stream().noneMatch(role -> role == z || role == SparkDlcRoles.dio()
                            || role == SparkDlcRoles.hunter() || role == Noellesroles.SERIAL_KILLER),
                    "only the two picking killers drew, and none of them a role a teammate keeps: " + opening.drawn);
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
        Map<String, Integer> shyOutcomes = new HashMap<>();
        BiPredicate<String, Collection<String>> any = (role, held) -> true;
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
                    any, new Random(seed));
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
                    List.of("a", "b", "blank"), List.of("a", "b"), "blank", (r, o) -> false, any, new Random(seed));
            require(Collections.frequency(few.values(), "a") == 1 && Collections.frequency(few.values(), "b") == 1
                    && Collections.frequency(few.values(), "blank") == 2, "seed " + seed + ": " + few);
            // Offered special roles go before the ones that were not offered. / 已提供的特殊身份先于未提供的。
            Map<String, String> order = SelfSelectRules.draw(List.of("p1", "p2"), Map.of("p1", "a"),
                    List.of("a", "b", "blank"), List.of("a", "b", "c", "d"), "blank", (r, o) -> false,
                    any, new Random(seed));
            require(order.equals(Map.of("p1", "a", "p2", "b")), "seed " + seed + ": " + order);
            // The blank role is never limited. / 白板身份不限人数。
            Map<String, String> blanks = SelfSelectRules.draw(pickers,
                    Map.of("p1", "blank", "p2", "blank", "p3", "blank", "p4", "b"),
                    List.of("a", "b", "blank"), List.of("a", "b"), "blank", (r, o) -> false, any, new Random(seed));
            require(blanks.equals(Map.of("p1", "blank", "p2", "blank", "p3", "blank", "p4", "b")),
                    "seed " + seed + ": " + blanks);
            // A role that excludes one already won counts as taken. / 与已被赢得的身份互斥的身份视为已被占用。
            Map<String, String> clash = SelfSelectRules.draw(List.of("p1", "p2"), Map.of("p1", "a", "p2", "b"),
                    List.of("a", "b", "blank"), List.of("a", "b", "c"), "blank",
                    (r, o) -> r.equals("a") && o.equals("b"), any, new Random(seed));
            require(clash.containsValue("c") && (clash.containsValue("a") != clash.containsValue("b")),
                    "seed " + seed + ": " + clash);
            // A role that may not appear beside one already settled counts as taken; settled first, it stands, and
            // the other role may still join it. / 在已确定的身份旁边不能出现的身份视为已被占用；若它先被确定则保持不变，
            // 另一个身份仍可加入。
            Map<String, String> shy = SelfSelectRules.draw(List.of("p1", "p2"), Map.of("p1", "a", "p2", "b"),
                    List.of("a", "b", "blank"), List.of("a", "b"), "blank", (r, o) -> false,
                    (role, held) -> !(role.equals("b") && held.contains("a")), new Random(seed));
            require(shy.get("p1").equals("a") && List.of("b", "blank").contains(shy.get("p2")),
                    "seed " + seed + ": " + shy);
            shyOutcomes.merge(shy.get("p2"), 1, Integer::sum);
            // Nor is it drawn by a player who lost. / 没抽中的玩家也抽不到它。
            Map<String, String> shyDraw = SelfSelectRules.draw(List.of("p1", "p2"), Map.of("p1", "a", "p2", "a"),
                    List.of("a", "blank"), List.of("a", "b", "c"), "blank", (r, o) -> false,
                    (role, held) -> !(role.equals("b") && held.contains("a")), new Random(seed));
            require(Collections.frequency(shyDraw.values(), "a") == 1 && Collections.frequency(shyDraw.values(), "c") == 1,
                    "seed " + seed + ": " + shyDraw);
            // A pick that was not offered is no pick. / 不在选项中的选择不算选择。
            Map<String, String> stray = SelfSelectRules.draw(List.of("p1"), Map.of("p1", "d"),
                    List.of("a", "blank"), List.of("a", "d"), "blank", (r, o) -> false, any, new Random(seed));
            require(stray.equals(Map.of("p1", "a")), "seed " + seed + ": " + stray);
        }
        require(shyOutcomes.getOrDefault("b", 0) > 60 && shyOutcomes.getOrDefault("blank", 0) > 60,
                "which of two such roles is settled first is the draw's random order: " + shyOutcomes);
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

            openForPicks(table, opening);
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
                    require(table.board.ticksLeft() == SelfSelectComponent.SHEET_TICKS, "and does not move this one");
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
                require(drawn.identifier().equals(view.role()) && view.startsAs() == null
                                && view.traits().equals(opening.traits.shownTraitsOf(killer.getUuid())),
                        "once drawn, a killer reads the final role and traits: " + view);
                // The numbered roster: every number shows the role its killer drew, the reader's own included.
                // 编号名单：每个编号显示其杀手抽到的身份，阅读者自己的也在其中。
                require(view.mates().size() == killers.size()
                                && drawn.identifier().equals(view.mates().get(view.selfNumber() - 1).role())
                                && view.mates().stream().allMatch(mate -> mate.numbered() && mate.role() != null),
                        "once drawn, a killer's roster shows each number's role: " + view.mates());
            }

            // Picks are closed now. / 此刻选择已截止。
            SelfSelectService.choose(killers.get(0), group.offered().indexOf(WatheRoles.KILLER));
            require(seenBy(table, killers.get(0)).choice() == group.offered().indexOf(shared)
                    && opening.drawn.get(killers.get(0).getUuid()) == shared, "a pick after the lottery is ignored");

            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(table.board.phase() == Phase.READING, "the roles are read for 10 s");
            require(!attempt(table) && table.board.phase() == Phase.READY,
                    "then the start is let through");
            require(!seenBy(table, killers.get(0)).concerns(), "and the opening screen closes");
            require(!attempt(table), "the start stays open until it has run");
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
            TraitPlayerComponent lockedBefore = TraitPlayerComponent.KEY.get(players.get(0));
            lockedBefore.addPendingTrait(TraitIds.CHILDISH);
            SelfSelectOpening opening = SelfSelectDraw.preview(table.world, table.game, players);
            // An admin locks a trait for somebody else while the opening runs: that lock is for the next round.
            // 管理员在开局阶段进行期间为另一个人锁定词条：这个锁定属于下一局。
            TraitPlayerComponent lockedDuring = TraitPlayerComponent.KEY.get(players.get(1));
            lockedDuring.addPendingTrait(TraitIds.CHILDISH);
            Map<UUID, List<Identifier>> previewed = new LinkedHashMap<>();
            players.forEach(player -> previewed.put(player.getUuid(), opening.traits.traitsOf(player.getUuid())));
            require(previewed.values().stream().anyMatch(traits -> !traits.isEmpty()), "the preview planned traits");

            openForPicks(table, opening);
            for (ServerPlayerEntity player : players) {
                View view = seenBy(table, player);
                UUID uuid = player.getUuid();
                // A member who keeps the dealt role (a viewer, or a locked or tied faction member) reads from the
                // first tick; only a picker waits for the draw.
                // 保留所发身份的成员（旁观者，或被锁定、被绑定的阵营成员）从第一刻起就能阅读；只有自选者要等抽签。
                if (!opening.picks(uuid)) {
                    require(opening.dealt.get(uuid).identifier().equals(view.role())
                                    && view.traits().equals(opening.traits.shownTraitsOf(uuid)),
                            "a member who does not pick reads role and traits from the first tick: " + view);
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
            require(!attempt(table), "the start is let through after 30 s on the sheet");
            require(List.copyOf(lockedBefore.getPendingTraitIds()).equals(List.of(TraitIds.CHILDISH)),
                    "the whole opening leaves the pending trait lock on its player");

            Map<UUID, Role> expected = new LinkedHashMap<>();
            players.forEach(player -> expected.put(player.getUuid(), opening.startRole(player.getUuid())));
            record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game));
            requireStarted(table, players, expected, shown);
            require(lockedBefore.getPendingTraitIds().isEmpty(),
                    "the real start takes the lock its plan was made from: " + lockedBefore.getPendingTraitIds());
            require(List.copyOf(lockedDuring.getPendingTraitIds()).equals(List.of(TraitIds.CHILDISH)),
                    "and leaves a lock that was set after the plan: " + lockedDuring.getPendingTraitIds());
            LOGGER.info("Self-select natural opening: seats {}, traits {}", opening.seats.values(), shown.values());
        }
        test.complete();
    }

    /** The real start dealt exactly these roles, once, with exactly these traits, and ended the opening. / 真正开局恰好发放了这些身份（各一次）与这些词条，并结束了开局阶段。 */
    static void requireStarted(Table table, List<ServerPlayerEntity> players, Map<UUID, Role> expected,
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
        require(table.board.phase() == Phase.IDLE && SelfSelectService.current(table.world.getServer()) == null,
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

            openForPicks(table, opening);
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
            require(!attempt(table), "the start is let through");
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
     * Owner, 2026-12-14: "自选模式下如果魔女、嘉豪阵营只有一个人则必选大魔女/黑警". A lone member of the Witch faction or of
     * Team Jiahao is offered the leading role alone, has it taken from the first tick, cannot pick anything else, and
     * starts the round as it (a Grand Witch, never a Bewitched). A faction of two keeps the usual offer with the blank
     * role, a lone member an admin decided for keeps the admin's role, and when the leading role is disabled the
     * usual offer stands.
     * 所有者 2026-12-14：“自选模式下如果魔女、嘉豪阵营只有一个人则必选大魔女/黑警”。魔女阵营或嘉豪阵营的唯一成员只会看到核心身份，
     * 从第一刻起就已选定，无法改选别的，并以该身份开局（大魔女，而不是魔化使）。两人的阵营保留带白板身份的通常选项；管理员已替其
     * 决定的唯一成员保留管理员给的身份；核心身份被禁用时沿用通常的选项。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFactionOfOneIsItsLeadingRole(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(10);
            ServerPlayerEntity witch = players.get(0);
            ServerPlayerEntity hao = players.get(1);
            Role grandWitch = SparkDlcRoles.grandWitch();
            Role corruptCop = Noellesroles.CORRUPT_COP;
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(witch, SparkDlcRoles.bewitched());
            dealt.put(hao, SparkDlcRoles.insider());
            players.subList(2, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));

            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(), 5L);
            Group witches = opening.groups.get(Seat.WITCH);
            Group haos = opening.groups.get(Seat.JIAHAO);
            require(witches != null && witches.offered().equals(List.of(grandWitch)),
                    "a lone witch is offered the Grand Witch alone: " + (witches == null ? null : ids(witches.offered())));
            require(haos != null && haos.offered().equals(List.of(corruptCop)),
                    "a lone member of Team Jiahao is offered the Corrupt Cop alone: "
                            + (haos == null ? null : ids(haos.offered())));

            openForPicks(table, opening);
            View witchView = seenBy(table, witch);
            View haoView = seenBy(table, hao);
            require(witchView.options().equals(List.of(grandWitch.identifier())) && witchView.choice() == 0,
                    "the lone witch's screen opens with the Grand Witch taken: " + witchView);
            require(haoView.options().equals(List.of(corruptCop.identifier())) && haoView.choice() == 0,
                    "the lone Jiahao member's screen opens with the Corrupt Cop taken: " + haoView);
            // No other index exists, so no pick can change it. / 没有别的下标，因此任何选择都改不了它。
            SelfSelectService.choose(witch, 1);
            SelfSelectService.choose(hao, 1);
            hold(table, SelfSelectComponent.CHOOSE_TICKS);
            witchView = seenBy(table, witch);
            haoView = seenBy(table, hao);
            require(grandWitch.identifier().equals(witchView.role()) && witchView.startsAs() == null,
                    "the lone witch reads the Grand Witch and does not start as the Bewitched: " + witchView);
            require(corruptCop.identifier().equals(haoView.role()), "the lone Jiahao member reads the Corrupt Cop: " + haoView);

            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(!attempt(table), "the start is let through");
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);
            require(table.game.getRole(witch) == grandWitch && table.game.getRole(hao) == corruptCop,
                    "the round starts with the Grand Witch and the Corrupt Cop: " + id(table.game.getRole(witch))
                            + ", " + id(table.game.getRole(hao)));
        }
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(10);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(players.get(0), SparkDlcRoles.grandWitch());
            dealt.put(players.get(1), SparkDlcRoles.bewitched());
            dealt.put(players.get(2), SparkDlcRoles.insider());
            players.subList(3, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));

            // Two witches: the usual offer. The lone Jiahao member is locked by an admin: no offer, the role stays.
            // 两名魔女：通常的选项。嘉豪阵营的唯一成员被管理员锁定：没有选项，身份保留。
            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(players.get(2).getUuid()), 5L);
            Group witches = opening.groups.get(Seat.WITCH);
            require(witches != null && witches.offered().size() == 3
                            && witches.offered().getFirst() == SparkDlcRoles.grandWitch()
                            && witches.offered().getLast() == SparkDlcRoles.accomplice(),
                    "two witches keep the usual offer: " + (witches == null ? null : ids(witches.offered())));
            require(opening.picks.isEmpty(), "nobody of a faction of two has a pick made for them: " + opening.picks);
            require(opening.groups.get(Seat.JIAHAO) == null && !opening.picks(players.get(2).getUuid())
                            && opening.finalRole(players.get(2).getUuid()) == SparkDlcRoles.insider(),
                    "a lone member an admin decided for keeps the admin's role");
        }
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(10);
            List<Role> witchPool = new ArrayList<>(AccompliceVariants.variants());
            witchPool.add(SparkDlcRoles.grandWitch());
            table.enableOnly(witchPool, AccompliceVariants.variants());
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(players.get(0), SparkDlcRoles.bewitched());
            players.subList(1, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(), 5L);
            Group witches = opening.groups.get(Seat.WITCH);
            require(witches != null && witches.offered().size() == 2
                            && !witches.offered().contains(SparkDlcRoles.grandWitch())
                            && witches.offered().getLast() == SparkDlcRoles.accomplice() && opening.picks.isEmpty(),
                    "with the Grand Witch disabled a lone witch keeps the usual offer: "
                            + (witches == null ? null : ids(witches.offered())));
        }
        test.complete();
    }

    /**
     * {@code /sparkdlc forceAccompliceRole} and {@code /sparkdlc forcePromotion} are refused while a self-select round
     * starts or runs; outside a round they really set their lock (run by a real player's source: Wathe's supporter
     * gate lets neither the console nor a fake player through). The Wraith queue of a running round ignores a
     * promotion lock in a self-select round only.
     * {@code /sparkdlc forceAccompliceRole} 与 {@code /sparkdlc forcePromotion} 在自选局开局或进行期间被拒绝；对局之外它们会
     * 真正写入锁定（由真实玩家的命令源执行：Wathe 的支持者检查既不放行控制台，也不放行假玩家）。进行中的对局里，冤魂晋升队列只在
     * 自选局中忽略晋升锁定。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void adminPromotionLocksDoNothingInASelfSelectRound(TestContext test) {
        try (Table table = new Table(test)) {
            ServerPlayerEntity player = table.add(1).getFirst();
            ServerPlayerEntity admin = new ServerPlayerEntity(table.world.getServer(), table.world,
                    new GameProfile(UUID.randomUUID(), "ss-admin"), SyncedClientOptions.createDefault());
            ServerCommandSource source = admin.getCommandSource().withWorld(table.world)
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
            Identifier accomplice = SparkDlcRoles.accomplice().identifier();
            for (String command : commands.keySet()) {
                require(run(table, source, command) == 1, "outside a round " + command + " runs");
                if (command.contains("forceAccompliceRole")) {
                    require(accomplice.equals(table.witchWorld.getPendingForcedAccompliceRoles().get(player.getUuid())),
                            command + " locks the promotion for the next round: "
                                    + table.witchWorld.getPendingForcedAccompliceRoles());
                    table.witchWorld.clearPendingForcedAccompliceRoles();
                } else {
                    require(SparkDlcRoles.CURSER_ID.equals(table.witchWorld.getForcedWraithPromotion(player.getUuid())),
                            command + " locks the Wraith promotion: "
                                    + table.witchWorld.getForcedWraithPromotion(player.getUuid()));
                    table.witchWorld.clearForcedWraithPromotion(player.getUuid());
                }
            }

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

            // The Wraith queue of a running round. / 进行中的对局里的冤魂晋升队列。
            table.witchWorld.setForcedWraithPromotion(player.getUuid(), SparkDlcRoles.CURSER_ID);
            table.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            try {
                require(WraithPromotionAccess.forcedPromotion(player) == null,
                        "in a running self-select round the Wraith queue ignores the promotion lock");
                require(SparkDlcRoles.CURSER_ID.equals(table.witchWorld.getForcedWraithPromotion(player.getUuid())),
                        "and leaves the lock in place");
                table.game.setGameMode(WatheGameModes.MURDER);
                require(SparkDlcRoles.CURSER_ID.equals(WraithPromotionAccess.forcedPromotion(player)),
                        "in a running round of another mode the Wraith queue applies the lock");
            } finally {
                table.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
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
            openForPicks(table, opening);
            SelfSelectService.choose(first, -1);
            SelfSelectService.choose(first, 3);
            SelfSelectService.choose(civilian, 0);
            SelfSelectService.choose(outsider, 0);
            require(opening.picks.isEmpty(), "a bad index, a viewer and an outsider pick nothing: " + opening.picks);
            SelfSelectService.choose(first, 2);
            SelfSelectService.choose(first, 1);
            require(opening.picks.equals(Map.of(first.getUuid(), 1)), "the last pick counts, at once");
            hold(table, 1);
            require(seenBy(table, first).choice() == 1, "and it is what the picker is sent with the next tick");

            hold(table, SelfSelectComponent.CHOOSE_TICKS - 1);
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
            openForPicks(table, opening);
            SelfSelectService.choose(first, 0);
            SelfSelectService.choose(second, 1);
            hold(table, SelfSelectComponent.SHEET_TICKS - 1);
            require(!attempt(table), "the start is let through");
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
     * An opening Wathe no longer tries to start is dropped: the board closes, nothing is dealt, and the pending trait
     * locks are where they were, because the plan never took them.
     * Wathe 不再尝试开局的开局阶段会被丢弃：告示板关闭，不发放任何东西；待生效词条锁定原封不动，因为方案从未取走它们。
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
            require(SelfSelectService.current(table.world.getServer()) == opening && table.board.isOpen(),
                    "an opening whose start was just attempted goes on");
            opening.lastHoldTick -= 2;
            SelfSelectService.dropAbandonedOpening(table.world.getServer());
            require(SelfSelectService.current(table.world.getServer()) == null && table.board.phase() == Phase.IDLE,
                    "an opening whose start is no longer attempted is dropped");
            require(!seenBy(table, traitLocked).concerns(), "the opening screen closes");
            require(List.copyOf(TraitPlayerComponent.KEY.get(traitLocked).getPendingTraitIds())
                    .equals(List.of(TraitIds.CHILDISH)), "the pending trait lock never left its player");
            require(table.game.getRoles().keySet().stream().noneMatch(uuids(players)::contains), "nothing was dealt");
            require(SelfSelectService.takePinnedTraits(table.world) == null, "no trait plan waits for a start");
            SelfSelectService.choose(players.get(1), 0);
        }
        test.complete();
    }

    /**
     * Reviewer's case: 24 players, four killers who pick, and only the Sack Ghost, the Specter and the Bell Ringer
     * enabled, whose appearance rules switch each other off. A role only a picker was dealt is given up, so it takes
     * nothing out of the offer; a role that stays does. The lottery then keeps the rules between the winners: the
     * Sack Ghost never starts beside either of the other two.
     * 审阅者的用例：24 名玩家、四名自选的杀手，特殊杀手只启用布袋鬼、幽魂与敲钟人，它们的出现条件互相关闭。只有自选者发到的身份会被
     * 放弃，因此不会从选项中拿走任何东西；会留下的身份则会。随后抽签在赢家之间维持这些规则：布袋鬼永远不会与另外两者之一同时开局。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRoleOnlyAPickerWasDealtTakesNothingOutOfTheOffer(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(24);
            Role sackGhost = SparkDlcRoles.sackGhost();
            Role specter = SparkDlcRoles.specter();
            Role bellRinger = SparkDlcRoles.bellRinger();
            Set<Role> three = Set.of(sackGhost, specter, bellRinger);
            three.forEach(table::enable);
            table.enableOnly(List.of(), List.copyOf(three));
            require(table.pool(Seat.KILLER, players, Map.of()).equals(three),
                    "with nobody seated the three roles may all appear: " + table.pool(Seat.KILLER, players, Map.of()));
            List<ServerPlayerEntity> killers = players.subList(0, 4);

            // Whatever the pickers were dealt, the offer is the three roles and the plain Killer.
            // 无论自选者发到了什么，选项都是这三个身份加上普通杀手。
            for (List<Role> provisional : List.of(List.of(sackGhost), List.of(specter, bellRinger), List.<Role>of())) {
                SelfSelectOpening opening = table.deal(killerTable(players, provisional), Map.of(), Set.of(), 31L);
                Group group = opening.groups.get(Seat.KILLER);
                require(group != null && group.pickers().equals(List.copyOf(uuids(killers))), "the four killers pick");
                require(new HashSet<>(group.specials()).equals(three) && group.offered().size() == 4
                                && new HashSet<>(group.offered().subList(0, 3)).equals(three)
                                && group.offered().getLast() == WatheRoles.KILLER,
                        "pickers dealt " + ids(provisional) + " are offered the three roles and the blank: "
                                + ids(group.offered()));
            }

            // A role that stays in play (its holder was decided by an admin) does take the others out.
            // 会留在场上的身份（其持有者由管理员决定）则确实会排除其他身份。
            SelfSelectOpening ghostStays = table.deal(killerTable(players, List.of(sackGhost)), Map.of(),
                    Set.of(killers.get(0).getUuid()), 31L);
            require(ghostStays.groups.get(Seat.KILLER).specials().isEmpty()
                            && ghostStays.groups.get(Seat.KILLER).offered().equals(List.of(WatheRoles.KILLER)),
                    "beside a Sack Ghost that stays nothing but the blank is offered: "
                            + ids(ghostStays.groups.get(Seat.KILLER).offered()));
            SelfSelectOpening specterStays = table.deal(killerTable(players, List.of(specter)), Map.of(),
                    Set.of(killers.get(0).getUuid()), 31L);
            require(specterStays.groups.get(Seat.KILLER).specials().equals(List.of(bellRinger)),
                    "beside a Specter that stays only the Bell Ringer is left: "
                            + ids(specterStays.groups.get(Seat.KILLER).specials()));

            // The lottery: one picker for each of the three, the fourth picks nothing.
            // 抽签：三个身份各有一人选择，第四人不选。
            Map<UUID, Role> rolesBefore = new HashMap<>(table.game.getRoles());
            int ghostRuns = 0;
            int pairRuns = 0;
            Random seeds = new Random(20261214L);
            for (int run = 0; run < 60; run++) {
                SelfSelectOpening opening = table.deal(killerTable(players, List.of(sackGhost)), Map.of(), Set.of(), run);
                Group group = opening.groups.get(Seat.KILLER);
                opening.picks.put(killers.get(0).getUuid(), group.offered().indexOf(sackGhost));
                opening.picks.put(killers.get(1).getUuid(), group.offered().indexOf(specter));
                opening.picks.put(killers.get(2).getUuid(), group.offered().indexOf(bellRinger));
                SelfSelectDraw.settle(opening, table.world, table.game, new Random(seeds.nextLong()));
                List<Role> drawn = killers.stream().map(killer -> opening.drawn.get(killer.getUuid())).toList();
                if (drawn.contains(sackGhost)) {
                    ghostRuns++;
                    require(drawn.equals(List.of(sackGhost, WatheRoles.KILLER, WatheRoles.KILLER, WatheRoles.KILLER)),
                            "run " + run + ": beside the Sack Ghost everyone else is a plain Killer: " + ids(drawn));
                } else {
                    pairRuns++;
                    require(drawn.equals(List.of(WatheRoles.KILLER, specter, bellRinger, WatheRoles.KILLER)),
                            "run " + run + ": the Specter and the Bell Ringer start together, without the Sack Ghost: "
                                    + ids(drawn));
                }
                require(table.game.getRoles().equals(rolesBefore), "run " + run + ": the lottery leaves the role map alone");
            }
            require(ghostRuns > 5 && pairRuns > 5, "both outcomes are drawn: " + ghostRuns + " / " + pairRuns);
        }
        test.complete();
    }

    /** A table of four killers and civilians; the first killers hold {@code provisional}, the others the plain Killer. / 四名杀手加平民的一桌；前几名杀手持有 {@code provisional}，其余为普通杀手。 */
    private static Map<ServerPlayerEntity, Role> killerTable(List<ServerPlayerEntity> players, List<Role> provisional) {
        Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
        for (int i = 0; i < players.size(); i++) {
            dealt.put(players.get(i), i < provisional.size() ? provisional.get(i)
                    : i < 4 ? WatheRoles.KILLER : WatheRoles.CIVILIAN);
        }
        return dealt;
    }

    /**
     * A Hunter the preview dealt without an Orthopedist (the Conscience compensation can make one) would be demoted
     * to the plain Killer by the pairing pass of the real start, a role the player never read: such a player picks
     * like any killer. A Hunter with an Orthopedist keeps the role, and so does the Orthopedist.
     * 预览发出的、没有骨科大夫的猎人（善良补偿可能产生）会在真正开局的配对步骤中被降为普通杀手，而玩家从未读过这个身份：这样的玩家
     * 与任何杀手一样自选。有骨科大夫的猎人保留身份，骨科大夫也一样。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aTiedKillerWithoutItsPartnerPicks(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(12);
            ServerPlayerEntity hunter = players.get(0);
            ServerPlayerEntity killer = players.get(1);
            ServerPlayerEntity third = players.get(2);
            Map<ServerPlayerEntity, Role> paired = new LinkedHashMap<>();
            paired.put(hunter, SparkDlcRoles.hunter());
            paired.put(killer, WatheRoles.KILLER);
            paired.put(third, SparkDlcRoles.orthopedist());
            players.subList(3, players.size()).forEach(player -> paired.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening withPartner = table.deal(paired, Map.of(), Set.of(), 13L);
            require(withPartner.seats.get(hunter.getUuid()) == Seat.KILLER && !withPartner.picks(hunter.getUuid())
                            && withPartner.killerNumbers.keySet().equals(Set.of(hunter.getUuid(), killer.getUuid()))
                            && withPartner.seats.get(third.getUuid()) == Seat.VIEWER
                            && withPartner.finalRole(hunter.getUuid()) == SparkDlcRoles.hunter()
                            && withPartner.finalRole(third.getUuid()) == SparkDlcRoles.orthopedist(),
                    "a Hunter with an Orthopedist keeps the role, the Orthopedist too");
            require(withPartner.groups.get(Seat.KILLER).pickers().equals(List.of(killer.getUuid())), "one killer picks");

            Map<ServerPlayerEntity, Role> lonelyDio = new LinkedHashMap<>(paired);
            lonelyDio.put(hunter, SparkDlcRoles.dio());
            lonelyDio.put(third, WatheRoles.CIVILIAN);
            require(table.deal(lonelyDio, Map.of(), Set.of(), 13L).picks(hunter.getUuid()),
                    "a Dio without a Jotaro picks");

            Map<ServerPlayerEntity, Role> lonely = new LinkedHashMap<>(paired);
            lonely.put(third, WatheRoles.CIVILIAN);
            SelfSelectOpening opening = table.deal(lonely, Map.of(), Set.of(), 13L);
            Group group = opening.groups.get(Seat.KILLER);
            require(opening.seats.get(hunter.getUuid()) == Seat.KILLER && opening.picks(hunter.getUuid())
                            && group.pickers().equals(List.of(hunter.getUuid(), killer.getUuid())),
                    "a Hunter without an Orthopedist picks: " + opening.seats.get(hunter.getUuid()));
            require(!group.specials().contains(SparkDlcRoles.hunter()), "and the Hunter is no role to pick");

            openForPicks(table, opening);
            require(seenBy(table, hunter).picks() && seenBy(table, hunter).role() == null,
                    "that player is shown an offer, not the Hunter: " + seenBy(table, hunter));
            hold(table, SelfSelectComponent.CHOOSE_TICKS);
            Map<UUID, Role> expected = new LinkedHashMap<>();
            Map<UUID, List<Identifier>> shown = new LinkedHashMap<>();
            for (ServerPlayerEntity player : players) {
                expected.put(player.getUuid(), opening.startRole(player.getUuid()));
                shown.put(player.getUuid(), opening.traits.traitsOf(player.getUuid()));
            }
            Role read = expected.get(hunter.getUuid());
            require(read != SparkDlcRoles.hunter() && read.identifier().equals(seenBy(table, hunter).role()),
                    "the player reads the drawn role: " + id(read));
            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(!attempt(table), "the start is let through");
            record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game));
            requireStarted(table, players, expected, shown);
            require(table.game.getAllWithRole(SparkDlcRoles.hunter()).isEmpty(), "nobody starts as a Hunter");
        }
        test.complete();
    }

    /**
     * Participants who leave during the opening are forgotten: no view, no row on a roster, no part in the lottery
     * (a picker who is simply not in the world at the draw takes no part either). Nothing is dealt again: the start
     * deals the others what they read, so a killer who left is one killer fewer.
     * 在开局阶段离开的参与者会被忘掉：没有视图、不在任何名单上、不参与抽签（抽签时只是不在世界中的自选者同样不参与）。不会重新
     * 发牌：开局按其余人读到的内容发放，因此离开的杀手就是少了一名杀手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aParticipantWhoLeavesIsForgotten(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(14);
            ServerPlayerEntity leaver = players.get(0);
            ServerPlayerEntity stays = players.get(1);
            ServerPlayerEntity missing = players.get(2);
            ServerPlayerEntity grandWitch = players.get(3);
            ServerPlayerEntity bewitched = players.get(4);
            ServerPlayerEntity civilianLeaver = players.get(5);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            for (ServerPlayerEntity killer : List.of(leaver, stays, missing)) {
                dealt.put(killer, WatheRoles.KILLER);
            }
            dealt.put(grandWitch, SparkDlcRoles.grandWitch());
            dealt.put(bewitched, SparkDlcRoles.bewitched());
            players.subList(5, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(), 17L);
            Group killers = opening.groups.get(Seat.KILLER);
            require(killers != null && killers.pickers().size() == 3 && killers.offered().size() == 5,
                    "three killers are offered five roles");
            Role wanted = killers.offered().get(0);
            openForPicks(table, opening);
            // All three want the same role. / 三人都想要同一个身份。
            for (ServerPlayerEntity killer : List.of(leaver, stays, missing)) {
                SelfSelectService.choose(killer, 0);
            }
            SelfSelectService.choose(bewitched, 1);
            require(seenBy(table, grandWitch).mates().size() == 2, "the witches see each other");

            table.leave(leaver);
            table.leave(bewitched);
            table.leave(civilianLeaver);
            table.vanish(missing);
            for (ServerPlayerEntity gone : List.of(leaver, bewitched, civilianLeaver)) {
                require(!seenBy(table, gone).concerns() && !opening.seats.containsKey(gone.getUuid())
                                && opening.finalRole(gone.getUuid()) == null,
                        "a player who left is no participant any more");
            }
            require(opening.groups.get(Seat.KILLER).pickers().equals(List.of(stays.getUuid(), missing.getUuid())),
                    "the killers' group lost its leaver");
            require(seenBy(table, grandWitch).mates().stream().map(Mate::id).toList()
                    .equals(List.of(grandWitch.getUuid())), "the roster lost the witch who left");
            require(seenBy(table, stays).options().equals(killers.offeredIds()), "the offer is what it was");
            SelfSelectService.choose(leaver, 1);
            require(!opening.picks.containsKey(leaver.getUuid()), "a player who left picks nothing");

            hold(table, SelfSelectComponent.CHOOSE_TICKS);
            require(opening.drawn.get(stays.getUuid()) == wanted,
                    "the one picker still there wins the role all three wanted: " + id(opening.drawn.get(stays.getUuid())));
            require(!opening.drawn.containsKey(leaver.getUuid()) && !opening.drawn.containsKey(missing.getUuid()),
                    "neither the leaver nor a picker who is not in the world is drawn anything");
            require(opening.drawn.get(grandWitch.getUuid()) != null, "the witch who stayed is drawn a role");

            hold(table, SelfSelectComponent.READ_TICKS - 1);
            require(!attempt(table), "the start is let through");
            List<ServerPlayerEntity> roster = players.stream()
                    .filter(player -> !List.of(leaver, missing, bewitched, civilianLeaver).contains(player)).toList();
            Map<UUID, Role> expected = new LinkedHashMap<>();
            Map<UUID, List<Identifier>> shown = new LinkedHashMap<>();
            for (ServerPlayerEntity player : roster) {
                expected.put(player.getUuid(), opening.startRole(player.getUuid()));
                shown.put(player.getUuid(), opening.traits.traitsOf(player.getUuid()));
            }
            record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, roster, table.game));
            requireStarted(table, roster, expected, shown);
            require(roster.stream().filter(player -> SelfSelectDraw.factionSeat(table.game.getRole(player)) == Seat.KILLER)
                            .toList().equals(List.of(stays)),
                    "the killers who left are not replaced: one killer starts");
            for (ServerPlayerEntity gone : List.of(leaver, missing, bewitched, civilianLeaver)) {
                require(!table.game.hasAnyRole(gone), "a player who left is dealt nothing");
            }
        }
        test.complete();
    }

    /**
     * A role an admin forces onto somebody else during the opening wins: the picker who had won that role draws
     * again (a special role of the faction nobody holds, the blank role when none is left), so no special role starts
     * twice, and the traits follow the role the picker ends up with.
     * 管理员在开局阶段把某个身份强制给别人时，以管理员为准：原本赢得该身份的自选者重新抽取（本阵营无人持有的特殊身份，一个都不剩时
     * 为白板身份），因此不会有特殊身份重复开局，词条也随该自选者最终拿到的身份校验。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRoleAnAdminGaveAwayDuringTheOpeningIsDrawnAgain(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(14);
            ServerPlayerEntity first = players.get(0);
            ServerPlayerEntity second = players.get(1);
            ServerPlayerEntity witch = players.get(2);
            ServerPlayerEntity otherWitch = players.get(3);
            ServerPlayerEntity newWitch = players.get(4);
            ServerPlayerEntity newKiller = players.get(5);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(first, WatheRoles.KILLER);
            dealt.put(second, WatheRoles.KILLER);
            dealt.put(witch, SparkDlcRoles.grandWitch());
            dealt.put(otherWitch, SparkDlcRoles.bewitched());
            players.subList(4, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(), 23L);
            Group killers = opening.groups.get(Seat.KILLER);
            Group witches = opening.groups.get(Seat.WITCH);
            require(killers.offered().size() == 3 && killers.specials().size() >= 3 && witches.offered().size() == 3,
                    "two killers and two witches are offered three roles each");
            openForPicks(table, opening);
            SelfSelectService.choose(first, 0);
            SelfSelectService.choose(second, 1);
            SelfSelectService.choose(witch, 0);
            SelfSelectService.choose(otherWitch, 1);
            hold(table, SelfSelectComponent.SHEET_TICKS - 1);
            require(!attempt(table), "the start is let through");
            Role won = opening.drawn.get(first.getUuid());
            Role kept = opening.drawn.get(second.getUuid());
            Role variant = opening.drawn.get(otherWitch.getUuid());
            require(won == killers.offered().get(0) && kept == killers.offered().get(1)
                            && opening.drawn.get(witch.getUuid()) == SparkDlcRoles.grandWitch()
                            && AccompliceVariants.isVariant(variant),
                    "everyone won what they picked");

            // During the opening an admin gave two of those roles to somebody else.
            // 管理员在开局阶段把其中两个身份给了别人。
            table.selector.addForcedRole(won, newKiller.getUuid());
            table.selector.addForcedRole(SparkDlcRoles.grandWitch(), newWitch.getUuid());
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);

            require(table.game.getRole(newKiller) == won && table.game.getRole(newWitch) == SparkDlcRoles.grandWitch(),
                    "the admin's forced roles stand");
            require(table.game.getAllWithRole(won).equals(List.of(newKiller.getUuid()))
                            && table.game.getAllWithRole(SparkDlcRoles.grandWitch()).equals(List.of(newWitch.getUuid())),
                    "and neither role starts twice: " + table.game.getAllWithRole(won) + " / "
                            + table.game.getAllWithRole(SparkDlcRoles.grandWitch()));
            Role again = table.game.getRole(first);
            require(again != won && again != kept && killers.specials().contains(again),
                    "the killer who had won the role draws another special role nobody holds: " + id(again));
            require(table.game.getRole(second) == kept, "the other killer starts as picked");
            require(!SparkTraitsApi.hasRoleRequiredTrait(again)
                            || !TraitPlayerComponent.KEY.get(first).getActiveTraitIds().isEmpty(),
                    "the traits are fitted to the role drawn again: "
                            + TraitPlayerComponent.KEY.get(first).getActiveTraitIds());
            Identifier lock = table.witchWorld.getPendingForcedAccompliceRoles().get(witch.getUuid());
            require(table.game.getRole(witch) == SparkDlcRoles.bewitched() && lock != null
                            && !lock.equals(SparkDlcRoles.grandWitch().identifier()) && !lock.equals(variant.identifier())
                            && (lock.equals(SparkDlcRoles.accomplice().identifier()) || witches.specials().stream()
                            .anyMatch(special -> special.identifier().equals(lock))),
                    "the witch who had won the Grand Witch starts as the Bewitched of a role nobody holds: " + lock);
            require(variant.identifier().equals(table.witchWorld.getPendingForcedAccompliceRoles()
                    .get(otherWitch.getUuid())), "the other witch keeps her pick");
            require(table.board.phase() == Phase.IDLE, "the real start ends the opening");
        }
        test.complete();
    }

    /**
     * Reviewer's case (round 2): an admin forced a killer role before the opening and the plan gave that killer
     * Conscience, so the role stayed in the offer and a real killer won it. At the real start Wathe deals the forced
     * role first; it is the very role the opening had for that player, so it reserves nothing and the winner keeps
     * the role, with no admin edit during the opening at all.
     * 审阅者的用例（第二轮）：管理员在开局阶段之前强制了一个杀手身份，而方案给了这名杀手【善良】，因此该身份留在选项中并被一名
     * 真正的杀手赢得。真正开局时 Wathe 先发放强制身份；它正是开局阶段为该玩家确定的身份，因此不占用任何东西，赢家保留这个身份
     * （开局阶段期间管理员没有做任何改动）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConscienceKillersForcedRoleReservesNothingAtTheRelease(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(12);
            List<Role> pool = table.specialKillers(players, List.of(WatheRoles.CIVILIAN));
            Role shared = pool.stream().filter(role -> !SparkTraitsApi.hasRoleRequiredTrait(role)).findFirst()
                    .orElseThrow(() -> new GameTestException("the test needs a special killer"));
            table.enableOnly(pool, List.of(shared));
            ServerPlayerEntity conscience = players.get(0);
            ServerPlayerEntity picker = players.get(1);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(conscience, shared);
            dealt.put(picker, WatheRoles.KILLER);
            players.subList(2, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(conscience.getUuid(), List.of(TraitIds.CONSCIENCE)),
                    Set.of(conscience.getUuid()), 41L);
            Group group = opening.groups.get(Seat.KILLER);
            require(group != null && group.pickers().equals(List.of(picker.getUuid()))
                            && group.offered().equals(List.of(shared, WatheRoles.KILLER)),
                    "the role a Conscience killer was forced into is offered to the one killer who picks");

            openForPicks(table, opening);
            SelfSelectService.choose(picker, 0);
            hold(table, SelfSelectComponent.SHEET_TICKS - 1);
            require(!attempt(table), "the start is let through");
            require(opening.drawn.get(picker.getUuid()) == shared, "the picker won the role");
            Map<UUID, Role> expected = new LinkedHashMap<>();
            Map<UUID, List<Identifier>> shown = new LinkedHashMap<>();
            for (ServerPlayerEntity player : players) {
                expected.put(player.getUuid(), opening.startRole(player.getUuid()));
                shown.put(player.getUuid(), opening.traits.traitsOf(player.getUuid()));
            }

            // The force the admin set before the opening is what Wathe's forced-role pass deals at the real start.
            // 管理员在开局阶段之前设置的强制身份，由 Wathe 的强制身份步骤在真正开局时发放。
            table.selector.addForcedRole(shared, conscience.getUuid());
            record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game));

            requireStarted(table, players, expected, shown);
            require(table.game.getRole(conscience) == shared && table.game.getRole(picker) == shared,
                    "the Conscience killer and the winner both start as the role: " + id(table.game.getRole(picker)));
        }
        test.complete();
    }

    /**
     * A role an admin forces onto somebody during the opening also unseats a faction member who only kept that role
     * (nothing was drawn for them): a killer who reads, and a locked Grand Witch whose faction has no picker. Both
     * draw again, special roles first, so neither role starts twice. Outside the three factions nothing is dealt
     * again: a civilian keeps the role they read beside the admin's copy of it (accepted as is).
     * 管理员在开局阶段强制给某人的身份，同样会让只是保留该身份的阵营成员（没有为其抽取过任何东西）让位：只阅读的杀手，以及阵营中
     * 无人自选的被锁定大魔女。两人重新抽取，优先特殊身份，因此这两个身份都不会重复开局。三个阵营之外不会重新发牌：平民保留自己
     * 读过的身份，即使管理员又强制了一个相同的身份（按现状接受）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKeptRoleAnAdminGaveAwayIsDrawnAgain(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(14);
            List<Role> pool = table.specialKillers(players, List.of(WatheRoles.CIVILIAN));
            require(pool.size() >= 3, "the test needs three special killers");
            Role kept = pool.get(0);
            List<Role> spare = pool.subList(1, 3);
            table.enableOnly(pool, pool.subList(0, 3));
            Role orthopedist = SparkDlcRoles.orthopedist();
            table.enable(orthopedist);
            ServerPlayerEntity keeper = players.get(0);
            ServerPlayerEntity picker = players.get(1);
            ServerPlayerEntity lockedWitch = players.get(2);
            ServerPlayerEntity doctor = players.get(3);
            ServerPlayerEntity newKiller = players.get(4);
            ServerPlayerEntity newWitch = players.get(5);
            ServerPlayerEntity newDoctor = players.get(6);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(keeper, kept);
            dealt.put(picker, WatheRoles.KILLER);
            dealt.put(lockedWitch, SparkDlcRoles.grandWitch());
            dealt.put(doctor, orthopedist);
            players.subList(4, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            // The killer and the witch keep their deal: an admin forced a skill on them (they are no forced roles).
            // 这名杀手与这名魔女保留发到的身份：管理员为他们强制了技能（并非强制身份）。
            SelfSelectOpening opening = table.deal(dealt, Map.of(),
                    Set.of(keeper.getUuid(), lockedWitch.getUuid()), 43L);
            Group killers = opening.groups.get(Seat.KILLER);
            require(!opening.picks(keeper.getUuid()) && killers.pickers().equals(List.of(picker.getUuid()))
                            && new HashSet<>(killers.specials()).equals(new HashSet<>(spare))
                            && killers.offered().size() == 2,
                    "one killer picks beside the kept role, from the two other roles: " + ids(killers.offered()));
            require(opening.groups.get(Seat.WITCH) == null && !opening.picks(lockedWitch.getUuid())
                            && !opening.specials.get(Seat.WITCH).isEmpty()
                            && !opening.specials.get(Seat.WITCH).contains(SparkDlcRoles.grandWitch()),
                    "nobody of the Witch faction picks, and its pool is known all the same");

            openForPicks(table, opening);
            SelfSelectService.choose(picker, 0);
            hold(table, SelfSelectComponent.SHEET_TICKS - 1);
            require(!attempt(table), "the start is let through");
            Role won = opening.drawn.get(picker.getUuid());
            require(spare.contains(won), "the picker won the offered special role: " + id(won));

            table.selector.addForcedRole(kept, newKiller.getUuid());
            table.selector.addForcedRole(SparkDlcRoles.grandWitch(), newWitch.getUuid());
            table.selector.addForcedRole(orthopedist, newDoctor.getUuid());
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);

            require(table.game.getAllWithRole(kept).equals(List.of(newKiller.getUuid()))
                            && table.game.getAllWithRole(SparkDlcRoles.grandWitch()).equals(List.of(newWitch.getUuid())),
                    "the admin's faction roles stand and neither starts twice: " + table.game.getAllWithRole(kept)
                            + " / " + table.game.getAllWithRole(SparkDlcRoles.grandWitch()));
            Role again = table.game.getRole(keeper);
            require(spare.contains(again) && again != won,
                    "the killer who had kept the role draws the special role nobody holds: " + id(again));
            require(table.game.getRole(picker) == won, "the picker starts as picked");
            Identifier lock = table.witchWorld.getPendingForcedAccompliceRoles().get(lockedWitch.getUuid());
            require(table.game.getRole(lockedWitch) == SparkDlcRoles.bewitched() && lock != null
                            && opening.specials.get(Seat.WITCH).stream()
                            .anyMatch(special -> special.identifier().equals(lock)),
                    "the witch who had kept the Grand Witch starts as the Bewitched of a special role: " + lock);
            require(table.game.getRole(doctor) == orthopedist && table.game.getRole(newDoctor) == orthopedist,
                    "a civilian keeps the role they read beside the admin's copy: " + id(table.game.getRole(doctor)));
            require(table.board.phase() == Phase.IDLE, "the real start ends the opening");
        }
        test.complete();
    }

    /**
     * When an admin's forced role overrides a winner, the role that winner had won is nobody's any more: the picker
     * the forced role unseats takes it instead of the blank role.
     * 管理员的强制身份覆盖了某位赢家时，该赢家原本赢得的身份不再属于任何人：被强制身份挤掉的自选者拿到它，而不是白板身份。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOverriddenWinIsFreeAgain(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(12);
            List<Role> pool = table.specialKillers(players, List.of(WatheRoles.CIVILIAN));
            require(pool.size() >= 2, "the test needs two special killers");
            Role first = pool.get(0);
            Role second = pool.get(1);
            table.enableOnly(pool, List.of(first, second));
            ServerPlayerEntity unseated = players.get(0);
            ServerPlayerEntity overridden = players.get(1);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(unseated, WatheRoles.KILLER);
            dealt.put(overridden, WatheRoles.KILLER);
            players.subList(2, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectOpening opening = table.deal(dealt, Map.of(), Set.of(), 47L);
            Group group = opening.groups.get(Seat.KILLER);
            require(group.offered().size() == 3 && group.offered().containsAll(List.of(first, second)),
                    "the two killers are offered the two special roles and the blank: " + ids(group.offered()));
            openForPicks(table, opening);
            SelfSelectService.choose(unseated, group.offered().indexOf(first));
            SelfSelectService.choose(overridden, group.offered().indexOf(second));
            hold(table, SelfSelectComponent.SHEET_TICKS - 1);
            require(!attempt(table), "the start is let through");
            require(opening.drawn.get(unseated.getUuid()) == first && opening.drawn.get(overridden.getUuid()) == second,
                    "both won what they picked");

            table.selector.addForcedRole(first, overridden.getUuid());
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);

            require(table.game.getRole(overridden) == first, "the admin's forced role stands");
            require(table.game.getRole(unseated) == second,
                    "the killer it unseats takes the role the other one no longer holds: "
                            + id(table.game.getRole(unseated)));
        }
        test.complete();
    }

    /**
     * A role an admin forces during the opening also unseats a winner whose role may not start beside it (the Sack
     * Ghost beside a Specter, at 24 players): that winner draws again and gets the one role that stands beside the
     * forced one.
     * 管理员在开局阶段强制的身份，同样会让不能与之同局的赢家让位（24 人时布袋鬼与幽魂）：这名赢家重新抽取，拿到唯一能与强制身份
     * 同局的身份。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aForcedRoleUnseatsARoleItExcludes(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(24);
            Role sackGhost = SparkDlcRoles.sackGhost();
            Role specter = SparkDlcRoles.specter();
            Role bellRinger = SparkDlcRoles.bellRinger();
            List<Role> three = List.of(sackGhost, specter, bellRinger);
            three.forEach(table::enable);
            table.enableOnly(List.of(), three);
            List<ServerPlayerEntity> killers = players.subList(0, 4);
            ServerPlayerEntity newSpecter = players.get(10);
            SelfSelectOpening opening = table.deal(killerTable(players, List.of()), Map.of(), Set.of(), 53L);
            Group group = opening.groups.get(Seat.KILLER);
            require(group != null && new HashSet<>(group.specials()).equals(new HashSet<>(three)),
                    "the four killers are offered the three roles: " + ids(group.offered()));
            openForPicks(table, opening);
            SelfSelectService.choose(killers.get(0), group.offered().indexOf(sackGhost));
            hold(table, SelfSelectComponent.SHEET_TICKS - 1);
            require(!attempt(table), "the start is let through");
            require(killers.stream().map(killer -> opening.drawn.get(killer.getUuid())).toList()
                            .equals(List.of(sackGhost, WatheRoles.KILLER, WatheRoles.KILLER, WatheRoles.KILLER)),
                    "the Sack Ghost was won, and beside it everyone else is a plain Killer");

            table.selector.addForcedRole(specter, newSpecter.getUuid());
            MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);

            require(table.game.getAllWithRole(specter).equals(List.of(newSpecter.getUuid())),
                    "the admin's Specter stands");
            require(table.game.getAllWithRole(sackGhost).isEmpty(),
                    "no Sack Ghost starts beside the Specter: " + table.game.getAllWithRole(sackGhost));
            require(table.game.getRole(killers.get(0)) == bellRinger,
                    "the killer who had won the Sack Ghost draws the role that stands beside the Specter: "
                            + id(table.game.getRole(killers.get(0))));
            for (ServerPlayerEntity other : killers.subList(1, 4)) {
                require(table.game.getRole(other) == WatheRoles.KILLER, "the other killers start as they read");
            }
        }
        test.complete();
    }

    /**
     * The real start takes exactly the pending trait locks its plan read. A lock an admin adds beside one of them
     * during the opening waits for the next round while the one the plan read is taken; a lock the admin removed and
     * set again during the opening is a new lock and waits too, although it names the same trait.
     * 真正开局只取走其方案读取过的那些待生效词条锁定。管理员在开局阶段期间在其旁边新增的锁定留给下一局，而方案读取过的那一个被
     * 取走；管理员在开局阶段期间移除后重新设置的锁定是一个新的锁定，尽管词条相同，同样留给下一局。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRealStartTakesExactlyTheTraitLocksItsPlanRead(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            List<ServerPlayerEntity> players = table.add(12);
            TraitPlayerComponent untouched = TraitPlayerComponent.KEY.get(players.get(0));
            TraitPlayerComponent added = TraitPlayerComponent.KEY.get(players.get(1));
            TraitPlayerComponent setAgain = TraitPlayerComponent.KEY.get(players.get(2));
            TraitPlayerComponent removed = TraitPlayerComponent.KEY.get(players.get(3));
            List<TraitPlayerComponent> locked = List.of(untouched, added, setAgain, removed);
            try {
                locked.forEach(traits -> traits.addPendingTrait(TraitIds.CHILDISH));
                removed.addPendingTrait(TraitIds.STANDS_FIRM);
                SelfSelectOpening opening = SelfSelectDraw.preview(table.world, table.game, players);
                require(opening.traits.entry(players.get(3).getUuid()).pendingLocks()
                        .equals(List.of(TraitIds.CHILDISH, TraitIds.STANDS_FIRM)), "the plan read both locks");
                SelfSelectService.open(table.world, opening);

                // The admin's edits while the opening runs. / 开局阶段进行期间管理员的改动。
                added.addPendingTrait(TraitIds.STANDS_FIRM);
                setAgain.removePendingTrait(TraitIds.CHILDISH);
                setAgain.addPendingTrait(TraitIds.CHILDISH);
                removed.removePendingTrait(TraitIds.STANDS_FIRM);

                hold(table, SelfSelectComponent.TOTAL_TICKS - 1);
                require(!attempt(table), "the start is let through");
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(table.world, players, table.game);

                require(untouched.getPendingTraitIds().isEmpty(),
                        "a lock nobody touched is taken: " + untouched.getPendingTraitIds());
                require(List.copyOf(added.getPendingTraitIds()).equals(List.of(TraitIds.STANDS_FIRM)),
                        "the lock the plan read is taken, the one added beside it waits: "
                                + added.getPendingTraitIds());
                require(List.copyOf(setAgain.getPendingTraitIds()).equals(List.of(TraitIds.CHILDISH)),
                        "a lock removed and set again is a new lock and waits: " + setAgain.getPendingTraitIds());
                require(removed.getPendingTraitIds().isEmpty(),
                        "beside a lock the admin removed, the other one the plan read is still taken: "
                                + removed.getPendingTraitIds());
            } finally {
                locked.forEach(TraitPlayerComponent::clearPendingTraits);
            }
        }
        test.complete();
    }

    /**
     * Reviewer's case (round 2): a Hunter who carries Conscience only reads, and the one player who could make up for
     * the Conscience killer is the Hunter's Orthopedist. The compensation leaves that player alone, so the real
     * start's pairing pass finds the Orthopedist and the Hunter starts as the Hunter it read for 30 s.
     * 审阅者的用例（第二轮）：带【善良】的猎人只阅读，而唯一能补上这名善良杀手的玩家正是猎人的骨科大夫。善良补偿不会动这名玩家，
     * 因此真正开局的配对步骤能找到骨科大夫，猎人以它读了 30 秒的猎人身份开局。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConscienceHunterStartsAsTheHunterItRead(TestContext test) {
        try (Table table = new Table(test)) {
            table.traits.setTraitSlotRollChance(0.0f);
            boolean conscienceEnabled = table.traits.isTraitEnabled(TraitIds.CONSCIENCE);
            List<ServerPlayerEntity> players = table.add(3);
            ServerPlayerEntity hunter = players.get(0);
            ServerPlayerEntity killer = players.get(1);
            ServerPlayerEntity partner = players.get(2);
            TraitPlayerComponent hunterTraits = TraitPlayerComponent.KEY.get(hunter);
            try {
                table.traits.setTraitEnabled(TraitIds.CONSCIENCE, true);
                table.enable(SparkDlcRoles.hunter());
                table.enable(SparkDlcRoles.orthopedist());
                table.selector.addForcedRole(SparkDlcRoles.hunter(), hunter.getUuid());
                table.selector.addForcedRole(WatheRoles.KILLER, killer.getUuid());
                hunterTraits.addPendingTrait(TraitIds.CONSCIENCE);
                Map<Role, List<UUID>> forced = copy(table.selector.forcedRoles);

                SelfSelectOpening opening = SelfSelectDraw.preview(table.world, table.game, players);
                require(opening.dealt.get(hunter.getUuid()) == SparkDlcRoles.hunter()
                                && opening.traits.carriesConscience(hunter.getUuid())
                                && opening.seats.get(hunter.getUuid()) == Seat.VIEWER,
                        "the Hunter carries Conscience and only reads: " + id(opening.dealt.get(hunter.getUuid()))
                                + " " + opening.traits.traitsOf(hunter.getUuid()));
                require(opening.dealt.get(partner.getUuid()) == SparkDlcRoles.orthopedist(),
                        "the compensation leaves the Hunter's only Orthopedist alone: "
                                + id(opening.dealt.get(partner.getUuid())));

                SelfSelectService.open(table.world, opening);
                require(SparkDlcRoles.hunter().identifier().equals(seenBy(table, hunter).role()),
                        "the player reads the Hunter");
                hold(table, SelfSelectComponent.TOTAL_TICKS - 1);
                require(!attempt(table), "the start is let through");
                Map<UUID, Role> expected = new LinkedHashMap<>();
                Map<UUID, List<Identifier>> shown = new LinkedHashMap<>();
                for (ServerPlayerEntity player : players) {
                    expected.put(player.getUuid(), opening.startRole(player.getUuid()));
                    shown.put(player.getUuid(), opening.traits.traitsOf(player.getUuid()));
                }
                require(copy(table.selector.forcedRoles).equals(forced), "the admin's forced roles are still set");
                record(() -> MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(
                        table.world, players, table.game));
                requireStarted(table, players, expected, shown);
                require(table.game.getRole(hunter) == SparkDlcRoles.hunter()
                                && table.game.getRole(partner) == SparkDlcRoles.orthopedist(),
                        "the Hunter starts as the Hunter, beside its Orthopedist");
            } finally {
                hunterTraits.clearPendingTraits();
                table.traits.setTraitEnabled(TraitIds.CONSCIENCE, conscienceEnabled);
            }
        }
        test.complete();
    }

    /**
     * The opening's clock counts server ticks, not start attempts: the map workflow attempts the start twice in the
     * tick the opening begins (the dispatch from the lobby, then the match copy's own tick). Real ticks, in a batch
     * of its own because the table stays open across them.
     * 开局阶段的计时按服务器刻计数，而不是按开局尝试计数：地图流程会在开局阶段开始的那一刻尝试开局两次（大厅的分发，以及比赛副本
     * 自己的 tick）。使用真实的刻；由于牌桌要跨刻保持打开，本测试单独占一个批次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "self_select_clock", tickLimit = 60)
    public void theClockMovesOncePerServerTick(TestContext test) {
        Table table = new Table(test);
        try {
            MinecraftServer server = table.world.getServer();
            List<ServerPlayerEntity> players = table.add(8);
            Map<ServerPlayerEntity, Role> dealt = new LinkedHashMap<>();
            dealt.put(players.get(0), WatheRoles.KILLER);
            players.subList(1, players.size()).forEach(player -> dealt.put(player, WatheRoles.CIVILIAN));
            SelfSelectService.open(table.world, table.deal(dealt, Map.of(), Set.of(), 3L));
            int opened = server.getTicks();
            for (int attempt = 0; attempt < 3; attempt++) {
                require(SelfSelectService.holdStart(table.world), "an attempt in the tick the opening began is held");
            }
            require(table.board.ticksLeft() == SelfSelectComponent.TOTAL_TICKS,
                    "attempts in the tick the opening began leave the whole time: " + table.board.ticksLeft());
            tickTheClock(test, table, opened, 1);
        } catch (Throwable failure) {
            table.close();
            throw failure;
        }
    }

    private static void tickTheClock(TestContext test, Table table, int opened, int step) {
        test.waitAndRun(1, () -> {
            try {
                int elapsed = table.world.getServer().getTicks() - opened;
                require(elapsed == step, "step " + step + " runs " + elapsed + " server ticks after the opening began");
                require(SelfSelectService.current(table.world.getServer()) != null && table.board.isOpen(),
                        "an opening attempted every tick goes on");
                // One, two or three attempts in this tick. / 这一刻内尝试一次、两次或三次。
                for (int attempt = 0; attempt <= step % 3; attempt++) {
                    require(SelfSelectService.holdStart(table.world), "the start is held");
                }
                require(table.board.ticksLeft() == SelfSelectComponent.TOTAL_TICKS - elapsed,
                        elapsed + " server ticks after the opening began " + table.board.ticksLeft() + " ticks are left");
            } catch (Throwable failure) {
                table.close();
                throw failure;
            }
            if (step < 12) {
                tickTheClock(test, table, opened, step + 1);
            } else {
                table.close();
                test.complete();
            }
        });
    }

    /** Open the board and drive the held start through the reveal. / 打开告示板，以开局尝试走完阵营展示。 */
    static void openForPicks(Table table, SelfSelectOpening opening) {
        SelfSelectService.open(table.world, opening);
        hold(table, DrawPreview.FACTION_TICKS);
    }

    /**
     * A start attempt in a server tick of its own. The opening's clock moves once per server tick and these tests run
     * inside one, so the opening is told its last attempt was a tick ago; a second attempt in the same tick is made by
     * calling {@link SelfSelectService#holdStart} directly.
     * 发生在独立一刻内的一次开局尝试。开局阶段的计时每个服务器刻只走一次，而这些测试都在同一刻内运行，因此先让开局阶段认为上一次
     * 尝试是一刻之前；同一刻内的第二次尝试则直接调用 {@link SelfSelectService#holdStart}。
     */
    static boolean attempt(Table table) {
        SelfSelectOpening opening = SelfSelectService.current(table.world.getServer());
        if (opening != null) {
            opening.lastHoldTick = table.world.getServer().getTicks() - 1;
        }
        return SelfSelectService.holdStart(table.world);
    }

    /** {@code ticks} server ticks with a start attempt, each of which must be held. / {@code ticks} 个带有开局尝试的服务器刻，每一次尝试都必须被按住。 */
    static void hold(Table table, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            require(attempt(table), "the start is held while the opening runs ("
                    + table.board.phase() + ", " + table.board.ticksLeft() + " ticks left)");
        }
    }

    /** What a command returns; a refusal fails the test. / 命令的返回值；被拒绝则测试失败。 */
    private static int run(Table table, ServerCommandSource source, String command) {
        try {
            return table.world.getServer().getCommandManager().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException exception) {
            throw new GameTestException(command + " is refused: " + exception.getMessage());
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
    static View seenBy(Table table, ServerPlayerEntity player) {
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

    /** A Hunter without an Orthopedist, a Dio without a Jotaro. / 没有骨科大夫的猎人、没有承太郎的迪奥。 */
    private static boolean lacksPartner(Role role, Collection<Role> dealt) {
        return role == SparkDlcRoles.hunter() && !dealt.contains(SparkDlcRoles.orthopedist())
                || role == SparkDlcRoles.dio() && !dealt.contains(SparkDlcRoles.jotaro());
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

    static <T> T record(Supplier<T> action) {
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

    static Set<UUID> uuids(List<ServerPlayerEntity> players) {
        Set<UUID> uuids = new LinkedHashSet<>();
        players.forEach(player -> uuids.add(player.getUuid()));
        return uuids;
    }

    static String id(@Nullable Role role) {
        return role == null ? "nothing" : role.identifier().toString();
    }

    private static List<String> ids(List<Role> roles) {
        return roles.stream().map(SelfSelectGameTest::id).toList();
    }

    static void require(boolean value, String description) {
        if (!value) {
            throw new GameTestException(description);
        }
    }

    /**
     * A self-select table: the mode switched on, fake players in the world, and every global the opening, the draw and
     * the tests touch remembered so that {@link #close} puts it back.
     * 一张自选牌桌：开启自选模式、世界中的假玩家，并记住开局阶段、抽取与测试会触及的每个全局状态，由 {@link #close} 恢复。
     */
    static final class Table implements AutoCloseable {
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
            require(board.phase() == Phase.IDLE && SelfSelectService.current(world.getServer()) == null,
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

        /** The player leaves the server while the table is open. / 该玩家在牌桌开着时离开服务器。 */
        void leave(ServerPlayerEntity player) {
            vanish(player);
            SelfSelectService.left(world.getServer(), player.getUuid());
        }

        /** The player is gone from the world without the server saying so. / 该玩家从世界中消失，而服务器没有发出离开的通知。 */
        void vanish(ServerPlayerEntity player) {
            require(connected.remove(player), "the player stands at the table");
            world.removePlayer(player, Entity.RemovalReason.DISCARDED);
        }

        /** Enables a role until the table closes. / 在牌桌关闭之前启用某个身份。 */
        void enable(Role role) {
            if (!game.isRoleEnabled(role)) {
                previousEnabled.putIfAbsent(role, false);
                game.setRoleEnabled(role, true);
            }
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

        /**
         * The special roles a group of this table may be offered when only {@code staying} is in play: the role map
         * holds exactly those roles while the appearance rules are asked.
         * 当在场的只有 {@code staying} 时，这张牌桌的某个分组可以被提供的特殊身份：询问出现条件期间，身份表中恰好只有这些身份。
         */
        Set<Role> pool(Seat seat, List<ServerPlayerEntity> table, Map<UUID, Role> staying) {
            List<Role> candidates = new ArrayList<>();
            Map<UUID, Role> before = new HashMap<>(game.getRoles());
            try {
                game.getRoles().clear();
                game.getRoles().putAll(staying);
                RoleSelectionContext context = selector.createSelectionContext(world, game, table);
                switch (seat) {
                    case KILLER -> {
                        for (Role role : WatheRoles.ROLES) {
                            if (SelfSelectDraw.factionSeat(role) == Seat.KILLER && role.canUseKiller()
                                    && !WatheRoles.VANILLA_ROLES.contains(role)
                                    && !WatheRoles.SPECIAL_ROLES.contains(role) && !isTied(role)
                                    && role.shouldAppear(context)) {
                                candidates.add(role);
                            }
                        }
                    }
                    case WITCH -> {
                        candidates.add(SparkDlcRoles.grandWitch());
                        candidates.addAll(AccompliceVariants.variants());
                    }
                    case JIAHAO -> candidates.addAll(List.of(Noellesroles.CORRUPT_COP, SparkDlcRoles.sphinxHao(),
                            SparkDlcRoles.sniper()));
                    case VIEWER -> {
                    }
                }
            } finally {
                game.getRoles().clear();
                game.getRoles().putAll(before);
            }
            Set<Role> pool = new LinkedHashSet<>();
            for (Role role : candidates) {
                if (game.isRoleEnabled(role) && !staying.containsValue(role) && staying.values().stream()
                        .noneMatch(other -> other != role && (role.excludes(other) || other.excludes(role)))) {
                    pool.add(role);
                }
            }
            return pool;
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
            SelfSelectOpening running = SelfSelectService.current(world.getServer());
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
