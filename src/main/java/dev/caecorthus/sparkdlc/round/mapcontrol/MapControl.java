package dev.caecorthus.sparkdlc.round.mapcontrol;

import dev.caecorthus.sparkdlc.component.MapControlComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

/**
 * Administrator map control: a closed map never enters Wathe's map vote, so it can neither be voted for nor drawn
 * by the roulette, nor picked as the only eligible map. It is listed as unavailable instead, with
 * {@link #CLOSED_REASON}. A change applies from the next vote; a vote already running keeps its list.
 *
 * <p>Wathe keys its registry by the logical map id, but vote entries — and therefore the closed state — carry the
 * registered dimension id, which datapack maps may choose independently. Every entry point here therefore accepts
 * either id: closing normalizes to the dimension id, reads cover the input key, the logical id and the dimension id
 * of every registration sharing it, so closed state written before this normalization (keyed by whatever the
 * administrator typed) keeps applying, and an explicit {@code on} clears it.
 * 管理员地图控制：被关闭的地图不进入 Wathe 的地图投票，因此既不能被投票、不会被轮盘抽中，也不会作为唯一可选地图被直接选中，
 * 而是以 {@link #CLOSED_REASON} 列为不可用。修改从下一次投票开始生效；正在进行的投票保持原列表。
 *
 * <p>Wathe 的注册表以逻辑地图 ID 为键，但投票条目——以及关闭状态——携带的是注册的维度 ID，数据包地图可以让两者不同。
 * 因此这里的每个入口都接受两种 ID：关闭时规范化到维度 ID；读取覆盖输入键、逻辑 ID 以及共享同一维度的每个注册条目的维度 ID，
 * 所以规范化之前（以管理员输入的任意键）写入的关闭状态继续生效，显式的 {@code on} 会清除它。
 */
public final class MapControl {
    /**
     * The unavailable reason Wathe syncs for a closed map. It has no ':' on purpose: Wathe's vote screen reads
     * "min_players:N" / "max_players:N" and shows its generic "unavailable" for anything else, which is what a client
     * without this mod's screen hook sees; this mod's client shows its own line.
     * Wathe 为被关闭地图同步的不可用原因。有意不含 ':'：Wathe 的投票界面只解析 "min_players:N" / "max_players:N"，其余一律显示
     * 通用的“不可用”，未装本模组界面钩子的客户端看到的就是这个；本模组的客户端显示自己的文字。
     */
    public static final String CLOSED_REASON = "sparkdlc.map_closed";

    /**
     * The unavailable reason for a closed map that currently fails the open-validation of the Slime
     * map import (missing template, unloaded source world or incomplete configuration). Same
     * no-colon contract as {@link #CLOSED_REASON}; this mod's client shows its own line.
     * 未通过开启校验的已关闭地图的不可用原因（缺模板、源世界未加载或配置不全）。与 {@link #CLOSED_REASON}
     * 同样不含冒号；本模组客户端显示自己的文字。
     */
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

    /**
     * Override hook for the unavailable reason of a closed map, installed by the Slime map import
     * (which owns the open-validation logic). Returns null when the generic closed reason applies.
     * 已关闭地图不可用原因的覆盖钩子，由 Slime 地图导入安装（它拥有开启校验逻辑）。返回 null 时使用通用关闭原因。
     */
    private static volatile @Nullable BiFunction<MinecraftServer, Identifier, @Nullable String> unavailableOverride;

    public static void unavailableOverride(BiFunction<MinecraftServer, Identifier, @Nullable String> override) {
        unavailableOverride = override;
    }

    /** The reason a closed map shows in the vote list; never null. */
    public static String unavailableReason(MinecraftServer server, Identifier map) {
        BiFunction<MinecraftServer, Identifier, @Nullable String> override = unavailableOverride;
        if (override != null) {
            String reason = override.apply(server, map);
            if (reason != null) {
                return reason;
            }
        }
        return CLOSED_REASON;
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
        if (state.disabledMaps().isEmpty()) {
            return false;
        }
        for (Identifier key : keysCovering(map)) {
            if (state.isDisabled(key)) {
                return true;
            }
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
     * Moves every closed map of a freshly built vote list to the unavailable list, and every map that cannot host
     * a round right now ({@link #playabilityGate}: failed, or without a template yet; under the old rounds
     * {@link LegacyMapMode#voteBlock}: its dimension is not loaded) with it. Called by Wathe's
     * {@code startVoting} after it sorted the registered maps by player count, before it sizes the vote counts.
     * 把刚建好的投票列表中每张被关闭的地图移到不可用列表，此刻无法开局的地图（{@link #playabilityGate}：加载失败或尚无模板；
     * 旧版开局下为 {@link LegacyMapMode#voteBlock}：维度未加载）也一并移走。由 Wathe 的 {@code startVoting} 在按人数分好
     * 已注册地图之后、确定票数数组大小之前调用。
     */
    public static void removeClosedMaps(
            MinecraftServer server,
            List<MapVotingComponent.VotingMapEntry> available,
            List<MapVotingComponent.UnavailableMapEntry> unavailable
    ) {
        BiFunction<MinecraftServer, Identifier, @Nullable String> gate =
                LegacyMapMode.enabled(server) ? LegacyMapMode::voteBlock : playabilityGate;
        if (gate == null && state(server).disabledMaps().isEmpty()) {
            return;
        }
        Iterator<MapVotingComponent.VotingMapEntry> it = available.iterator();
        while (it.hasNext()) {
            MapVotingComponent.VotingMapEntry entry = it.next();
            String reason = isClosed(server, entry.dimensionId()) ? unavailableReason(server, entry.dimensionId())
                    : gate == null ? null : gate.apply(server, entry.dimensionId());
            if (reason != null) {
                it.remove();
                unavailable.add(new MapVotingComponent.UnavailableMapEntry(
                        entry.dimensionId(), entry.displayName(), reason));
            }
        }
        // A map that is also outside its player range keeps Wathe's player-count reason: it is unavailable either way.
        // 同时超出人数范围的地图保留 Wathe 的人数原因：无论如何它都不可用。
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
