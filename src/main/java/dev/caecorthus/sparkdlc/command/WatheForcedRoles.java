package dev.caecorthus.sparkdlc.command;

import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The codex and command share Wathe's role name lookup. Only the server reads a player's lock for trait and
 * witch-skill validation.
 * 图鉴与命令共用 Wathe 的身份名查找。只有服务端读取玩家锁定的身份，用于校验词条与魔女技能。
 */
public final class WatheForcedRoles {
    private WatheForcedRoles() {
    }

    /**
     * Wathe's {@code ForceRoleCommand} takes the first non-special role with this path in live registry order,
     * ignoring the namespace. Returns null if no such role exists.
     * Wathe 的 {@code ForceRoleCommand} 按当前注册顺序取路径匹配的第一个非特殊身份，忽略命名空间。找不到则返回 null。
     */
    public static @Nullable Role findForceableRole(@Nullable String roleName) {
        for (Role role : WatheRoles.ROLES) {
            if (!WatheRoles.SPECIAL_ROLES.contains(role) && role.identifier().getPath().equals(roleName)) {
                return role;
            }
        }
        return null;
    }

    /** The role Wathe has locked for the player's next round, or null. / Wathe 为该玩家下局锁定的身份，没有则为 null。 */
    public static Role forcedRoleFor(ServerCommandSource source, ServerPlayerEntity player) {
        ScoreboardRoleSelectorComponent selector =
                ScoreboardRoleSelectorComponent.KEY.get(source.getServer().getScoreboard());
        return selector.getForcedRoleForPlayer(player.getUuid());
    }
}
