package dev.caecorthus.sparkdlc.item.handcuffs;

import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The one question every lock, renderer and rule asks about Handcuffs: does this player wear them. Both sides, synced
 * state only ({@link HandcuffedComponent}), never a role.
 * 所有锁、渲染与规则对手铐只问这一个问题：这名玩家是否戴着手铐。两端通用，只读同步状态（{@link HandcuffedComponent}），从不读取职业。
 */
public final class Handcuffs {
    private Handcuffs() {
    }

    public static boolean isCuffed(@Nullable PlayerEntity player) {
        return player != null && HandcuffedComponent.KEY.get(player).cuffed();
    }
}
