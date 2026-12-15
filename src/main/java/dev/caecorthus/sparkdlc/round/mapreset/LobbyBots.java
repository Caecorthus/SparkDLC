package dev.caecorthus.sparkdlc.round.mapreset;

import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Test players for the lobby through Carpet's {@code /player} command, when Carpet is installed: spawn BOT1…BOTn at the
 * lobby's public spawn in survival (so they stand in the ready area and count like players), and remove them again.
 * Only Carpet's own fake players named {@code BOT<n>} are ever removed; a real account with such a name is left alone.
 * 通过 Carpet 的 {@code /player} 指令为大厅提供测试假人（仅在安装 Carpet 时）：在大厅公共出生点以生存模式召唤 BOT1…BOTn
 * （从而站在准备区内、像玩家一样计数），并可再次清除。只会清除 Carpet 自己的、名为 {@code BOT<n>} 的假人；同名真实账号不受影响。
 */
public final class LobbyBots {
    public static final int MAX_BOTS = 50;
    private static final Pattern NAME = Pattern.compile("BOT\\d{1,3}");
    private static final String FAKE_PLAYER = "carpet.patches.EntityPlayerMPFake";

    private LobbyBots() { }

    public static boolean available() {
        return FabricLoader.getInstance().isModLoaded("carpet");
    }

    /** Whether {@code player} is one of these bots: a Carpet fake player named {@code BOT<n>}. / 是否为本功能的假人。 */
    public static boolean isBot(ServerPlayerEntity player) {
        return isBot(player.getClass().getName(), player.getGameProfile().getName());
    }

    static boolean isBot(String className, String name) {
        return FAKE_PLAYER.equals(className) && NAME.matcher(name).matches();
    }

    public static List<ServerPlayerEntity> online(MinecraftServer server) {
        List<ServerPlayerEntity> result = new ArrayList<>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (isBot(player)) result.add(player);
        }
        return result;
    }

    /** The {@code /player} command spawning {@code name} at {@code pos} facing yaw/pitch in survival. / 召唤指令。 */
    static String spawnCommand(String name, Vec3d pos, float yaw, float pitch) {
        return String.format(Locale.ROOT, "player %s spawn at %.3f %.3f %.3f facing %.2f %.2f in minecraft:overworld in survival",
                name, pos.x, pos.y, pos.z, yaw, pitch);
    }

    static String killCommand(String name) {
        return "player " + name + " kill";
    }

    /**
     * Spawns BOT1…BOT{@code count} that are not online yet, never past the server's free slots. Returns how many
     * commands were issued. / 召唤尚未在线的 BOT1…BOT{@code count}，不超过服务器剩余名额；返回发出的指令数。
     */
    public static int spawn(MinecraftServer server, int count) {
        if (!available() || server.getOverworld() == null) return 0;
        int wanted = Math.max(0, Math.min(MAX_BOTS, count));
        int free = Math.max(0, server.getMaxPlayerCount() - server.getCurrentPlayerCount());
        var spawn = MapVariablesWorldComponent.KEY.get(server.getOverworld()).getSpawnPos();
        Vec3d pos = spawn == null ? Vec3d.ofBottomCenter(server.getOverworld().getSpawnPos()) : spawn.pos;
        float yaw = spawn == null ? 0 : spawn.yaw, pitch = spawn == null ? 0 : spawn.pitch;
        int issued = 0;
        for (int i = 1; i <= wanted && issued < free; i++) {
            String name = "BOT" + i;
            if (server.getPlayerManager().getPlayer(name) != null) continue;
            server.getCommandManager().executeWithPrefix(source(server), spawnCommand(name, pos, yaw, pitch));
            issued++;
        }
        return issued;
    }

    /** Removes every online bot; returns how many. / 清除所有在线假人，返回数量。 */
    public static int clear(MinecraftServer server) {
        if (!available()) return 0;
        List<ServerPlayerEntity> bots = online(server);
        for (ServerPlayerEntity bot : bots) {
            server.getCommandManager().executeWithPrefix(source(server), killCommand(bot.getGameProfile().getName()));
        }
        return bots.size();
    }

    private static ServerCommandSource source(MinecraftServer server) {
        return server.getCommandSource().withLevel(4).withSilent();
    }
}
