package dev.caecorthus.sparkdlc.role.killer.dio;

import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Whether a player is held in the feeding pose this tick: Dio's feed channel runs ({@link DioComponent}, known to the
 * server and to the feeder's own client, the two sides that compute a player's pose; observers follow vanilla's synced
 * pose). A rider, a sleeper and a spectator keep vanilla's pose. Safe on both sides.
 * 玩家这一刻是否被固定在吸食姿势：迪奥的吸食引导正在进行（{@link DioComponent}，服务端与吸食者自己的客户端都知道——计算玩家姿势的
 * 正是这两端；旁观者跟随原版同步的姿势）。骑乘者、睡眠者与旁观者保持原版姿势。两端可用。
 */
public final class DioFeedPose {
    private DioFeedPose() {
    }

    public static boolean holds(@Nullable PlayerEntity player) {
        return player != null && DioComponent.KEY.get(player).isFeeding() && !player.isSpectator()
                && !player.hasVehicle() && !player.isSleeping();
    }
}
