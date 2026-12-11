/*
 * Derived from StarRailExpress RivalBladesClient at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesClashStateS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesCombatFxS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesFxS2CPayload;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesOpenFactionS2CPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;

/**
 * Client hub of the Rival Blades presentation (one line in {@code SparkDLCClient}): the receivers of the four S2C
 * payloads, the client tick, one HUD callback (in this order: intro bars and glyphs, victory words, the duellist HUD,
 * edge flash and crosshair punch, then the black fade over all of it), the skill rows in the bottom-right HUD portal,
 * the outlines ({@link RivalBladesGlow}), the cloak layer on every player renderer and the duel music. The key dispatch of the role's skills is not here (the shared
 * ability-key dispatcher in {@code SparkDLCClient}). Everything resets on disconnect and on joining a world.
 * 对立双刃表现层的客户端注册中心（{@code SparkDLCClient} 中的一行）：四个 S2C 数据包的接收器、客户端刻、一个 HUD 回调（顺序：开场
 * 黑边与大字、胜利文字、决斗者 HUD、边缘闪光与准星冲击，最后是覆盖其上的黑幕）、右下角 HUD 接口中的技能行、描边
 * （{@link RivalBladesGlow}）、每个玩家渲染器上的披风层与决斗音乐。职业技能的按键分发不在这里（在 {@code SparkDLCClient} 的共享技能键分发器中）。断线与进入世界时全部重置。
 */
public final class RivalBladesClient {
    private static boolean initialized;

    private RivalBladesClient() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ClientPlayNetworking.registerGlobalReceiver(RivalBladesFxS2CPayload.ID,
                (payload, context) -> RivalBladesFxClient.apply(payload));
        ClientPlayNetworking.registerGlobalReceiver(RivalBladesCombatFxS2CPayload.ID,
                (payload, context) -> RivalBladesCombatFxClient.apply(payload));
        ClientPlayNetworking.registerGlobalReceiver(RivalBladesClashStateS2CPayload.ID,
                (payload, context) -> RivalBladesHud.applyClash(payload));
        ClientPlayNetworking.registerGlobalReceiver(RivalBladesOpenFactionS2CPayload.ID,
                (payload, context) -> openFaction(context.client(), payload));
        ClientTickEvents.END_CLIENT_TICK.register(RivalBladesClient::tick);
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (!SparkDlcServerConnection.isConfirmedServer()) {
                return;
            }
            RivalBladesIntro.render(context, tickCounter.getTickDelta(false));
            RivalBladesFxClient.render(context);
            RivalBladesHud.render(context);
            RivalBladesFeedback.render(context);
            RivalBladesFeedback.renderBlack(context, Math.max(RivalBladesFeedback.fadeBlack(), RivalBladesIntro.black()));
        });
        // Skill zone of the bottom-right HUD portal. / 右下角 HUD 接口的技能区。
        CornerHudStack.register(SparkDLC.id("rival_blades_skills"), CornerHudStack.Zone.SKILL, 0,
                RivalBladesHud::renderSkillRows);
        RivalBladesGlow.register();
        // Fired once per player renderer (default and slim), so a Morphling skin swap keeps the cloak.
        // 每个玩家渲染器（默认与纤细）各触发一次，因此化形者切换皮肤后披风仍在。
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer playerRenderer) {
                helper.register(new RivalBladesCloakFeature(playerRenderer));
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset(client));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset(client));
    }

    private static void tick(MinecraftClient client) {
        RivalBladesIntro.tick(client);
        RivalBladesFxClient.tick();
        RivalBladesFeedback.tickFade(0.05F);
        RivalBladesMusic.tick(client);
        // The choice was made elsewhere or the round ended: the screen has nothing left to choose.
        // 已在别处作出选择或对局已结束：界面已无可选内容。
        if (client.currentScreen instanceof RivalBladesFactionScreen && (client.player == null
                || RivalDuelWorldComponent.phase(client.player) != RivalDuelWorldComponent.Phase.WON_PENDING)) {
            client.setScreen(null);
        }
    }

    private static void openFaction(MinecraftClient client, RivalBladesOpenFactionS2CPayload payload) {
        if (client.currentScreen instanceof RivalBladesFactionScreen screen) {
            screen.updateCounts(payload.civilianCount(), payload.killerCount(), payload.neutralCount());
        } else if (payload.openScreen()) {
            client.setScreen(new RivalBladesFactionScreen(payload.civilianCount(), payload.killerCount(),
                    payload.neutralCount()));
        }
    }

    private static void reset(MinecraftClient client) {
        RivalBladesIntro.reset();
        RivalBladesFxClient.reset();
        RivalBladesFeedback.reset();
        RivalBladesHud.reset();
        RivalBladesMusic.stop(client);
    }
}
