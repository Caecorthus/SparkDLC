package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerExitReason;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.neutral.criminalreasoner.CriminalReasonerRuntime;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * Everything the Lone Walker Moment has to cut short the instant it starts. StarRailExpress calls into each role's own
 * service (the soul recursion, the controlled cart); SparkDLC has no single such hook, so this collects the ones that
 * do exist behind one call.
 * <p>
 * 孤行者时刻开始的那一刻必须掐断的一切。StarRailExpress 会逐个调用职业自己的服务（灵魂递归、被控制的小车）；
 * SparkDLC 没有统一的钩子，所以把确实存在的入口收进一个调用里。
 * <ul>
 *     <li>Seeker remote cart / camera session — ends with {@link SeekerExitReason#STUNNED} so the owner is told why.
 *     / 搜寻者的遥控小车 / 摄像头会话——用「被击晕」结束，拥有者会收到原因提示。</li>
 *     <li>Koko's stream progress — its traffic counter and win progress are round state, not inventory, so the rewind
 *     cannot restore them by itself. / 可可的直播进度——流量与胜利进度是回合状态而非物品栏，回溯本身救不回来。</li>
 *     <li>Criminal Reasoner's deductions — cleared so the neutral win progress does not survive the moment.
 *     / 犯罪推理学家的推理记录——清掉，避免中立胜利进度跨过时刻存活。</li>
 * </ul>
 */
public final class LoneWalkerMomentInterrupts {

    private LoneWalkerMomentInterrupts() {
    }

    public static void interruptAll(ServerWorld world) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            // Idempotent and a no-op without a session. / 幂等，无会话时为空操作。
            SeekerRemoteSessionService.end(player, SeekerExitReason.STUNNED);
            KokoComponent koko = KokoComponent.KEY.getNullable(player);
            if (koko != null) {
                koko.clear();
            }
        }
        CriminalReasonerRuntime.clearRoundState();
    }
}
