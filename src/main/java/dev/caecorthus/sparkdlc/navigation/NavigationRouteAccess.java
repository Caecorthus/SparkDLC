package dev.caecorthus.sparkdlc.navigation;

import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * The lightweight proof that one published route's remaining part is still passable: the exact doorways the walk
 * crosses, each passage keeping the arc interval its body overlaps the doorway and the exact leaf positions it
 * swept. Checking it after a door swing or an inventory change never re-plans and never scans the world route —
 * it walks the route's own doorway list, re-reads every swept leaf's honest {@link NavigationDoorAccess.Passage},
 * and counts the unpaid limited entries against the player's real {@link NavigationKeyBudget} exactly like the
 * query did. 一条已发布路线剩余部分仍可通行的轻量证明：步行真正穿过的门口集合，每次通过携带身体重叠该门口的弧长
 * 区间与真实扫掠到的门扇位置。门开关或背包变化后核对它既不重新规划也不扫描世界路线——只遍历路线自身的门口列表，
 * 重读每扇扫到门扇的诚实通行等级，并把尚未支付的受限进入按玩家真实的钥匙预算计费，与查询当时完全一致。
 *
 * <p>The rules mirror the query word for word. Passability first: an impassable leaf the sweep actually crosses
 * kills the route even when the walker stands inside the doorway, exactly as {@code computeDoorCost} vetoes the
 * edge before any charging rule applies — a paired double door is only as open as the leaf the walk really uses,
 * never as open as its luckier partner. Charging second: entering a canonical doorway costs once however the path
 * crosses its leaves, the highest tier the swept leaves ask; a doorway fully behind the walker — the arc has
 * reached the end of its overlap — is spent business and never counts again; and the doorway the walker's feet
 * actually stand inside charges nothing, the same exemption {@code insideDoorway} grants the search, because the
 * entry was already paid. Arc intervals are edge-granular on purpose: the builder merges one doorway across the
 * contiguous edges whose sweep volumes overlap it, and walking away for a whole edge ends the passage, so
 * wandering back in later is a new entry that pays again, like the real openings would. / 规则逐字复刻查询。通行
 * 权限优先：扫掠实际跨过的不可通行门扇即使步行者正站在门口内也终结路线，正如 computeDoorCost 在任何计费规则之前
 * 先否决那条边——配对双开门的通行性取决于步行真实使用的那扇，绝不是它更幸运的伙伴。计费其次：进入一个规范门口
 * 计费一次，无论路径跨过哪扇门扇，取扫掠门扇中最高的一档；完全走到身后的门口——弧长已达到其重叠末尾——是结清的账，
 * 绝不再计；步行者脚部实际站立其内的门口不计费，与 insideDoorway 给予搜索的豁免相同，因为进入时已经付过费。
 * 弧长区间刻意为边粒度：构建器把同一道门口在连续重叠边之间合并，离开整整一条边即结束这次通过，之后折返重新进入
 * 算新的一次，像真实开门一样重新付费。</p>
 *
 * <p>Optimistic about the unfinished world: a leaf in a chunk that has not loaded yet is skipped rather than
 * condemned, because loading never removes capability — the proof is revalidated when the chunk arrives. Everything
 * else is the real API's own answer, jammed, blasted and key-renamed doors included. / 对未完成的世界保持乐观：尚未加载
 * 区块中的门扇被跳过而不是被定罪，因为加载绝不会削减能力——区块到达时证明会被重新校验。其余一切沿用真实 API 自己的
 * 答案，卡住、炸开与改名换锁的门都在内。</p>
 */
public final class NavigationRouteAccess {
    /** Arc tolerance for interval boundaries: far above float error, far below one sample step. / 区间边界的弧长容差：远高于浮点误差，远低于一个采样步长。 */
    private static final double ARC_EPSILON = 1.0E-4;

    /** One passage through one canonical doorway: the arc span of the overlap plus the exact leaves the walk sweeps. / 一次穿过一道规范门口：重叠的弧长跨度，加上步行真实扫掠的门扇。 */
    private record Passage(long doorway, double startArc, double endArc, List<BlockPos> leaves) {
    }

    private final List<Passage> passages;

    private NavigationRouteAccess(List<Passage> passages) {
        this.passages = passages;
    }

    /**
     * Accumulates the doorways of a route under construction, one edge at a time. {@code doors} are the canonical
     * doorway positions of that edge as {@code Query.doorways} reports them and {@code touchedLeaves} the exact
     * leaf positions of {@code Query.doorLeafPositions}; {@code startArc}/{@code endArc} are the edge's arc bounds
     * measured over its own samples, so later collinear compression of the published polyline never shifts them.
     * Consecutive edges overlapping one doorway merge into a single passage with their leaves unioned; an edge in
     * between without the doorway ends it, and coming back later starts a new one. / 逐边累计构建中路线的门口。
     * doors 是该边规范门口位置（Query.doorways 所报），touchedLeaves 是 Query.doorLeafPositions 的真实门扇位置；
     * startArc/endArc 是按边自身采样测得的弧长边界，因此发布折线后续的共线压缩绝不移动它们。重叠同一道门口的连续边
     * 合并为一次通过、门扇取并集；中间隔了一条不含该门口的边即结束，之后折返则另起一次。
     */
    public static final class Builder {
        private final Map<Long, List<Passage>> intervals = new LinkedHashMap<>();
        private final Map<Long, LinkedHashSet<BlockPos>> leafSets = new LinkedHashMap<>();

        /**
         * The original edge fold, for callers that only know the canonical doorways: the representatives double
         * as the swept leaves, which is exact for single doors and conservative for paired ones.
         * 面向只知道规范门口的调用方的原始折叠：代表位置兼任扫掠门扇——对单扇门精确，对配对双门保守。
         */
        public void include(List<BlockPos> doors, double startArc, double endArc) {
            include(doors, doors, startArc, endArc);
        }

        /**
         * Folds one edge's doorways into the proof. Must be called exactly once per edge, in route order, with
         * contiguous arcs — edges without doors are included with empty lists so a doorway's passage honestly
         * ends where the body stops overlapping it. / 把一条边的门口折进证明。必须沿路线顺序对每条边恰好调用一次，
         * 弧长连续——无门的边也以空列表计入，这样一道门口的通过诚实地结束于身体停止重叠它的地方。
         */
        public void include(List<BlockPos> doors, List<BlockPos> touchedLeaves, double startArc, double endArc) {
            if (!(endArc >= startArc)) {
                throw new IllegalArgumentException("Edge arcs must be ordered");
            }
            // A leaf joins a doorway's passage when it is the canonical leaf, either half of it, or the paired
            // leaf of a double door: pairing places the partner exactly one orthogonally adjacent block away
            // ({@code SmallDoorBlock.getNeighborDoorEntity}), so the horizontal Manhattan distance is at most one
            // and either half sits within one row vertically. Two unrelated doorways adjacent this closely are a
            // pathological layout; over-associating there only mirrors the sweep the query already vetoed on.
            // 门扇在以下情况并入门口的通过：它是规范门扇本身或其任一半，或是双开门的配对门扇——配对把伙伴放在恰好一格
            // 正交相邻处（SmallDoorBlock.getNeighborDoorEntity），因此水平曼哈顿距离至多为一，而上下半各在垂直一行之内。
            // 两道无关门口贴得这么近是病态布局；那里的过度并入只是复刻查询本就已否决的扫掠。
            for (BlockPos door : doors) {
                long canonical = door.toImmutable().asLong();
                int cx = door.getX();
                int cy = door.getY();
                int cz = door.getZ();
                LinkedHashSet<BlockPos> swept = new LinkedHashSet<>();
                for (BlockPos leaf : touchedLeaves) {
                    int horizontal = Math.abs(leaf.getX() - cx) + Math.abs(leaf.getZ() - cz);
                    if (horizontal <= 1 && Math.abs(leaf.getY() - cy) <= 1) {
                        swept.add(leaf.toImmutable());
                    }
                }
                if (swept.isEmpty()) {
                    // A caller that cannot say which leaves were swept still proves the canonical leaf.
                    // 说不出扫到哪些门扇的调用方，至少仍证明规范门扇本身。
                    swept.add(door.toImmutable());
                }
                LinkedHashSet<BlockPos> known = leafSets.computeIfAbsent(canonical, key -> new LinkedHashSet<>());
                known.addAll(swept);
                List<Passage> spans = intervals.computeIfAbsent(canonical, key -> new ArrayList<>());
                if (!spans.isEmpty()) {
                    Passage last = spans.getLast();
                    if (last.endArc() >= startArc - ARC_EPSILON) {
                        spans.set(spans.size() - 1, new Passage(canonical, last.startArc(),
                                Math.max(last.endArc(), endArc), List.copyOf(known)));
                        continue;
                    }
                }
                spans.add(new Passage(canonical, startArc, endArc, List.copyOf(known)));
            }
        }

        /** The finished proof; the builder may keep collecting for a later rebuild. / 完成的证明；构建器仍可继续累计以便之后重建。 */
        public NavigationRouteAccess build() {
            List<Passage> all = new ArrayList<>();
            for (List<Passage> spans : intervals.values()) {
                all.addAll(spans);
            }
            all.sort((a, b) -> Double.compare(a.startArc(), b.startArc()));
            return new NavigationRouteAccess(List.copyOf(all));
        }
    }

    /**
     * Whether the door change at {@code changed} belongs to a doorway of this proof — upper and lower halves and
     * paired double-door leaves all match their shared doorway. The swept leaf positions are matched exactly first,
     * so even a leaf that was just broken away still hits its own passage; then the canonical doorway id of the
     * block now standing there decides, which is how a partner leaf of a wathe double door matches while it stands.
     * A change in an unloaded chunk cannot be inspected and is conservatively not matched — the chunk's arrival
     * revalidates every proof anyway. / 变化位置的门是否属于本证明的某道门口——上下两半与配对双开门的门扇都归入同一道门口。
     * 先精确匹配扫掠到的门扇位置，因此即使一扇门扇刚被破坏消失，其位置仍命中自己的通过；再由当前方块的规范门口 id 判定，
     * Wathe 双开门仍立着的配对门扇由此命中。未加载区块中的变化无法检查，保守地按不匹配处理——区块到达时本就会重新校验
     * 每份证明。
     */
    public boolean containsDoor(ServerWorld world, BlockPos changed) {
        long packed = changed.toImmutable().asLong();
        for (Passage passage : passages) {
            if (passage.doorway() == packed) {
                return true;
            }
            // The canonical position is a doorway's lower leaf: its upper half sits directly above.
            // 规范位置是门口的下半门扇：上半在其正上方。
            if (passage.doorway() == BlockPos.asLong(changed.getX(), changed.getY() - 1, changed.getZ())) {
                return true;
            }
            for (BlockPos leaf : passage.leaves()) {
                if (leaf.asLong() == packed) {
                    return true;
                }
            }
        }
        if (!world.getChunkManager().isChunkLoaded(ChunkSectionPos.getSectionCoord(changed.getX()),
                ChunkSectionPos.getSectionCoord(changed.getZ()))) {
            return false;
        }
        BlockState state = world.getBlockState(changed);
        if (!NavigationDoorAccess.isDoorBlock(state)) {
            return false;
        }
        long doorway = NavigationDoorAccess.doorwayId(world, changed, state);
        for (Passage passage : passages) {
            if (passage.doorway() == doorway) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the player may still honestly walk the rest of the route from {@code currentArc}. Passages whose
     * overlap the arc has fully passed never count at all. For every passage still ahead, each swept leaf answers
     * its real passage tier first — one impassable leaf refuses the route even when the walker stands inside the
     * doorway, exactly like the query vetoing the edge before any charge is discussed. Then charging: free leaves
     * cost nothing, one entry is charged per passage at the highest tier its swept leaves ask, and that entry is
     * only counted when the walker's feet are not already inside the doorway — the same exemption the query
     * grants, because it was paid when the walk crossed in. Rooms and trains accumulate exactly as
     * {@link NavigationKeyBudget#canAfford} decides. A leaf in an unloaded chunk is skipped: loading can only ever
     * add information, so the proof waits for it instead of dying early. / 玩家从 currentArc 起是否仍能诚实走完剩余
     * 路线。弧长已完全越过重叠的通过绝不再计。对仍在前方的每次通过，先让每扇扫到的门扇回答真实通行等级——一扇不可通行
     * 的门扇即使步行者正站在门口内也拒绝路线，正如查询在讨论任何计费之前先否决那条边。然后是计费：免费门扇零消耗，
     * 每次通过按其扫掠门扇所求的最高档计一次进入，且仅当步行者脚部尚未站在该门口内时才计入——与查询给予的豁免相同，
     * 因为穿越进入时已经付过费。房门与列车门完全按 NavigationKeyBudget.canAfford 的判定累计。未加载区块中的门扇被跳过：
     * 加载只会增加信息，因此证明等待它而不是提前死亡。
     */
    public boolean permits(ServerPlayerEntity player, ServerWorld world, double currentArc) {
        long inside = insideDoorway(player, world);
        int rooms = 0;
        int trains = 0;
        for (Passage passage : passages) {
            if (currentArc >= passage.endArc() - ARC_EPSILON) {
                // Fully walked past the overlap: the entry is spent business whatever happens to the door now.
                // 已完全走过重叠区：无论门现在怎样，这次进入都是结清的账。
                continue;
            }
            int rank = 0;
            for (BlockPos leaf : passage.leaves()) {
                if (!world.getChunkManager().isChunkLoaded(ChunkSectionPos.getSectionCoord(leaf.getX()),
                        ChunkSectionPos.getSectionCoord(leaf.getZ()))) {
                    // The chunk is not loaded: unloading cannot remove capability, so wait for it instead of
                    // failing. / 区块未加载：卸载不会削减通行能力，因此等待它而不是失败。
                    continue;
                }
                NavigationDoorAccess.Passage tier = NavigationDoorAccess.passage(player, world, leaf);
                if (tier == NavigationDoorAccess.Passage.IMPASSABLE) {
                    return false;
                }
                if (tier == NavigationDoorAccess.Passage.TRAIN) {
                    rank = Math.max(rank, 2);
                } else if (tier == NavigationDoorAccess.Passage.ROOM) {
                    rank = Math.max(rank, 1);
                }
            }
            if (rank == 0) {
                continue;
            }
            if (passage.doorway() == inside) {
                // Standing inside the doorway: the entry was paid at the crossing, so moving on or out spends
                // nothing — passability above was still answered first. / 正站在门口内：进入在穿越时已经付过费，
                // 继续前进或离开分文不花——但上面的通行权限仍然先行判定。
                continue;
            }
            if (rank == 2) {
                trains++;
            } else {
                rooms++;
            }
        }
        return NavigationKeyBudget.of(player).canAfford(rooms, trains);
    }

    /**
     * The canonical doorway the player's feet actually stand inside, or 0: a door leaf in the foot row or the row
     * directly above, exactly the two rows {@code Query.insideDoorway} inspects for a standing cell.
     * 玩家脚部实际站立所处的规范门口，没有则为 0：脚部所在行或其正上方一行中的门扇，正是 Query.insideDoorway
     * 为站立格检查的两行。
     */
    private static long insideDoorway(ServerPlayerEntity player, ServerWorld world) {
        BlockPos feet = player.getBlockPos();
        if (!world.getChunkManager().isChunkLoaded(ChunkSectionPos.getSectionCoord(feet.getX()),
                ChunkSectionPos.getSectionCoord(feet.getZ()))) {
            return 0L;
        }
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int y = feet.getY(); y <= feet.getY() + 1; y++) {
            cursor.set(feet.getX(), y, feet.getZ());
            BlockState state = world.getBlockState(cursor);
            if (NavigationDoorAccess.isDoorBlock(state)) {
                return NavigationDoorAccess.doorwayId(world, cursor, state);
            }
        }
        return 0L;
    }

    /** The number of distinct doorway passages this proof tracks, for diagnostics. / 本证明跟踪的门口通过次数，供诊断。 */
    public int passageCount() {
        return passages.size();
    }
}
