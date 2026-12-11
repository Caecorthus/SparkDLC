package dev.caecorthus.sparkdlc.client.role.killer.saboteur;

import dev.caecorthus.sparkdlc.client.hooks.AbilityKeyBridge;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurRole;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/** Renders only Saboteur's two specified ability states. / 仅渲染破坏者规定的两种技能状态。 */
public final class SaboteurHudRenderer {
    private static final int RIGHT_PADDING = 5;
    private static final int BOTTOM_PADDING = 5;

    private SaboteurHudRenderer() {
    }

    public static void render(DrawContext context, ClientPlayerEntity player) {
        SaboteurPlayerComponent component = SaboteurPlayerComponent.KEY.get(player);

        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        Text line = stateText(component.getCooldownTicks());
        int x = context.getScaledWindowWidth() - RIGHT_PADDING - renderer.getWidth(line);
        int y = context.getScaledWindowHeight() - BOTTOM_PADDING - renderer.fontHeight;
        context.drawTextWithShadow(renderer, line, x, y, SaboteurRole.COLOR);
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    private static Text stateText(int cooldownTicks) {
        if (cooldownTicks > 0) {
            return Text.translatable(
                    "hud.sparkdlc.skill.sabotage.cooldown",
                    SaboteurHudRules.cooldownSeconds(cooldownTicks)
            );
        }
        return Text.translatable(
                "hud.sparkdlc.skill.sabotage.ready",
                AbilityKeyBridge.keyText()
        );
    }
}
