package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyMapResetState;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.cca.AutoStartComponent;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds Wathe's auto-start countdown: parked at its start value while no round can start from this world
 * ({@code SlimeMaps.blocksAutoStart}), and at zero while the selected map loads. Runs on both sides: the client ticks
 * its own copy of the countdown between syncs, so it must park it too — the server's answer for the lobby reaches it
 * through {@code LobbyMapResetComponent#isAutoStartHeld}; without that the client's copy would count down past zero
 * while the server stands still.
 * 停住 Wathe 的自动开局倒计时：从这个世界开不了局时（{@code SlimeMaps.blocksAutoStart}）停在起始值，选中的地图加载期间停在零。
 * 两端都会运行：客户端在两次同步之间自行 tick 倒计时副本，因此它也必须停住——服务端对大厅的判断通过
 * {@code LobbyMapResetComponent#isAutoStartHeld} 到达客户端；否则服务端不动时客户端的副本会一路数到零以下。
 */
@Mixin(value = AutoStartComponent.class, remap = false)
public abstract class AutoStartComponentMapResetMixin {
    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$waitForMapReset(CallbackInfo ci) {
        AutoStartComponent autoStart = (AutoStartComponent) (Object) this;
        if (autoStart.world instanceof ServerWorld world) {
            if (!LegacyMapMode.enabled(world) && SlimeMaps.blocksAutoStart(world)) {
                if (autoStart.time != Math.max(0, autoStart.startTime)) autoStart.setTime(Math.max(0, autoStart.startTime));
                ci.cancel();
                return;
            }
        } else if (LobbyMapResetState.autoStartParked(autoStart.world)) {
            // No sync from a client: only the local copy is parked. / 客户端不同步：只停住本地副本。
            autoStart.time = Math.max(0, autoStart.startTime);
            ci.cancel();
            return;
        }
        if (LobbyMapResetState.holdsAutoStart(autoStart.world, autoStart.startTime, autoStart.time)) {
            ci.cancel();
        }
    }

    /**
     * The players the countdown waits for: the lobby rules' threshold when one is set above the game mode's own
     * (synced to both sides through the lobby component), else the game mode's own. / 倒计时等待的人数：大厅规则设置的门槛
     * 高于游戏模式自身的门槛时用它（经大厅组件同步到两端），否则沿用游戏模式自身的门槛。
     */
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "tick()V", at = @At(value = "FIELD",
            target = "Ldev/doctor4t/wathe/api/GameMode;minPlayerCount:I"))
    private int sparkdlc$lobbyAutoStartPlayers(int original) {
        AutoStartComponent autoStart = (AutoStartComponent) (Object) this;
        return dev.caecorthus.sparkdlc.component.LobbyMapResetComponent.KEY.get(autoStart.world.getScoreboard())
                .autoStartThreshold(original);
    }
}
