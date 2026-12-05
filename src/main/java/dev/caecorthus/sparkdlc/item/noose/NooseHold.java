package dev.caecorthus.sparkdlc.item.noose;

import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Side-neutral read of the Noose hold: a hanged player rides its {@link NooseEntity}, and the passenger link is synced
 * to every client, so both sides answer the same way without a component. Stable seam (Rope strangle precedent):
 * {@code ControlExpertStun.isStunned} answers true while held, so the stun's server interaction guards, its payload
 * deny-list, every role's own stun refusal and the owner's client key lock apply to the victim; mouse look stays free
 * and none of the Taser's Blindness or Slowness is applied. Voice is muted separately ({@link NooseService#isHanged}).
 * 套绳定身的两端通用读取：被吊住的玩家骑乘在 {@link NooseEntity} 上，乘客关系会同步给所有客户端，因此两端无需组件即可给出相同答案。
 * 稳定接缝（绳索勒杀先例）：被吊期间 {@code ControlExpertStun.isStunned} 返回 true，因此眩晕的服务端交互拦截、数据包拦截名单、各职业
 * 自身的眩晕拒绝以及本人客户端的按键锁都作用于受害者；鼠标视角保持自由，也不会施加电击枪的失明或缓慢。语音另行静音
 * （{@link NooseService#isHanged}）。
 */
public final class NooseHold {
    private NooseHold() {
    }

    public static boolean isHeld(@Nullable PlayerEntity player) {
        return player != null && player.getVehicle() instanceof NooseEntity;
    }
}
