package dev.caecorthus.sparkdlc.client.hud.moodle;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPaint;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Every status effect on the player, by category: harmful, neutral, beneficial, each with its badges, names and time
 * left (owner 2026-12-07: "点进去就有 GUI 能看到目前身上所有的效果（记得分类）"). Opened from {@link MoodleEffectsButton} in
 * Wathe's in-round inventory, it goes back there when closed. Read live every frame, so times count down and an effect
 * that ends leaves the list. The guide's brass panel. Display only.
 * 玩家身上的全部状态效果，按分类列出：负面、中性、正面，每个都有徽章、名称与剩余时间（所有者 2026-12-07：“点进去就有 GUI 能看到
 * 目前身上所有的效果（记得分类）”）。从 Wathe 局内背包中的 {@link MoodleEffectsButton} 打开，关闭时回到背包。每帧实时读取，
 * 因此时间会倒数，结束的效果会离开列表。外观为指南的黄铜面板。仅用于展示。
 */
public final class MoodleEffectsScreen extends Screen {
    private static final int PANEL_WIDTH = 240;
    private static final int MARGIN = 20;
    /** Content inset inside the panel's frame. / 面板边框内的内容缩进。 */
    private static final int INSET = 8;
    private static final int TITLE_BAND = 21;
    private static final int HEADER_HEIGHT = 14;
    private static final int ROW_HEIGHT = MoodleRules.PITCH;
    private static final int SECTION_GAP = 4;
    private static final int SCROLL_STEP = ROW_HEIGHT;

    private final @Nullable Screen parent;
    private double scroll;

    public MoodleEffectsScreen(@Nullable Screen parent) {
        super(Text.translatable("screen.sparkdlc.effects.title"));
        this.parent = parent;
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll -= verticalAmount * SCROLL_STEP;
        return true;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            close();
            return;
        }
        List<Section> sections = sections(MoodleHud.effects(player));
        int contentHeight = contentHeight(sections);
        int panelWidth = Math.min(PANEL_WIDTH, this.width - 2 * MARGIN);
        int panelHeight = Math.min(TITLE_BAND + INSET + contentHeight + INSET, this.height - 2 * MARGIN);
        int x = (this.width - panelWidth) / 2;
        int y = (this.height - panelHeight) / 2;
        ExpressPaint.panel(context, x, y, panelWidth, panelHeight);
        ExpressPaint.titleBand(context, x, y, panelWidth);
        context.drawTextWithShadow(this.textRenderer, this.title, x + INSET, y + 7, ExpressPalette.TITLE);

        int viewTop = y + TITLE_BAND + INSET / 2;
        int viewBottom = y + panelHeight - INSET / 2;
        int viewHeight = viewBottom - viewTop;
        scroll = MathHelper.clamp(scroll, 0.0, Math.max(0, contentHeight + INSET - viewHeight));
        int left = x + INSET;
        int right = x + panelWidth - INSET;
        if (sections.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("screen.sparkdlc.effects.none"),
                    x + panelWidth / 2, viewTop + 4, ExpressPalette.MUTED);
            return;
        }
        context.enableScissor(x + 3, viewTop, x + panelWidth - 3, viewBottom);
        RenderSystem.enableBlend();
        int cursor = viewTop + INSET / 2 - (int) scroll;
        StatusEffectInstance hovered = null;
        int hoveredY = 0;
        for (Section section : sections) {
            int accent = section.family().accent(3);
            context.drawTextWithShadow(this.textRenderer,
                    Text.translatable("screen.sparkdlc.effects." + section.family().id(), section.effects().size()),
                    left, cursor + 2, accent);
            ExpressPaint.etched(context, left, right, cursor + HEADER_HEIGHT - 3);
            cursor += HEADER_HEIGHT;
            for (StatusEffectInstance instance : section.effects()) {
                MoodleHud.drawBadge(context, client, instance, left, cursor);
                int textY = cursor + (MoodleRules.BADGE - this.textRenderer.fontHeight) / 2 + 1;
                Text time = MoodleHud.duration(client, instance);
                int timeWidth = this.textRenderer.getWidth(time);
                context.drawTextWithShadow(this.textRenderer, time, right - timeWidth, textY, ExpressPalette.TIP_DESC);
                int nameLeft = left + MoodleRules.BADGE + 6;
                String name = MoodleHud.name(instance).getString();
                int nameWidth = Math.max(0, right - timeWidth - 6 - nameLeft);
                if (this.textRenderer.getWidth(name) > nameWidth) {
                    name = this.textRenderer.trimToWidth(name, Math.max(0, nameWidth - this.textRenderer.getWidth(
                            ExpressPaint.ELLIPSIS))) + ExpressPaint.ELLIPSIS;
                }
                context.drawTextWithShadow(this.textRenderer, name, nameLeft, textY, ExpressPalette.TEXT_HI);
                if (mouseX >= left && mouseX < right && mouseY >= Math.max(cursor, viewTop)
                        && mouseY < Math.min(cursor + ROW_HEIGHT, viewBottom)) {
                    hovered = instance;
                    hoveredY = cursor;
                }
                cursor += ROW_HEIGHT;
            }
            cursor += SECTION_GAP;
        }
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        context.disableScissor();
        if (contentHeight + INSET > viewHeight) {
            int track = viewHeight;
            int thumb = ExpressPaint.thumbSize(track, viewHeight, contentHeight + INSET);
            int thumbTop = ExpressPaint.thumbOffset(viewTop, track, thumb, (int) scroll, viewHeight,
                    contentHeight + INSET);
            ExpressPaint.scrollbarDark(context, x + panelWidth - 6, viewTop, viewHeight, thumbTop, thumb, false);
        }
        if (hovered != null) {
            renderDescription(context, hovered, left + MoodleRules.BADGE + 6, hoveredY + MoodleRules.BADGE + 2);
        }
    }

    /**
     * The hovered effect's name and description, when the effect has one ({@code <effect key>.description}, as the
     * instinct moodles do; owner 2026-12-13), in the guide's brass tooltip under its row, kept on screen.
     * 悬停效果的名称与描述（效果有描述时：{@code <效果键>.description}，如本能 moodle；所有者 2026-12-13），以指南的黄铜提示框画在
     * 该行下方，并保持在屏幕内。
     */
    private void renderDescription(DrawContext context, StatusEffectInstance instance, int x, int y) {
        String key = MoodleHud.descriptionKey(instance);
        if (!I18n.hasTranslation(key)) {
            return;
        }
        List<Text> lines = List.of(MoodleHud.name(instance), Text.translatable(key));
        int width = ExpressPaint.tooltipWidth(this.textRenderer, lines);
        int height = ExpressPaint.tooltipHeight(lines.size());
        int tipX = Math.max(4, Math.min(x, this.width - width - 4));
        int tipY = y + height + 4 > this.height ? Math.max(4, y - MoodleRules.BADGE - height - 6) : y;
        ExpressPaint.tooltip(context, this.textRenderer, lines, tipX, tipY, width);
    }

    /** The effects grouped harmful, neutral, beneficial, empty groups left out. / 按负面、中性、正面分组，省略空组。 */
    static List<Section> sections(List<StatusEffectInstance> effects) {
        List<Section> sections = new ArrayList<>();
        for (MoodleRules.Family family : List.of(MoodleRules.Family.HARMFUL, MoodleRules.Family.NEUTRAL,
                MoodleRules.Family.BENEFICIAL)) {
            List<StatusEffectInstance> members = new ArrayList<>();
            for (StatusEffectInstance instance : effects) {
                if (MoodleHud.family(instance) == family) {
                    members.add(instance);
                }
            }
            if (!members.isEmpty()) {
                sections.add(new Section(family, members));
            }
        }
        return sections;
    }

    private static int contentHeight(List<Section> sections) {
        if (sections.isEmpty()) {
            return HEADER_HEIGHT;
        }
        int height = 0;
        for (Section section : sections) {
            height += HEADER_HEIGHT + section.effects().size() * ROW_HEIGHT + SECTION_GAP;
        }
        return height - SECTION_GAP;
    }

    /** One category and its effects, in the row's order. / 一个分类及其效果，按效果行的顺序。 */
    record Section(MoodleRules.Family family, List<StatusEffectInstance> effects) {
    }
}
