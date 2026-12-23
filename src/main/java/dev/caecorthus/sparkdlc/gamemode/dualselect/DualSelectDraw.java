package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.mixin.wathe.MurderGameModeAccessor;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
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
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Wathe's own draw for ordinary and dual-select boarding. RoleAssigned, history and trait commitment are skipped;
 * roles, profiles and forced roles are restored in the same tick.
 * 普通局和双选局登车前运行 Wathe 原抽取。跳过 RoleAssigned、历史记录与词条提交，同刻还原身份、档案与强制名单。
 */
public final class DualSelectDraw {
    // Only inside the synchronous DrawPreview.run call, never during self select. / 仅在同步预抽调用内持有，自选不使用。
    private static @Nullable DualSelectDraw current;
    private final Set<UUID> locked;
    private final Map<UUID, Role> seats = new LinkedHashMap<>();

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

    /** Only the pairing pass needs the original civilian seats. / 只有配对步骤需要补偿前的好人座位。 */
    record Deal(Map<UUID, Role> dealt, Map<UUID, DualRoleSelectionComponent.Offer> offers,
                PlannedRoundTraits traits, Map<UUID, Role> beforeCompensation) {
    }

    /** At the trait seam after pairing, before Conscience. / 词条接缝处，配对之后、善良补偿之前。 */
    public static void captureSeats(GameWorldComponent game, List<ServerPlayerEntity> players) {
        if (current == null) {
            return;
        }
        for (ServerPlayerEntity player : players) {
            Role role = game.getRole(player);
            if (role != null && role != WatheRoles.NO_ROLE) {
                current.seats.put(player.getUuid(), role);
            }
        }
    }

    private Deal finish(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        PlannedRoundTraits traits = Objects.requireNonNull(DrawPreview.plannedTraits());
        Map<UUID, Role> beforeCompensation = new LinkedHashMap<>();
        seats.replaceAll((player, role) -> {
            Role finalRole = game.getRole(player);
            if (finalRole != role) {
                beforeCompensation.put(player, role);
            }
            return finalRole;
        });
        Map<UUID, DualRoleSelectionComponent.Offer> offers = DualSelectService.isDualSelectRound(game)
                ? DualSelectOffers.offers(world, game, players, seats, locked, traits, new Random(world.getRandom().nextLong()))
                : Map.of();
        return new Deal(seats, offers, traits, beforeCompensation);
    }

    static Deal preview(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        ScoreboardRoleSelectorComponent selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
        Map<Role, List<UUID>> forcedBefore = new LinkedHashMap<>();
        selector.forcedRoles.forEach((role, uuids) -> forcedBefore.put(role, new ArrayList<>(uuids)));
        Map<UUID, Role> rolesBefore = new HashMap<>(game.getRoles());
        Map<UUID, GameProfile> profilesBefore = new HashMap<>(game.getGameProfiles());
        try {
            return DrawPreview.run(() -> {
                current = new DualSelectDraw(DualSelectService.isDualSelectRound(game)
                        ? lockedPlayers(players, forcedBefore) : Set.of());
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(world, players, game);
                return current.finish(world, game, players);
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
