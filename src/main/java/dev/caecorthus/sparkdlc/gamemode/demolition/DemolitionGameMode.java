package dev.caecorthus.sparkdlc.gamemode.demolition;

import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The demolition game mode, {@code sparkdlc:demolition} (owner 2026-12-06): a Wathe mode of its own, played in the
 * team fight's two teams. The class is only Wathe's entry; everything it does is {@link DemolitionService}.
 * 爆破游戏模式 {@code sparkdlc:demolition}（所有者 2026-12-06）：独立的 Wathe 模式，以团队战的两支队伍进行。本类只是 Wathe 的入口；
 * 实际行为都在 {@link DemolitionService}。
 */
public final class DemolitionGameMode extends GameMode {
    public DemolitionGameMode(Identifier identifier) {
        super(identifier, DemolitionRules.DEFAULT_MINUTES, DemolitionRules.MIN_PLAYERS);
    }

    @Override
    public void initializeGame(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        DemolitionService.begin(world, game, players);
    }

    @Override
    public void tickServerGameLoop(ServerWorld world, GameWorldComponent game) {
        DemolitionService.tick(world, game);
    }
}
