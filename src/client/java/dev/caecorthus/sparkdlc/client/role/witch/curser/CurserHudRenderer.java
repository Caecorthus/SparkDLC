package dev.caecorthus.sparkdlc.client.role.witch.curser;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.role.witch.curser.CurserPlayerComponent;
import dev.caecorthus.sparkdlc.util.TickTime;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/** Curser-owned bottom-right cooldown HUD. / 诅咒师自有的右下角冷却 HUD。 */
public final class CurserHudRenderer {
    private CurserHudRenderer() {
    }

    public static void render(DrawContext context, ClientPlayerEntity player) {
        int cooldown = CurserPlayerComponent.KEY.get(player).getCooldownTicks();
        Text line = cooldown > 0
                ? Text.translatable("hud.sparkdlc.curser.cooldown", TickTime.ceilSecondsUnclamped(cooldown))
                : Text.translatable("hud.sparkdlc.curser.ready", SparkDLCClient.abilityKeyText());
        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        int y = context.getScaledWindowHeight() - 5 - renderer.fontHeight;
        context.drawTextWithShadow(
                renderer,
                line,
                context.getScaledWindowWidth() - 5 - renderer.getWidth(line),
                y,
                0xD248C6
        );
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }
}
