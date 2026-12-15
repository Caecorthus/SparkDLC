package dev.caecorthus.sparkdlc.compat.tacz;

import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import java.util.Set;

/**
 * The game modes whose rounds forbid TACZ Refabricated's prone position, its crawl (owner 2026-12-07: no prone in
 * murder mode, nor in the demolition mode once its id is known). The dual-select and self-select modes are murder
 * with a role pick, so they are listed too. A round counts from the moment it starts until it is reset, whatever its
 * phase; the lobby between rounds is free. Nothing is said to the player: the key is simply dead, as on a static rope.
 *
 * <p>Both sides read the same rule ({@link #forbidsCrawl}): the owner's client refuses the key and stands a prone
 * player up ({@code client.compat.tacz.TaczLocalCrawl}, {@code TaczLocalPlayerCrawlMixin}); the server, the authority,
 * ends every player's crawl at the start of each tick of such a round ({@link #register}).</p>
 *
 * 对局中禁止使用 TACZ Refabricated 趴下（它的 crawl）的游戏模式（所有者 2026-12-07：谋杀模式不能趴下，爆破模式在知道它的 id
 * 后同样加入）。双选模式与自选模式就是带选职业的谋杀模式，因此一并列入。对局从开始到重置为止都算，不论处于哪个阶段；两局之间的大厅不受
 * 限制。不给玩家任何提示：按键直接无效，与静力绳上相同。
 *
 * <p>双端读取同一条规则（{@link #forbidsCrawl}）：玩家本人的客户端拒绝按键并让已趴下的玩家起身（{@code client.compat.tacz.
 * TaczLocalCrawl}、{@code TaczLocalPlayerCrawlMixin}）；服务端作为权威，在此类对局的每个刻开始时结束所有玩家的趴下
 * （{@link #register}）。</p>
 */
public final class TaczCrawlModes {
    // Add the demolition mode's id here when it exists. / 爆破模式存在后把它的 id 加到这里。
    private static final Set<Identifier> NO_CRAWL = Set.of(WatheGameModes.MURDER_ID, DualSelectService.MODE_ID,
            SelfSelectService.MODE_ID);

    private TaczCrawlModes() {
    }

    /**
     * Whether the world is in a round of a mode that forbids TACZ's crawl. Either side; reads Wathe's synced round.
     * 该世界是否正处于禁止 TACZ 趴下的模式的对局中。双端可用；读取 Wathe 同步的对局状态。
     */
    public static boolean forbidsCrawl(World world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GameMode mode = game.getGameMode();
        return game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE
                && mode != null && NO_CRAWL.contains(mode.identifier);
    }

    /**
     * Ends every player's TACZ crawl at the start of each server tick of such a round, before the players' own ticks
     * could put a crawl asked for between ticks into the swimming pose (as the static rope does). Nothing is
     * registered without TACZ.
     * 在此类对局的每个服务端刻开始时结束所有玩家的 TACZ 趴下，赶在玩家自身的 tick 把两刻之间请求的趴下变成游泳姿态之前
     * （与静力绳的做法相同）。没有 TACZ 时什么都不注册。
     */
    public static void register() {
        if (!FabricLoader.getInstance().isModLoaded(TaczCrawlControl.MOD_ID)) {
            return;
        }
        ServerTickEvents.START_SERVER_TICK.register(TaczCrawlModes::standUp);
    }

    private static void standUp(MinecraftServer server) {
        for (ServerWorld world : server.getWorlds()) {
            if (world.getPlayers().isEmpty() || !forbidsCrawl(world)) {
                continue;
            }
            for (ServerPlayerEntity player : world.getPlayers()) {
                TaczCrawlControl.stop(player);
            }
        }
    }
}
