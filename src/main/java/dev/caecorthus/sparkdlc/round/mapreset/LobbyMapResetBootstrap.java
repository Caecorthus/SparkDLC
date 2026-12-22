package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.api.event.GameEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

/**
 * Wires Slime migration, arena preparation and disposal to native server and round events.
 * 将 Slime 首启迁移、副本准备与回收接入原生服务端和对局生命周期。
 */
public final class LobbyMapResetBootstrap {
    private static boolean registered;

    private LobbyMapResetBootstrap() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Crash leftovers go first, before anything opens a template or a map copy. / 崩溃残留最先清理，早于任何模板或副本被打开。
        ServerLifecycleEvents.SERVER_STARTING.register(
                dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeStorageLifecycle::starting);
        ServerLifecycleEvents.SERVER_STARTING.register(
                dev.caecorthus.sparkdlc.round.mapreset.slime.SourceMapRetirement::executePendingPreBoot);
        ServerLifecycleEvents.SERVER_STOPPED.register(
                dev.caecorthus.sparkdlc.round.mapreset.slime.SourceMapRetirement::executePendingPostShutdown);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            // The lobby and legacy maps share the server difficulty. Native copies have their own level properties.
            // 大厅与旧版地图共享存档难度，原生副本独立设置。
            server.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
            if (dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode.enabled(server)) {
                // Old rounds: the Slime pipeline stays unstarted and the countdown is not parked by it.
                // 旧版开局：Slime 流程不启动，倒计时也不被它停住。
                dev.caecorthus.sparkdlc.component.LobbyMapResetComponent.KEY.get(server.getScoreboard()).setAutoStartHeld(false);
                // Heal a ready area the new lobby had cleared before this world switched to the old rounds.
                // 修复这个世界切回旧版之前被新版大厅清空的准备区。
                SharedLobbyConfig.restoreOverworldLobby(server);
                return;
            }
            SlimeMaps.resume(server);
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.requestRecheck();
        });
        ServerTickEvents.END_SERVER_TICK.register(SlimeMaps::tick);
        LobbyEffects.register();
        // The old rounds' own reset job ticks only while the old-rounds switch is on. / 旧版重置任务只在旧版开关打开时推进。
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode.enabled(server)) {
                LobbyMapReset.tick(server);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LobbyMapReset.clear());
        ServerLifecycleEvents.BEFORE_SAVE.register(SharedLobbyConfig::beforeSave);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> SlimeMaps.joined(handler.player));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> SlimeMaps.finalized(world));
        ServerLifecycleEvents.SERVER_STOPPING.register(SlimeMaps::stop);
        // The environment snapshot sync rides the same lifecycle: its listeners key on live worlds and
        // players only, so registration order against SlimeMaps does not matter. / 环境快照同步挂在同一
        // 生命周期上：其监听器只以活动世界与玩家为键，因此相对 SlimeMaps 的注册顺序无所谓。
        dev.caecorthus.sparkdlc.mapedit.MapEnvironmentService.register();
        // World keys are shared by every singleplayer save. / 所有单人存档共用同一组世界键。
        ServerLifecycleEvents.SERVER_STOPPED.register(SlimeMaps::clear);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LobbyRules.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(
                dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeStorageLifecycle::stopped);
    }
}
