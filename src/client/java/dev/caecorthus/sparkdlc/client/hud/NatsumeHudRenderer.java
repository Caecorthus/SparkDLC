package dev.caecorthus.sparkdlc.client.hud;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeClientState;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * 夏目安安's readout, from her own synced component: her active special tasks on the left (as before the rework), and
 * two right-aligned rows in the bottom-right corner, Hypnosis below (hypnotised with its seconds, the cooldown seconds,
 * no charge, or ready with the ability key; then her charges out of 2) and Book Fangs above (cooldown seconds, the
 * mana shortfall, or ready with the Role Skill 2 key). Both rows lift together above the hotbar column at narrow GUI
 * widths (the Fiend Dash layout). Mana itself is the shared top-right mana row's. Drawn by the
 * {@code RoleHudDispatcher.renderNatsume} layer, which owns the confirmed-server and liveness gates; hidden with F1 or
 * a screen open. Every line carries a {@code hud.sparkdlc.natsume.*} key, so it stays readable under the hypnosis HUD
 * garble when she hypnotised herself.
 * 夏目安安的信息，读取她自身同步的组件：左侧为当前特殊任务（与重做前相同），右下角两行右对齐：下行为催眠（被催眠及其秒数、冷却
 * 秒数、无次数，或就绪及技能键；后接催眠次数 n/2），上行为书页尖牙（冷却秒数、魔力不足，或就绪及职业技能 2 键）。GUI 较窄时两行
 * 一同抬升到快捷栏列之上（魔人疾驰布局）。魔力数值由右上角共享魔力行显示。由 {@code RoleHudDispatcher.renderNatsume} 层绘制，
 * 已确认服务器与存活门槛由该层负责；按 F1 或打开界面时隐藏。每行都带有 {@code hud.sparkdlc.natsume.*} 键，因此她催眠自己时在
 * 催眠 HUD 乱码下仍可读。
 */
public final class NatsumeHudRenderer {
    private static final int COLOR = 0xFF000000 | NatsumeRules.COLOR;
    private static final int COOLDOWN_COLOR = FiendDashHudRules.COOLDOWN_COLOR;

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
        String[] tasks = { "watch", "knife", "alone", "poison" };
        int y = context.getScaledWindowHeight() - 104;
        for (int index = 0; index < tasks.length; index++) {
            if ((component.activeTaskMask() & (1 << index)) == 0) continue;
            Text task = Text.translatable("hud.sparkdlc.natsume.task." + tasks[index], component.knifeHits());
            context.drawTextWithShadow(client.textRenderer, Text.literal("• ").append(task).formatted(Formatting.LIGHT_PURPLE),
                    8, y, 0xFFFFFF);
            y += 11;
        }

        boolean hypnosisReady = !component.isHypnotised() && component.getCooldownSeconds() <= 0
                && component.charges() > 0;
        Text hypnosis = (component.isHypnotised()
                ? Text.translatable("hud.sparkdlc.natsume.hypnotised", component.getHypnosisSeconds())
                : component.getCooldownSeconds() > 0
                        ? Text.translatable("hud.sparkdlc.natsume.cooldown", component.getCooldownSeconds())
                        : component.charges() <= 0
                                ? Text.translatable("hud.sparkdlc.natsume.no_charges")
                                : Text.translatable("hud.sparkdlc.natsume.ready", SparkDLCClient.abilityKeyText()))
                .copy().append(Text.literal("  ")).append(
                        Text.translatable("hud.sparkdlc.natsume.charges", component.charges()));
        int mana = WitchPlayerComponent.KEY.get(player).getMana();
        boolean fangsReady = component.getFangsCooldownSeconds() <= 0 && mana >= NatsumeRules.FANGS_MANA_COST;
        Text fangs = component.getFangsCooldownSeconds() > 0
                ? Text.translatable("hud.sparkdlc.natsume.fangs.cooldown", component.getFangsCooldownSeconds())
                : mana < NatsumeRules.FANGS_MANA_COST
                        ? Text.translatable("hud.sparkdlc.natsume.fangs.no_mana", mana, NatsumeRules.FANGS_MANA_COST)
                        : Text.translatable("hud.sparkdlc.natsume.fangs.ready",
                                SecondaryAbilityController.secondaryKeyText(), NatsumeRules.FANGS_MANA_COST);

        // The shared bottom-right corner (Fiend Dash layout; she has no witch skill line): the lift is decided on the
        // wider row so both rows move together. / 共享的右下角（魔人疾驰布局；她没有魔女技能行）：按较宽的一行决定是否
        // 抬升，使两行一同移动。
        int width = context.getScaledWindowWidth();
        int fontHeight = client.textRenderer.fontHeight;
        int measured = Math.max(client.textRenderer.getWidth(hypnosis), client.textRenderer.getWidth(fangs));
        int bottomY = FiendDashHudRules.rowY(width, context.getScaledWindowHeight(), measured, fontHeight, false);
        drawRight(context, client, hypnosis, bottomY, hypnosisReady ? COLOR : COOLDOWN_COLOR);
        drawRight(context, client, fangs, bottomY - fontHeight - FiendDashHudRules.ROW_GAP,
                fangsReady ? COLOR : COOLDOWN_COLOR);
    }

    private static void drawRight(DrawContext context, MinecraftClient client, Text line, int y, int color) {
        int x = FiendDashHudRules.rowX(context.getScaledWindowWidth(), client.textRenderer.getWidth(line));
        context.drawTextWithShadow(client.textRenderer, line, x, y, color);
    }
}
