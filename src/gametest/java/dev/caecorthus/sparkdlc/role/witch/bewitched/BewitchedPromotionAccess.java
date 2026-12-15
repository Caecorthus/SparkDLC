package dev.caecorthus.sparkdlc.role.witch.bewitched;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Game tests of other features reach the Bewitched promotion itself (package-private: in play only the promotion
 * queue calls it) through this class of the same runtime package.
 * 其他功能的游戏测试通过这个处于同一运行时包中的类调用魔化使晋升本身（包内可见：实际游戏中只有晋升队列会调用它）。
 */
public final class BewitchedPromotionAccess {
    private BewitchedPromotionAccess() {
    }

    /** Promotes a Bewitched now, as the queue does once its tasks are done. / 立即晋升一名魔化使，与队列在其任务完成后所做的相同。 */
    public static void promote(ServerPlayerEntity player) {
        BewitchedPromotionService.promote(player);
    }
}
