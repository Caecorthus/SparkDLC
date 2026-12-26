package dev.caecorthus.sparkdlc.client.role.civilian.attendant.flashlight;

import dev.caecorthus.sparkdlc.role.civilian.attendant.FlashlightBeamGeometry;
import dev.caecorthus.sparkdlc.role.civilian.attendant.FlashlightBeamRules;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * One lit flashlight as seen by this client for the current frame. Origin and direction are frame-interpolated
 * world coordinates; {@code rayMap} carries the latest tick's occlusion grid, or null before its first cast.
 * 当前帧本客户端看到的一支已开启手电筒。origin 与 direction 为逐帧插值的世界坐标；
 * {@code rayMap} 为最近一个 tick 的遮挡网格，首次投射前为 null。
 *
 * @param cameraAnchored true when the light sits exactly at the camera (local player, first person): every surface
 *                       the camera sees is lit, so receivers skip the shadow test. / 光源与相机重合（本地玩家第一人称）时为
 *                       true：相机可见的表面都被照亮，因此受光面跳过阴影测试。
 */
public record FlashlightLight(
        int ownerEntityId,
        Vec3d origin,
        Vec3d direction,
        boolean cameraAnchored,
        @Nullable FlashlightRayMap rayMap
) {
    /**
     * At close range the beam can hit a shoulder yet miss every point on the player's axis. Shift the ray into the
     * tick box's frame; interval[0] is the distance to the rendered surface, where the occlusion test must stop.
     * 近距离光束可能照到肩膀却错过中轴上的所有点。将射线平移到 tick 碰撞箱的坐标系，遮挡检测只到绘制表面距离 interval[0]。
     */
    int directPlayerLight(Box box, double offsetX, double offsetY, double offsetZ, double[] interval) {
        if (!FlashlightBeamGeometry.rayBox(origin.x - offsetX, origin.y - offsetY, origin.z - offsetZ,
                direction.x, direction.y, direction.z, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ,
                interval)) {
            return 0;
        }
        return FlashlightBeamRules.entityBlockLight(FlashlightBeamRules.intensity(1.0, interval[0]));
    }
}
