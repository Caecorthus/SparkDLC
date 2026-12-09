package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeClashes;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeCombat;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Server entry points of the duellist's combat inputs that arrive as packets: a clash press, the dodge (G) and the
 * heavy strike (Role Skill 2). Called on the server thread by {@code net.RivalBladesNetworking}; each must re-check the
 * sender's duel state, tier, stagger, clash, cooldown and every lock itself.
 * 以数据包到达的决斗者战斗输入的服务端入口：拼刀按键、闪避（G）与破阵重击（职业技能 2）。由 {@code net.RivalBladesNetworking}
 * 在服务端线程调用；每个入口都必须自行重新检查发送者的决斗状态、阶位、僵直、拼刀、冷却与各种锁。
 */
public final class RivalBladesCombatInputs {
    private RivalBladesCombatInputs() {
    }

    /** A clash press ({@link RivalBladesRules#CLASH_INPUT_A} / {@code _B}). / 拼刀按键。 */
    public static void clashInput(ServerPlayerEntity player, int input) {
        RivalBladeClashes.handleInput(player, input);
    }

    /** The dodge request (tier I, DUELING). / 闪避请求（阶位 I，决斗中）。 */
    public static void dodge(ServerPlayerEntity player) {
        RivalBladeCombat.dodge(player);
    }

    /** The heavy-strike request (tier IV, DUELING). / 破阵重击请求（阶位 IV，决斗中）。 */
    public static void heavy(ServerPlayerEntity player) {
        RivalBladeCombat.heavy(player);
    }
}
