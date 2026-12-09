/*
 * Derived from StarRailExpress THRedHouseRoles (setCanSeeCoin, setKillExtraCoinAwards) at commit eaabe9d
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Devil's Sister's coins, on the model of the mod's other neutrals with a shop (the Pathogen, Koko): no start
 * balance and no passive income (a Wathe-native neutral gets neither, and StarRailExpress gives her neither),
 * +{@link FurandoruRules#TASK_COINS} per completed (fake) task, and +{@link FurandoruRules#KILL_BONUS_COINS} for each
 * kill she makes (StarRailExpress {@code setKillExtraCoinAwards(25)}; she gets no killer kill reward). The coin HUD
 * shows while she plays and lives and is hidden once she is dead; the round clock she sees through the role's
 * {@code canSeeTime}. Paid only to a living sister of an ACTIVE round in survival who is not a restricted Wraith; the
 * task coins not to an Impostor (the Impostor trait pays its holder's task income itself).
 *
 * <p>The kill bonus is an observer of finished kills ({@code KillPlayer.AFTER}, listed as bookkeeping in
 * {@code damage-parity.gradle}): the kill belongs to the death's attacker ({@code DeathCause}: a bleed-out is the kill
 * of whoever wounded), never to herself.</p>
 *
 * 恶魔之妹的金币，沿用本模组其他带商店的中立（病原体、可可）的模式：开局没有余额，也没有被动收入（Wathe 原生中立两者都没有，
 * StarRailExpress 也都不给她），每完成一个（假）任务 +{@link FurandoruRules#TASK_COINS}，每次击杀 +{@link
 * FurandoruRules#KILL_BONUS_COINS}（StarRailExpress {@code setKillExtraCoinAwards(25)}；她没有杀手的击杀奖励）。她在局中存活时
 * 显示金币，死亡后隐藏；倒计时由职业的 {@code canSeeTime} 显示。只发给 ACTIVE 对局中以生存模式存活、不是受限冤魂的恶魔之妹；
 * 任务金币不发给内鬼（内鬼的任务收入由内鬼词条自行支付）。
 *
 * <p>击杀奖励是已完成击杀的观察者（{@code KillPlayer.AFTER}，在 {@code damage-parity.gradle} 中列为 bookkeeping）：击杀归属于
 * 死亡的攻击者（{@code DeathCause}：流血致死算作造成伤口者的击杀），自杀不算。</p>
 */
public final class FurandoruEconomyService {
    private static boolean registered;

    private FurandoruEconomyService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        TaskComplete.EVENT.register((player, task) -> onTaskComplete(player));
        CanSeeMoney.EVENT.register(FurandoruEconomyService::canSeeMoney);
        KillPlayer.AFTER.register(FurandoruEconomyService::afterKill);
    }

    /**
     * {@code addToBalance} so income observers (the income record, the Snowball trait) see ordinary income.
     * 使用 {@code addToBalance}，使收入观察者（收入记录、滚雪球词条）视其为普通收入。
     */
    static void onTaskComplete(ServerPlayerEntity player) {
        if (canEarn(player) && !SparkTraitsApi.hasActiveTrait(player, TraitIds.IMPOSTOR)) {
            PlayerShopComponent.KEY.get(player).addToBalance(FurandoruRules.TASK_COINS);
        }
    }

    static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        ServerPlayerEntity attacker = DeathCause.of(victim, reason).attacker();
        if (attacker == null) {
            attacker = killer;
        }
        if (attacker != null && attacker != victim && canEarn(attacker)) {
            PlayerShopComponent.KEY.get(attacker).addToBalance(FurandoruRules.KILL_BONUS_COINS);
        }
    }

    /**
     * DENY once dead (otherwise Wathe falls back to its shop-access rule and a dead player whose shop is built by role
     * would keep the coin HUD), ALLOW while playing and alive, null for everyone else.
     * 死亡后 DENY（否则 Wathe 退回其商店访问规则，按职业构建商店的死者仍会看到金币 HUD），参与且存活时 ALLOW，其他人返回 null。
     */
    private static CanSeeMoney.@Nullable Result canSeeMoney(PlayerEntity player) {
        if (player == null) {
            return null;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (!FurandoruRules.isFurandoru(game.getRole(player))) {
            return null;
        }
        if (game.isPlayerDead(player.getUuid())) {
            return CanSeeMoney.Result.DENY;
        }
        return GameFunctions.isPlayerPlayingAndAlive(player) ? CanSeeMoney.Result.ALLOW : null;
    }

    private static boolean canEarn(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && FurandoruRules.isFurandoru(game.getRole(player))
                && !player.isSpectator() && !player.isCreative()
                && !SparkRoleApi.isWraithRestricted(player);
    }
}
