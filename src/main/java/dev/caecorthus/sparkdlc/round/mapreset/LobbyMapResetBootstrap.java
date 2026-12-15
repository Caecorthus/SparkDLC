package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.MapVotingComponent;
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
            SlimeMaps.start(server);
            var selected = MapVotingComponent.KEY.get(server.getScoreboard()).getLastSelectedDimension();
            if (selected != null) SlimeMaps.selected(server, selected);
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.requestRecheck();
        });
        ServerTickEvents.END_SERVER_TICK.register(SlimeMaps::tick);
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
