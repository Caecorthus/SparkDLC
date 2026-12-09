package dev.caecorthus.sparkdlc.mapedit;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

/**
 * Temporary block corners for one armed area capture. The client owns the target and world binding, and clears
 * these corners whenever the capture completes, is cancelled, or its editing context changes.
 * 一次区域捕获的临时方块角点。客户端负责目标及世界绑定，完成、取消和编辑上下文变更时均释放角点。
 */
public record MapEditSelection(@Nullable BlockPos pos1, @Nullable BlockPos pos2) {

    public static final MapEditSelection EMPTY = new MapEditSelection(null, null);

    public MapEditSelection withPos1(BlockPos pos) {
        return new MapEditSelection(pos.toImmutable(), pos2);
    }

    public MapEditSelection withPos2(BlockPos pos) {
        return new MapEditSelection(pos1, pos.toImmutable());
    }

    /** Both corners as an inclusive block box, or null while either corner is missing. / 两个角组成的闭区间方块盒；缺任一角时为 null。 */
    public @Nullable Box toBox() {
        if (pos1 == null || pos2 == null) {
            return null;
        }
        return new Box(
                Math.min(pos1.getX(), pos2.getX()), Math.min(pos1.getY(), pos2.getY()), Math.min(pos1.getZ(), pos2.getZ()),
                Math.max(pos1.getX(), pos2.getX()) + 1.0, Math.max(pos1.getY(), pos2.getY()) + 1.0,
                Math.max(pos1.getZ(), pos2.getZ()) + 1.0
        );
    }
}
