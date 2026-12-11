package dev.caecorthus.sparkdlc.client.role.killer.witchmaiden;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityHandler;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityRegistry;
import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.skin.MiniWitherSkinAnimator;
import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.skin.MiniWitherSkinManager;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherEntities;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherSkullEntity;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.net.ToggleMiniWitherC2SPayload;
import dev.caecorthus.sparkdlc.util.TickTime;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.text.Text;


/**
 * Client side of the Mini Wither: key 2 sends the toggle request (the server checks the unlock, cooldown and states and
 * answers a refusal on the action bar), the Wither and skull renderers, the local skin and its animations, the Gohei
 * left-click input, and the bottom-right HUD line.
 * 小凋灵的客户端部分：技能键 2 发送切换请求（解锁、冷却与各种状态由服务端校验，拒绝时在动作栏回复）、小凋灵与头颅的渲染、
 * 本地皮肤及其动画、凋灵御币左键输入，以及右下角的 HUD 行。
 */
public final class MiniWitherClient {
    private static boolean registered;

    private MiniWitherClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        SecondaryAbilityRegistry.register(WitchMaidenRules.ROLE_ID, new SecondaryAbilityHandler() {
            @Override
            public void onPressed(MinecraftClient client) {
                if (client.player != null) {
                    ClientPlayNetworking.send(new ToggleMiniWitherC2SPayload());
                }
            }
        });
        // Fired once per player renderer (default and slim). / 每个玩家渲染器（默认与纤细）各触发一次。
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, entityRenderer, helper, context) -> {
            if (entityRenderer instanceof PlayerEntityRenderer playerRenderer) {
                helper.register(new MiniWitherRenderer.Feature(playerRenderer));
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(MiniWitherRenderer::renderCameraWither);
        EntityRendererRegistry.register(MiniWitherEntities.skull(), MiniWitherSkullEntityRenderer::new);
        MiniWitherSkinManager.register();
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof MiniWitherSkullEntity skull) {
                MiniWitherSkinAnimator.onSkullLoaded(skull);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!SparkDlcServerConnection.isConfirmedServer()) {
                WitherGoheiFireInput.reset();
                MiniWitherFollow.clear();
                MiniWitherSkinAnimator.clear();
                return;
            }
            WitherGoheiFireInput.tick(client);
            MiniWitherFollow.tick(client);
            MiniWitherSkinAnimator.tick(client);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            WitherGoheiFireInput.reset();
            MiniWitherFollow.clear();
            MiniWitherSkinAnimator.clear();
        });
        // Also on JOIN: a proxy backend switch re-joins without a disconnect, and play state only arrives after JOIN.
        // JOIN 时同样重置：代理切换后端时不会断线而是重新加入，而 play 阶段的状态只会在 JOIN 之后到达。
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            WitherGoheiFireInput.reset();
            MiniWitherFollow.clear();
            MiniWitherSkinAnimator.clear();
        });
    }

    /**
     * The Witch Maiden's bottom-right line: the Mini Wither skill (unlock progress, toggle cooldown, or the summon /
     * dismiss key). Focused Footsteps keeps its avatar countdown and draws no line. The crimson skull has no line
     * (owner 2026-12-09: item cooldowns left the bottom-right corner, which shows active-skill cooldowns only): it is
     * fired with the Wither Gohei, whose item cooldown stays on its hotbar slot, and a shot refused for mana is
     * answered by the server.
     * 巫女的右下角状态行：小凋灵技能（解锁进度、召唤冷却，或召唤 / 收回按键）。聚焦步伐仍使用头像倒计时，不绘制状态行。
     * 赤色凋灵之首没有状态行（所有者 2026-12-09：物品冷却不再出现在右下角，右下角只显示主动技能的冷却）：它由凋灵御币发射，
     * 御币的物品冷却留在其快捷栏格上，魔力不足的发射由服务端提示。
     */
    public static void renderHud(DrawContext context, TextRenderer renderer, ClientPlayerEntity player, int rightX,
                                 int bottomY) {
        Text line = hudLine(player);
        context.drawTextWithShadow(renderer, line, rightX - renderer.getWidth(line), bottomY, WitchMaidenRules.COLOR);
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, bottomY);
    }

    static Text hudLine(ClientPlayerEntity player) {
        MiniWitherPlayerComponent wither = MiniWitherPlayerComponent.KEY.get(player);
        if (!wither.isUnlocked()) {
            return Text.translatable("hud.sparkdlc.mini_wither.locked", wither.getCompletedTasks(),
                    MiniWitherRules.UNLOCK_TASKS);
        }
        if (wither.getToggleCooldownTicks() > 0) {
            return Text.translatable("hud.sparkdlc.mini_wither.cooldown",
                    TickTime.ceilSecondsUnclamped(wither.getToggleCooldownTicks()));
        }
        return Text.translatable(wither.isActive() ? "hud.sparkdlc.mini_wither.dismiss"
                : "hud.sparkdlc.mini_wither.summon", SecondaryAbilityController.secondaryKeyText());
    }
}
