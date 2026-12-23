package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.faction.api.FactionCategory;
import dev.caecorthus.sparkdlc.faction.api.PoliceRoles;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Who is offered a pick and which role they may switch to. A role takes part, on either side of a switch, only if it
 * is an ordinary seat of Wathe's draw: a civilian, killer or neutral role of its own (not a base role, not police, not
 * a third-faction role), dealt alone and costing one slot, and not tied to another player's role. An alternative must
 * also be one the draw itself could deal this round (enabled, its appearance rule met, not already dealt, not
 * mutually exclusive with a role in play), and comes from the same group, so the faction sizes, the killer team and
 * the innocent count stay what Wathe dealt.
 * 谁能收到选择，以及能换成哪个身份。一个身份只有是 Wathe 抽取中的普通座位，才能出现在换选的任何一侧：自成一格的平民、杀手或中立
 * 身份（不是基础身份、不是警职、不是第三方阵营身份），单人发放、只占一个名额，且不与其他玩家的身份绑定。备选身份还必须是本局抽取
 * 本身能发出的（已启用、满足出现条件、尚未发出、与在场身份不互斥），并来自同一组，因此各阵营人数、杀手队伍与好人人数都保持 Wathe
 * 发出时的样子。
 */
final class DualSelectOffers {
    private DualSelectOffers() {
    }

    /** The group a switch stays inside. / 换选不会越出的分组。 */
    private record Group(FactionCategory category, boolean killerTeam, boolean innocent) {
    }

    static Map<UUID, DualRoleSelectionComponent.Offer> offers(
            ServerWorld world,
            GameWorldComponent game,
            List<ServerPlayerEntity> players,
            Map<UUID, Role> dealt,
            Set<UUID> locked,
            PlannedRoundTraits traits,
            Random random
    ) {
        RoleSelectionContext context = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard())
                .createSelectionContext(world, game, players);
        Set<Role> tied = tiedRoles();
        Map<Group, List<ServerPlayerEntity>> pickers = new LinkedHashMap<>();
        for (ServerPlayerEntity player : players) {
            Role role = dealt.get(player.getUuid());
            if (!locked.contains(player.getUuid()) && isOrdinarySeat(role, tied)) {
                pickers.computeIfAbsent(groupOf(role), ignored -> new ArrayList<>()).add(player);
            }
        }

        Collection<Role> inPlay = dealt.values();
        Set<Role> taken = new HashSet<>(inPlay);
        Map<UUID, Role> alternatives = new LinkedHashMap<>();
        for (Map.Entry<Group, List<ServerPlayerEntity>> entry : pickers.entrySet()) {
            List<Role> pool = new ArrayList<>();
            for (Role candidate : WatheRoles.ROLES) {
                if (isOrdinarySeat(candidate, tied)
                        && groupOf(candidate).equals(entry.getKey())
                        && game.isRoleEnabled(candidate)
                        && candidate.shouldAppear(context)) {
                    pool.add(candidate);
                }
            }
            List<ServerPlayerEntity> groupPlayers = entry.getValue();
            Collections.shuffle(pool, random);
            Collections.shuffle(groupPlayers, random);
            for (ServerPlayerEntity player : groupPlayers) {
                Role own = dealt.get(player.getUuid());
                Role alternative = firstFree(pool, taken, own, inPlay, alternatives.values(), candidate ->
                        SparkFactionApi.resolveBaseFaction(own).equals(SparkFactionApi.resolveBaseFaction(candidate))
                                && traits.canChoose(world, game, player, candidate));
                if (alternative != null) {
                    taken.add(alternative);
                    alternatives.put(player.getUuid(), alternative);
                }
            }
        }

        Map<UUID, DualRoleSelectionComponent.Offer> offers = new LinkedHashMap<>();
        dealt.forEach((player, role) -> offers.put(player,
                new DualRoleSelectionComponent.Offer(role, alternatives.get(player))));
        return offers;
    }

    private static @Nullable Role firstFree(List<Role> pool, Set<Role> taken, Role own, Collection<Role> inPlay,
                                            Collection<Role> otherAlternatives, Predicate<Role> fits) {
        for (Role candidate : pool) {
            if (!taken.contains(candidate)
                    && compatible(candidate, own, inPlay)
                    && compatible(candidate, own, otherAlternatives)
                    && fits.test(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /** No mutual exclusion with a role that can be in play next to it. / 与可能同场的身份不互斥。 */
    private static boolean compatible(Role candidate, Role own, Collection<Role> others) {
        for (Role other : others) {
            if (other != own && (candidate.excludes(other) || other.excludes(candidate))) {
                return false;
            }
        }
        return true;
    }

    static boolean isOrdinarySeat(@Nullable Role role, Set<Role> tied) {
        if (role == null || WatheRoles.VANILLA_ROLES.contains(role) || WatheRoles.SPECIAL_ROLES.contains(role)) {
            return false;
        }
        FactionCategory category = SparkFactionApi.factionCategory(role);
        return (category == FactionCategory.CIVILIAN
                || category == FactionCategory.KILLER
                || category == FactionCategory.NEUTRAL)
                && !PoliceRoles.contains(role) && isSingleSeat(role, tied);
    }

    private static boolean isSingleSeat(Role role, Set<Role> tied) {
        return role.getSpawnGroupSize() <= 1 && role.getSlotCost() <= 1 && !tied.contains(role);
    }

    private static Group groupOf(Role role) {
        return new Group(SparkFactionApi.factionCategory(role), role.canUseKiller(), role.isInnocent());
    }

    /**
     * Roles dealt or played together with another player's role, so neither side of a switch: the Hunter always
     * brings an Orthopedist ({@code HunterOrthopedistPairingService}); the Bodyguard is dealt only with a Serial Killer
     * and guards its target; the Murderous Witch belongs to the Witch factions, which keep their dealt roles, although
     * its Wathe faction is the neutral one; Dio always brings a Jotaro and Jotaro exists only as Dio's partner
     * ({@code DioJotaroPairingService}), so a switch into or out of either would leave half a pair.
     * 与其他玩家的身份一起发放或一起运作的身份，因此不出现在换选的任何一侧：猎人总会带来一名骨科大夫
     * （{@code HunterOrthopedistPairingService}）；保镖只随连环杀手发放并守护其目标；杀意魔女属于魔女阵营（魔女阵营保留发到的
     * 身份），尽管它的 Wathe 阵营是中立；迪奥总会带来一名承太郎，承太郎只作为迪奥的搭档存在
     * （{@code DioJotaroPairingService}），换入或换出其中任何一个都会留下半对搭档。
     */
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
}
