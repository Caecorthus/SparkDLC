package dev.caecorthus.sparkdlc.timestop;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.UUID;

/**
 * Who a time stop touches, on both sides: the server decides with it, and each client repeats the same decision from
 * the synced movers and its own view of the round. A player is affected when it is a living round participant
 * (Wathe's {@code isPlayerPlayingAndAlive}) and neither a spectator nor in creative; the dead, spectators, creative
 * admins and players outside the round are never frozen. An affected player who is not a mover is frozen.
 * 时停影响谁，双端通用：服务端据此判定，每个客户端也用同步来的可行动者名单与自己看到的对局状态做同样的判定。存活的对局参与者
 * （Wathe 的 {@code isPlayerPlayingAndAlive}）且既非旁观也非创造模式时，玩家受时停影响；死者、旁观者、创造模式的管理员与对局
 * 之外的玩家永远不会被冻结。受影响且不是可行动者的玩家被冻结。
 */
public final class TimeStopRules {
    private TimeStopRules() {
    }

    /** Whether a time stop can touch {@code player} at all. / 时停能否影响该玩家。 */
    public static boolean isAffected(@Nullable PlayerEntity player) {
        return player != null && !player.isSpectator() && !player.isCreative()
                && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    /**
     * Whether {@code player} is frozen by a stop with these movers. / 在给定可行动者名单下，该玩家是否被冻结。
     */
    public static boolean isFrozen(@Nullable PlayerEntity player, boolean active, Collection<UUID> movers) {
        return active && player != null && !movers.contains(player.getUuid()) && isAffected(player);
    }
}
