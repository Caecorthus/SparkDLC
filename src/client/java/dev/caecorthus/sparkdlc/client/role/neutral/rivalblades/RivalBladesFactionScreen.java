/*
 * Derived from StarRailExpress RivalBladesFactionScreen at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd
 * (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.jiahao.insider.InsiderRules;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesChooseFactionC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;

/**
 * Five choices, but the server's three living counts still group witches and Team Jiahao with the other sides.
 * Esc closes the screen; Role Skill 2 reopens it while the server still considers the winner undecided.
 * 五种选择，服务端的三组存活人数仍把魔女和嘉豪计入其他阵营。Esc 关闭；服务端判定尚未选边时可用职业技能二重开。
 */
public final class RivalBladesFactionScreen extends Screen {
    private static final String PREFIX = "screen.sparkdlc.rival_blades.";
    private static final int MAX_WIDTH = 420;
    private static final int HEADER_H = 42;
    private static final int ROW_H = 36;
    private static final int GAP = 3;
    private static final int BUTTON_W = 86;
    private static final int CARD_FILL = 0xD0141720;
    private static final List<Choice> SIDES = List.of(Choice.CIVILIAN, Choice.KILLER, Choice.NEUTRAL,
            Choice.WITCH, Choice.JIAHAO);

    private Text counts;

    RivalBladesFactionScreen(int civilians, int killers, int neutrals) {
        super(Text.translatable(PREFIX + "title"));
        updateCounts(civilians, killers, neutrals);
    }

    void updateCounts(int civilians, int killers, int neutrals) {
        counts = Text.translatable(PREFIX + "counts", Math.max(0, civilians), Math.max(0, killers), Math.max(0, neutrals));
    }

    private int rowWidth() {
        return Math.min(MAX_WIDTH, width - 16);
    }

    private int topY() {
        return (height - HEADER_H - SIDES.size() * (ROW_H + GAP) + GAP) / 2;
    }

    @Override
    protected void init() {
        int x = (width - rowWidth()) / 2 + 9;
        int y = topY() + HEADER_H + (ROW_H - 20) / 2;
        for (Choice choice : SIDES) {
            Text label = Text.translatable(PREFIX + "pick_" + choice.keySuffix());
            addDrawableChild(ButtonWidget.builder(label, button -> choose(choice))
                    .dimensions(x, y, BUTTON_W, 20).build());
            y += ROW_H + GAP;
        }
    }

    private void choose(Choice choice) {
        if (ClientPlayNetworking.canSend(RivalBladesChooseFactionC2SPayload.ID)) {
            ClientPlayNetworking.send(new RivalBladesChooseFactionC2SPayload(choice));
        }
        close();
    }

    /**
     * The cards go between the background and the buttons (the background may blur only once a frame).
     * 卡片画在背景与按钮之间（背景每帧只能模糊一次）。
     */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        int y = topY();
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, y, 0xFFFFD166);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable(PREFIX + "subtitle"),
                width / 2, y + 13, 0xFFCCCCCC);
        context.drawCenteredTextWithShadow(textRenderer, counts, width / 2, y + 26, 0xFFFFFFFF);
        y += HEADER_H;
        int x = (width - rowWidth()) / 2;
        for (Choice choice : SIDES) {
            context.fill(x, y, x + rowWidth(), y + ROW_H, CARD_FILL);
            context.fill(x, y, x + 3, y + ROW_H, accent(choice));
            Text perk = Text.translatable(PREFIX + "perk_" + choice.keySuffix());
            List<OrderedText> lines = textRenderer.wrapLines(perk, rowWidth() - BUTTON_W - 26);
            int lineY = y + (ROW_H - lines.size() * textRenderer.fontHeight) / 2;
            for (OrderedText line : lines) {
                context.drawTextWithShadow(textRenderer, line, x + BUTTON_W + 18, lineY, 0xFFE0E0E0);
                lineY += textRenderer.fontHeight;
            }
            y += ROW_H + GAP;
        }
    }

    private static int accent(Choice choice) {
        return switch (choice) {
            case CIVILIAN -> 0xFF33AA55;
            case KILLER -> 0xFFCC3344;
            case NEUTRAL -> 0xFFD4A024;
            case WITCH -> 0xFFBC82FF;
            case JIAHAO -> 0xFF000000 | InsiderRules.TEAM_JIAHAO_COLOR;
            case NONE -> throw new IllegalArgumentException("Not a faction");
        };
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
