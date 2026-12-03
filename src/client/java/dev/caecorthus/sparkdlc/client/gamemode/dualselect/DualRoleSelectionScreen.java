package dev.caecorthus.sparkdlc.client.gamemode.dualselect;

import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.BRASS_HI;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.COIN;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.INK;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.INK_RULE_SOFT;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.MUTED;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.PAPER;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.TEXT;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.TEXT_HI;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.TITLE;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryInfoCard;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPaint;
import dev.caecorthus.sparkdlc.client.hud.rolecard.RoleCardRules;
import dev.caecorthus.sparkdlc.client.text.RoleDisplayTexts;
import dev.caecorthus.sparkdlc.faction.api.FactionDefinition;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualRoleChoiceC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualRoleSelectionComponent;
import dev.caecorthus.sparkdlc.guidebook.decor.DecorPalette;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import org.jetbrains.annotations.Nullable;

/**
 * The opening-pick sheet of a dual-select round, drawn with the guidebook's brass panel and paper. While picks are
 * open and the player was dealt two roles, it shows a keep row and a switch row: role gem, prefix, name, faction chip
 * and the role's one-line description, so a touch player reads everything without hovering. Otherwise, and once the
 * choose window has closed, a paper sheet names the role the round will start with. The countdown is the synced
 * {@code ticksLeft}; the highlight is the pick the server holds ({@code localChoice}), never a local guess. Each click
 * sends the pick and the player may change it until the window closes. The sheet never closes itself and never
 * sends a default: {@link DualSelectClient} takes it down, and a player who never clicks keeps the dealt role.
 * <p>
 * 双选局的开局抉择页，用指南的黄铜面板与纸张绘制。选择开放且玩家拿到两个身份时，显示「保留」与「换成」两行：身份宝石、前缀、
 * 名字、阵营徽记以及一句话简介，触屏玩家无需悬停即可读到全部内容。其余情况以及选择窗口结束后，纸页写出本局将使用的身份。倒计时
 * 取自同步的 {@code ticksLeft}；高亮取自服务端记录的选择（{@code localChoice}），绝不使用本地推测。每次点击都会发送选择，窗口
 * 结束前可以随意改选。本页从不自行关闭，也从不发送默认选择：由 {@link DualSelectClient} 撤下；从未点击的玩家保留发到的身份。
 */
public final class DualRoleSelectionScreen extends Screen {
    private static final String TITLE_KEY = "screen.sparkdlc.dual_role.title";
    private static final String COUNTDOWN_KEY = "screen.sparkdlc.dual_role.countdown";
    private static final String PROMPT_KEY = "screen.sparkdlc.dual_role.prompt";
    private static final String KEEP_KEY = "screen.sparkdlc.dual_role.keep_prefix";
    private static final String SWITCH_KEY = "screen.sparkdlc.dual_role.switch_prefix";
    private static final String HOLD_KEY = "screen.sparkdlc.dual_role.hold";

    private static final int PREFERRED_WIDTH = 300;
    private static final int MIN_WIDTH = 120;
    /** Gap kept to the window edges. / 与窗口边缘保持的间距。 */
    private static final int SCREEN_MARGIN = 6;
    /** Title band height, engraved rule included. / 标题带高度（含刻线）。 */
    private static final int BAND = 23;
    /** Rows and the sheet sit this far inside the panel's outer edge. / 行与纸页距面板外沿的缩进。 */
    private static final int BLOCK_INSET = 4;
    private static final int LINE = 10;
    /** Header line of a row or the sheet: the chip height. / 行或纸页的标题行高度，等于徽记高度。 */
    private static final int HEAD = 11;
    private static final int ROW_PAD = 4;
    private static final int ROW_GAP = 3;
    private static final int SHEET_PAD = 6;
    /** Gem (5 px) plus its gap before the text. / 宝石（5 像素）及其与文字的间距。 */
    private static final int GEM_SPACE = 9;
    private static final int CHIP_PAD = 4;
    /** Upper bounds; fit() lowers them until the panel fits the window. / 上限；fit() 会逐步降低直到面板放进窗口。 */
    private static final int MAX_ROW_LINES = 6;
    private static final int MAX_SHEET_LINES = 10;

    private final DualRoleSelectionComponent pick;
    private final List<Identifier> ids;
    private final List<Option> options;
    // Rebuilt by init() for each window size. / 每次窗口尺寸变化由 init() 重建。
    private @Nullable Layout choose;
    private List<Layout> sheets = List.of();

    /** One offered role, resolved once. / 一个被提供的身份，只解析一次。 */
    private record Option(Text name, int rgb, @Nullable Text faction, int factionRgb, @Nullable Text description) {
    }

    /** Panel box and its content for one mode; block y is relative to the panel top. / 某一模式下的面板区域与内容；块的 y 相对面板顶边。 */
    private record Layout(int x, int y, int width, int height, List<OrderedText> prompt, List<Block> blocks) {
    }

    /** An option row or the paper sheet, with its wrapped description. / 一个选项行或纸页，及其换行后的简介。 */
    private record Block(int y, int height, List<OrderedText> lines) {
    }

    public DualRoleSelectionScreen(DualRoleSelectionComponent pick) {
        super(Text.translatable(TITLE_KEY));
        this.pick = pick;
        this.ids = List.copyOf(pick.localOptions());
        this.options = this.ids.stream().map(DualRoleSelectionScreen::resolve).toList();
    }

    /** The offer this sheet shows, dealt role first. / 本页显示的选项，发到的身份在前。 */
    List<Identifier> options() {
        return ids;
    }

    private static Option resolve(Identifier id) {
        Role role = WatheRoles.getRole(id);
        Text name = RoleDisplayTexts.roleName(RoleDisplayTextRules.roleTranslationKey(id.getPath()));
        int rgb = role == null ? BRASS_HI & 0xFFFFFF : role.color() & 0xFFFFFF;
        // The role's own faction: the player has no role yet, so no player-based resolver applies.
        // 身份自身的阵营：玩家此时还没有身份，不适用基于玩家的解析。
        FactionDefinition faction = role == null ? null
                : SparkFactionApi.getFaction(SparkFactionApi.resolveBaseFaction(role)).orElse(null);
        Text factionName = faction == null ? null
                : Text.translatableWithFallback(faction.translationKeyPrefix(), faction.id().getPath());
        int factionRgb = faction == null ? rgb : faction.color() & 0xFFFFFF;
        String descriptionKey = RoleCardRules.descriptionKey(id, Language.getInstance()::hasTranslation);
        return new Option(name, rgb, factionName, factionRgb,
                descriptionKey == null ? null : Text.translatable(descriptionKey));
    }

    // ================================================================ layout / 布局

    @Override
    protected void init() {
        int panelWidth = Math.max(MIN_WIDTH, Math.min(PREFERRED_WIDTH, this.width - 2 * SCREEN_MARGIN));
        this.choose = options.size() == 2 ? fit(panelWidth, -1) : null;
        List<Layout> laid = new ArrayList<>(options.size());
        for (int i = 0; i < options.size(); i++) {
            laid.add(fit(panelWidth, i));
        }
        this.sheets = List.copyOf(laid);
    }

    /**
     * The layout with the most description lines that still fits the window height; with none at all it may still
     * overflow a tiny window. {@code sheet} is the option the paper sheet names, or -1 for the two rows.
     * 在窗口高度内能容纳最多简介行的布局；即使不显示简介仍放不下时（极小窗口）允许溢出。{@code sheet} 为纸页显示的选项，-1 表示两行选项。
     */
    private Layout fit(int panelWidth, int sheet) {
        int room = this.height - 2 * SCREEN_MARGIN;
        Layout laid = null;
        for (int lines = sheet < 0 ? MAX_ROW_LINES : MAX_SHEET_LINES; lines >= 0; lines--) {
            laid = layout(panelWidth, lines, sheet);
            if (laid.height() <= room) {
                break;
            }
        }
        return laid;
    }

    private Layout layout(int panelWidth, int maxLines, int sheet) {
        int cursor = BAND + 3;
        List<OrderedText> prompt = List.of();
        List<Block> blocks = new ArrayList<>(2);
        if (sheet < 0) {
            prompt = InventoryInfoCard.wrapParagraph(this.textRenderer, Text.translatable(PROMPT_KEY),
                    panelWidth - 2 * (BLOCK_INSET + 2));
            cursor += prompt.size() * LINE + 2;
            for (int i = 0; i < 2; i++) {
                if (i > 0) {
                    cursor += ROW_GAP;
                }
                List<OrderedText> lines = description(options.get(i), rowTextWidth(panelWidth), maxLines);
                int height = ROW_PAD + HEAD + (lines.isEmpty() ? 0 : 2 + lines.size() * LINE) + ROW_PAD;
                blocks.add(new Block(cursor, height, lines));
                cursor += height;
            }
        } else {
            List<OrderedText> lines = description(options.get(sheet), sheetTextWidth(panelWidth), maxLines);
            int height = SHEET_PAD + HEAD + (lines.isEmpty() ? 0 : 3 + lines.size() * LINE) + SHEET_PAD;
            blocks.add(new Block(cursor, height, lines));
            cursor += height;
        }
        int panelHeight = cursor + 5;
        int x = (this.width - panelWidth) / 2;
        int y = Math.max(SCREEN_MARGIN, (this.height - panelHeight) / 2);
        return new Layout(x, y, panelWidth, panelHeight, prompt, List.copyOf(blocks));
    }

    /** Description width in a row: after the coin bar, the gem and its gap. / 行内简介宽度：位于金币竖条与宝石之后。 */
    private static int rowTextWidth(int panelWidth) {
        return panelWidth - 2 * BLOCK_INSET - 6 - GEM_SPACE - 4;
    }

    private static int sheetTextWidth(int panelWidth) {
        return panelWidth - 2 * BLOCK_INSET - 2 * SHEET_PAD;
    }

    /** The wrapped description, cut to {@code maxLines} with an ellipsis. / 换行后的简介，超出 {@code maxLines} 时以省略号截断。 */
    private List<OrderedText> description(Option option, int wrapWidth, int maxLines) {
        if (option.description() == null || maxLines <= 0) {
            return List.of();
        }
        List<OrderedText> wrapped = InventoryInfoCard.wrapParagraph(this.textRenderer, option.description(), wrapWidth);
        if (wrapped.size() <= maxLines) {
            return wrapped;
        }
        List<OrderedText> kept = new ArrayList<>(wrapped.subList(0, maxLines));
        String last = ExpressPaint.ellipsize(this.textRenderer, plain(wrapped.get(maxLines - 1)) + ExpressPaint.ELLIPSIS,
                wrapWidth);
        kept.set(maxLines - 1, Text.literal(last).asOrderedText());
        return List.copyOf(kept);
    }

    private static String plain(OrderedText text) {
        StringBuilder out = new StringBuilder();
        text.accept((index, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }

    // ================================================================ state / 状态

    private boolean showsRows() {
        return choose != null && pick.isChoosing();
    }

    private boolean clickable() {
        return showsRows() && ClientPlayNetworking.canSend(DualRoleChoiceC2SPayload.ID);
    }

    /** The option the round will start with as far as the server knows. / 按服务端记录，本局开局将使用的选项。 */
    private int lockedIndex() {
        return Math.min(Math.max(pick.localChoice(), 0), options.size() - 1);
    }

    private int rowAt(Layout laid, double mouseX, double mouseY) {
        int x1 = laid.x() + BLOCK_INSET;
        int x2 = laid.x() + laid.width() - BLOCK_INSET;
        for (int i = 0; i < laid.blocks().size(); i++) {
            Block row = laid.blocks().get(i);
            int top = laid.y() + row.y();
            if (mouseX >= x1 && mouseX < x2 && mouseY >= top && mouseY < top + row.height()) {
                return i;
            }
        }
        return -1;
    }

    // ================================================================ drawing / 绘制

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // The round is still behind Wathe's black fade: keep the world hidden, with no vanilla dim or blur.
        // 对局仍在 Wathe 的黑屏之后：保持世界不可见，不使用原版压暗或模糊。
        context.fill(0, 0, this.width, this.height, 0xFF000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        if (sheets.isEmpty()) {
            return;
        }
        boolean rows = showsRows();
        Layout laid = rows ? choose : sheets.get(lockedIndex());
        drawFrame(context, laid);
        if (rows) {
            int lineY = laid.y() + BAND + 3;
            for (OrderedText line : laid.prompt()) {
                context.drawText(this.textRenderer, line, laid.x() + BLOCK_INSET + 2, lineY, MUTED, true);
                lineY += LINE;
            }
            int hovered = clickable() ? rowAt(laid, mouseX, mouseY) : -1;
            for (int i = 0; i < 2; i++) {
                drawRow(context, laid, i, hovered == i, pick.localChoice() == i);
            }
        } else {
            drawSheet(context, laid, lockedIndex());
        }
    }

    /** Panel, title on the left and the countdown on the right of the band. / 面板，标题带左侧为标题、右侧为倒计时。 */
    private void drawFrame(DrawContext context, Layout laid) {
        int x = laid.x();
        int y = laid.y();
        int w = laid.width();
        ExpressPaint.panel(context, x, y, w, laid.height());
        ExpressPaint.titleBand(context, x, y, w);
        int seconds = (Math.max(0, pick.ticksLeft()) + 19) / 20;
        Text countdown = Text.translatable(COUNTDOWN_KEY, seconds);
        int countdownWidth = this.textRenderer.getWidth(countdown);
        context.drawText(this.textRenderer, countdown, x + w - 7 - countdownWidth, y + 7, COIN, false);
        String title = ExpressPaint.ellipsize(this.textRenderer, this.title.getString(), w - 14 - countdownWidth - 8);
        context.drawText(this.textRenderer, title, x + 7, y + 7, TITLE, false);
    }

    private void drawRow(DrawContext context, Layout laid, int index, boolean hovered, boolean selected) {
        Block row = laid.blocks().get(index);
        Option option = options.get(index);
        int x1 = laid.x() + BLOCK_INSET;
        int x2 = laid.x() + laid.width() - BLOCK_INSET;
        int top = laid.y() + row.y();
        ExpressPaint.rowState(context, x1, top, x2, row.height(), hovered, selected, false);
        int left = x1 + 6;
        int right = x2 - 4;
        int headY = top + ROW_PAD;
        ExpressPaint.gem(context, left, headY + 3, option.rgb(), hovered || selected);
        int textX = left + GEM_SPACE;
        int chipLeft = drawChip(context, option, right, headY, (right - textX) / 3);
        Text prefix = Text.translatable(index == 0 ? KEEP_KEY : SWITCH_KEY);
        context.drawText(this.textRenderer, prefix, textX, headY + 2, selected ? COIN : MUTED, true);
        int nameX = textX + this.textRenderer.getWidth(prefix) + 3;
        String name = ExpressPaint.ellipsize(this.textRenderer, option.name().getString(), chipLeft - 6 - nameX);
        context.drawText(this.textRenderer, name, nameX, headY + 2, hovered || selected ? TEXT_HI : TEXT, true);
        int lineY = headY + HEAD + 2;
        for (OrderedText line : row.lines()) {
            context.drawText(this.textRenderer, line, textX, lineY, MUTED, true);
            lineY += LINE;
        }
    }

    /** The paper sheet naming the role the round starts with. / 写出本局开局身份的纸页。 */
    private void drawSheet(DrawContext context, Layout laid, int index) {
        Block sheet = laid.blocks().get(0);
        Option option = options.get(index);
        int x = laid.x() + BLOCK_INSET;
        int w = laid.width() - 2 * BLOCK_INSET;
        int top = laid.y() + sheet.y();
        ExpressPaint.paper(context, x, top, w, sheet.height());
        int left = x + SHEET_PAD;
        int right = x + w - SHEET_PAD;
        int headY = top + SHEET_PAD;
        ExpressPaint.gem(context, left, headY + 3, option.rgb(), true);
        int textX = left + GEM_SPACE;
        int chipLeft = drawChip(context, option, right, headY, (right - textX) / 3);
        Text hold = Text.translatable(HOLD_KEY, option.name());
        context.drawText(this.textRenderer, ExpressPaint.ellipsize(this.textRenderer, hold.getString(),
                chipLeft - 6 - textX), textX, headY + 2, INK, false);
        if (sheet.lines().isEmpty()) {
            return;
        }
        // A rule in the role colour over a soft ink line, as on the round-start role card.
        // 身份色细线叠在淡墨线上，与开局身份卡一致。
        int ruleY = headY + HEAD + 1;
        context.fill(left, ruleY + 1, right, ruleY + 2, INK_RULE_SOFT);
        context.fill(left, ruleY, left + Math.min(36, right - left), ruleY + 1,
                DecorPalette.mix(0xFF000000 | option.rgb(), INK, 0.35));
        int lineY = ruleY + 4;
        for (OrderedText line : sheet.lines()) {
            context.drawText(this.textRenderer, line, left, lineY, INK, false);
            lineY += LINE;
        }
    }

    /**
     * The faction chip right-aligned at {@code right}, in the role card's recipe (a wash of the faction colour with
     * ink of the same hue); the label is cut to {@code maxWidth}. Returns the chip's left edge, or {@code right}
     * when the role has no faction.
     * 阵营徽记，右对齐于 {@code right}，与开局身份卡同一配方（阵营色淡底配同色系墨色）；标签截断到 {@code maxWidth}。
     * 返回徽记左边缘；没有阵营时返回 {@code right}。
     */
    private int drawChip(DrawContext context, Option option, int right, int y, int maxWidth) {
        if (option.faction() == null) {
            return right;
        }
        String label = ExpressPaint.ellipsize(this.textRenderer, option.faction().getString(),
                Math.max(0, maxWidth - 2 * CHIP_PAD));
        int colour = 0xFF000000 | option.factionRgb();
        int w = this.textRenderer.getWidth(label) + 2 * CHIP_PAD;
        int x = right - w;
        ExpressPaint.roundedFill(context, x, y, w, HEAD, DecorPalette.mix(colour, PAPER, 0.78));
        ExpressPaint.roundedOutline(context, x, y, w, HEAD, DecorPalette.mix(colour, INK, 0.3));
        context.drawText(this.textRenderer, label, x + CHIP_PAD, y + 2, DecorPalette.mix(colour, INK, 0.55), false);
        return x;
    }

    // ================================================================ input / 输入

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && clickable()) {
            int index = rowAt(choose, mouseX, mouseY);
            if (index >= 0) {
                // Every click is sent; the highlight follows when the server's record comes back.
                // 每次点击都会发送；服务端记录回传后高亮随之更新。
                ClientPlayNetworking.send(new DualRoleChoiceC2SPayload(index));
                this.client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        // Esc does nothing during the pick; DualSelectClient takes the sheet down. / 抉择期间 Esc 无效；由 DualSelectClient 撤下本页。
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
