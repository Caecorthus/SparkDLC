package dev.caecorthus.sparkdlc.mapedit;

import net.minecraft.util.math.Vec3d;

/**
 * One spawn point of a room: a position with the yaw and pitch a player placed there keeps. This mirrors
 * {@code RoomConfig.SpawnPoint} of Wathe's datapack configuration ({@code x/y/z/yaw/pitch}); the editor works on
 * this small record so the screen, the pick logic and the NBT tree share one shape.
 * 房间的一个落点：一个位置加上玩家落到此处时保持的朝向。它镜像 Wathe 数据包配置中 {@code RoomConfig.SpawnPoint}
 * 的结构（{@code x/y/z/yaw/pitch}）；编辑器用这个小记录让界面、取点逻辑与 NBT 树共用同一种形态。
 */
public record MapEditSpawnPoint(double x, double y, double z, float yaw, float pitch) {

    public Vec3d pos() {
        return new Vec3d(x, y, z);
    }
}
