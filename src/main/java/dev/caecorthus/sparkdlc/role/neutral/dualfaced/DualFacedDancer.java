package dev.caecorthus.sparkdlc.role.neutral.dualfaced;

import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class DualFacedDancer {
    private static final Set<ServerWorld> FINISHING = new HashSet<>();

    private DualFacedDancer() {}

    public static void register() {
        DancerFeignService.register();
    }

    public static void enter(ServerPlayerEntity dancer) {
        ServerWorld world = dancer.getServerWorld();
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (GameFunctions.isPlayerPlayingAndAlive(player)) {
                EngineerStunnedPlayerComponent.KEY.get(player).freeze(40);
            }
        }
    }

    /** A feigning victim is still a living round participant, including neutral roles. Players the settlement never
     * counts as alive (Stowaway, Black Raven, Schrödinger's Cat, a Ferryman without a Soul Moment: the same
     * {@link SettlementExclusions} the pair's own win uses) need not be feigned.
     * Nor need a Fiend, judged by its raw role whatever its state (dormant, which no hit can feign, in its Fiend
     * Moment, or spent): it never holds up the Dancer's finish, and one the Dancer has not feigned is left alive.
     * 假死者和其他中立职业均计入存活参赛者。结算从不计为存活的玩家（偷渡客、黑羽鸦、薛定谔之猫、没有亡魂时刻的卡戎，即与
     * 影誓搭档胜利相同的 {@link SettlementExclusions}）无需假死。魔人同样无需假死：按原始职业判断，
     * 无论处于何种状态（休眠，任何攻击都无法使其假死；魔人时刻中；或已耗尽），都不会阻止独舞者谢幕；未被独舞者假死的魔人在谢幕后仍存活。 */
    static boolean tryFinish(ServerPlayerEntity dancer) {
        ServerWorld world = dancer.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || FINISHING.contains(world)
                || !DualFacedRoles.is(game.getRole(dancer), DualFacedRoles.DANCER)
                || game.isPlayerDead(dancer.getUuid()) || DancerFeignService.isFeigned(dancer)) {
            return false;
        }
        for (UUID id : game.getRoles().keySet()) {
            if (!id.equals(dancer.getUuid()) && game.hasAnyRole(id) && !game.isPlayerDead(id)
                    && world.getServer().getPlayerManager().getPlayer(id) != null
                    && !SettlementExclusions.isExcluded(game, id)
                    && !FiendParticipation.isFiendRole(game.getRole(id))
                    && !DancerFeignService.heldBy(id, dancer.getUuid())) {
                return false;
            }
        }
        FINISHING.add(world);
        try {
            DancerFeignService.executeVictims(dancer);
            world.playSound(null, dancer.getX(), dancer.getEyeY(), dancer.getZ(), WatheSounds.ITEM_REVOLVER_SHOOT,
                    SoundCategory.PLAYERS, 5.0F, 1.0F);
            DancerFeignService.execute(dancer, dancer, GameConstants.DeathReasons.GUN);
            // This winner is deliberately dead when Wathe writes the row. / 写入胜者行时，舞者已经自尽。
            GameEvents.ON_WIN_DETERMINED.invoker().onWinDetermined(world, game, GameFunctions.WinStatus.NEUTRAL, dancer);
            GameRoundEndComponent.KEY.get(world.getScoreboard()).setRoundEndData(world, dancer.getUuid());
            GameFunctions.stopGame(world);
            return true;
        } finally {
            FINISHING.remove(world);
        }
    }

    /** Runs before ordinary Wathe win selection. A finish stops the round itself and answers with a block so no later
     * listener acts on the stopped round; otherwise {@code null}: a living dancer holds up nobody else's win. A timeout
     * uses the normal result.
     * 先于常规胜负判定。终幕会自行结束本局，并返回阻断以免后续监听器处理已结束的对局；否则返回 {@code null}：存活的
     * 独舞者不会拖住任何其他胜利。时间耗尽沿用正常结算。 */
    public static @Nullable CheckWinCondition.WinResult checkWin(ServerWorld world, GameWorldComponent game,
                                                                 GameFunctions.WinStatus currentStatus) {
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || currentStatus == GameFunctions.WinStatus.TIME) {
            return null;
        }
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            if (DualFacedRoles.is(game.getRole(player), DualFacedRoles.DANCER) && !game.isPlayerDead(player.getUuid())
                    && tryFinish(player)) {
                return CheckWinCondition.WinResult.block();
            }
        }
        return null;
    }
}
