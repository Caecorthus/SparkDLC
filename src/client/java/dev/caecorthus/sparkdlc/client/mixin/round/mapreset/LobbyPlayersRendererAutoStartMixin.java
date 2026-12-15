package dev.caecorthus.sparkdlc.client.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.doctor4t.wathe.client.gui.LobbyPlayersRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The lobby HUD's "starts at N players" line and its waiting check read the lobby rules' auto-start threshold, synced
 * through the lobby component, when it is above the game mode's own count.
 * 大厅 HUD 的“达到 N 人开始”提示及其等待判断在大厅规则的自动开始人数（经大厅组件同步）高于游戏模式自身人数时读取前者。
 */
@Mixin(value = LobbyPlayersRenderer.class, remap = false)
public abstract class LobbyPlayersRendererAutoStartMixin {
    @ModifyExpressionValue(method = "renderHud", at = @At(value = "FIELD",
            target = "Ldev/doctor4t/wathe/api/GameMode;minPlayerCount:I"))
    private static int sparkdlc$lobbyAutoStartPlayers(int original, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) ClientPlayerEntity player) {
        return LobbyMapResetComponent.KEY.get(player.getWorld().getScoreboard()).autoStartThreshold(original);
    }
}
