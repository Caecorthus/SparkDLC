package dev.caecorthus.sparkdlc.client.hud;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeClientState;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Owner-synced hypnosis cooldown and charges on the right, with active special tasks on the left.
 * 右下角显示仅本人同步的催眠冷却和次数，左侧显示当前特殊任务。
 */
public final class NatsumeHudRenderer {

    private NatsumeHudRenderer() {
    }

    public static void render(DrawContext context, ClientPlayerEntity player) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options.hudHidden || client.currentScreen != null) {
            return;
        }
        if (!NatsumeClientState.isNatsume(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        NatsumeComponent component = NatsumeComponent.KEY.get(player);
        Text line = component.getCooldownSeconds() > 0
                ? Text.translatable("message.sparkdlc.natsume.cooldown",
                        component.getCooldownSeconds()).formatted(Formatting.GRAY)
                : component.charges() == 0
                        ? Text.translatable("hud.sparkdlc.natsume.no_charges").formatted(Formatting.GRAY)
                        : Text.translatable("hud.sparkdlc.natsume.ready",
                                SparkDLCClient.abilityKeyText()).formatted(Formatting.LIGHT_PURPLE);
        line = line.copy().append(Text.literal("  ")).append(
                Text.translatable("hud.sparkdlc.natsume.charges", component.charges()).formatted(Formatting.LIGHT_PURPLE));
        String[] tasks = { "watch", "knife", "alone", "poison" };
        int y = context.getScaledWindowHeight() - 104;
        for (int index = 0; index < tasks.length; index++) {
            if ((component.activeTaskMask() & (1 << index)) == 0) continue;
            Text task = Text.translatable("hud.sparkdlc.natsume.task." + tasks[index], component.knifeHits());
            context.drawTextWithShadow(client.textRenderer, Text.literal("• ").append(task).formatted(Formatting.LIGHT_PURPLE),
                    8, y, 0xFFFFFF);
            y += 11;
        }
        // The shared bottom-right row (Fiend Dash layout; she has no witch skill line): lifted above the hotbar when
        // it would reach it. / 共享的右下角行（魔人疾驰布局；她没有魔女技能行）：会伸入快捷栏时抬升到其上方。
        int width = context.getScaledWindowWidth();
        int textWidth = client.textRenderer.getWidth(line);
        context.drawTextWithShadow(client.textRenderer, line, FiendDashHudRules.rowX(width, textWidth),
                FiendDashHudRules.rowY(width, context.getScaledWindowHeight(), textWidth,
                        client.textRenderer.fontHeight, false), 0xFFFFFF);
    }
}
