package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.mixin.wathe.MurderGameModeAccessor;
import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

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
 * The preview deal of a dual-select round: Wathe's own role draw, with every hook the mod adds to it, run once before
 * the round starts to see who would get which role. Nothing of it stays behind: RoleAssigned, role history and the
 * trait plan are skipped while {@link #isPreviewing()} is true, and the role map and Wathe's forced-role list are put
 * back exactly as they were, in the same tick, so no client ever receives the preview.
 * 双选局的预览发牌：在开局前运行一次 Wathe 自己的身份抽取（连同本模组加在其中的全部钩子），看谁会拿到哪个身份。它不留任何痕迹：
 * {@link #isPreviewing()} 为真期间跳过 RoleAssigned、身份历史与词条规划，身份表与 Wathe 的强制身份名单在同一刻内原样恢复，
 * 因此没有客户端会收到预览结果。
 */
public final class DualSelectDraw {
    private DualSelectDraw() {
    }

    /**
     * Whether the role draw now running is a preview, whose hand-out steps must not run: the one flag of
     * {@link DrawPreview}, which the self-select preview raises too.
     * 当前运行的身份抽取是否为预览（其发放步骤不得运行）：即 {@link DrawPreview} 的唯一标记，自选预览同样会开启它。
     */
    public static boolean isPreviewing() {
        return DrawPreview.isPreviewing();
    }

    /** What the preview dealt and to whom picks are offered. / 预览发了什么，以及向谁提供选择。 */
    record Deal(Map<UUID, Role> dealt, Map<UUID, DualRoleSelectionComponent.Offer> offers) {
        boolean anyPick() {
            return offers.values().stream().anyMatch(offer -> offer.alternative() != null);
        }
    }

    static Deal preview(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        ScoreboardRoleSelectorComponent selector = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard());
        Map<Role, List<UUID>> forcedBefore = new LinkedHashMap<>();
        selector.forcedRoles.forEach((role, uuids) -> forcedBefore.put(role, new ArrayList<>(uuids)));
        Map<UUID, Role> rolesBefore = new HashMap<>(game.getRoles());
        Map<UUID, GameProfile> profilesBefore = new HashMap<>(game.getGameProfiles());
        Set<UUID> locked = lockedPlayers(players, forcedBefore);

        try {
            return DrawPreview.run(false, () -> {
                MurderGameModeAccessor.sparkdlc$assignRolesAndGetKillerCount(world, players, game);
                Map<UUID, Role> dealt = new LinkedHashMap<>();
                for (ServerPlayerEntity player : players) {
                    Role role = game.getRole(player);
                    if (role != null && role != WatheRoles.NO_ROLE) {
                        dealt.put(player.getUuid(), role);
                    }
                }
                // The offers are drawn while the preview roles are still in place: appearance rules may read them.
                // 选项在预览身份仍在时抽取：出现条件可能会读取它们。
                Map<UUID, DualRoleSelectionComponent.Offer> offers = DualSelectOffers.offers(
                        world, game, players, dealt, locked, new Random(world.getRandom().nextLong()));
                return new Deal(dealt, offers);
            });
        } finally {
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
