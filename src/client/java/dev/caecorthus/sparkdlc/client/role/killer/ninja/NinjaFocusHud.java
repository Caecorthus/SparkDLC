package dev.caecorthus.sparkdlc.client.role.killer.ninja;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaRules;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaSecondSkill;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * The local Ninja's Focus (Role Skill 2) readout, from the owner-only {@code sparkdlc:ninja_focus_status} snapshot of
 * absolute world ticks: holding, cooling down or ready. Presentation only; the server decides every Focus.
 * 本地忍者“蓄势”（职业技能 2）的读数，来自只发给本人的 {@code sparkdlc:ninja_focus_status} 绝对世界刻快照：蓄势中、冷却中或就绪。
 * 仅作展示；蓄势一律由服务端判定。
 */
public final class NinjaFocusHud {
    private static NinjaSecondSkill.Status status = new NinjaSecondSkill.Status(0, 0);

    private NinjaFocusHud() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(NinjaSecondSkill.Status.ID, (packet, context) -> status = packet);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> status = new NinjaSecondSkill.Status(0, 0));
        HudRenderCallback.EVENT.register((context, ticks) -> draw(context));
    }

    private static void draw(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        var player = client.player;
        if (!SparkDlcServerConnection.isConfirmedServer() || player == null || player.isSpectator()
                || client.currentScreen != null || client.options.hudHidden || status.readyAt() == 0
                || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()
                || !GameFunctions.isPlayerPlayingAndAlive(player)) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || !NinjaRules.isNinja(game.getRole(player))) return;
        long now = player.getWorld().getTime();
        Text key = SecondaryAbilityController.secondaryKeyText();
        Text line;
        if (now < status.heldUntil()) {
            line = Text.translatable("hud.sparkdlc.ninja.focus.holding", TickTime.ceilSeconds(status.heldUntil() - now));
        } else if (now < status.readyAt()) {
            line = Text.translatable("hud.sparkdlc.ninja.focus.cooldown", key, TickTime.ceilSeconds(status.readyAt() - now));
        } else {
            line = Text.translatable("hud.sparkdlc.ninja.focus.ready", key);
        }
        var renderer = client.textRenderer;
        // One row above the Ninja's shared witch skill line (Fiend Dash layout), lifted above the hotbar when needed.
        // 位于忍者共享魔女技能行之上一行（魔人疾驰布局），必要时抬升到快捷栏上方。
        int width = context.getScaledWindowWidth();
        int textWidth = renderer.getWidth(line);
        int y = FiendDashHudRules.rowY(width, context.getScaledWindowHeight(), textWidth, renderer.fontHeight, true);
        context.drawTextWithShadow(renderer, line, FiendDashHudRules.rowX(width, textWidth), y, NinjaRules.COLOR);
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }
}
