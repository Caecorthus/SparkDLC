package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The server's door to {@link SackGhostFormComponent}: which of the three forms ({@code REALM}, {@code SHADE},
 * {@code SHROUD}) a player is in. {@link #has} is safe on both sides.
 * 服务端访问 {@link SackGhostFormComponent} 的入口：玩家处于三种形态（{@code REALM}、{@code SHADE}、{@code SHROUD}）中的哪些。
 * {@link #has} 两端可用。
 */
public final class SackGhostForms {
    private SackGhostForms() {
    }

    /** Whether {@code player} has any bit of {@code flag}. / {@code player} 是否带有 {@code flag} 的任一位。 */
    public static boolean has(@Nullable PlayerEntity player, int flag) {
        return player != null && SackGhostFormComponent.KEY.get(player).has(flag);
    }

    /** Whether the player is the realm ghost or the shade: untouchable, unselectable. / 是否处于里世界鬼形态或鬼影。 */
    public static boolean intangible(@Nullable PlayerEntity player) {
        return has(player, SackGhostFormComponent.REALM | SackGhostFormComponent.SHADE);
    }

    /** Sets the bits; true when that changed anything. / 置位；有变化时返回 true。 */
    public static boolean set(ServerPlayerEntity player, int flag) {
        return SackGhostFormComponent.KEY.get(player).set(flag);
    }

    /** Clears the bits; true when that changed anything. / 清除位；有变化时返回 true。 */
    public static boolean clear(ServerPlayerEntity player, int flag) {
        return SackGhostFormComponent.KEY.get(player).clear(flag);
    }

    /** Clears every form. / 清除全部形态。 */
    public static void clearAll(ServerPlayerEntity player) {
        SackGhostFormComponent.KEY.get(player).clear();
    }

    /**
     * Ends a running Shroud early because its holder attacked, was hit or used another art; true when a Shroud was
     * running. The foundation only drops the form flag and the remaining time.
     * 因持有者攻击、受击或使用其他诡物而提前结束进行中的隐身；确有隐身在进行时返回 true。地基只清除形态标记与剩余时间。
     */
    public static boolean breakShroud(ServerPlayerEntity player) {
        SackGhostComponent state = SackGhostComponent.KEY.get(player);
        boolean running = clear(player, SackGhostFormComponent.SHROUD) | state.shroudRemaining() > 0;
        if (!running) {
            return false;
        }
        state.setShroudRemaining(0);
        // Removes the Shroud's Invisibility, starts the Shroud item's 30 s cooldown and tells the holder.
        // 移除隐身诡物施加的隐身效果、开始隐身物品的 30 秒冷却并提示持有者。
        dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtShroud.onEnded(player);
        return true;
    }
}
