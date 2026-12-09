package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.neutral.lonewalker.PlayerStatsBeforeRefugee;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Sack Ghost across the Lone Walker Moment's rewind (the rules of StarRailExpress' own rewind: "a rewind
 * interrupts the realm, keeps the stage and the arts, and never resets cooldowns"). The Moment calls the four steps
 * here; nothing else does.
 * <ul>
 * <li><b>The snapshot</b> ({@link #atCapture}): the role's component is rewound by its NBT like any other (stage,
 * fear, the Shroud flag and the three saved cooldowns). A ghost captured in its realm is captured where an
 * interrupted realm would put it, at its lying body, not where its ghost form roamed. A realm that is open when the
 * Moment opens keeps running.</li>
 * <li><b>Before anybody is put back</b> ({@link #beforeRewind}): every open realm of the world ends as interrupted
 * (body gone, marks dropped, nobody executed) and every shade ends.</li>
 * <li><b>Around each player's restore</b> ({@link #beforeRestore}, {@link #afterRestore}): whatever the role and the
 * arts keep on the player is cleared first (the one cleanup, {@link SackGhostService#reset}), so no form, mark,
 * pressure, freeze or body outlives the rewind; then the snapshot is replayed; then each of the three saved cooldowns
 * (draw, realm, substitute death) is raised to what the ghost had left before the rewind when that is more: a rewind
 * never shortens a cooldown. For a ghost that died during the Moment, "what it had left" is what it had when its
 * component was cleared ({@link #beforeReset}).</li>
 * </ul>
 * So a Sack Ghost comes out of a rewind alive, in no form, with the stage, fear and inventory (arts included) of the
 * snapshot, and is never begun or handed its kit a second time: the replayed component is a started one.
 *
 * 布袋鬼与孤行者时刻的回溯（沿用 StarRailExpress 自身回溯的规则：“回溯会中断里世界，保留阶段与诡物，且绝不重置冷却”）。只有时刻会
 * 调用这里的四个步骤。
 * <ul>
 * <li><b>快照</b>（{@link #atCapture}）：职业组件与其他组件一样按 NBT 回溯（阶段、恐惧、隐身标记与三项保存的冷却）。在里世界中被
 * 拍下的布袋鬼，记录的是里世界被中断时它会回到的位置（躺卧的本体处），而不是鬼形态游荡到的位置。时刻开启时已经开启的里世界继续运行。</li>
 * <li><b>放回任何人之前</b>（{@link #beforeRewind}）：本世界所有开启中的里世界按中断结束（本体消失、标记作废、无人被处决），所有
 * 鬼影结束。</li>
 * <li><b>每名玩家恢复前后</b>（{@link #beforeRestore}、{@link #afterRestore}）：先清掉职业与诡物记在该玩家身上的一切（唯一的清理
 * 入口 {@link SackGhostService#reset}），因此没有形态、标记、压迫、冻结或本体能活过回溯；再回放快照；最后把三项保存的冷却（抽取、
 * 里世界、替死）各自抬到回溯前剩余的数值（若那更大）：回溯绝不缩短冷却。对在时刻中死去的布袋鬼，“剩余的数值”取其组件被清空时
 * 的数值（{@link #beforeReset}）。</li>
 * </ul>
 * 因此布袋鬼在回溯之后存活、不处于任何形态，带着快照中的阶段、恐惧与物品栏（含诡物），也不会被再次启动或再次发放开局物资：回放出
 * 的组件是已启动的。
 */
public final class SackGhostRewind {
    /** The three cooldowns that are saved, and so rewound. / 三项会被保存、因而会被回溯的冷却。 */
    private static final List<SackGhostComponent.Counter> KEPT_COUNTERS = List.of(
            SackGhostComponent.Counter.DRAW_COOLDOWN,
            SackGhostComponent.Counter.REALM_COOLDOWN,
            SackGhostComponent.Counter.ESCAPE_COOLDOWN);

    /**
     * What each ghost had left of {@link #KEPT_COUNTERS} before its component was cleared during a Moment, by
     * player. Server thread only, in memory like the Moment's own snapshots; an entry is dropped when its owner is
     * captured for a new Moment and when a rewind has used it.
     * 每名布袋鬼的组件在时刻中被清空之前，{@link #KEPT_COUNTERS} 各自的剩余值，按玩家存放。仅服务端线程，与时刻自己的快照一样只在
     * 内存中；其主人被新的时刻拍下快照时、以及回溯用掉它之后，条目即被丢弃。
     */
    private static final Map<UUID, int[]> KEPT = new HashMap<>();

    private SackGhostRewind() {
    }

    /**
     * The Moment opens: {@code stats} is what was just captured of {@code player}. Returns it unchanged, except for a
     * ghost in its realm, whose place becomes the one an interrupted realm returns it to.
     * 时刻开启：{@code stats} 是刚为 {@code player} 拍下的快照。原样返回；只有身处里世界的布袋鬼例外，其位置改为里世界被中断时它会
     * 回到的位置。
     */
    public static PlayerStatsBeforeRefugee atCapture(ServerPlayerEntity player, PlayerStatsBeforeRefugee stats) {
        KEPT.remove(player.getUuid());
        Vec3d place = SackGhostRealmService.returnPlace(player);
        if (place == null) {
            return stats;
        }
        return stats.standingAt(place, SackGhostComponent.KEY.get(player).bodyYaw(), 0.0F);
    }

    /**
     * The rewind starts, before any player is put back: every open realm of {@code world} ends as interrupted and
     * every shade ends, so a ghost is moved to its body before its snapshot moves it, and no restored victim is
     * touched afterwards by a realm that ends late.
     * 回溯开始、尚未放回任何玩家之前：{@code world} 中所有开启的里世界按中断结束，所有鬼影结束。这样布袋鬼先回到本体、再被快照移动，
     * 已恢复的受害者也不会被迟一步结束的里世界再碰一次。
     */
    public static void beforeRewind(ServerWorld world) {
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            SackGhostRealmService.end(player, false);
            SackGhostEscape.end(player);
        }
    }

    /**
     * Right before {@code player}'s snapshot is replayed (and before the rewind puts a changed role back, which would
     * begin the role anew): remembers the cooldowns and clears everything the role and the arts keep on the player.
     * 在回放 {@code player} 的快照之前（也在回溯放回已改变的身份之前，那会让职业重新开始）：记下冷却，并清空职业与诡物记在该玩家
     * 身上的一切。
     */
    public static void beforeRestore(ServerPlayerEntity player) {
        keep(player);
        SackGhostService.reset(player);
    }

    /**
     * Right after {@code player}'s snapshot was replayed: a cooldown the rewind would have shortened gets back what
     * was left of it. / 在回放 {@code player} 的快照之后：会被回溯缩短的冷却恢复为此前剩余的数值。
     */
    public static void afterRestore(ServerPlayerEntity player) {
        int[] kept = KEPT.remove(player.getUuid());
        SackGhostComponent state = SackGhostComponent.KEY.get(player);
        if (kept == null || !state.started()) {
            return;
        }
        for (int i = 0; i < kept.length; i++) {
            SackGhostComponent.Counter counter = KEPT_COUNTERS.get(i);
            if (kept[i] > state.get(counter)) {
                state.set(counter, kept[i]);
            }
        }
    }

    /**
     * Called first by {@link SackGhostService#reset}: while a Moment runs in the player's world, what is about to be
     * cleared (a ghost that died, or lost its role, during the Moment) is remembered for the rewind.
     * 由 {@link SackGhostService#reset} 最先调用：玩家所在世界处于时刻中时，把即将被清空的数值（在时刻中死去或失去身份的布袋鬼）
     * 记下来留给回溯。
     */
    static void beforeReset(ServerPlayerEntity player) {
        if (RefugeeComponent.isMomentActive(player.getWorld())) {
            keep(player);
        }
    }

    /** Remembers the larger of what is kept and what the component holds now. / 记下已保留值与组件当前值中较大的一个。 */
    private static void keep(ServerPlayerEntity player) {
        SackGhostComponent state = SackGhostComponent.KEY.get(player);
        if (!state.started()) {
            return;
        }
        int[] kept = KEPT.computeIfAbsent(player.getUuid(), id -> new int[KEPT_COUNTERS.size()]);
        for (int i = 0; i < kept.length; i++) {
            kept[i] = Math.max(kept[i], state.get(KEPT_COUNTERS.get(i)));
        }
    }
}
