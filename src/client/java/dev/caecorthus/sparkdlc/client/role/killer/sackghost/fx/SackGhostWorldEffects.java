package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffectS2CPayload;

/**
 * The Sack Ghost's world effects on the client: receives every {@link SackGhostEffectS2CPayload} (one of the twelve
 * {@code SackGhostEffect}s with its origin, duration and parameters; a duration of 0 cancels a running effect). THE
 * FOUNDATION SHIPS ONLY THE ENTRY POINT: the geometry effects are the fx stream's.
 * 布袋鬼世界特效的客户端入口：接收每个 {@link SackGhostEffectS2CPayload}（十二种 {@code SackGhostEffect} 之一，带原点、持续时间与
 * 参数；持续时间为 0 表示取消进行中的特效）。地基只提供入口：几何特效由特效工作线编写。
 */
public final class SackGhostWorldEffects {
    private SackGhostWorldEffects() {
    }

    /** Called on the client thread for every effect packet. / 每个特效数据包在客户端线程调用一次。 */
    public static void accept(SackGhostEffectS2CPayload payload) {
        // fx stream
    }
}
