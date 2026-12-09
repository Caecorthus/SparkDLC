package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The substitute death (替死): one recharging death-saver that turns the Sack Ghost into an untouchable shade for
 * 12 seconds. THE FOUNDATION SHIPS ONLY THE SEAMS the other streams call; the death hook and the shade are the realm
 * stream's.
 * 替死：一次可恢复的保命，使布袋鬼化为 12 秒不可触碰的鬼影。地基只提供其他工作线调用的接缝；死亡钩子与鬼影由里世界部分编写。
 */
public final class SackGhostEscape {
    private SackGhostEscape() {
    }

    /**
     * Whether {@code player} is the shade right now: it cannot attack, draw, cast an art or open the realm. Safe on
     * both sides (reads the form component, which every client receives).
     * {@code player} 此刻是否为鬼影：不能攻击、抽取、施放诡物或开启里世界。两端可用（读取所有客户端都会收到的形态组件）。
     */
    public static boolean inShade(@Nullable PlayerEntity player) {
        return SackGhostForms.has(player, SackGhostFormComponent.SHADE);
    }

    /**
     * Called by the role's ticker once per unpaused tick for a living Sack Ghost, before the realm's upkeep: counts
     * the recharge and the shade down and ends the shade.
     * 由职业计时器对存活的布袋鬼每个未暂停刻调用一次，先于里世界维护：给恢复时间与鬼影倒数，并结束鬼影。
     */
    public static void tick(ServerPlayerEntity ghost, SackGhostComponent state) {
        // realm stream / 里世界部分
    }

    /**
     * Drops a running shade at once (role lost, death, round end); does not touch the recharge.
     * 立即解除进行中的鬼影（失去身份、死亡、回合结束）；不改变恢复时间。
     */
    public static void end(ServerPlayerEntity ghost) {
        // realm stream / 里世界部分
    }
}
