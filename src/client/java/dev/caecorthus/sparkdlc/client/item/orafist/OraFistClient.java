/*
 * Derived from StarRailExpress OraGoldArmRenderer, OraGoldArmFeatureRenderer and the jojo client mixins at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.orafist;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.render.entity.PlayerEntityRenderer;

/**
 * Client half of the Ora Fist (one line in {@code SparkDLCClient}): the gold arm layer on every player renderer. The
 * rest is in the four {@code client.mixin.item.orafist} mixins (no item in the hand, the first-person gold arm, the
 * flurry in first and third person). Nothing reads a role; the rush's count line comes from the server.
 * 欧拉一拳的客户端部分（{@code SparkDLCClient} 中的一行）：每个玩家渲染器上的金色手臂层。其余在四个
 * {@code client.mixin.item.orafist} mixin 中（手里不画物品、第一人称金色手臂、第一与第三人称的连打）。不读取任何职业；连打的
 * 计数提示来自服务端。
 */
public final class OraFistClient {
    private static boolean initialized;

    private OraFistClient() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer playerRenderer) {
                helper.register(new OraFistArmFeature(playerRenderer));
            }
        });
    }
}
