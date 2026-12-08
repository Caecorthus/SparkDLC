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
        // TODO(rival-blades victory): spec §8.4 with the owner's changes (+1 shield on civilian / neutral, killer role
        // change with 150 coins). / TODO（对立双刃胜利）：规格 §8.4 及所有者的改动（平民 / 中立 +1 盾，杀手改职业并给 150 金币）。
    }

    /** 「角争」: every living player glows for 5 s, 45 s cooldown. / 「角争」：全场存活玩家发光 5 秒，冷却 45 秒。 */
    public static void jiaoZheng(ServerPlayerEntity player) {
        // TODO(rival-blades victory): spec §8.3. / TODO（对立双刃胜利）：规格 §8.3。
    }

    /** A pending winner reopens the faction screen. / 待选择的胜者重新打开阵营界面。 */
    public static void reopenFaction(ServerPlayerEntity player) {
        // TODO(rival-blades victory): send RivalBladesOpenFactionS2CPayload with openScreen = true.
        // TODO（对立双刃胜利）：发送 openScreen = true 的 RivalBladesOpenFactionS2CPayload。
    }
}
