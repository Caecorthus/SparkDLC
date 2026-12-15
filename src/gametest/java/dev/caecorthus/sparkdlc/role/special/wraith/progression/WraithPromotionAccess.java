package dev.caecorthus.sparkdlc.role.special.wraith.progression;

import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Game tests of other features read what the Wraith promotion queue would do with an admin's promotion lock through
 * this class of the same runtime package.
 * 其他功能的游戏测试通过这个处于同一运行时包中的类，读取冤魂晋升队列会如何对待管理员的晋升锁定。
 */
public final class WraithPromotionAccess {
    private WraithPromotionAccess() {
    }

    /** The forced promotion the queue would apply to this player now, or null. / 队列此刻会对该玩家应用的强制晋升，没有则为 null。 */
    public static @Nullable Identifier forcedPromotion(ServerPlayerEntity player) {
        return WraithPromotionQueue.forcedPromotion(player,
                WitchWorldComponent.KEY.get(player.getServer().getOverworld()));
    }
}
