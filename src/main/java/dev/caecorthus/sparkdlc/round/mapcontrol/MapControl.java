package dev.caecorthus.sparkdlc.round.mapcontrol;

import dev.caecorthus.sparkdlc.component.MapControlComponent;
import dev.caecorthus.sparkdlc.round.mapreset.VoteParticipation;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.s2c.common.CommonPingS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;

/**
 * Closed and incomplete maps stay out of both public vote lists, including votes already in progress.
 *
 * <p>Wathe keys its registry by the logical map id, but vote entries — and therefore the closed state — carry the
 * registered dimension id, which datapack maps may choose independently. Every entry point here therefore accepts
 * either id: closing normalizes to the dimension id, reads cover the input key, the logical id and the dimension id
 * of every registration sharing it, so closed state written before this normalization (keyed by whatever the
 * administrator typed) keeps applying, and an explicit {@code on} clears it.
 * 已关闭及配置不完整的地图从两份公开投票列表中隐藏，进行中的投票同样适用。
 *
 * <p>Wathe 的注册表以逻辑地图 ID 为键，但投票条目——以及关闭状态——携带的是注册的维度 ID，数据包地图可以让两者不同。
 * 因此这里的每个入口都接受两种 ID：关闭时规范化到维度 ID；读取覆盖输入键、逻辑 ID 以及共享同一维度的每个注册条目的维度 ID，
 * 所以规范化之前（以管理员输入的任意键）写入的关闭状态继续生效，显式的 {@code on} 会清除它。
 */
public final class MapControl {
    // Internal reasons also found in saved votes from older versions. / 内部原因，旧版投票存档里也可能存在。
    public static final String CLOSED_REASON = "sparkdlc.map_closed";
    public static final String INCOMPLETE_REASON = "sparkdlc.map_incomplete";

    /**
     * The unavailable reason for a map that failed to load: its template could not be captured, read or started.
     * It returns to the vote once an administrator's retry or a new publish succeeds. Same no-colon contract as
     * {@link #CLOSED_REASON}.
     * 加载失败的地图的不可用原因：它的模板无法捕获、读取或开局。管理员重试或重新发布成功后回到投票。
     * 与 {@link #CLOSED_REASON} 同样不含冒号。
     */
    public static final String FAILED_REASON = "sparkdlc.map_failed";

    /**
     * The unavailable reason for a map whose template does not exist yet: a legacy map still waiting for, or in,
     * its first capture. It joins the vote by itself once the template is published. Same no-colon contract.
     * 模板尚不存在的地图的不可用原因：仍在等待或正在进行首次捕获的旧地图。模板发布后自行进入投票。同样不含冒号。
     */
    public static final String PREPARING_REASON = "sparkdlc.map_preparing";
    /** A map one of the last rounds was played on, kept out by the lobby's vote rule. / 最近几局用过、被大厅投票规则排除的地图。 */
    public static final String RECENT_REASON = "sparkdlc.map_recent";
    /** A playable map left out because the vote shows fewer candidates. / 因投票只列出部分候选而未入选的可玩地图。 */
    public static final String NOT_DRAWN_REASON = "sparkdlc.map_not_drawn";

    /**
     * The unavailable reason, under the old rounds ({@link LegacyMapMode}), for a map whose own dimension is not
     * loaded: it lives in its published template only, which the old rounds do not use. Same no-colon contract.
     * 旧版开局（{@link LegacyMapMode}）下，自身维度未加载的地图的不可用原因：它只存在于已发布的模板里，而旧版开局不使用模板。
     * 同样不含冒号。
     */
    public static final String OLD_ROUNDS_REASON = "sparkdlc.map_old_rounds";

    /**
     * Whether a map that is NOT closed can host a round right now, installed by the Slime map lifecycle (which
     * owns templates and failures). Returns the unavailable reason, or null when the map may be voted for — also
     * for a map that lifecycle does not know. Not asked under the old rounds, which answer for themselves
     * ({@link LegacyMapMode#voteBlock}).
     * 一张未被关闭的地图此刻能否开局，由 Slime 地图生命周期安装（它拥有模板与失败状态）。返回不可用原因；地图可以被投票时
     * 返回 null——该生命周期不认识的地图也是。旧版开局下不询问它，由旧版开局自己回答（{@link LegacyMapMode#voteBlock}）。
     */
    private static volatile @Nullable BiFunction<MinecraftServer, Identifier, @Nullable String> playabilityGate;

    public static void playabilityGate(BiFunction<MinecraftServer, Identifier, @Nullable String> gate) {
        playabilityGate = gate;
    }

    public static boolean privateReason(@Nullable String reason) {
        return CLOSED_REASON.equals(reason) || INCOMPLETE_REASON.equals(reason);
    }

    private static @Nullable String voteBlock(MinecraftServer server, Identifier dimension) {
        if (isClosed(server, dimension)) return CLOSED_REASON;
        if (LegacyMapMode.enabled(server)) return LegacyMapMode.voteBlock(server, dimension);
        var gate = playabilityGate;
        return gate == null ? null : gate.apply(server, dimension);
    }

    private static boolean hiddenFromVote(MinecraftServer server, MapVotingComponent.UnavailableMapEntry entry) {
        return privateReason(entry.reason()) || privateReason(voteBlock(server, entry.dimensionId()));
    }

    private static boolean hasBlockedCandidate(MinecraftServer server, MapVotingComponent vote) {
        for (var map : vote.getAvailableMaps()) {
            if (voteBlock(server, map.dimensionId()) != null) {
                return true;
            }
        }
        return false;
    }

    private static final Map<ServerPlayNetworkHandler, Integer> PENDING_BALLOTS = new WeakHashMap<>();

    /** Wathe sends only an index. The client answers vanilla ping on its main thread after reading the new list.
     * Wathe 只发送下标。客户端主线程读完新列表后才回复原版 ping，之前发出的票仍属于旧列表。 */
    public static boolean refreshVote(@Nullable MinecraftServer server, MapVotingComponent vote) {
        if (server == null || !vote.isVotingActive()) {
            return false;
        }
        if (!hasBlockedCandidate(server, vote)) {
            if (vote.getUnavailableMaps().removeIf(entry -> hiddenFromVote(server, entry))) {
                vote.sync();
            }
            return false;
        }
        vote.reset();
        vote.startVoting();
        if (vote.isVotingActive()) {
            for (var world : server.getWorlds()) {
                for (ServerPlayerEntity player : world.getPlayers()) {
                    int token = ThreadLocalRandom.current().nextInt();
                    PENDING_BALLOTS.put(player.networkHandler, token);
                    player.networkHandler.sendPacket(new CommonPingS2CPacket(token));
                }
            }
        }
        return true;
    }

    public static void confirmBallot(ServerPlayNetworkHandler handler, int token) {
        PENDING_BALLOTS.remove(handler, token);
    }

    public static boolean staleBallot(@Nullable MinecraftServer server, MapVotingComponent vote, UUID voter) {
        if (server == null || !vote.isVotingActive()) {
            return false;
        }
        if (!PENDING_BALLOTS.isEmpty()) {
            ServerPlayerEntity player = VoteParticipation.resolveOnline(server, voter);
            if (player != null && PENDING_BALLOTS.containsKey(player.networkHandler)) {
                return true;
            }
        }
        return hasBlockedCandidate(server, vote);
    }

    /** A join can sync a saved vote before its first tick. Never modify Wathe's on-disk selection.
     * 玩家可能在首刻前收到存档中的投票。只过滤发出的数据，不改 Wathe 保存的选图。 */
    public static void writeBallot(@Nullable MinecraftServer server, MapVotingComponent vote, RegistryByteBuf buf) {
        NbtCompound data = new NbtCompound();
        if (server != null && vote.isVotingActive() && !hasBlockedCandidate(server, vote)) {
            vote.writeToNbt(data, buf.getRegistryManager());
            data.remove("LastSelectedDimension");
            var unavailable = data.getList("UnavailableMaps", NbtElement.COMPOUND_TYPE);
            var entries = vote.getUnavailableMaps();
            for (int i = entries.size() - 1; i >= 0; i--) {
                if (hiddenFromVote(server, entries.get(i))) {
                    unavailable.remove(i);
                }
            }
        } else {
            data.putInt("SelectedMapIndex", -1);
        }
        buf.writeNbt(data);
    }

    private MapControl() {
    }

    public static MapControlComponent state(MinecraftServer server) {
        return MapControlComponent.KEY.get(server.getScoreboard());
    }

    /**
     * The registry entry {@code map} addresses, whether it is the logical key of a registration or the dimension
     * id of one; null when nothing registered matches. Wathe supports both differing, so either id names the map.
     * {@code map} 指向的注册条目，无论它是注册的逻辑键还是某个注册的维度 ID；没有匹配时为 null。
     * Wathe 允许两者不同，所以两个 ID 都能指认这张地图。
     */
    public static @Nullable MapRegistryEntry entryOf(Identifier map) {
        MapRegistryEntry logical = MapRegistry.getInstance().getMap(map);
        if (logical != null) {
            return logical;
        }
        for (Map.Entry<Identifier, MapRegistryEntry> registration : MapRegistry.getInstance().getMaps().entrySet()) {
            if (registration.getValue().dimensionId().equals(map)) {
                return registration.getValue();
            }
        }
        return null;
    }

    /**
     * Every key under which {@code map}'s closed state may be stored: the key itself, the dimension id of the
     * registration it names, and the logical key of every registration sharing that dimension. Reads and clears use
     * this set; writes use only the dimension id.
     * {@code map} 的关闭状态可能存储其下的全部键：该键本身、它指认的注册的维度 ID，以及共享该维度的每个注册的逻辑键。
     * 读取与清除使用这个集合；写入只使用维度 ID。
     */
    public static Set<Identifier> keysCovering(Identifier map) {
        Set<Identifier> keys = new LinkedHashSet<>();
        keys.add(map);
        MapRegistryEntry entry = entryOf(map);
        if (entry != null) {
            keys.add(entry.dimensionId());
            for (Map.Entry<Identifier, MapRegistryEntry> registration : MapRegistry.getInstance().getMaps().entrySet()) {
                if (registration.getValue().dimensionId().equals(entry.dimensionId())) {
                    keys.add(registration.getKey());
                }
            }
        }
        return keys;
    }

    /**
     * Whether the map {@code map} names is closed, under any of the keys its state may have been written with.
     * 无论状态曾以哪个键写入，{@code map} 指认的地图是否被关闭。
     */
    public static boolean isClosed(MinecraftServer server, Identifier map) {
        MapControlComponent state = state(server);
        if (state.isDisabled(map)) return true;
        var disabled = state.disabledMaps();
        if (disabled.isEmpty()) return false;
        // Vote ticks and outgoing packets check every entry. Resolve disabled aliases without building a key set
        // or scanning the full registry for each map. / 每次投票 tick 和同步都要逐图检查，只解析停用键的别名。
        var registry = MapRegistry.getInstance();
        var logical = registry.getMap(map);
        Identifier dimension = logical == null ? map : logical.dimensionId();
        if (state.isDisabled(dimension)) return true;
        for (Identifier key : disabled) {
            var alias = registry.getMap(key);
            if (alias != null && alias.dimensionId().equals(dimension)) return true;
        }
        return false;
    }

    /**
     * Closes the map {@code map} names: the state is written under the registered dimension id — the key vote
     * entries carry — or, for an unregistered key, under the key itself. Returns whether the state changed.
     * 关闭 {@code map} 指认的地图：状态写在注册的维度 ID 下——投票条目携带的键——未注册的键则写在其自身下。返回状态是否改变。
     */
    public static boolean close(MinecraftServer server, Identifier map) {
        MapRegistryEntry entry = entryOf(map);
        return state(server).setDisabled(entry == null ? map : entry.dimensionId(), true);
    }

    /**
     * Opens the map {@code map} names: every covering key is cleared, so state written under the logical id,
     * the dimension id or a pre-normalization input key all goes away with one explicit {@code on}.
     * Returns whether the state changed.
     * 开启 {@code map} 指认的地图：清除每一个覆盖键，因此以逻辑 ID、维度 ID 或规范化之前的输入键写入的状态
     * 都随一次显式的 {@code on} 消失。返回状态是否改变。
     */
    public static boolean open(MinecraftServer server, Identifier map) {
        MapControlComponent state = state(server);
        boolean changed = false;
        for (Identifier key : keysCovering(map)) {
            changed |= state.setDisabled(key, false);
        }
        return changed;
    }

    /**
     * Wathe has already split the registry by player count. Keep private maps out of both lists before sizing
     * the vote counts, preserving the existing reasons for other maps.
     * Wathe 已按人数分出两份列表。在确定票数数组大小前，从两份列表剔除非公开地图，保留其他地图的原有提示。
     */
    public static void removeClosedMaps(
            MinecraftServer server,
            List<MapVotingComponent.VotingMapEntry> available,
            List<MapVotingComponent.UnavailableMapEntry> unavailable
    ) {
        unavailable.removeIf(entry -> hiddenFromVote(server, entry));
        Iterator<MapVotingComponent.VotingMapEntry> it = available.iterator();
        while (it.hasNext()) {
            MapVotingComponent.VotingMapEntry entry = it.next();
            String reason = voteBlock(server, entry.dimensionId());
            if (reason == null) continue;
            it.remove();
            if (!privateReason(reason)) {
                unavailable.add(new MapVotingComponent.UnavailableMapEntry(
                        entry.dimensionId(), entry.displayName(), reason));
            }
        }
    }

    /**
     * The lobby's vote rules after the closed maps are out: maps of the last {@code avoidRecent} rounds step aside
     * (unless that would leave nothing to vote on), then a random {@code candidates} of the rest stay when there are
     * more. Pure for tests; {@code random} draws the candidates. / 关闭地图移出之后的大厅投票规则：最近 {@code avoidRecent}
     * 局用过的地图让出（若这样会无图可投则保留），其余超过 {@code candidates} 张时随机保留 {@code candidates} 张。
     */
    public static void applyVoteRules(List<MapVotingComponent.VotingMapEntry> available,
                                      List<MapVotingComponent.UnavailableMapEntry> unavailable,
                                      List<Identifier> recent, int candidates, java.util.Random random) {
        if (!recent.isEmpty()) {
            List<MapVotingComponent.VotingMapEntry> kept = new java.util.ArrayList<>();
            List<MapVotingComponent.VotingMapEntry> aside = new java.util.ArrayList<>();
            for (var entry : available) (recent.contains(entry.dimensionId()) ? aside : kept).add(entry);
            if (!kept.isEmpty() && !aside.isEmpty()) {
                available.clear();
                available.addAll(kept);
                for (var entry : aside) unavailable.add(new MapVotingComponent.UnavailableMapEntry(entry.dimensionId(), entry.displayName(), RECENT_REASON));
            }
        }
        if (candidates > 0 && available.size() > candidates) {
            List<MapVotingComponent.VotingMapEntry> shuffled = new java.util.ArrayList<>(available);
            java.util.Collections.shuffle(shuffled, random);
            var drawn = new java.util.HashSet<>(shuffled.subList(0, candidates));
            Iterator<MapVotingComponent.VotingMapEntry> it = available.iterator();
            while (it.hasNext()) {
                var entry = it.next();
                if (drawn.contains(entry)) continue;
                it.remove();
                unavailable.add(new MapVotingComponent.UnavailableMapEntry(entry.dimensionId(), entry.displayName(), NOT_DRAWN_REASON));
            }
        }
    }
}
