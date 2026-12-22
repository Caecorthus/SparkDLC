package dev.caecorthus.sparkdlc.round.mapreset;

import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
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
    private static final Pattern NAME = Pattern.compile("BOT\\d{1,3}", Pattern.CASE_INSENSITIVE);
    private static final int TIMEOUT_TICKS = 20 * 15;
    private static final List<Request> pending = new ArrayList<>();
    private static int lastCount;

    // Carpet resolves profiles asynchronously and may return different casing. Match the actual online names.
    // Carpet 异步获取档案，返回的名字大小写可能不同，以实际在线名单确认结果。
    record Request(UUID sender, boolean clear, Set<String> targets, int deadline) {
        int completed(Set<String> online) {
            int done = 0;
            for (String name : targets) if (online.contains(name) != clear) done++;
            return done;
        }
    }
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

    public static void request(MinecraftServer server, UUID sender, boolean clear, int count) {
        if (!available() || server.getOverworld() == null) return;
        Set<String> targets = new HashSet<>();
        if (clear) {
            for (ServerPlayerEntity bot : online(server)) {
                String name = bot.getGameProfile().getName();
                targets.add(name.toUpperCase(Locale.ROOT));
                server.getCommandManager().executeWithPrefix(source(server), killCommand(name));
            }
        } else {
            int wanted = Math.min(MAX_BOTS, count);
            int free = server.getMaxPlayerCount() - server.getCurrentPlayerCount();
            Set<String> joining = new HashSet<>();
            for (Request request : pending) if (!request.clear()) joining.addAll(request.targets());
            joining.removeIf(name -> server.getPlayerManager().getPlayer(name) != null);
            var spawn = MapVariablesWorldComponent.KEY.get(server.getOverworld()).getSpawnPos();
            Vec3d pos = spawn == null ? Vec3d.ofBottomCenter(server.getOverworld().getSpawnPos()) : spawn.pos;
            float yaw = spawn == null ? 0 : spawn.yaw, pitch = spawn == null ? 0 : spawn.pitch;
            for (int i = 1; i <= wanted && targets.size() + joining.size() < free; i++) {
                String name = "BOT" + i;
                if (joining.contains(name) || server.getPlayerManager().getPlayer(name) != null) continue;
                targets.add(name);
                server.getCommandManager().executeWithPrefix(source(server), spawnCommand(name, pos, yaw, pitch));
            }
        }
        pending.add(new Request(sender, clear, targets, server.getTicks() + TIMEOUT_TICKS));
    }

    /** Return true when all open lobby editors need a new count. / 实际人数变化时刷新所有编辑者。 */
    public static boolean poll(MinecraftServer server) {
        if (!available()) return false;
        var players = online(server);
        boolean changed = lastCount != players.size();
        lastCount = players.size();
        if (pending.isEmpty()) return changed;
        Set<String> names = new HashSet<>();
        for (var player : players) names.add(player.getGameProfile().getName().toUpperCase(Locale.ROOT));
        for (var it = pending.iterator(); it.hasNext();) {
            var request = it.next();
            int done = request.completed(names);
            if (done < request.targets().size() && server.getTicks() < request.deadline()) continue;
            it.remove();
            var sender = server.getPlayerManager().getPlayer(request.sender());
            if (sender != null) {
                String key = request.clear() ? "commands.sparkdlc.mapedit.bots.cleared" : "commands.sparkdlc.mapedit.bots.spawned";
                sender.sendMessage(Text.translatable(key, done).formatted(Formatting.YELLOW), true);
            }
            changed = true;
        }
        return changed;
    }

    public static void reset() {
        pending.clear();
        lastCount = 0;
    }

    private static ServerCommandSource source(MinecraftServer server) {
        return server.getCommandSource().withLevel(4).withSilent();
    }
}
