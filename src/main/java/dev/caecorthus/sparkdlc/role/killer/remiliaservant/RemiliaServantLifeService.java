/*
 * Derived from StarRailExpress RemiliaBloodServantRoleData (serverTick, death) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.List;

/**
 * A servant lives 180 s (owner 2026-12-09: "可以存活180s", StarRailExpress {@code MAX_ALIVE}) and then dies of
 * {@link SparkDlcDeathReasons#REMILIA_SERVANT_EXPIRED}: no killer, a death of the role's own rule and no attack (listed
 * in {@code gradle/verify/damage-parity.gradle}); as the Cat Killer's expiry, a forced kill with a SparkTraits terminal
 * death reason, so no shield, no kill-cancelling listener and no trait death-saver takes it.
 *
 * <p>The timer is the absolute {@code expireTick} of {@link RemiliaServantComponent}. It starts when the role is
 * assigned in an ACTIVE round (the rise, or an admin's setRole), and, for a living servant found without one (a role
 * set without {@code RoleAssigned}), on the next world tick. Only a living servant of an ACTIVE round is settled; a
 * servant that is dead loses its timer, so one brought back by other means lives a fresh 180 s instead of dying on the
 * spot. A servant that is alive but held in spectator mode (swallowed by a Taotie, inside a Rift Gate) keeps its timer:
 * the 180 s run on and it dies on the first tick back if they are over. The timer is cleared before the kill, so the
 * expiry happens once. The same pass over the world's players runs
 * the water and light check ({@link RemiliaServantEnvironment}).</p>
 *
 * 仆从存活 180 秒（所有者 2026-12-09：“可以存活180s”，StarRailExpress {@code MAX_ALIVE}），然后死于
 * {@link SparkDlcDeathReasons#REMILIA_SERVANT_EXPIRED}：没有击杀者，是职业自身规则造成的死亡而非攻击（列于
 * {@code gradle/verify/damage-parity.gradle}）；与猫娘杀手的到期一样是强制击杀，死因登记为 SparkTraits 终结死因，因此护盾、取消击杀
 * 的监听与词条免死都接不住。
 *
 * <p>计时是 {@link RemiliaServantComponent} 的绝对时刻 {@code expireTick}。在 ACTIVE 回合中分配到该身份时开始（站起，或管理员
 * setRole）；对没有计时的存活仆从（未经 {@code RoleAssigned} 设置的身份）则在下一个世界刻开始。只结算 ACTIVE 回合中存活的仆从；已
 * 死亡的仆从失去计时，因此被其他方式带回来的仆从重新活 180 秒，而不是当场死亡。活着但被留在旁观模式的仆从（被饕餮吞下、在裂隙门内）保留计时：180 秒照常流逝，若已超时则在回来的第一刻死亡。
 * 计时在击杀之前清空，因此到期只发生一次。对世界玩家的
 * 同一轮遍历也执行水与光照检查（{@link RemiliaServantEnvironment}）。</p>
 */
public final class RemiliaServantLifeService {
    private static boolean registered;

    private RemiliaServantLifeService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        RoleAssigned.EVENT.register(RemiliaServantLifeService::onRoleAssigned);
        ResetPlayer.EVENT.register(player -> RemiliaServantComponent.KEY.get(player).clear());
        ServerTickEvents.END_WORLD_TICK.register(RemiliaServantLifeService::tick);
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(SparkDlcDeathReasons.REMILIA_SERVANT_EXPIRED));
    }

    /**
     * A role assignment ends any wait to rise (the player has a role of their own now). A servant made in an ACTIVE
     * round starts its 180 s; any other role has no timer.
     * 身份分配会结束等待站起（玩家此刻已有自己的身份）。在 ACTIVE 回合中产生的仆从开始 180 秒计时；其他任何身份都没有计时。
     */
    private static void onRoleAssigned(PlayerEntity player, Role role) {
        RemiliaServantComponent state = RemiliaServantComponent.KEY.get(player);
        if (RemiliaServantRules.isServant(role) && player instanceof ServerPlayerEntity servant
                && GameWorldComponent.KEY.get(servant.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
            state.setRiseTick(0L);
            begin(servant);
        } else {
            state.clear();
        }
    }

    /** Server only: the 180 s start now. / 仅服务端：180 秒从现在开始。 */
    public static void begin(ServerPlayerEntity servant) {
        RemiliaServantComponent.KEY.get(servant)
                .setExpireTick(RemiliaServantRules.expireTick(servant.getServerWorld().getTime()));
    }

    /**
     * Every world tick of an ACTIVE round, for each servant of the world (see the class comment).
     * ACTIVE 回合的每个世界刻，针对该世界的每名仆从（见类注释）。
     */
    static void tick(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        long now = world.getTime();
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            if (!RemiliaServantRules.isServant(game.getRole(player))) {
                continue;
            }
            RemiliaServantComponent state = RemiliaServantComponent.KEY.get(player);
            if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                state.setExpireTick(0L);
                continue;
            }
            if (!SparkPlayers.isLivingParticipant(player)) {
                // Alive but held in spectator mode (a Taotie's belly, a Rift Gate) or in creative: the 180 s keep
                // running and nothing lands meanwhile; an overdue servant dies on the first tick back.
                // 活着但被留在旁观模式（饕餮腹中、裂隙门内）或处于创造模式：180 秒照常流逝，期间不结算任何事；已超时的仆从在
                // 回来的第一刻死亡。
                continue;
            }
            if (state.expireTick() <= 0L) {
                begin(player);
            } else if (RemiliaServantRules.expires(true, true, true, state.expireTick(), now)) {
                state.setExpireTick(0L);
                GameFunctions.killPlayer(player, true, null, SparkDlcDeathReasons.REMILIA_SERVANT_EXPIRED, true);
                continue;
            }
            if (RemiliaServantRules.isEnvironmentCheckTick(now)) {
                RemiliaServantEnvironment.check(world, player);
            }
        }
    }
}
