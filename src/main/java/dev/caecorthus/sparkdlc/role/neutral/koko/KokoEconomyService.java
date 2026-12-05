package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Koko's coins (owner 2026-12-04): +{@link KokoRules#TASK_COINS} per completed (fake) task, her only coin income; she
 * spends them on the Split Screen. Wathe's {@code TaskComplete} fires for her fake tasks. Paid only to a living Koko of
 * an ACTIVE round in survival who is not a restricted Wraith (the Hanna and Noa gate) and not an Impostor (the Impostor
 * trait pays its holder's task income itself; owner rule from #189: no double pay). The generic paths do not pay her:
 * she is not a {@code RoleEconomyRules} money role, and as a Wathe-native neutral she gets neither the killer passive
 * income nor the custom-faction compensation. Her +{@link KokoRules#TASK_MANA} mana per task is not paid here: it is
 * {@code WitchManaRules.taskReward}. {@code CanSeeMoney} lives with her shop ({@link KokoShopService}).
 * 可可的金币（所有者 2026-12-04）：每完成一个（假）任务 +{@link KokoRules#TASK_COINS}，这是她唯一的金币来源，用于购买小分屏。
 * Wathe 的 {@code TaskComplete} 会为她的假任务触发。只发给 ACTIVE 回合中以生存模式存活、不是受限冤魂（与汉娜、诺亚相同的
 * 门槛）且不是内鬼的可可（内鬼的任务收入由内鬼词条自行支付；#189 的所有者规则：不重复发放）。通用路径不会给她发钱：她不是
 * {@code RoleEconomyRules} 的金币职业；作为 Wathe 原生中立，她既没有杀手被动收入，也没有自定义阵营的补偿。每个任务的
 * +{@link KokoRules#TASK_MANA} 魔力不在此处发放，而是 {@code WitchManaRules.taskReward}。{@code CanSeeMoney} 与她的商店放在
 * 一起（{@link KokoShopService}）。
 */
final class KokoEconomyService {
    private static boolean registered;

    private KokoEconomyService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        TaskComplete.EVENT.register((player, task) -> onTaskComplete(player));
    }

    /**
     * {@code addToBalance} so income observers (the income record, the Snowball trait) see ordinary income.
     * 使用 {@code addToBalance}，使收入观察者（收入记录、滚雪球词条）视其为普通收入。
     */
    private static void onTaskComplete(ServerPlayerEntity player) {
        if (canEarn(player) && !SparkTraitsApi.hasActiveTrait(player, TraitIds.IMPOSTOR)) {
            PlayerShopComponent.KEY.get(player).addToBalance(KokoRules.TASK_COINS);
        }
    }

    private static boolean canEarn(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && KokoRules.isKoko(game.getRole(player))
                && !player.isSpectator() && !player.isCreative()
                && !SparkRoleApi.isWraithRestricted(player);
    }
}
