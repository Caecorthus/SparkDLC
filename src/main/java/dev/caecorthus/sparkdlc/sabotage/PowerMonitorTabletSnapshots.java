package dev.caecorthus.sparkdlc.sabotage;

import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.block.JunctionBoxBlock;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The tablet's power monitor (配电监控) for a viewer holding {@code TabletFeature.POWER_MONITOR}: the Conductor watches
 * whether the lights and the engine run and what every wired junction box looks like (owner 2026-12-09).
 * 拥有 TabletFeature.POWER_MONITOR 的查看者看到的平板配电监控：列车长查看灯光与动力是否正常，以及每个已接线的接线箱的样子
 * （所有者 2026-12-09）。
 *
 * <p>Everything here is what any player standing at the fixture could see: a box's look is its blockstate, a blackout
 * and a halted train are public. Nothing killer-private is read: no actor, no unlock, arming or cooldown timer, no
 * sabotage log.
 * 这里的一切都是任何站在设施前的玩家能看到的：箱子的样子就是它的方块状态，熄灯和停驶人人可见。不读取任何杀手私有的内容：
 * 没有操作者，没有解锁、准备或冷却计时，没有破坏日志。</p>
 */
public final class PowerMonitorTabletSnapshots {
    /** Boxes are numbered in position order, so a box keeps its number for the whole round. / 箱子按位置顺序编号，整局保持同一编号。 */
    private static final Comparator<BlockPos> BY_POSITION = Comparator.comparingInt(BlockPos::getX)
            .thenComparingInt(BlockPos::getZ)
            .thenComparingInt(BlockPos::getY);

    private PowerMonitorTabletSnapshots() {
    }

    /**
     * Power-monitor access. {@code realRole} must be the real round role, never a disguise; the only disguise that
     * grants it is a Coroner currently disguised as the Conductor (the Attendant door monitor's rule; a Black Raven's
     * disguise gets nothing). The holder must be playing and alive.
     * 配电监控权限。realRole 必须是真实局内身份而非伪装；唯一能获得它的伪装是当前伪装成列车长的验尸官（与乘务员房门监控同一规则；
     * 黑鸦的伪装什么都得不到）。持有者必须在局内且存活。
     */
    public static boolean hasPowerMonitor(@Nullable Role realRole, boolean coronerConductorDisguise,
                                          boolean playingAndAlive) {
        return playingAndAlive && (NoellesRoleIds.isConductor(realRole) || coronerConductorDisguise);
    }

    /**
     * The page, the same for every viewer: the lights card, the engine card (only on a map with engine units), then one
     * row per junction box wired to one of those circuits, numbered from 1 within its circuit. Empty until the round's
     * map has been scanned. The lights card also reads Wathe's own blackout, which is no sabotage outage.
     * 页面内容，对每个查看者都相同：灯光卡片、动力卡片（仅在有动力装置的地图上），然后是接入这两条线路的每个接线箱各一行，
     * 在各自线路内从 1 开始编号。本局地图扫描完成前为空。灯光卡片也读取 Wathe 自己的熄灯（它不是破坏造成的熄灯）。
     */
    public static List<TabletSnapshot.PowerRow> rows(ServerWorld world) {
        SabotageWorldComponent sabotage = SabotageWorldComponent.KEY.get(world);
        if (!sabotage.isMapReady()) {
            return List.of();
        }
        boolean engineOnMap = SabotageType.ENGINE.availableOn(sabotage.hasEngineUnits());
        List<TabletSnapshot.PowerRow> rows = new ArrayList<>();
        rows.add(TabletSnapshot.PowerRow.system(SabotageType.LIGHTS.wire(), lightsOut(world, sabotage)
                ? TabletSnapshot.PowerRow.LIGHTS_OUT : TabletSnapshot.PowerRow.NORMAL));
        if (engineOnMap) {
            // 0 = running, else the EnginePhase wire. / 0 为正常，否则为 EnginePhase 的 wire 值。
            rows.add(TabletSnapshot.PowerRow.system(SabotageType.ENGINE.wire(),
                    EnginePhase.wireOf(sabotage.enginePhase(world.getTime()))));
        }
        List<BlockPos> boxes = new ArrayList<>(sabotage.junctionBoxes());
        boxes.sort(BY_POSITION);
        for (SabotageType type : SabotageType.values()) {
            if (!type.availableOn(sabotage.hasEngineUnits())) {
                // Engine boxes do nothing on a map without engine units. / 没有动力装置的地图上，动力接线箱不起作用。
                continue;
            }
            int index = 0;
            for (BlockPos pos : boxes) {
                BlockState box = world.getBlockState(pos);
                if (!box.isOf(SparkDlcBlocks.junctionBox()) || JunctionBoxBlock.typeOf(box) != type) {
                    continue;
                }
                rows.add(TabletSnapshot.PowerRow.box(type.wire(), ++index, switch (box.get(JunctionBoxBlock.STATE)) {
                    case CLOSED -> TabletSnapshot.PowerRow.NORMAL;
                    case BROKEN -> TabletSnapshot.PowerRow.BOX_BROKEN;
                    case HACKED -> TabletSnapshot.PowerRow.BOX_HACKED;
                }));
            }
        }
        return rows;
    }

    /** A lights sabotage, or Wathe's own blackout. / 灯光破坏，或 Wathe 自己的熄灯。 */
    private static boolean lightsOut(ServerWorld world, SabotageWorldComponent sabotage) {
        SabotageWorldComponent.Outage outage = sabotage.outage();
        return (outage != null && outage.type() == SabotageType.LIGHTS)
                || WorldBlackoutComponent.KEY.get(world).isBlackoutActive();
    }
}
