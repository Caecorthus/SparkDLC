package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The Rain-Prayer Village game mode, {@code sparkdlc:rain_village} (祈雨村, owner 2026-12-13): a Wathe mode of its
 * own, not a murder round and not a team mode of the team fight, so none of their draws, traits, tasks, passive
 * income, truce, zone or win checks run. The class is only Wathe's entry; everything it does is
 * {@link RainVillageService}.
 * 祈雨村游戏模式 {@code sparkdlc:rain_village}（所有者 2026-12-13）：它是独立的 Wathe 模式，既不是谋杀局，也不是建立在团队战之上的
 * 模式，因此二者的抽取、词条、任务、被动收入、非交战时间、缩圈与胜负判定都不会运行。本类只是 Wathe 的入口；实际行为都在
 * {@link RainVillageService}。
 */
public final class RainVillageGameMode extends GameMode {
    public RainVillageGameMode(Identifier identifier) {
        super(identifier, RainVillageRules.DEFAULT_MINUTES, RainVillageRules.MIN_PLAYERS);
    }

    @Override
    public void initializeGame(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        RainVillageService.begin(world, game, players);
    }

    @Override
    public void tickServerGameLoop(ServerWorld world, GameWorldComponent game) {
        RainVillageService.tick(world, game);
    }
}
