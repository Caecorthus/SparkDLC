/*
 * Derived from StarRailExpress OraPunchManager and BowenBadgeItem at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.orafist;

import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Side-neutral read of the Ora Fist's hold on the BOUND player (the rusher stays free). Stable seam (the Rope hold's
 * precedent): {@code ControlExpertStun.isStunned} answers true while bound, so the hold reuses the stun's server
 * interaction guards (no item, no block, no attack), its payload deny-list, every role's own stun refusal and the
 * bound player's client key lock; mouse look stays free and none of the Taser's Blindness or Slowness is applied.
 * Server: the authoritative session table. Client: the synced {@link OraFistComponent}.
 * 欧拉一拳对“被绑定”玩家的定身读取，两端通用（出拳方保持自由）。稳定接缝（绳索定身先例）：被绑定期间
 * {@code ControlExpertStun.isStunned} 返回 true，因此定身复用眩晕的服务端交互拦截（不能用物品、方块、攻击）、数据包拦截名单、各职业
 * 自身的眩晕拒绝以及被绑定玩家客户端的按键锁；鼠标视角保持自由，也不会施加电击枪的失明或缓慢。服务端：读取权威会话表。客户端：读取
 * 同步的 {@link OraFistComponent}。
 */
public final class OraFistHold {
    private OraFistHold() {
    }

    /** True for the bound player of a running rush. / 进行中连打的被绑定玩家返回 true。 */
    public static boolean isHeld(@Nullable PlayerEntity player) {
        return side(player) == OraFistComponent.Side.BOUND;
    }

    /** True for the player whose rush is running. / 连打进行中的出拳玩家返回 true。 */
    public static boolean isRushing(@Nullable PlayerEntity player) {
        return side(player) == OraFistComponent.Side.RUSHING;
    }

    static OraFistComponent.Side side(@Nullable PlayerEntity player) {
        if (player == null) {
            return OraFistComponent.Side.NONE;
        }
        if (!player.getWorld().isClient()) {
            return OraFistService.serverSide(player);
        }
        return OraFistComponent.KEY.get(player).side();
    }
}
