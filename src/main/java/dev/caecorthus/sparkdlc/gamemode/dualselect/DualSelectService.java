package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.gamemode.DrawPreview;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The dual-select game mode ({@code sparkdlc:dual_role_murder}): a classic murder round in which, before the round
 * starts, every player in an ordinary seat is offered one other role of the same group and picks one of the two.
 * <p>
 * Flow: when Wathe's STARTING fade is fully black it calls {@code initializeGame}; ordinary murder and dual select
 * both preview the deal ({@link DualSelectDraw}) and hold the start for boarding. Only if someone can pick does
 * the hold include the sheet ({@link DualRoleSelectionComponent#TOTAL_TICKS}). Then the start runs once,
 * with the previewed or picked roles dealt right after Wathe's forced roles
 * ({@link #dealPickedRoles}). Every start step (RoleAssigned kits, traits, role history, the welcome, shops, letters,
 * the finish-initialize loadouts) therefore sees only the final role, and nothing has to be taken back.
 * <p>
 * 双选模式（{@code sparkdlc:dual_role_murder}）：一局经典谋杀，只是在开局前，每名坐在普通座位上的玩家会收到一个同组的其他身份，
 * 从两者中选一个。流程：Wathe 的 STARTING 黑屏完全变黑后调用 {@code initializeGame}；普通局和双选局都先预览发牌
 * （{@link DualSelectDraw}），在登车期间按住开局。只有有人可以选择时才追加抉择页（总计 {@link DualRoleSelectionComponent#TOTAL_TICKS} 刻）。
 * 随后只开局一次，预抽或选定的身份紧接 Wathe 的强制身份
 * 发放（{@link #dealPickedRoles}）。因此开局的每一步（RoleAssigned 道具、词条、身份历史、欢迎词、商店、信件、初始化完成时的
 * 装备）都只看到最终身份，没有任何东西需要收回。
 */
public final class DualSelectService {

    /** The mode id. / 模式 id。 */
    public static final Identifier MODE_ID = SparkDLC.id("dual_role_murder");

    /** GameWorldComponent attempts initialization every tick at full fade. / Wathe 全黑后逐刻尝试开局。 */
    private static final int FULL_FADE_TICKS = 3 * 20;

    private static GameMode mode;

    private DualSelectService() {
    }

    public static void register() {
        mode = WatheGameModes.registerGameMode(MODE_ID, new DualRoleGameMode(MODE_ID));
        PayloadTypeRegistry.playC2S().register(DualRoleChoiceC2SPayload.ID, DualRoleChoiceC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DualRoleChoiceC2SPayload.ID, (payload, context) ->
                pick(context.server()).choose(context.player().getUuid(), payload.index()));
        SlimeRuntimeAccess.registerStartHold(DualSelectService::holdStart);
        ServerTickEvents.END_SERVER_TICK.register(DualSelectService::dropAbandonedPick);
    }

    public static boolean isDualSelectRound(GameWorldComponent game) {
        return mode != null && game.getGameMode() == mode;
    }

    private static boolean boards(GameWorldComponent game) {
        return game.getGameMode() == WatheGameModes.MURDER || isDualSelectRound(game);
    }

    /**
     * Called at the head of every {@code GameFunctions.initializeGame}; returns whether this start attempt is held.
     * 在每次 {@code GameFunctions.initializeGame} 开头调用；返回本次开局尝试是否被按住。
     */
    public static boolean holdStart(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        return game.getGameStatus() == GameWorldComponent.GameStatus.STARTING && game.getFade() >= FULL_FADE_TICKS
                && holdStart(world, null);
    }

    /** The shared lobby supplies its locked roster before the destination starts. / 共享大厅在副本开局前传入锁定名单。 */
    private static boolean holdStart(ServerWorld world, @Nullable List<ServerPlayerEntity> roster) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!boards(game)) {
            return false;
        }
        DualRoleSelectionComponent pick = pick(world.getServer());
        return switch (pick.phase()) {
            case IDLE -> {
                List<ServerPlayerEntity> players = DrawPreview.openingPlayers(world, roster);
                yield players == null || deal(world, game, pick, players);
            }
            case CHOOSING, BOARDING -> {
                if (!world.getRegistryKey().equals(pick.worldKey())) {
                    // A second round elsewhere waits for this opening to finish.
                    // 其他维度的第二局等待本次开场结束。
                    yield true;
                }
                DrawPreview.holdInPlace(roster == null ? world.getPlayers() : roster, pick.anchors());
                if (game.getGameMode() == WatheGameModes.MURDER) {
                    refreshBoarding(world, game, pick, roster);
                }
                yield !pick.countDown(world.getServer().getTicks());
            }
            case READY -> false;
        };
    }

    // Refresh before the shared shot's syncs, never change entrances mid-shot or restart the clock.
    // 在共用站台镜头每次同步前更新名单，不在第一幕中途切换入口，也不重置倒计时。
    private static void refreshBoarding(ServerWorld world, GameWorldComponent game, DualRoleSelectionComponent pick,
                                        @Nullable List<ServerPlayerEntity> roster) {
        int left = pick.ticksLeft() - 1;
        if (left <= 0 || left > DrawPreview.FACTION_TICKS - DrawPreview.ENTRANCE_TICKS || left % 20 != 0) {
            return;
        }
        List<ServerPlayerEntity> players = DrawPreview.readyPlayers(world, roster);
        if (players.isEmpty()) {
            return;
        }
        if (pick.matchesRoster(players)) {
            Map<UUID, Role> forced = new LinkedHashMap<>();
            ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard()).forcedRoles.forEach((role, uuids) ->
                    uuids.forEach(uuid -> forced.put(uuid, role)));
            pick.reconcileLocks(players, forced);
            return;
        }
        DualSelectDraw.Deal deal = DualSelectDraw.preview(world, game, players);
        pick.replaceBoarding(deal.dealt(), deal.boarding());
        pick.anchors().keySet().retainAll(deal.dealt().keySet());
        for (ServerPlayerEntity player : players) {
            pick.anchors().putIfAbsent(player.getUuid(), player.getPos());
        }
    }

    private static boolean deal(ServerWorld world, GameWorldComponent game, DualRoleSelectionComponent pick,
                                List<ServerPlayerEntity> players) {
        if (players.isEmpty()) {
            return false;
        }
        DualSelectDraw.Deal deal = DualSelectDraw.preview(world, game, players);
        Map<UUID, Vec3d> anchors = new LinkedHashMap<>();
        for (ServerPlayerEntity player : players) {
            anchors.put(player.getUuid(), player.getPos());
        }
        if (deal.boarding() != null) {
            pick.board(world, deal.dealt(), deal.boarding(), anchors);
        } else {
            pick.begin(world, deal.offers(), anchors);
        }
        return true;
    }

    /**
     * Deals the picked roles to the players of the held start, right after Wathe's forced roles. A role an admin
     * forced meanwhile wins; a player who joined during the pick is dealt by the draw as usual.
     * 紧接 Wathe 的强制身份之后，把选定的身份发给被按住那次开局的玩家。管理员在此期间强制的身份优先；抉择期间加入的玩家照常由抽取发牌。
     */
    public static void dealPickedRoles(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        DualRoleSelectionComponent pick = readyPick(world, game);
        if (pick == null) {
            return;
        }
        // A late departure can leave every survivor pinned as a civilian. Let Wathe fill the new roster instead.
        // 最后时刻退出可能只剩已锁定的好人，此时让 Wathe 按实际名单重新分配身份和词条。
        if (game.getGameMode() == WatheGameModes.MURDER && !pick.matchesRoster(players)) {
            pick.reset();
            return;
        }
        // A lock can still change after the last sync. Only Wathe's forced seats are occupied at this point.
        // 最后一次同步之后仍可能改锁。此刻身份表里只有 Wathe 的强制身份。
        pick.reconcileLocks(players, game.getRoles());
        for (ServerPlayerEntity player : players) {
            if (game.hasAnyRole(player)) {
                continue;
            }
            Role role = pick.plannedRole(player.getUuid());
            if (role != null) {
                game.addRole(player, role);
            }
        }
        if (pick.boarding() == null) {
            pick.reset();
        }
    }

    /**
     * After pairing but before RoleAssigned, apply the preview's Conscience conversions and release the fixed plan.
     * Only the real roster participates, and a role forced during boarding still wins.
     * 配对之后、RoleAssigned 之前，落实预抽中的善良补偿并交出固定方案。只处理真正开局的名单，登车期间强制的身份仍优先。
     */
    public static @Nullable PlannedRoundTraits takePinnedTraits(ServerWorld world, GameWorldComponent game,
                                                                List<ServerPlayerEntity> players, Set<UUID> forced) {
        DualRoleSelectionComponent pick = readyPick(world, game);
        if (pick == null || pick.boarding() == null) {
            return null;
        }
        DualSelectDraw.Boarding boarding = pick.boarding();
        for (ServerPlayerEntity player : players) {
            UUID uuid = player.getUuid();
            Role role = pick.compensationRole(uuid);
            if (role != null && !forced.contains(uuid)) {
                game.addRole(player, role);
            }
        }
        pick.reset();
        return boarding.traits();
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

    private static @Nullable DualRoleSelectionComponent readyPick(ServerWorld world, GameWorldComponent game) {
        if (DualSelectDraw.isPreviewing() || !boards(game)) {
            return null;
        }
        DualRoleSelectionComponent pick = pick(world.getServer());
        return pick.phase() == DualRoleSelectionComponent.Phase.READY && world.getRegistryKey().equals(pick.worldKey())
                ? pick : null;
    }

    private static DualRoleSelectionComponent pick(MinecraftServer server) {
        return DualRoleSelectionComponent.KEY.get(server.getScoreboard());
    }

    /** Anchors include non-pickers and are cleared on release. / 锚点也包含不参与抉择的玩家，放行开局时清空。 */
    public static boolean holdsPlayer(GameWorldComponent game, ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        DualRoleSelectionComponent pick = pick(world.getServer());
        return boards(game) && world.getRegistryKey().equals(pick.worldKey())
                && pick.anchors().containsKey(player.getUuid());
    }
}
