package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx.SackGhostWorldEffects;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityHandler;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityRegistry;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffectS2CPayload;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmS2CPayload;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.UseSackGhostDrawC2SPacket;
import dev.caecorthus.sparkdlc.role.killer.sackghost.UseSackGhostRealmC2SPacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;

/**
 * Client side of the Sack Ghost (布袋鬼, 2026-12-09). The foundation wires the keys and the two S2C payloads: the
 * shared ability key draws a ghost art (dispatched here by {@code SparkDLCClient}), Role Skill 2 opens the realm, the
 * realm payload is kept in {@link SackGhostRealmClientState} and the effect payload is handed to
 * {@link SackGhostWorldEffects}. Server authority: the client only sends the two empty requests and never checks the
 * stage, a cooldown or liveness. HUD, renderers of the forms, filters and the realm's music are the client and fx
 * streams' ("client stream" / "fx stream" markers).
 * 布袋鬼（2026-12-09）的客户端部分。地基接好按键与两个 S2C 数据包：共享技能键抽取诡物（由 {@code SparkDLCClient} 分发到这里），
 * 职业技能 2 开启里世界，里世界数据包存入 {@link SackGhostRealmClientState}，特效数据包交给 {@link SackGhostWorldEffects}。
 * 服务端权威：客户端只发送两个空请求，从不检查阶段、冷却或存活状态。HUD、各形态的渲染、滤镜与里世界音乐由客户端与特效工作线编写
 * （见“client stream”/“fx stream”标记）。
 */
public final class SackGhostClientModule {
    private static boolean initialized;

    private SackGhostClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        // ---- Foundation / 地基 ----
        ClientPlayNetworking.registerGlobalReceiver(SackGhostRealmS2CPayload.ID,
                (payload, context) -> SackGhostRealmClientState.accept(payload));
        ClientPlayNetworking.registerGlobalReceiver(SackGhostEffectS2CPayload.ID,
                (payload, context) -> SackGhostWorldEffects.accept(payload));
        ClientTickEvents.END_CLIENT_TICK.register(SackGhostRealmClientState::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SackGhostRealmClientState.clear());
        SecondaryAbilityRegistry.register(SackGhostRules.ROLE_ID, new SecondaryAbilityHandler() {
            /**
             * The realm: an empty request; the server checks the role, the stage, the cooldown and every lock. Never
             * sent over an open screen.
             * 里世界：空请求；服务端检查职业、阶段、冷却与所有锁。界面打开时绝不发送。
             */
            @Override
            public void onPressed(MinecraftClient client) {
                if (client.player == null
                        || client.currentScreen != null
                        || !ClientPlayNetworking.canSend(UseSackGhostRealmC2SPacket.ID)) {
                    return;
                }
                ClientPlayNetworking.send(new UseSackGhostRealmC2SPacket());
            }
        });

        // ---- client stream: corner HUD rows, status panel, gun warning, Veil cover, form renderers, hidden arts in
        // hand, instinct highlight (the realm HUD and the view shake are the realm-fx and fx streams'). ----
        // ---- 客户端部分：角落 HUD 行、状态面板、枪械警示、鬼遮眼遮挡、形态渲染、手持诡物的隐藏、本能高亮（里世界 HUD 与
        // 画面晃动属于里世界特效与特效部分）。----
        SackGhostHudModule.init();

        // ---- fx stream: world effects, floating glyphs, the realm post shader and music. ----
        // ---- 特效部分：世界特效、飘浮符纹、里世界后处理着色器与音乐。----
        dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx.SackGhostFxModule.init();

        // ---- realm-fx stream: realm HUD, edge, ambience, music, post shader, glyphs, block retexturing. ----
        // ---- 里世界表现部分：里世界 HUD、边缘、环境音、音乐、后处理着色器、符纹、方块换肤。----
        dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmFxModule.init();
    }

    /**
     * Called by the shared ability-key dispatcher in {@code SparkDLCClient} when the local player's real role is the
     * Sack Ghost. Skips the send only when the server has no receiver for the request (fail closed).
     * 当本地玩家的真实职业为布袋鬼时，由 {@code SparkDLCClient} 的共享技能键分发调用。仅在服务端没有该请求的接收器时跳过发送
     * （失败即关闭）。
     */
    public static void onAbilityKey(MinecraftClient client) {
        if (client != null && client.player != null
                && ClientPlayNetworking.canSend(UseSackGhostDrawC2SPacket.ID)) {
            ClientPlayNetworking.send(new UseSackGhostDrawC2SPacket());
        }
    }
}
