package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerExitReason;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * What the Lone Walker Moment cuts short the instant it opens, before the snapshot, the way StarRailExpress ends the
 * live domain skills (the soul recursion, the controlled cart) first. Only sessions that live outside the player's own
 * state belong here: round progress (Koko's stream, the Criminal Reasoner's deductions) is captured by the snapshot and
 * comes back with the rewind, so it is never wiped.
 * <ul>
 *     <li>Seeker remote cart / camera session: ends with {@link SeekerExitReason#STUNNED} so the owner is told why.</li>
 * </ul>
 * 孤行者时刻开启的那一刻、拍快照之前要掐断的东西，与 StarRailExpress 先结束进行中的领域技能（灵魂递归、被控制的小车）一致。只有
 * 存在于玩家自身状态之外的会话属于这里：回合进度（可可的直播、犯罪推理学家的推理）会被快照记下并随回溯归来，因此从不清除。
 * <ul>
 *     <li>搜寻者的遥控小车 / 摄像头会话：以「被击晕」结束，拥有者会收到原因提示。</li>
 * </ul>
 */
public final class LoneWalkerMomentInterrupts {

    private LoneWalkerMomentInterrupts() {
    }

    public static void interruptAll(ServerWorld world) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            // Idempotent and a no-op without a session. / 幂等，无会话时为空操作。
            SeekerRemoteSessionService.end(player, SeekerExitReason.STUNNED);
        }
    }
}
