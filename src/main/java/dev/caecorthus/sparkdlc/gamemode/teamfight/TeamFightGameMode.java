package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The team fight game mode, {@code sparkdlc:team_fight} (owner 2026-12-05): a Wathe mode of its own, not a murder
 * round, so none of the murder mode's draws, traits, tasks, passive income or win checks run. The class is only
 * Wathe's entry; everything it does is {@link TeamFightService}.
 * 团队战游戏模式 {@code sparkdlc:team_fight}（所有者 2026-12-05）：它是独立的 Wathe 模式而非谋杀局，因此谋杀模式的抽取、词条、任务、
 * 被动收入与胜负判定都不会运行。本类只是 Wathe 的入口；实际行为都在 {@link TeamFightService}。
 */
public final class TeamFightGameMode extends GameMode {
    public TeamFightGameMode(Identifier identifier) {
        super(identifier, TeamFightRules.DEFAULT_MINUTES, TeamFightRules.MIN_PLAYERS);
    }

    @Override
    public void initializeGame(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
        TeamFightService.begin(world, game, players);
    }

    @Override
    public void tickServerGameLoop(ServerWorld world, GameWorldComponent game) {
        TeamFightService.tick(world, game);
    }
}
