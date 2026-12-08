package dev.caecorthus.sparkdlc.role.civilian.magicapprentice;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.economy.RolePassiveIncome;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Magic Apprentice keeps coins to unlock spells (owner 2026-12-08), on the USEC model: the balance is overwritten
 * with {@link MagicApprenticeRules#INITIAL_MONEY} at the round start (after-default {@code ON_FINISH_INITIALIZE} phase,
 * final roles), +{@link MagicApprenticeRules#TASK_REWARD} per task for a non-Impostor (the Impostor trait pays its
 * holder's task income itself), and +{@link MagicApprenticeRules#PASSIVE_INCOME} every
 * {@link MagicApprenticeRules#PASSIVE_INCOME_INTERVAL_TICKS} with no cap, through the shared
 * {@link RolePassiveIncome}. The coin HUD is visible while playing and alive and hidden once dead. Server writes, the
 * client only reads {@code CanSeeMoney}.
 * 魔法学徒持有金币用于解锁法术（所有者 2026-12-08），沿用 USEC 模式：开局（默认阶段之后的 {@code ON_FINISH_INITIALIZE}
 * 阶段、按最终身份）把余额覆盖为 {@link MagicApprenticeRules#INITIAL_MONEY}；非内鬼每完成一个任务 +{@link
 * MagicApprenticeRules#TASK_REWARD}（内鬼的任务收入由内鬼词条自行支付）；经共用的 {@link RolePassiveIncome} 每隔
 * {@link MagicApprenticeRules#PASSIVE_INCOME_INTERVAL_TICKS} 刻 +{@link MagicApprenticeRules#PASSIVE_INCOME}，不设上限。
 * 参与且存活时显示金币，死亡后隐藏。服务端写入，客户端只读取 {@code CanSeeMoney}。
 */
public final class MagicApprenticeEconomyService {
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("magic_apprentice_economy_finish_initialize");

    private static boolean registered;

    private MagicApprenticeEconomyService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        TaskComplete.EVENT.register((player, task) -> onTaskComplete(player));
        CanSeeMoney.EVENT.register(MagicApprenticeEconomyService::canSeeMoney);
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                initializeBalances(serverWorld, game);
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(world -> RolePassiveIncome.tick(world,
                MagicApprenticeRules.PASSIVE_INCOME_INTERVAL_TICKS, MagicApprenticeRules::isMagicApprentice,
                MagicApprenticeRules.PASSIVE_INCOME, MagicApprenticeRules.PASSIVE_INCOME_NO_CAP));
    }

    static void initializeBalances(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            // Still STARTING: the running-state helper would reject every player. / 仍处于 STARTING：运行态判定会拒绝所有玩家。
            if (game.hasAnyRole(player) && !game.isPlayerDead(player.getUuid())
                    && MagicApprenticeRules.isMagicApprentice(game.getRole(player))) {
                PlayerShopComponent.KEY.get(player).setBalance(MagicApprenticeRules.INITIAL_MONEY);
            }
        }
    }

    static void onTaskComplete(ServerPlayerEntity player) {
        if (canEarn(player) && !SparkTraitsApi.hasActiveTrait(player, TraitIds.IMPOSTOR)) {
            PlayerShopComponent.KEY.get(player).addToBalance(MagicApprenticeRules.TASK_REWARD);
        }
    }

    /**
     * Running round, playing and alive, exactly the Magic Apprentice, survival, not a restricted Wraith (USEC, Knight
     * and Seeker eligibility). / 对局进行中、参与且存活、身份恰为魔法学徒、生存模式、不是受限冤魂（与 USEC、骑士、搜寻者相同）。
     */
    static boolean canEarn(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && MagicApprenticeRules.isMagicApprentice(game.getRole(player))
                && !player.isSpectator()
                && !player.isCreative()
                && !SparkRoleApi.isWraithRestricted(player);
    }

    /**
     * USEC's visibility: DENY once dead (otherwise Wathe falls back to its shop-access rule and a dead player of a
     * role-built shop kept the coin HUD), ALLOW while playing and alive, no answer otherwise and for other roles. Reads
     * only synced facts, so both sides agree.
     * 与 USEC 相同的可见性：死亡后 DENY（否则 Wathe 退回其商店访问规则，按职业构建商店的死者仍会看到金币 HUD），参与且存活时
     * ALLOW，其余情况及其他职业不作答。只读取已同步的信息，因此两端一致。
     */
    static @Nullable CanSeeMoney.Result moneyVisibility(@Nullable Role role, boolean dead, boolean playingAndAlive) {
        if (!MagicApprenticeRules.isMagicApprentice(role)) {
            return null;
        }
        if (dead) {
            return CanSeeMoney.Result.DENY;
        }
        return playingAndAlive ? CanSeeMoney.Result.ALLOW : null;
    }

    private static @Nullable CanSeeMoney.Result canSeeMoney(PlayerEntity player) {
        if (player == null) {
            return null;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return moneyVisibility(game.getRole(player), game.isPlayerDead(player.getUuid()),
                GameFunctions.isPlayerPlayingAndAlive(player));
    }
}
