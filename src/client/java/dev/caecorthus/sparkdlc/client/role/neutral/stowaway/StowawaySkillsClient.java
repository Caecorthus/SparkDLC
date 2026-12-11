package dev.caecorthus.sparkdlc.client.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.client.hooks.AbilityKeyBridge;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityRegistry;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayRules;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawaySkillC2SPacket;
import dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawaySkills;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.client.WatheClient;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

public final class StowawaySkillsClient {
    private StowawaySkillsClient() {}

    public static void register() {
        StowawayCamouflageTextures.register();
        SecondaryAbilityRegistry.register(StowawayRules.ROLE_ID, client -> press(client, true));
        HudRenderCallback.EVENT.register((context, counter) -> render(context));
    }

    public static void press(MinecraftClient client, boolean whistle) {
        if (!StowawaySkills.active(client.player) || !ClientPlayNetworking.canSend(StowawaySkillC2SPacket.ID)) return;
        ClientPlayNetworking.send(new StowawaySkillC2SPacket(whistle));
    }

    private static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!SparkDlcServerConnection.isConfirmedServer() || client.player == null
                || client.options.hudHidden || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()) return;
        var state = StowawayPlayerComponent.KEY.get(client.player);
        int lineHeight = client.textRenderer.fontHeight + 2;
        int bottom = context.getScaledWindowHeight() - client.textRenderer.fontHeight - 5;
        if (state.shieldLayers() > 0 && StowawaySkills.livingParticipant(client.player)) {
            draw(context, client, Text.translatable("hud.sparkdlc.stowaway.shield_layers", state.shieldLayers()),
                    bottom - 3 * lineHeight);
            // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
            CornerHudStack.reportSkill(context, bottom - 3 * lineHeight);
        }
        if (!StowawaySkills.active(client.player)) return;
        long now = client.player.getWorld().getTime();
        Text camouflage = now >= state.camouflageReadyAt()
                ? Text.translatable("hud.sparkdlc.stowaway.camouflage", AbilityKeyBridge.keyText())
                : Text.translatable("hud.sparkdlc.stowaway.camouflage_cooldown", TickTime.ceilSeconds(state.camouflageReadyAt() - now));
        Text whistle = now >= state.whistleReadyAt()
                ? Text.translatable("hud.sparkdlc.stowaway.whistle", SecondaryAbilityController.secondaryKeyText())
                : Text.translatable("hud.sparkdlc.stowaway.whistle_cooldown", TickTime.ceilSeconds(state.whistleReadyAt() - now));
        boolean locked = ControlExpertStun.isStunned(client.player)
                || EngineerStunnedPlayerComponent.KEY.get(client.player).isStunned()
                || KnightDuelWorldComponent.KEY.get(client.player.getWorld()).isDuelist(client.player.getUuid())
                || GrandWitchFearService.isPlayerFeared(client.player)
                || SparkTraitsApi.isRoleSkillBlocked(client.player);
        if (locked) {
            Text unavailable = Text.translatable("hud.sparkdlc.stowaway.manual_unavailable");
            if (now >= state.camouflageReadyAt()) camouflage = unavailable;
            if (now >= state.whistleReadyAt()) whistle = Text.translatable("hud.sparkdlc.stowaway.whistle_unavailable");
        }
        if (state.camouflage() != null) {
            camouflage = Text.translatable("hud.sparkdlc.stowaway.camouflaged", camouflage);
        }
        draw(context, client, camouflage, bottom);
        draw(context, client, whistle, bottom - lineHeight);
        draw(context, client, Text.translatable("hud.sparkdlc.stowaway.heartbeat", state.heartbeat()), bottom - 2 * lineHeight);
        CornerHudStack.reportSkill(context, bottom - 2 * lineHeight);
    }

    private static void draw(DrawContext context, MinecraftClient client, Text line, int y) {
        int x = Math.max(0, context.getScaledWindowWidth() - client.textRenderer.getWidth(line) - 5);
        context.drawTextWithShadow(client.textRenderer, line, x, y, 0xFF000000 | StowawayRules.COLOR);
    }
}
