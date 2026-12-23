package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Server entry points of the duel winner's packets: the faction pick, 「角争」 (G) and reopening the faction screen
 * (Role Skill 2). Called on the server thread by {@code net.RivalBladesNetworking}; each must re-check the sender's
 * phase ({@link RivalDuelWorldComponent}), the round, life, cooldown and every lock itself.
 * 决斗胜者数据包的服务端入口：阵营选择、「角争」（G）与重新打开阵营界面（职业技能 2）。由 {@code net.RivalBladesNetworking} 在
 * 服务端线程调用；每个入口都必须自行重新检查发送者的阶段（{@link RivalDuelWorldComponent}）、对局、存活、冷却与各种锁。
 */
public final class RivalBladesVictoryInputs {
    private RivalBladesVictoryInputs() {
    }

    /** A pending winner's pick; {@link Choice#NONE} is refused. / 待选择胜者的选择；NONE 会被拒绝。 */
    public static void chooseFaction(ServerPlayerEntity player, Choice choice) {
        RivalDuelVictory.chooseFaction(player, choice);
    }

    /** 「角争」: eligible participants glow for 5 s, 45 s cooldown. / 「角争」：可受影响的参战者发光 5 秒，冷却 45 秒。 */
    public static void jiaoZheng(ServerPlayerEntity player) {
        RivalDuelVictory.jiaoZheng(player);
    }

    /** A pending winner reopens the faction screen. / 待选择的胜者重新打开阵营界面。 */
    public static void reopenFaction(ServerPlayerEntity player) {
        RivalDuelVictory.reopenFaction(player);
    }
}
