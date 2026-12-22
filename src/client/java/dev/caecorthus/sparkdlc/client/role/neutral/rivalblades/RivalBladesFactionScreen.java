/*
 * Derived from StarRailExpress RivalBladesFactionScreen at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd
 * (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesChooseFactionC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * The pending winner can choose civilians or killers. Both cards show the living count and perks; the neutral count
 * is for information only. Each button sends {@code sparkdlc:rival_blades_choose_faction} and closes the screen.
 * Opened and refreshed by {@code sparkdlc:rival_blades_open_faction}; never pauses; Esc closes it (the Role
 * Skill 2 key asks the server to open it again). The server decides everything.
 * 胜者可选平民或杀手。两张卡片显示各方存活人数与选择后得到什么，中立只显示存活人数。点击任一卡片的按钮后发送
 * {@code sparkdlc:rival_blades_choose_faction} 并关闭。由 {@code sparkdlc:rival_blades_open_faction} 打开与刷新；从不暂停；
 * Esc 关闭（“职业技能 2”键会请服务端再次打开）。一切由服务端决定。
 */
public final class RivalBladesFactionScreen extends Screen {
    private static final int CARD_W = 148;
    private static final int CARD_H = 112;
    private static final int GAP = 14;
    private static final int CARD_FILL = 0xD0141720;
    private static final int CIVILIAN = 0xFF33AA55;
    private static final int KILLER = 0xFFCC3344;
    private static final int NEUTRAL = 0xFFD4A024;

    private int civilians;
    private int killers;
    private int neutrals;

    RivalBladesFactionScreen(int civilians, int killers, int neutrals) {
        super(Text.translatable("screen.sparkdlc.rival_blades.title"));
        updateCounts(civilians, killers, neutrals);
    }

    void updateCounts(int civilians, int killers, int neutrals) {
        this.civilians = Math.max(0, civilians);
        this.killers = Math.max(0, killers);
        this.neutrals = Math.max(0, neutrals);
    }

    private int startX() {
        return (width - (CARD_W * 2 + GAP)) / 2;
    }

    private int topY() {
        return (height - CARD_H) / 2 + 6;
    }

    @Override
    protected void init() {
        int buttonY = topY() + CARD_H - 28;
        addButton(0, "screen.sparkdlc.rival_blades.pick_civilian", Choice.CIVILIAN, buttonY);
        addButton(1, "screen.sparkdlc.rival_blades.pick_killer", Choice.KILLER, buttonY);
    }

    private void addButton(int card, String key, Choice choice, int y) {
        int x = startX() + (CARD_W + GAP) * card + 14;
        addDrawableChild(ButtonWidget.builder(Text.translatable(key), button -> choose(choice))
                .dimensions(x, y, CARD_W - 28, 20).build());
    }

    private void choose(Choice choice) {
        if (ClientPlayNetworking.canSend(RivalBladesChooseFactionC2SPayload.ID)) {
            ClientPlayNetworking.send(new RivalBladesChooseFactionC2SPayload(choice));
        }
        close();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int y = topY();
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, y - 36, 0xFFFFD166);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("screen.sparkdlc.rival_blades.subtitle"),
                width / 2, y - 22, 0xFFCCCCCC);
    }

    /**
     * The cards go between the background and the buttons (the background may blur only once a frame).
     * 卡片画在背景与按钮之间（背景每帧只能模糊一次）。
     */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        int x = startX();
        int y = topY();
        card(context, x, y, CIVILIAN, "civilian", civilians);
        card(context, x + CARD_W + GAP, y, KILLER, "killer", killers);
        Text neutralCount = Text.translatable("screen.sparkdlc.rival_blades.neutral").append("  ")
                .append(Text.translatable("screen.sparkdlc.rival_blades.alive", neutrals));
        context.drawCenteredTextWithShadow(textRenderer, neutralCount, width / 2, y + CARD_H + 12, NEUTRAL);
    }

    private void card(DrawContext context, int x, int y, int accent, String side, int count) {
        context.fill(x, y, x + CARD_W, y + CARD_H, CARD_FILL);
        context.fill(x, y, x + CARD_W, y + 3, accent);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("screen.sparkdlc.rival_blades." + side),
                x + CARD_W / 2, y + 12, accent);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("screen.sparkdlc.rival_blades.alive", count),
                x + CARD_W / 2, y + 30, 0xFFFFFFFF);
        context.drawTextWrapped(textRenderer, Text.translatable("screen.sparkdlc.rival_blades.perk_" + side),
                x + 10, y + 46, CARD_W - 20, 0xFFBBBBBB);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
