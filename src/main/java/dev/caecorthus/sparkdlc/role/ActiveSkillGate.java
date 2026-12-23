package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * A single request's facts for role keys that require ACTIVE and the same control checks. Ineligibility is silent;
 * each skill decides when cooldown and Fear should be reported relative to its own refusals. Never for item use.
 * 仅供要求 ACTIVE 且受控条件相同的职业按键，每次请求重新读取。资格不足静默拒绝；冷却与恐惧相对职业特有拒绝的提示顺序
 * 由技能自己决定。不可用于物品。
 */
public record ActiveSkillGate(boolean eligible, boolean ready, boolean feared) {
    public static ActiveSkillGate check(ServerPlayerEntity player, Predicate<@Nullable Role> matches, boolean ready) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return from(matches.test(game.getRole(player)), game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), AbilityLocks.isControlled(player),
                ready, GrandWitchFearService.isPlayerFeared(player));
    }

    /** The same gate for callers supplying individual facts. / 供逐项提供条件的调用方使用同一门槛。 */
    public static ActiveSkillGate of(boolean matchesRole, boolean active, boolean aliveParticipant, boolean swallowed,
                                     boolean stunned, boolean roleSkillBlocked, boolean ready, boolean feared) {
        return from(matchesRole, active, aliveParticipant, swallowed || stunned || roleSkillBlocked, ready, feared);
    }

    private static ActiveSkillGate from(boolean matchesRole, boolean active, boolean aliveParticipant, boolean controlled,
                                        boolean ready, boolean feared) {
        return new ActiveSkillGate(matchesRole && active && aliveParticipant && !controlled, ready, feared);
    }
}
