package dev.caecorthus.sparkdlc.role.civilian.seeker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Device lifecycle hooks (game start sweep, finish-initialize binding and the Seeker's loadout, role change, final
 * death, reset, win, finalize sweep, disconnect, server stop). Server only. The devices belong to whoever holds the
 * items (owner 2026-12-01), so nothing here takes them from a living holder because of the holder's role: only death,
 * leaving the round, a reset and the end of the round do. The Taotie victim's {@code KillPlayer.AFTER} return is
 * WP-06's own listener; this service never touches NoellesRoles.
 * 设备生命周期钩子（开局清扫、初始化完成时的绑定与搜寻者的开局装备、职业变更、最终死亡、重置、胜负判定、结算清扫、断线、
 * 服务器停止）。仅服务端。设备属于持有物品的人（所有者 2026-12-01），因此这里不会因为持有者的职业而从存活的持有者手中收走设备：
 * 只有死亡、离开对局、重置与对局结束才会。饕餮受害者的 {@code KillPlayer.AFTER} 归还由 WP-06 自己的监听器负责；本服务从不触及 NoellesRoles。
 *
 * <p>Final death clears state only through a non-intercepted {@code KillPlayer.AFTER} or the component's tick fallback
 * ({@code isPlayerDead && !isLastStandPending}); alive-spectator states (swallowed body, Last Stand) only end the
 * session, so devices, LostTo and PendingReturn survive a release or revive.
 * 最终死亡只通过未被拦截的 {@code KillPlayer.AFTER} 或组件刻兜底清空状态；活着的旁观状态（本体被吞、背水一战）
 * 只结束会话，因此设备、LostTo 与 PendingReturn 在释放或复活后依然保留。
 */
public final class SeekerLifecycleService {
    /**
     * Wathe's ON_FINISH_INITIALIZE phase for the Seeker, ordered after the default phase so Wathe has started the
     * replay match (the binding id) and every default listener (e.g. the Conscience trait's compensation) has settled
     * final roles.
     * 搜寻者在 Wathe ON_FINISH_INITIALIZE 上使用的阶段，排在默认阶段之后：此时 Wathe 已开始回放对局（绑定 id），
     * 所有默认监听器（如良心词条补偿）也已确定最终身份。
     */
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("seeker_finish_initialize");

    private static boolean registered;
    private static volatile @Nullable MinecraftServer server;

    private SeekerLifecycleService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerLifecycleEvents.SERVER_STARTED.register(started -> server = started);
        ServerLifecycleEvents.SERVER_STOPPED.register(stopped -> server = null);

        // Stray devices from an aborted round never enter the new one. / 中止回合残留的设备不会进入新回合。
        GameEvents.ON_GAME_START.register(gameMode -> {
            MinecraftServer current = server;
            if (current != null) {
                SeekerDeviceService.sweepAll(current);
            }
        });

        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                onFinishInitialize(serverWorld, game);
            }
        });

        // A role assignment only closes an open remote view, whatever the old and the new role are: the car, the
        // cameras and the rest of the state stay with their holder (owner 2026-12-01; until then a change away from
        // the Seeker dropped them). The holder reconnects through the console when the new role's entry settled.
        // 职业指派只关闭打开着的遥控视角，不论新旧职业是什么：小车、摄像头与其余状态仍归持有者（所有者 2026-12-01；此前从搜寻者
        // 转出会把它们清除）。新职业的入场流程结束后，持有者可经控制台重新连接。
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                endSession(serverPlayer, SeekerExitReason.ROLE_CHANGED);
            }
        });

        // Last Stand gate: an intercepted death keeps devices; the component tick ends the session and later decides.
        // 背水一战门槛：被拦截的死亡保留设备；由组件刻结束会话并在之后判定。
        KillPlayer.AFTER.register((victim, killer, deathReason) -> {
            if (victim == null || !holdsState(victim) || SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
                return;
            }
            cleanUp(victim, SeekerExitReason.DIED);
        });

        ResetPlayer.EVENT.register(player -> cleanUp(player, SeekerExitReason.ROUND_END));

        // Nobody watches the end screen from a car. / 不让任何人从小车视角观看结算画面。
        GameEvents.ON_WIN_DETERMINED.register((world, game, winStatus, neutralWinner) -> {
            for (ServerPlayerEntity player : List.copyOf(world.getServer().getPlayerManager().getPlayerList())) {
                endSession(player, SeekerExitReason.ROUND_END);
            }
        });

        // Wathe never removes custom entities: sweep every world, then clear every component.
        // Wathe 从不移除自定义实体：清扫所有世界，再清空所有组件。
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                MinecraftServer current = serverWorld.getServer();
                SeekerDeviceService.sweepAll(current);
                for (ServerPlayerEntity player : List.copyOf(current.getPlayerManager().getPlayerList())) {
                    cleanUp(player, SeekerExitReason.ROUND_END);
                }
            }
        });

        // Only the session ends here; Wathe's ESCAPED kill then runs the KillPlayer.AFTER cleanup.
        // 这里只结束会话；随后 Wathe 的 ESCAPED 击杀会执行 KillPlayer.AFTER 清理。
        ServerDisconnectCleanup.register((player, server) -> {
            endSession(player, SeekerExitReason.DISCONNECTED);
            SeekerStatusComponent.KEY.get(player).setSessionState(null);
        });
    }

    /**
     * Still STARTING here, so no running-state helper is used. Every online player is bound to the new match (state
     * from another match is dropped first); each final, living Seeker gets exactly one loadout grant.
     * 此时对局仍处于 STARTING，因此不使用运行态判定。所有在线玩家绑定到新对局（先清除属于其他对局的状态）；
     * 每名最终存活的搜寻者恰好获得一次开局装备。
     */
    static void onFinishInitialize(ServerWorld world, GameWorldComponent game) {
        String matchId = SeekerTargeting.currentMatchId(world);
        if (matchId == null) {
            SparkDLC.LOGGER.warn("Seeker could not bind the round: Wathe reported no active match");
        }
        for (ServerPlayerEntity player : List.copyOf(world.getServer().getPlayerManager().getPlayerList())) {
            SeekerStatusComponent component = SeekerStatusComponent.KEY.get(player);
            if (!Objects.equals(component.state().matchId(), matchId)) {
                cleanUp(player, SeekerExitReason.ROUND_END);
            }
            if (matchId != null) {
                component.bindMatch(matchId);
            }
        }
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            if (receivesLoadout(game.hasAnyRole(player), game.isPlayerDead(player.getUuid()), game.getRole(player))) {
                SeekerLoadoutService.grant(player);
            }
        }
    }

    /**
     * Mid-round entry for a player who becomes a Seeker after the round start (Schrödinger's Cat transformation): the
     * same per-player match binding (stale state from another match dropped first) and loadout the round start hands
     * out, called once after {@code RoleAssigned}.
     * 对局开始后才成为搜寻者的玩家的中途入口（薛定谔之猫转化）：
     * 与开局相同的个人对局绑定（先清除其他对局的残留状态）与开局装备，在 {@code RoleAssigned} 之后调用一次。
     */
    public static void grantLateLoadout(ServerPlayerEntity player) {
        // Like the round start: bind when Wathe reports a match, grant either way.
        // 与开局相同：Wathe 报告对局时绑定，无论如何都发放。
        bindToCurrentMatch(player);
        SeekerLoadoutService.grant(player);
    }

    /**
     * The per-player match binding of the round start, on demand: state from another match is dropped first, then the
     * player is bound when Wathe reports a match. Every online player is bound at the round start, so this only
     * matters for a holder who was not (joined later and was given a device): the device service calls it before a
     * car is deployed or a camera placed, so the new device has an owner of record at once.
     * 开局时的个人对局绑定，按需执行：先清除属于其他对局的状态，Wathe 报告对局时再绑定该玩家。所有在线玩家在开局时都已绑定，
     * 因此它只对当时未绑定的持有者有意义（之后才加入并得到设备）：设备服务在部署小车或放置摄像头之前调用它，使新设备立刻拥有
     * 记录中的拥有者。
     */
    public static void bindToCurrentMatch(ServerPlayerEntity player) {
        String matchId = SeekerTargeting.currentMatchId(player.getWorld());
        SeekerStatusComponent component = SeekerStatusComponent.KEY.get(player);
        if (Objects.equals(component.state().matchId(), matchId)) {
            return;
        }
        cleanUp(player, SeekerExitReason.ROUND_END);
        if (matchId != null) {
            component.bindMatch(matchId);
        }
    }

    /** Final roles only at the round start; {@link #grantLateLoadout} is the one mid-round path.
     * 开局时仅按最终身份；{@link #grantLateLoadout} 是唯一的中途路径。 */
    static boolean receivesLoadout(boolean hasRole, boolean dead, @Nullable Role finalRole) {
        return hasRole && !dead && SeekerRules.isSeeker(finalRole);
    }

    /**
     * Terminal cleanup for one player, in order: end the session (WP-09), discard every device (the car and all
     * cameras, WP-03), clear the component. A no-op for players holding no device state. Also the component tick's
     * self-heal and final-death path. For a police-channel member who only watches a camera it ends that view (such a
     * player owns no device, and the cameras it watched stay with their owners).
     * 单名玩家的终局清理，顺序：结束会话（WP-09）、移除所有设备（小车与全部摄像头，WP-03）、清空组件。
     * 对不持有设备状态的玩家为空操作。同时也是组件刻自愈与最终死亡路径。对只是在观看摄像头的义警频道成员，它结束该视角
     * （这类玩家没有任何设备，其观看的摄像头仍归各自的拥有者）。
     */
    static void cleanUp(ServerPlayerEntity player, SeekerExitReason reason) {
        if (!holdsState(player)) {
            return;
        }
        SeekerStatusComponent component = SeekerStatusComponent.KEY.get(player);
        SeekerRemoteSessionService.end(player, reason);
        MinecraftServer current = player.getServer();
        if (current != null) {
            SeekerDeviceService.discardAllFor(current, player.getUuid());
        }
        component.clearAll();
    }

    private static boolean holdsState(ServerPlayerEntity player) {
        SeekerStatusComponent component = SeekerStatusComponent.KEY.get(player);
        return !component.state().isIdle() || component.sessionState() != null;
    }

    private static void endSession(ServerPlayerEntity player, SeekerExitReason reason) {
        SeekerStatusComponent component = SeekerStatusComponent.KEY.get(player);
        if (component.sessionMode() != SeekerSessionMode.NONE || component.sessionState() != null) {
            SeekerRemoteSessionService.end(player, reason);
        }
    }
}
