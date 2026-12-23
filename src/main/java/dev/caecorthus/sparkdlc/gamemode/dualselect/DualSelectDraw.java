package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.mixin.wathe.MurderGameModeAccessor;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.RoleHistoryComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Wathe's own draw for ordinary and dual-select boarding. RoleAssigned, history and trait commitment are skipped;
 * roles, profiles and forced roles are restored in the same tick. Only a deal without a pick can plan traits here.
 * 普通局和双选局登车前运行 Wathe 原抽取。跳过 RoleAssigned、历史记录与词条提交，同刻还原身份、档案与强制名单。
 * 只有无人可选时才能在此规划词条。
 */
public final class DualSelectDraw {
    // Only inside the synchronous DrawPreview.run call, never during self select. / 仅在同步预抽调用内持有，自选不使用。
    private static @Nullable DualSelectDraw current;
    private final Set<UUID> locked;
    private final Map<UUID, Role> seats = new LinkedHashMap<>();
    private Map<UUID, DualRoleSelectionComponent.Offer> offers = Map.of();

    private DualSelectDraw(Set<UUID> locked) {
        this.locked = locked;
    }

    /**
     * Whether the role draw now running is a preview, whose hand-out steps must not run: the one flag of
     * {@link DrawPreview}, which the self-select preview raises too.
     * 当前运行的身份抽取是否为预览（其发放步骤不得运行）：即 {@link DrawPreview} 的唯一标记，自选预览同样会开启它。
     */
    public static boolean isPreviewing() {
        return DrawPreview.isPreviewing();
    }

    /** The seats before Conscience compensation, and either a pick or a fixed boarding plan.
     * 善良补偿前的座位，以及双选选项或已确定的登车方案。 */
    record Deal(Map<UUID, Role> dealt, Map<UUID, DualRoleSelectionComponent.Offer> offers, @Nullable Boarding boarding) {
    }

    record Boarding(PlannedRoundTraits traits, Map<UUID, Role> compensation) {
    }

    /**
     * At Wathe's trait step, every seat is known. Only a dual draw with a real choice must defer its trait roll.
     * 到 Wathe 词条步骤时座位已定。只有确实有人可以选择的双选局才要推迟抽词条。
     */
    public static boolean prepareOffers(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        DualSelectDraw draw = current;
        if (draw == null) {
            return false;
        }
        for (ServerPlayerEntity player : players) {
            Role role = game.getRole(player);
            if (role != null && role != WatheRoles.NO_ROLE) {
                draw.seats.put(player.getUuid(), role);
            }
        }
        if (!DualSelectService.isDualSelectRound(game)) {
            return false;
        }
        // Appearance rules read the preview roles. / 出现条件会读取预抽身份。
        draw.offers = DualSelectOffers.offers(world, game, players, draw.seats, draw.locked,
                new Random(world.getRandom().nextLong()));
        return draw.offers.values().stream().anyMatch(offer -> offer.alternative() != null);
    }

    private Deal finish(GameWorldComponent game) {
        PlannedRoundTraits traits = DrawPreview.plannedTraits();
        if (traits == null) {
            return new Deal(seats, offers, null);
        }
        // Compensation happens after pairing. Replay it there too: a compensation Hunter would otherwise be demoted
        // by the second pairing pass. / 补偿发生在配对之后，真正开局时也要在同一处补偿，否则补偿出的猎人会被第二次配对降级。
        Map<UUID, Role> compensation = new LinkedHashMap<>();
        seats.forEach((player, role) -> {
            Role finalRole = game.getRole(player);
            if (finalRole != role) {
                compensation.put(player, finalRole);
            }
        });
        return new Deal(seats, offers, new Boarding(traits, compensation));
    }

    static Deal preview(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        ScoreboardRoleSelectorComponent selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
        Map<Role, List<UUID>> forcedBefore = new LinkedHashMap<>();
        selector.forcedRoles.forEach((role, uuids) -> forcedBefore.put(role, new ArrayList<>(uuids)));
        Map<UUID, Role> rolesBefore = new HashMap<>(game.getRoles());
        Map<UUID, GameProfile> profilesBefore = new HashMap<>(game.getGameProfiles());
        try {
            return DrawPreview.run(true, () -> {
                current = new DualSelectDraw(DualSelectService.isDualSelectRound(game)
                        ? lockedPlayers(players, forcedBefore) : Set.of());
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(world, players, game);
                return current.finish(game);
            });
        } finally {
            current = null;
            game.getRoles().clear();
            game.getRoles().putAll(rolesBefore);
            game.getGameProfiles().clear();
            game.getGameProfiles().putAll(profilesBefore);
            selector.forcedRoles.clear();
            forcedBefore.forEach((role, uuids) -> selector.forcedRoles.put(role, new ArrayList<>(uuids)));
        }
    }

    // Both stages travel with a swapped seat: even a displaced compensation Hunter must land after pairing.
    // 换位时两阶段身份一起移动：即使被顶替的是补偿猎人，也必须在配对之后才发放。
    record Seat(Role dealt, @Nullable Role compensation) {
        Role shown() {
            return compensation == null ? dealt : compensation;
        }
    }

    /**
     * A late lock takes the matching seat, not an extra seat. Move the displaced role, never its player's locks.
     * Start from the original deal each time so withdrawing a lock also undoes its swap.
     * 中途锁定占用对应名额，不额外加人。只换走被顶替的身份，不转移玩家的锁定。每次从原方案出发，撤锁也能撤销换位。
     */
    static Map<UUID, Seat> reconcile(Map<UUID, Seat> plan, List<ServerPlayerEntity> players, Map<UUID, Role> forced,
                                     @Nullable Boarding boarding) {
        Map<UUID, Seat> seats = plan;
        for (ServerPlayerEntity player : players) {
            UUID uuid = player.getUuid();
            Role lock = forced.get(uuid);
            Seat displaced = seats.get(uuid);
            if (lock == null || lock == WatheRoles.NO_ROLE || displaced != null && lock == displaced.shown()) {
                continue;
            }
            if (seats == plan) {
                seats = new LinkedHashMap<>(plan);
            }
            UUID other = matchingSeat(players, seats, forced, boarding, lock, displaced);
            if (other != null) {
                if (displaced == null) {
                    // A new arrival has no old seat to exchange. Wathe fills the vacancy.
                    // 中途加入者没有原座位可交换，空位交给 Wathe 补齐。
                    seats.remove(other);
                } else {
                    seats.put(other, displaced);
                }
            }
            seats.put(uuid, new Seat(lock, null));
        }
        return seats;
    }

    private static @Nullable UUID matchingSeat(List<ServerPlayerEntity> players, Map<UUID, Seat> seats,
                                               Map<UUID, Role> forced, @Nullable Boarding boarding,
                                               Role lock, @Nullable Seat displaced) {
        UUID substitute = null;
        boolean changesGroup = displaced != null && !sameSeat(lock, displaced.shown());
        if (!changesGroup && WatheRoles.VANILLA_ROLES.contains(lock)) {
            return null;
        }
        Set<Role> tied = DualSelectOffers.tiedRoles();
        for (ServerPlayerEntity player : players) {
            UUID uuid = player.getUuid();
            Seat seat = seats.get(uuid);
            if (seat == null || forced.get(uuid) == seat.shown()
                    || boarding != null && boarding.traits().carriesConscience(uuid)
                    || WitchPlayerComponent.KEY.get(player).getForcedSkillId() != null) {
                continue;
            }
            Role role = seat.shown();
            if (role == lock) {
                return uuid;
            }
            // The real draw need not iterate players in the lobby's order. / 正式发牌的玩家顺序未必与大厅相同。
            if (changesGroup && (substitute == null || uuid.compareTo(substitute) < 0)
                    && sameSeat(role, lock) && DualSelectOffers.isSingleSeat(role, tied)) {
                substitute = uuid;
            }
        }
        return substitute;
    }

    // Police rotation counts Savior but not Jotaro. Third factions can share a rotation category, not a seat.
    // 警位轮换包括救世主而不包括承太郎。第三方阵营可以共用轮换分类，但不共用名额。
    private static boolean sameSeat(Role first, Role second) {
        return RoleHistoryComponent.categoryOf(first) == RoleHistoryComponent.categoryOf(second)
                && SparkFactionApi.resolveBaseFaction(first).equals(SparkFactionApi.resolveBaseFaction(second));
    }

    /**
     * Players an admin already decided for: a role forced with {@code /wathe forceRole} (Wathe empties that list while
     * dealing, so it is read first), or a skill forced with {@code /sparkdlc forceAbility}, which only lands on the
     * skill role they are dealt. They keep their dealt role and are never offered a pick.
     * 管理员已经替其决定的玩家：用 {@code /wathe forceRole} 强制了身份（Wathe 会在发牌中清空该名单，故先读取），或用
     * {@code /sparkdlc forceAbility} 强制了技能（只会落在其发到的技能身份上）。他们保留发到的身份，永远不会收到选项。
     */
    public static Set<UUID> lockedPlayers(List<ServerPlayerEntity> players, Map<Role, List<UUID>> forced) {
        Set<UUID> locked = new LinkedHashSet<>();
        forced.values().forEach(locked::addAll);
        for (ServerPlayerEntity player : players) {
            if (WitchPlayerComponent.KEY.get(player).getForcedSkillId() != null) {
                locked.add(player.getUuid());
            }
        }
        return locked;
    }
}
