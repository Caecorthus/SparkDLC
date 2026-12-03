package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mixin.wathe.GameFunctionsAccessor;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The dual-select game mode ({@code sparkdlc:dual_role_murder}): a classic murder round in which, before the round
 * starts, every player in an ordinary seat is offered one other role of the same group and picks one of the two.
 * <p>
 * Flow: when Wathe's STARTING fade is fully black it calls {@code initializeGame}; the first call of a dual-select
 * round runs a preview deal ({@link DualSelectDraw}) and, if anyone has a pick, holds the start
 * ({@link #holdStart}) for {@link DualRoleSelectionComponent#TOTAL_TICKS} while the players choose. Then the start
 * runs once, as in a classic round, except that the picked roles are dealt right after Wathe's forced roles
 * ({@link #dealPickedRoles}). Every start step (RoleAssigned kits, traits, role history, the welcome, shops, letters,
 * the finish-initialize loadouts) therefore sees only the final role, and nothing has to be taken back.
 * <p>
 * 双选模式（{@code sparkdlc:dual_role_murder}）：一局经典谋杀，只是在开局前，每名坐在普通座位上的玩家会收到一个同组的其他身份，
 * 从两者中选一个。流程：Wathe 的 STARTING 黑屏完全变黑后调用 {@code initializeGame}；双选局的第一次调用先做一次预览发牌
 * （{@link DualSelectDraw}），若有人可以选择，就在玩家选择期间按住开局（{@link #holdStart}）
 * {@link DualRoleSelectionComponent#TOTAL_TICKS} 刻。随后开局像经典局一样只运行一次，区别仅在于选定的身份紧接 Wathe 的强制身份
 * 发放（{@link #dealPickedRoles}）。因此开局的每一步（RoleAssigned 道具、词条、身份历史、欢迎词、商店、信件、初始化完成时的
 * 装备）都只看到最终身份，没有任何东西需要收回。
 */
public final class DualSelectService {

    /** The mode id. / 模式 id。 */
    public static final Identifier MODE_ID = SparkDLC.id("dual_role_murder");

    private static GameMode mode;

    private DualSelectService() {
    }

    public static void register() {
        mode = WatheGameModes.registerGameMode(MODE_ID, new DualRoleGameMode(MODE_ID));
        PayloadTypeRegistry.playC2S().register(DualRoleChoiceC2SPayload.ID, DualRoleChoiceC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DualRoleChoiceC2SPayload.ID, (payload, context) ->
                pick(context.server()).choose(context.player().getUuid(), payload.index()));
        ServerTickEvents.END_SERVER_TICK.register(DualSelectService::dropAbandonedPick);
    }

    public static boolean isDualSelectRound(GameWorldComponent game) {
        return mode != null && game.getGameMode() == mode;
    }

    /**
     * Called at the head of every {@code GameFunctions.initializeGame}; returns whether this start attempt is held.
     * 在每次 {@code GameFunctions.initializeGame} 开头调用；返回本次开局尝试是否被按住。
     */
    public static boolean holdStart(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!isDualSelectRound(game)) {
            return false;
        }
        DualRoleSelectionComponent pick = pick(world.getServer());
        return switch (pick.phase()) {
            case IDLE -> deal(world, game, pick);
            case CHOOSING -> {
                if (!world.getRegistryKey().equals(pick.worldKey())) {
                    // A second dual-select round elsewhere waits for this pick to finish.
                    // 其他维度的第二个双选局等待本次抉择结束。
                    yield true;
                }
                holdInPlace(world, pick.anchors());
                yield !pick.countDown(world.getServer());
            }
            case READY -> false;
        };
    }

    private static boolean deal(ServerWorld world, GameWorldComponent game, DualRoleSelectionComponent pick) {
        List<ServerPlayerEntity> players = GameFunctionsAccessor.sparkdlc$getReadyPlayerList(world);
        DualSelectDraw.Deal deal = DualSelectDraw.preview(world, game, players);
        if (!deal.anyPick()) {
            // Nobody has a pick: start right away, with a fresh deal like a classic round.
            // 没有人能选择：立即开局，像经典局一样重新发牌。
            return false;
        }
        Map<UUID, Vec3d> anchors = new LinkedHashMap<>();
        for (ServerPlayerEntity player : players) {
            anchors.put(player.getUuid(), player.getPos());
        }
        pick.begin(world, deal.offers(), anchors);
        return true;
    }

    /**
     * Deals the picked roles to the players of the held start, right after Wathe's forced roles. A role an admin
     * forced meanwhile wins; a player who joined during the pick is dealt by the draw as usual.
     * 紧接 Wathe 的强制身份之后，把选定的身份发给被按住那次开局的玩家。管理员在此期间强制的身份优先；抉择期间加入的玩家照常由抽取发牌。
     */
    public static void dealPickedRoles(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        if (DualSelectDraw.isPreviewing() || !isDualSelectRound(game)) {
            return;
        }
        DualRoleSelectionComponent pick = pick(world.getServer());
        if (pick.phase() != DualRoleSelectionComponent.Phase.READY
                || !world.getRegistryKey().equals(pick.worldKey())) {
            return;
        }
        for (ServerPlayerEntity player : players) {
            Role role = pick.plannedRole(player.getUuid());
            if (role != null && !game.hasAnyRole(player)) {
                game.addRole(player, role);
            }
        }
        pick.reset();
    }

    /**
     * Keeps every player of the pick where the deal found them, so the ready list Wathe reads at the real start is the
     * one the roles were dealt to.
     * 让抉择中的每名玩家留在发牌时的位置，使 Wathe 真正开局时读取的就绪名单就是发牌时的那一份。
     */
    private static void holdInPlace(ServerWorld world, Map<UUID, Vec3d> anchors) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            Vec3d anchor = anchors.get(player.getUuid());
            if (anchor != null && player.getPos().squaredDistanceTo(anchor) > 0.01D) {
                player.requestTeleport(anchor.x, anchor.y, anchor.z);
                player.setVelocity(Vec3d.ZERO);
                player.velocityModified = true;
            }
        }
    }

    /**
     * A pick whose start Wathe no longer attempts (the round was stopped or reset, the world unloaded) is dropped, so
     * the next round deals afresh and the clients close the sheet.
     * Wathe 不再尝试开局的抉择（对局被停止或重置、世界被卸载）会被丢弃，使下一局重新发牌，客户端关闭抉择页。
     */
    private static void dropAbandonedPick(MinecraftServer server) {
        DualRoleSelectionComponent pick = pick(server);
        if (pick.isAbandoned(server)) {
            pick.reset();
        }
    }

    private static DualRoleSelectionComponent pick(MinecraftServer server) {
        return DualRoleSelectionComponent.KEY.get(server.getScoreboard());
    }
}
