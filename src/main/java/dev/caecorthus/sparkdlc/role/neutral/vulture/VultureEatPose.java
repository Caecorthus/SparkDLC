package dev.caecorthus.sparkdlc.role.neutral.vulture;

import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Whether a player is held in the eating pose this tick: the Vulture's eat channel runs ({@link VultureEatComponent},
 * known to the server and to the eater's own client, the two sides that compute a player's pose; observers follow
 * vanilla's synced pose). A rider, a sleeper and a spectator keep vanilla's pose. Safe on both sides. Dio's
 * {@code DioFeedPose} model, kept apart so Dio's feed is untouched.
 * 玩家这一刻是否被固定在进食姿势：秃鹫的进食引导正在进行（{@link VultureEatComponent}，服务端与进食者自己的客户端都知道——计算
 * 玩家姿势的正是这两端；旁观者跟随原版同步的姿势）。骑乘者、睡眠者与旁观者保持原版姿势。两端可用。沿用迪奥
 * {@code DioFeedPose} 的模式，但单独实现，迪奥的吸食不受影响。
 */
public final class VultureEatPose {
    private VultureEatPose() {
    }

    public static boolean holds(@Nullable PlayerEntity player) {
        return player != null && VultureEatComponent.KEY.get(player).isEating() && !player.isSpectator()
                && !player.hasVehicle() && !player.isSleeping();
    }
}
