package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.doctor4t.wathe.cca.AutoStartComponent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The shared lobby's round rules at run time ({@link MapRules}, lobby level): loaded with {@code lobby.nbt}, replaced on
 * every lobby save, and pushed into Wathe's auto-start countdown. A rule the lobby never set keeps what the server did
 * before: the countdown Wathe's own command set, its game mode's player threshold, its 30-second vote. The maps the
 * last rounds were played on are kept here too, in memory, for the vote's "avoid recent maps" rule.
 * 运行时的共享大厅对局规则（{@link MapRules} 的大厅级）：随 {@code lobby.nbt} 加载，每次大厅保存后替换，并推入 Wathe 的自动开局
 * 倒计时。大厅从未设置的规则保持服务器原有行为：Wathe 自己指令设置的倒计时、游戏模式的人数门槛、30 秒的投票。最近几局所用的
 * 地图也记录在这里（仅内存），供投票的“避开最近地图”规则使用。
 */
public final class LobbyRules {
    private static final int RECENT_LIMIT = 10;
    private static volatile NbtCompound current = new NbtCompound();
    private static final Deque<Identifier> RECENT = new ArrayDeque<>();

    private LobbyRules() { }

    /** The lobby rules in root shape ({@code MapConfiguration.sparkdlc_rules}); a copy. / 根形状的大厅规则副本。 */
    public static NbtCompound root() { return current.copy(); }

    /** Adopts the rules of a lobby root and applies them. / 采用大厅根中的规则并应用。 */
    public static void adopt(@Nullable MinecraftServer server, NbtCompound lobbyRoot) {
        NbtCompound next = rulesOnly(lobbyRoot);
        boolean minimumChanged = MapRules.get(current, MapRules.Field.MIN_PLAYERS).orElse(-1)
                != MapRules.get(next, MapRules.Field.MIN_PLAYERS).orElse(-1);
        current = next;
        if (server == null) return;
        apply(server);
        if (minimumChanged) dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.refreshAllRegistrations(server);
    }

    /** Only the rules subtree of a lobby root, in root shape. / 只取大厅根中的规则子树（根形状）。 */
    public static NbtCompound rulesOnly(NbtCompound lobbyRoot) {
        NbtCompound result = new NbtCompound();
        NbtCompound configuration = lobbyRoot.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION);
        if (configuration.contains(MapRules.KEY, NbtElement.COMPOUND_TYPE)) {
            NbtCompound wrapper = new NbtCompound();
            wrapper.put(MapRules.KEY, configuration.getCompound(MapRules.KEY).copy());
            result.put(MapEditConfig.KEY_MAP_CONFIGURATION, wrapper);
        }
        return result;
    }

    /**
     * Pushes the auto-start rules into Wathe's countdown and the threshold into the synced lobby component. Rules the
     * lobby never set change nothing. / 把自动开始规则推入 Wathe 倒计时，并把人数门槛推入同步的大厅组件；未设置的规则不做改动。
     */
    public static void apply(MinecraftServer server) {
        if (server.getOverworld() == null) return;
        NbtCompound rules = current;
        OptionalInt enabled = MapRules.get(rules, MapRules.Field.AUTO_START);
        if (enabled.isPresent()) {
            AutoStartComponent autoStart = AutoStartComponent.KEY.get(server.getOverworld());
            int seconds = MapRules.get(rules, MapRules.Field.AUTO_START_SECONDS)
                    .orElse(Math.max(1, autoStart.startTime > 0 ? autoStart.startTime / 20 : 30));
            int start = enabled.getAsInt() == 1 ? seconds * 20 : 0;
            if (autoStart.startTime != start) autoStart.setStartTime(start);
        }
        LobbyMapResetComponent.KEY.get(server.getScoreboard())
                .setAutoStartPlayers(MapRules.get(rules, MapRules.Field.AUTO_START_PLAYERS).orElse(0));
    }

    /** The players an automatic start waits for, or {@code fallback} (the game mode's). / 自动开始所需人数。 */
    public static int autoStartPlayers(int fallback) {
        return MapRules.get(current, MapRules.Field.AUTO_START_PLAYERS).orElse(fallback);
    }

    /** The fewest players a vote needs. / 投票所需最少人数。 */
    public static int minPlayers() {
        return MapRules.get(current, MapRules.Field.MIN_PLAYERS).orElse(MapRules.DEFAULT_MIN_PLAYERS);
    }

    public static int voteTicks() {
        return MapRules.get(current, MapRules.Field.VOTE_SECONDS).orElse(MapRules.DEFAULT_VOTE_SECONDS) * 20;
    }

    public static int voteCandidates() {
        return MapRules.get(current, MapRules.Field.VOTE_CANDIDATES).orElse(0);
    }

    public static int avoidRecent() {
        return MapRules.get(current, MapRules.Field.VOTE_AVOID_RECENT).orElse(0);
    }

    /** A round started on {@code map}. / 一局在 {@code map} 上开始。 */
    public static synchronized void recordRound(Identifier map) {
        RECENT.remove(map);
        RECENT.addFirst(map);
        while (RECENT.size() > RECENT_LIMIT) RECENT.removeLast();
    }

    /** The maps of the last {@code count} rounds, newest first. / 最近 {@code count} 局的地图，最新在前。 */
    public static synchronized List<Identifier> recent(int count) {
        List<Identifier> result = new ArrayList<>();
        for (Identifier map : RECENT) {
            if (result.size() >= count) break;
            result.add(map);
        }
        return result;
    }

    /** Test seam: forget every rule and recent round. / 测试接缝：清除全部规则与最近对局。 */
    public static synchronized void reset() {
        current = new NbtCompound();
        RECENT.clear();
    }
}
