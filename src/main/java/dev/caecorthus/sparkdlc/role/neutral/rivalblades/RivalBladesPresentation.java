package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * TEMPORARY stub, replaced at merge by wip/rb-client (the client stream's server presentation helpers). Same
 * signatures, empty bodies, so the core stream compiles against them.
 * 临时桩，合并时由 wip/rb-client 的版本取代（客户端工作流的服务端表现辅助方法）。签名相同、方法体为空，使核心工作流可以编译。
 */
public final class RivalBladesPresentation {
    private RivalBladesPresentation() {
    }

    static void introCue(ServerPlayerEntity self, @Nullable ServerPlayerEntity rival) {
    }

    static void victory(ServerWorld world, ServerPlayerEntity winner, @Nullable Vec3d loserPos, int winnerColor) {
    }

    static void winnerFirework(ServerWorld world, ServerPlayerEntity winner) {
    }

    static void shieldBreak(ServerPlayerEntity victim, float strength) {
    }

    static void refreshTracking(ServerPlayerEntity duellist) {
    }

    static boolean glows(Duellist row) {
        return row.dueling() || row.cloak();
    }
}
