package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurLightOutageService;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block.TrainDoorBlock;
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.index.WatheProperties;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * The Soul Moment's 3 s outage of the Charon's current carriage. The lamps go dark under local leases of the shared
 * lamp ledger ({@link SaboteurLightOutageService#darken}), which also restores them: on time, or after an overlapping
 * Wathe blackout or lights sabotage ends, and at the round boundary, unload or server stop. Skipped while a Wathe
 * blackout is already running.
 * 亡魂时刻对卡戎当前车厢的 3 秒熄灯。灯具以共享灯具账本（{@link SaboteurLightOutageService#darken}）的局部租约熄灭，并由它
 * 恢复：按时恢复，或在与之重叠的 Wathe 停电或灯光破坏结束之后恢复，回合边界、卸载与停服时也会恢复。Wathe 停电进行中时跳过。
 */
final class FerrymanCarriageLights {
    static final int OUTAGE_TICKS = 60;
    private static final int HORIZONTAL_LIMIT = 40;
    private static final int VERTICAL_LIMIT = 7;
    private static final int SEARCH_LIMIT = 8_192;

    private FerrymanCarriageLights() {}

    static void start(ServerWorld world, BlockPos origin) {
        if (WorldBlackoutComponent.KEY.get(world).isBlackoutActive()) return;
        List<BlockPos> lights = findCarriageLights(world, origin);
        if (lights.isEmpty()) return;
        SaboteurLightOutageService.darken(world, lights, world.getTime() + OUTAGE_TICKS);
    }

    // Wathe has no live carriage-region registry. Walk the covered interior, stopping at train doors.
    // Wathe 没有运行时车厢区域登记。沿有屋顶的内部空间查找，遇到车厢门停止。
    private static List<BlockPos> findCarriageLights(ServerWorld world, BlockPos origin) {
        List<BlockPos> lights = new ArrayList<>();
        if (!hasCeiling(world, origin)) return lights;
        var queued = new ArrayDeque<BlockPos>();
        Set<BlockPos> seen = new HashSet<>();
        queued.add(origin);
        seen.add(origin);
        while (!queued.isEmpty() && seen.size() < SEARCH_LIMIT) {
            BlockPos pos = queued.removeFirst();
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.offset(direction);
                if (Math.abs(next.getX() - origin.getX()) > HORIZONTAL_LIMIT
                        || Math.abs(next.getZ() - origin.getZ()) > HORIZONTAL_LIMIT
                        || Math.abs(next.getY() - origin.getY()) > VERTICAL_LIMIT
                        || !seen.add(next) || !world.isChunkLoaded(next)) continue;
                BlockState state = world.getBlockState(next);
                if (state.contains(WatheProperties.ACTIVE) && state.contains(Properties.LIT) && state.get(Properties.LIT)) {
                    lights.add(next);
                }
                if (state.getBlock() instanceof TrainDoorBlock || !hasCeiling(world, next)) continue;
                if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof SmallDoorBlock
                        || state.getCollisionShape(world, next).isEmpty()) {
                    queued.addLast(next);
                }
            }
        }
        return lights;
    }

    private static boolean hasCeiling(ServerWorld world, BlockPos pos) {
        for (int height = 1; height <= VERTICAL_LIMIT; height++) {
            BlockPos above = pos.up(height);
            BlockState roof = world.getBlockState(above);
            if (Block.isShapeFullCube(roof.getCollisionShape(world, above))) return true;
        }
        return false;
    }
}
