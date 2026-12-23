package dev.caecorthus.sparkdlc.gamemode;

import dev.caecorthus.sparkdlc.mixin.wathe.GameFunctionsAccessor;
import dev.caecorthus.sparkdlc.round.mapreset.OpeningPositions;
import dev.caecorthus.sparkdlc.trait.api.PlannedRoundTraits;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.AutoStartComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Wathe's synchronous preview never grants equipment or records history. Ordinary rounds and self select pin
 * traits here; a dual deal with a genuine choice waits for the final role. The world is restored before returning.
 * 同步预抽不发装备、不计历史。普通局和自选在这里预定词条，确实有选项的双选等待最终身份。返回前还原世界。
 */
public final class DrawPreview {
    /** Both shots finish before the actual deal or either pick clock. / 两幕在正式发牌或开始选角计时前播完。 */
    public static final int FACTION_TICKS = 15 * 20;
    public static final int ENTRANCE_TICKS = 8 * 20;

    private static boolean previewing;
    private static boolean plansTraits;
    private static @Nullable PlannedRoundTraits plannedTraits;

    private DrawPreview() {
    }

    /** Wathe looks up forced players only in the destination and then clears the locks, even before transfer.
     * Wathe 只在目标世界查找强制身份的玩家，随后清空锁定，即使预抽时名单仍在大厅。 */
    public static void assignLobbyLocks(ScoreboardRoleSelectorComponent selector, ServerWorld destination,
                                        GameWorldComponent game, List<ServerPlayerEntity> players) {
        if (!previewing || selector.forcedRoles.isEmpty()) {
            return;
        }
        for (ServerPlayerEntity player : players) {
            if (player.getServerWorld() != destination) {
                Role role = selector.getForcedRoleForPlayer(player.getUuid());
                if (role != null) {
                    game.addRole(player, role);
                }
            }
        }
    }

    /** Only same-world rounds read the live ready area. / 只有同世界开局才实时读取准备区。 */
    public static List<ServerPlayerEntity> readyPlayers(ServerWorld world, @Nullable List<ServerPlayerEntity> roster) {
        return roster == null ? GameFunctionsAccessor.sparkdlc$getReadyPlayerList(world) : new ArrayList<>(roster);
    }

    /** A null result cancels this initialization. Shared lobbies already reserved the waiting positions.
     * 返回 null 表示本次初始化已取消。共享大厅已提前预留等候位置。
     */
    public static @Nullable List<ServerPlayerEntity> openingPlayers(ServerWorld world,
                                                                   @Nullable List<ServerPlayerEntity> roster) {
        List<ServerPlayerEntity> players = readyPlayers(world, roster);
        if (roster != null || OpeningPositions.separateWaiting(world, players)) {
            return players;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        game.setFade(0);
        game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        AutoStartComponent.KEY.get(world).reset();
        Text message = Text.translatable("message.sparkdlc.slime_map.not_enough_space");
        for (ServerPlayerEntity player : players) {
            player.sendMessage(message, false);
        }
        return null;
    }

    /** Anchors belong to the waiting players, not the map used for the draw. / 锚点属于等候的玩家，而非用于预抽的地图。 */
    public static void holdInPlace(List<ServerPlayerEntity> players, Map<UUID, Vec3d> anchors) {
        for (ServerPlayerEntity player : players) {
            Vec3d anchor = anchors.get(player.getUuid());
            if (anchor != null && player.getPos().squaredDistanceTo(anchor) > 0.01D) {
                player.requestTeleport(anchor.x, anchor.y, anchor.z);
                player.setVelocity(Vec3d.ZERO);
                player.velocityModified = true;
            }
        }
    }

    /**
     * Whether the role draw now running is a preview, whose hand-out steps must not run. Read by the draw's seams in
     * Wathe and by the trait plan.
     * 当前运行的身份抽取是否为预览（其发放步骤不得运行）。由 Wathe 抽取中的接缝与词条规划读取。
     */
    public static boolean isPreviewing() {
        return previewing;
    }

    /**
     * Whether the running preview wants the round's traits planned (ahead of the round, nothing committed).
     * 正在运行的预览是否需要规划本局词条（提前制定，不提交任何东西）。
     */
    public static boolean plansTraits() {
        return previewing && plansTraits;
    }

    /** The trait feature hands the plan it made for the running preview. / 词条功能交出它为正在运行的预览制定的方案。 */
    public static void keepPlannedTraits(PlannedRoundTraits plan) {
        if (plansTraits()) {
            plannedTraits = plan;
        }
    }

    /** Inside a preview that plans traits: the plan, once the draw has reached the trait step. / 在规划词条的预览内部：抽取到达词条步骤之后的方案。 */
    public static @Nullable PlannedRoundTraits plannedTraits() {
        return plannedTraits;
    }

    /**
     * Runs {@code preview} with the flag up. The caller restores what the draw wrote (role map, game profiles, forced
     * roles) before it returns from {@code preview} or right after this call.
     * 在标记开启期间运行 {@code preview}。调用方负责在 {@code preview} 返回之前或本调用结束后立即恢复抽取写入的内容（身份表、
     * 对局档案、强制身份）。
     */
    public static <T> T run(boolean withTraitPlan, Supplier<T> preview) {
        if (previewing) {
            throw new IllegalStateException("A preview draw is already running");
        }
        previewing = true;
        plansTraits = withTraitPlan;
        plannedTraits = null;
        try {
            return preview.get();
        } finally {
            previewing = false;
            plansTraits = false;
            plannedTraits = null;
        }
    }
}
