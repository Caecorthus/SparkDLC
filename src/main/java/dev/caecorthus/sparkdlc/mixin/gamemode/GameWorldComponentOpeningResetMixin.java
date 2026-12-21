package dev.caecorthus.sparkdlc.mixin.gamemode;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wathe's idle sweep also runs during STARTING. The lobby's ready area can overlap its play area. Skip only that
 * reset for held players, leaving start retries and explicit resets (including an aborted start) alone.
 * Wathe 的空闲清理在 STARTING 期间也会执行，大厅的准备区可能与游玩区重叠。只为等待开局的玩家跳过这次重置，
 * 不影响开局重试和主动重置（包括开局失败后的清理）。
 */
@Mixin(value = GameWorldComponent.class, remap = false)
public abstract class GameWorldComponentOpeningResetMixin {
    @WrapWithCondition(method = "serverTick()V", at = @At(value = "INVOKE",
            target = "Ldev/doctor4t/wathe/game/GameFunctions;resetPlayer(Lnet/minecraft/server/network/ServerPlayerEntity;)V"),
            allow = 1)
    private boolean sparkdlc$resetUnlessHeldForOpening(ServerPlayerEntity player) {
        GameWorldComponent game = (GameWorldComponent) (Object) this;
        return game.getGameStatus() != GameWorldComponent.GameStatus.STARTING
                || !(SlimeMaps.boardingInLobby(player) || DualSelectService.holdsPlayer(game, player)
                || SelfSelectService.holdsPlayer(game, player));
    }
}
