package dev.caecorthus.sparkdlc.role.neutral.taotie;

import dev.caecorthus.sparkdlc.health.medical.MedicalSessions;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDazeComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Facade over the daze lock. {@link #isDazed} is side-neutral: on the server it is authoritative, on the client it reads
 * the owner-only synced component (so it is only meaningful for the local player).
 * 眩晕锁的门面。{@link #isDazed} 两端通用：服务端为权威结果；客户端读取只同步给本人的组件（因此只对本地玩家有意义）。
 */
public final class TaotieHeadDaze {
    private TaotieHeadDaze() {
    }

    public static boolean isDazed(PlayerEntity player) {
        return player != null && TaotieHeadDazeComponent.KEY.get(player).getDazeTicks() > 0;
    }

    public static void apply(ServerPlayerEntity player, int ticks) {
        TaotieHeadDazeComponent.KEY.get(player).apply(ticks);
        // The daze blocks starting an item, but a bow-class charge already running would still fire in onStoppedUsing
        // once the use key is let go (as the M1903A4 did until 2026-12-05, when its release stopped firing; its raised
        // scope is simply lowered here now). Cancel the use without a release, as the Control Expert stun does;
        // the cleared using flag syncs, so the client stops too.
        // 眩晕阻止开始使用物品，但已在蓄力的弓类武器在松开使用键时仍会于 onStoppedUsing 中开火（M1903A4 在 2026-12-05
        // 松手不再开火之前即如此；如今这里只是放下它举起的瞄准镜）。因此像控场专
        // 家眩晕一样取消使用而不触发松手；清除后的使用标志会同步，客户端也随之停止。
        if (player.isUsingItem()) {
            player.clearActiveItem();
        }
        // A blade stance outlives the use that raised it, so it is ended whether or not a use is running.
        // 举刀架势比举起它的那次使用活得更久，因此无论是否正在使用物品都要结束它。
        BladeStance.end(player);
        // A medical use from the inventory runs with no item use, so it is interrupted here as well (owner: a stun
        // interrupts a use). / 背包中的医疗使用并不是物品使用，因此同样在这里打断（所有者：眩晕会打断使用）。
        MedicalSessions.interrupt(player);
    }

    public static void clear(PlayerEntity player) {
        TaotieHeadDazeComponent.KEY.get(player).clear();
    }
}
