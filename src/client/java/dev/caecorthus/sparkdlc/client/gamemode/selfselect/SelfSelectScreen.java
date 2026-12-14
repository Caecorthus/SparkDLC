package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.ACTIVE_TEXT;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.ALERT_TEXT;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.BAND;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.BODY;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.BRASS;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.BRASS_HI;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.BRASS_LO;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.BUTTON_HOVER;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.COIN;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.EDGE;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.FAINT;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.FOCUS;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.HEADING;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.INK_MUTED;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.MUTED;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.READY_TEXT;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.TEXT;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.TEXT_HI;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.TITLE;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.WELL;
import static dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette.WELL_LIP;

import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Member;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectInputGuard.Deal;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Frame;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Rect;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Kind;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Row;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryInfoCard;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookArticles;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookResources;
import dev.caecorthus.sparkdlc.client.guidebook.render.GuidebookContentRenderer;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPaint;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ReaderPainter;
import dev.caecorthus.sparkdlc.client.text.RoleDisplayTexts;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectChatC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectChoiceC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.guidebook.GuidebookCatalog;
import dev.caecorthus.sparkdlc.guidebook.GuidebookEntry;
import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlock;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookPage;
import dev.caecorthus.sparkdlc.guidebook.decor.DecorPalette;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.resource.language.TranslationStorage;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * The opening screen of a self-select round: a pure black screen, one layout for every seat, drawn with the
 * guidebook's brass panels and paper. A header names the phase and counts it down; the list column on the left holds
 * what the player may read (their role and traits, or the roles offered to their group); the reader in the middle
 * shows the guide article of the row being read, typeset and painted by the guidebook's own renderer; a seat that
 * talks (Witch faction, Team Jiahao) gets the faction column on the right, with who is in the faction, what each
 * picks, and the faction chat.
 * <p>
 * Reading and picking are two actions on purpose: clicking a row only opens its guide, and the "pick this" button
 * under the list sends the pick, so browsing the guides never changes a pick by accident. The mark of the picked row
 * is the pick the server holds ({@code View.choice}), never a local guess. Everything shown is read from the synced
 * {@link SelfSelectComponent} each frame; geometry and hit testing come from {@link SelfSelectLayout}, the rows from
 * {@link SelfSelectTabs}. The screen never closes itself, and Esc only leads to the game menu (the way out of the
 * server), from which the player comes straight back: {@link SelfSelectClient} takes the screen down.
 * <p>
 * 自选局的开局界面：纯黑背景，所有分组共用一套布局，用指南的黄铜面板与纸张绘制。标题带写明阶段并倒计时；左侧列表栏是玩家可以
 * 阅读的内容（自己的身份与词条，或本分组的可选身份）；中间阅读栏显示当前所读那一行的指南正文，由指南自己的排版与绘制代码完成；
 * 可交流的分组（魔女阵营、嘉豪阵营）在右侧有阵营栏：阵营成员、各自的选择，以及阵营聊天。
 * 阅读与选择特意分成两个动作：点击某行只打开其指南，列表下方的“选这个”按钮才发送选择，因此翻看指南不会误改选择。已选标记取自
 * 服务端记录的选择（{@code View.choice}），绝不使用本地推测。显示的一切都逐帧读取同步的 {@link SelfSelectComponent}；几何与
 * 点击判定来自 {@link SelfSelectLayout}，各行来自 {@link SelfSelectTabs}。本界面从不自行关闭，Esc 只通向游戏菜单
 * （离开服务器的途径），离开菜单后立即回到本界面：由 {@link SelfSelectClient} 撤下。
 */
public final class SelfSelectScreen extends Screen {
    static final String TITLE_KEY = "gamemode.sparkdlc.self_select_murder";
    private static final String KEY = "screen.sparkdlc.self_select.";
    private static final int WHEEL_STEP = 22;
    private static final int LINE_STEP = SelfSelectLayout.MEMBER_ROW / 2;
    private static final int CARET_ROOM = 6;
    private static final int RULE = 0x35C5A244;

    private final SelfSelectChatLog chat;

    // What the board said when the rows were last built. / 上次构建各行时告示板的内容。
    private View view = View.NONE;
    private Phase phase = Phase.IDLE;
    private int ticksLeft;
    private int chooseTicksLeft;
    private List<Row> rows = List.of();
    private int selected = -1;
    private @Nullable Frame frame;
    private List<Member> members = List.of();
    // Notes under the list: while picking, one for "nothing picked" and one for "picked"; else at most one.
    // 列表下方的说明：选择阶段有“还没选”与“已选”两种，其余情况至多一种。
    private List<OrderedText> noteUnpicked = List.of();
    private List<OrderedText> notePicked = List.of();

    private int listScroll;
    private int articleScroll;
    private int rosterScroll;
    private int chatScroll;
    // The wrapped chat lines last drawn, and the line kept at the bottom of the log while the reader is scrolled back.
    // 上次绘制的换行后聊天行，以及玩家往回翻看时保持在记录底部的那一行。
    private List<SelfSelectChatLog.Line> chatLines = List.of();
    private long anchorMessage;
    private int anchorPart;
    private boolean draggingArticle;
    private boolean draggingList;
    // Who the chat reaches now; a change forgets the typed line (it was written to other people).
    // 聊天当前能到达的范围；变化时丢弃已输入的文字（那是写给另一批人的）。
    private @Nullable SelfSelectChatLog.Group group;
    // Holds every input to the frame the player saw: the deal it showed, and the row its pick button was enabled for.
    // 让每次输入都对应玩家看到的那一帧：该帧显示的发牌内容，以及该帧“选这个”按钮可用时所对应的行。
    private final SelfSelectInputGuard guard = new SelfSelectInputGuard();
    // The row this frame draws the pick button enabled for; null for none. / 本帧把“选这个”按钮绘制为可用时所对应的行；没有则为 null。
    private @Nullable Row pickDrawn;

    private @Nullable TextFieldWidget chatInput;
    private String chatDraft = "";
    private boolean chatFocused;

    // Laid articles and resolved names, valid for one catalog, measure and text scale. / 排好的正文与解析过的名字，仅对同一目录、版心与文字倍率有效。
    private final Map<String, Article> articles = new HashMap<>();
    private final Map<String, Label> labels = new HashMap<>();
    private @Nullable GuidebookCatalog articleCatalog;
    private int articleMeasure = -1;
    private float articleScale = -1;
    private @Nullable List<Text> tooltip;

    /** A row's name and colour, resolved once. / 一行的名字与颜色，只解析一次。 */
    private record Label(String name, int rgb) {
    }

    /** A guide article laid for the sheet. / 为纸页排好的指南正文。 */
    private record Article(ReaderPainter.PageHeader header, GuidebookContentRenderer.Layout body) {
    }

    SelfSelectScreen(SelfSelectChatLog chat) {
        super(Text.translatable(TITLE_KEY));
        this.chat = chat;
    }

    // ================================================================ following the board / 跟随告示板

    @Override
    protected void init() {
        // A new window size: everything laid for the old one is dropped; the typed line and its focus are kept.
        // 窗口尺寸变了：按旧尺寸排好的内容全部丢弃；已输入的文字与输入焦点保留。
        // (The screen dropped its children and their focus before calling this, so the focus is tracked here.)
        // （界面在调用本方法前已清掉子元素及其焦点，因此输入焦点由本类自己记录。）
        if (chatInput != null) {
            chatDraft = chatInput.getText();
            chatInput = null;
        }
        frame = null;
        draggingArticle = false;
        draggingList = false;
        articles.clear();
        labels.clear();
        chat.invalidateWrap();
        follow();
    }

    /**
     * Brings the rows, the selection and the geometry up to the synced board. Called before every frame and every
     * input, so no event ever acts on a stale row list. The row being read stays selected through a sync when it is
     * still shown; when it is gone (the draw replaced the offer by the final role, a re-deal changed the offer) the
     * default row is selected and its article starts at the top.
     * <p>
     * A sync that changes what a click or a key would do (other rows, another row selected, picks opened or closed,
     * another faction, boxes elsewhere) is reported to the {@link SelfSelectInputGuard}: an input that arrives before
     * the next frame was meant for what the player still sees, so {@link #stale()} has it swallowed instead of
     * applied to the new deal. A sync that only changes whether the row being read can be picked (the server's
     * record of the player's own pick came back) leaves the other inputs alone; the guard holds the pick itself to
     * the button as it was drawn.
     * <p>
     * 让各行、选中项与几何跟上同步的告示板。每帧绘制与每次输入之前调用，因此任何事件都不会作用于过期的行。正在阅读的行在同步后
     * 仍然显示则保持选中；不再显示时（抽签把可选名单换成了最终身份、重新发牌改变了名单）选中默认行，其正文从头显示。
     * 若一次同步改变了点击或按键的含义（行变了、选中的行变了、选择开放或关闭了、换了阵营、区域位置变了），则报告给
     * {@link SelfSelectInputGuard}：在下一帧绘制之前到达的输入是针对玩家眼前仍看到的内容的，因此由 {@link #stale()} 判定后吞掉，
     * 而不是作用于新的一局发牌。只改变“正在阅读的行能否选择”的同步（服务端对本人选择的记录回传了）不影响其他输入；选择本身由
     * guard 按按钮绘制时的状态把关。
     */
    private void follow() {
        if (client == null || client.world == null || textRenderer == null) {
            return;
        }
        SelfSelectComponent board = SelfSelectComponent.KEY.get(client.world.getScoreboard());
        ticksLeft = board.ticksLeft();
        chooseTicksLeft = board.chooseTicksLeft();
        View nextView = board.localView();
        Phase nextPhase = board.phase();
        if (chatInput != null) {
            // The chat channel may become sendable after the screen opened. / 聊天通道可能在界面打开之后才可发送。
            chatInput.setEditable(canChat());
        }
        if (frame != null && nextPhase == phase && nextView.equals(view)) {
            return;
        }
        Deal dealBefore = deal();
        Frame frameBefore = frame;
        int selectedBefore = selected;
        Row previous = selectedRow();
        view = nextView;
        phase = nextPhase;
        SelfSelectChatLog.Group nextGroup = SelfSelectChatLog.group(view);
        chat.enter(nextGroup);
        if (!Objects.equals(nextGroup, group)) {
            // Another faction, or other members: the typed line was meant for the people before.
            // 换了阵营或成员变了：已输入的文字是写给之前那批人的。
            group = nextGroup;
            chatDraft = "";
            if (chatInput != null) {
                chatInput.setText("");
            }
            blurChat();
            chatScroll = 0;
        }
        rows = SelfSelectTabs.rows(view, phase);
        selected = SelfSelectTabs.select(rows, previous, view, phase);
        Row current = selectedRow();
        boolean moved = current == null || !current.sameSubject(previous);
        if (moved) {
            articleScroll = 0;
            draggingArticle = false;
        }
        UUID self = client.player == null ? null : client.player.getUuid();
        members = SelfSelectChatLog.roster(view, phase, self);
        layout();
        listScroll = SelfSelectLayout.settle(frameBefore, frame, rows.size(), selectedBefore, selected, moved,
                listScroll);
        if (guard.synced(dealBefore, deal())) {
            draggingList = false;
        }
    }

    private Deal deal() {
        return new Deal(rows, selected, SelfSelectTabs.picking(view, phase), group, frame);
    }

    /**
     * Whether a sync changed the deal since the frame the player is looking at was drawn. An input for which this
     * holds is swallowed: Enter must not pick a role of a seat the player has not seen yet, and a click on "pick
     * this" must not send an option of an offer that was never drawn.
     * 自玩家眼前这一帧绘制以来，是否有同步改变了发牌内容。此时到达的输入会被吞掉：回车不能替玩家选一个他还没看到的分组里的身份，
     * 点击“选这个”也不能发出一份从未绘制过的名单中的选项。
     */
    private boolean stale() {
        return guard.stale();
    }

    /**
     * Whether a pick input (the button, Enter) sends {@code row}: it can be picked now, and the frame the player is
     * looking at drew the button enabled for it. The button drawn disabled on the held pick ("picked") thus stays
     * dead when the server's record moves to another row just before the click.
     * 一次选择输入（按钮、回车）是否发送 {@code row}：该行此刻可选，且玩家眼前这一帧正是为它把按钮绘制为可用。因此在已选身份上
     * 绘制为不可用（“已选”）的按钮，即使服务端记录在点击前一刻换到了另一行，也仍然不起作用。
     */
    private boolean mayPick(@Nullable Row row) {
        return guard.mayPick(row, canPick(row));
    }

    private void layout() {
        boolean picking = SelfSelectTabs.picking(view, phase);
        boolean faction = view.concerns() && view.seat().talks();
        // The list column's width does not depend on the note, so a first pass gives the width to wrap it to.
        // 列表栏的宽度与说明无关，先排一遍即可得到说明的换行宽度。
        int noteWidth = SelfSelectLayout.frame(new SelfSelectLayout.Spec(width, height, picking, faction, 0,
                members.size())).listView().width();
        noteUnpicked = List.of();
        notePicked = List.of();
        if (picking) {
            noteUnpicked = wrapNote(Text.translatable(KEY + "hint_unpicked"), noteWidth);
            notePicked = wrapNote(Text.translatable(KEY + "hint_picked"), noteWidth);
        } else if (view.role() != null && view.startsAs() != null && !view.startsAs().equals(view.role())) {
            notePicked = wrapNote(Text.translatable(KEY + "starts_as_note", roleLabel(view.startsAs()).name(),
                    roleLabel(view.role()).name()), noteWidth);
        }
        // Both notes of the pick share one reserved height, so picking never moves the button or the list. The
        // height is what the longer one really wraps to (the layout only gives fewer lines when the list would be
        // left with less than two rows), so a narrow column never cuts a sentence short.
        // 选择阶段的两种说明共用同一预留高度，因此选择不会让按钮或列表移位。高度按较长那条实际换行的行数预留（只有当列表会剩下
        // 不足两行时布局才少给），因此栏窄时句子不会被截断。
        int noteLines = Math.max(noteUnpicked.size(), notePicked.size());
        frame = SelfSelectLayout.frame(new SelfSelectLayout.Spec(width, height, picking, faction, noteLines,
                members.size()));
        listScroll = MathHelper.clamp(listScroll, 0, SelfSelectLayout.maxListScroll(frame, rows.size()));
        rosterScroll = MathHelper.clamp(rosterScroll, 0, SelfSelectLayout.maxRosterScroll(frame, members.size()));
        if (frame.measure() != articleMeasure) {
            articles.clear();
        }
        placeChatInput();
    }

    private List<OrderedText> wrapNote(Text text, int wrapWidth) {
        return InventoryInfoCard.wrapParagraph(textRenderer, text, Math.max(1, wrapWidth));
    }

    /** Creates, moves or removes the chat input line to match the frame. / 按当前几何创建、移动或移除聊天输入行。 */
    private void placeChatInput() {
        Rect box = frame == null ? null : frame.chatInput();
        if (box == null) {
            if (chatInput != null) {
                blurChat();
                remove(chatInput);
                chatInput = null;
                chatDraft = "";
            }
            return;
        }
        if (chatInput == null) {
            chatInput = new TextFieldWidget(textRenderer, box.x() + 4, box.y() + 3, chatInputWidth(box), 9,
                    Text.translatable(KEY + "chat"));
            chatInput.setDrawsBackground(false);
            chatInput.setMaxLength(SelfSelectChatC2SPayload.MAX_CHARS);
            chatInput.setEditableColor(TEXT & 0xFFFFFF);
            chatInput.setText(chatDraft);
            addSelectableChild(chatInput);
            if (chatFocused) {
                focusChat();
            }
        } else {
            chatInput.setX(box.x() + 4);
            chatInput.setY(box.y() + 3);
            chatInput.setWidth(chatInputWidth(box));
        }
        chatInput.setEditable(canChat());
    }

    /**
     * The text of the input stops short of the box's right inset, so the caret after a full line still lies inside.
     * 输入文字在输入框右侧缩进之前就停下，因此写满一行后其后的光标仍在框内。
     */
    private static int chatInputWidth(Rect box) {
        return Math.max(1, box.width() - 8 - CARET_ROOM);
    }

    private @Nullable Row selectedRow() {
        return selected >= 0 && selected < rows.size() ? rows.get(selected) : null;
    }

    private boolean canChat() {
        return view.concerns() && view.seat().talks() && ClientPlayNetworking.canSend(SelfSelectChatC2SPayload.ID);
    }

    private boolean canPick(@Nullable Row row) {
        return SelfSelectTabs.canPick(view, phase, row) && ClientPlayNetworking.canSend(SelfSelectChoiceC2SPayload.ID);
    }

    private boolean typing() {
        return chatInput != null && chatInput.isFocused();
    }

    private void focusChat() {
        if (chatInput != null) {
            setFocused(chatInput);
            chatFocused = true;
        }
    }

    private void blurChat() {
        if (typing()) {
            setFocused(null);
        }
        chatFocused = false;
    }

    @Override
    protected void setInitialFocus() {
        // No element takes the focus by itself: with the keyboard as the last input vanilla would focus the chat
        // line as the screen opens, and the arrow keys would then no longer move through the list.
        // 不让任何元素自动获得焦点：上一次输入来自键盘时，原版会在界面打开时把焦点给聊天输入行，方向键就无法在列表中移动了。
    }

    // ================================================================ names and articles / 名字与正文

    private Label label(Row row) {
        return row.trait() ? traitLabel(row.id()) : roleLabel(row.id());
    }

    private Label roleLabel(Identifier id) {
        return labels.computeIfAbsent("r:" + id, key -> {
            Role role = WatheRoles.getRole(id);
            String name = RoleDisplayTexts.roleName(RoleDisplayTextRules.roleTranslationKey(id.getPath())).getString();
            return new Label(name, role == null ? BRASS_HI & 0xFFFFFF : role.color() & 0xFFFFFF);
        });
    }

    private Label traitLabel(Identifier id) {
        return labels.computeIfAbsent("t:" + id, key -> {
            Trait trait = TraitRegistry.get(id);
            String nameKey = trait != null ? trait.nameTranslationKey()
                    : "trait." + id.getNamespace() + "." + id.getPath() + ".name";
            return new Label(Text.translatableWithFallback(nameKey, id.getPath()).getString(),
                    trait == null ? BRASS_HI & 0xFFFFFF : trait.color() & 0xFFFFFF);
        });
    }

    /** A colour kept readable on the dark panels: a dark one is lifted halfway to white. / 保证在暗色面板上可读的颜色：过暗的颜色向白色提亮一半。 */
    private static int legible(int rgb) {
        int r = rgb >> 16 & 255;
        int g = rgb >> 8 & 255;
        int b = rgb & 255;
        if (r * 0.2126 + g * 0.7152 + b * 0.0722 < 145) {
            r = (r + 255) / 2;
            g = (g + 255) / 2;
            b = (b + 255) / 2;
        }
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private ReaderPainter.Sheet sheet() {
        Rect paper = frame.sheet();
        return new ReaderPainter.Sheet(paper.x(), paper.y(), paper.width(), paper.height());
    }

    /**
     * The guide article of {@code row}, laid for the sheet: the guide's entry of that role or trait (an authored page,
     * or the one the guide generates for a role or trait without one), typeset by the guide's renderer at the guide's
     * text size. Demo buttons are left out (they take no space when no demo is playable): a demo would open another
     * screen on top of the opening. The guide reads in Chinese, as everywhere else.
     * {@code row} 的指南正文，按纸页排好：取该身份或词条的指南条目（人工页面，或指南为没有页面的身份、词条生成的页面），由指南的
     * 排版代码按指南的文字大小排版。不显示演示按钮（没有可播放的演示时它们不占位置）：演示会在开局界面之上另开一个界面。
     * 与其他各处一样，指南以中文显示。
     */
    private @Nullable Article article(@Nullable Row row) {
        if (row == null || row.id() == null || frame == null || client == null) {
            return null;
        }
        GuidebookCatalog catalog = GuidebookResources.catalog(client);
        int guiScale = (int) Math.round(client.getWindow().getScaleFactor());
        float scale = SparkDlcClientSettings.guidebookTextSize().scale(guiScale);
        int measure = frame.measure();
        if (catalog != articleCatalog || measure != articleMeasure || scale != articleScale) {
            articles.clear();
            articleCatalog = catalog;
            articleMeasure = measure;
            articleScale = scale;
        }
        boolean picked = SelfSelectTabs.picked(view, phase, row);
        return articles.computeIfAbsent((row.trait() ? "t:" : "r:") + row.id() + (picked ? "*" : ""), key -> {
            TranslationStorage chinese = GuidebookResources.chineseTranslations(client);
            Function<String, String> translate = value -> chinese.hasTranslation(value)
                    ? chinese.get(value) : Text.translatable(value).getString();
            GuidebookEntry entry = catalog.find(row.id().toString()).orElse(null);
            Label label = label(row);
            String title = entry == null ? label.name() : translate.apply(entry.nameKey());
            int gem = entry == null ? label.rgb() : entry.color();
            List<GuidebookBlock> blocks = entry == null
                    ? List.of(GuidebookArticles.paragraph(KEY + "no_guide")) : GuidebookArticles.blocks(entry);
            GuidebookContentRenderer.Layout body = GuidebookContentRenderer.layout(new GuidebookPage(blocks),
                    textRenderer, Math.max(24, (int) Math.floor(measure / scale)), translate).scaled(scale);
            return new Article(ReaderPainter.PageHeader.fit(textRenderer, title, gem, picked,
                    Text.translatable(KEY + "picked_chip").getString(), measure), body);
        });
    }

    private int maxArticleScroll() {
        Article article = article(selectedRow());
        return article == null ? 0 : ReaderPainter.maxScroll(sheet(), article.body(), false);
    }

    // ================================================================ drawing / 绘制

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Pure black, as the owner asked: no world, no blur, no dimmed scrim. / 按所有者要求为纯黑：不显示世界，不模糊，不压暗。
        context.fill(0, 0, this.width, this.height, 0xFF000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        follow();
        if (frame == null) {
            return;
        }
        tooltip = null;
        pickDrawn = null;
        drawHeader(context);
        drawColumn(context, mouseX, mouseY);
        drawReader(context, mouseX, mouseY);
        if (frame.faction() != null) {
            drawFaction(context, mouseX, mouseY, delta);
        }
        if (tooltip != null) {
            int tipWidth = ExpressPaint.tooltipWidth(textRenderer, tooltip);
            int x = MathHelper.clamp(mouseX + 10, 6, Math.max(6, this.width - tipWidth - 6));
            int y = MathHelper.clamp(mouseY - 4, 6, Math.max(6, this.height - 14));
            ExpressPaint.tooltip(context, textRenderer, tooltip, x, y, tipWidth);
        }
        guard.drawn(pickDrawn);
    }

    private String fit(String text, int maxWidth) {
        return SelfSelectChatLog.ellipsize(text, Math.max(0, maxWidth), textRenderer::getWidth);
    }

    private static OrderedText plain(String text) {
        // Drawn with an empty style and no formatting-code parsing. / 以空样式绘制，不解析格式代码。
        return OrderedText.styledForwardsVisitedString(text, Style.EMPTY);
    }

    /** Mode title and phase on the left; the seat chip and the countdown on the right; the phase's time bar below. / 左侧为模式名与阶段；右侧为分组徽记与倒计时；下方是本阶段的时间条。 */
    private void drawHeader(DrawContext context) {
        Rect box = frame.header();
        if (box.height() < 12) {
            return;
        }
        ExpressPaint.panel(context, box.x(), box.y(), box.width(), box.height());
        int textY = box.y() + (box.height() - 8) / 2 - 1;
        int right = box.right() - 8;
        boolean choosing = phase == Phase.CHOOSING;
        boolean open = choosing || phase == Phase.READING;
        if (open) {
            int ticks = Math.max(0, choosing ? chooseTicksLeft : ticksLeft);
            int seconds = (ticks + 19) / 20;
            String countdown = Text.translatable(KEY + "countdown", seconds).getString();
            int countdownWidth = textRenderer.getWidth(countdown);
            context.drawText(textRenderer, countdown, right - countdownWidth, textY, seconds <= 5 ? ALERT_TEXT : COIN,
                    true);
            right -= countdownWidth + 8;
            // The bar empties over the phase. / 时间条随阶段流逝变空。
            float whole = choosing ? SelfSelectComponent.CHOOSE_TICKS : SelfSelectComponent.READ_TICKS;
            int track = box.width() - 12;
            int filled = Math.round(track * MathHelper.clamp(ticks / whole, 0.0F, 1.0F));
            int barY = box.bottom() - 5;
            context.fill(box.x() + 6, barY, box.x() + 6 + track, barY + 1, EDGE);
            context.fill(box.x() + 6, barY, box.x() + 6 + filled, barY + 1, seconds <= 5 ? ALERT_TEXT : BRASS_HI);
        }
        Seat seat = view.seat();
        if (view.concerns() && view.picks()) {
            String seatName = Text.translatable(KEY + "seat." + seat.name().toLowerCase(Locale.ROOT)).getString();
            int colour = legible(seatColour(seat));
            String shown = fit(seatName, (right - box.x() - 8) / 2 - 8);
            int chipWidth = textRenderer.getWidth(shown) + 8;
            int chipX = right - chipWidth;
            ExpressPaint.roundedFill(context, chipX, textY - 2, chipWidth, 11, DecorPalette.mix(colour, BODY, 0.75));
            ExpressPaint.roundedOutline(context, chipX, textY - 2, chipWidth, 11, DecorPalette.mix(colour, BODY, 0.35));
            context.drawText(textRenderer, shown, chipX + 4, textY, colour, false);
            right = chipX - 8;
        }
        int left = box.x() + 8;
        String phaseName = open ? Text.translatable(phaseKey()).getString() : "";
        String modeName = this.title.getString();
        int room = right - left;
        if (phaseName.isEmpty()) {
            context.drawText(textRenderer, fit(modeName, room), left, textY, TITLE, false);
            return;
        }
        String separator = " · ";
        if (textRenderer.getWidth(modeName + separator + phaseName) <= room) {
            context.drawText(textRenderer, modeName, left, textY, TITLE, false);
            int x = left + textRenderer.getWidth(modeName);
            context.drawText(textRenderer, separator, x, textY, FAINT, false);
            context.drawText(textRenderer, phaseName, x + textRenderer.getWidth(separator), textY, TEXT_HI, false);
        } else {
            // Too narrow for both: the phase is what the player needs. / 两者放不下时只写阶段，那才是玩家需要的。
            context.drawText(textRenderer, fit(phaseName, room), left, textY, TEXT_HI, false);
        }
    }

    /**
     * The phase as this player lives it: only a player who picks is told to pick; everyone else (a faction member who
     * keeps the dealt role included) is told that others are picking. 本玩家所处的阶段：只有自选的玩家会被告知“选择身份”，
     * 其余玩家（含保留发到身份的阵营成员）被告知别人正在选。
     */
    private String phaseKey() {
        if (phase != Phase.CHOOSING) {
            return KEY + "phase.reading";
        }
        return KEY + (view.concerns() && view.picks() ? "phase.choosing" : "phase.choosing_viewer");
    }

    private static int seatColour(Seat seat) {
        Identifier faction = switch (seat) {
            case WITCH -> SparkDlcFactions.WITCH;
            case JIAHAO -> SparkDlcFactions.JIAHAO;
            default -> FactionIds.KILLER;
        };
        return SparkFactionApi.getFaction(faction).map(definition -> definition.color() & 0xFFFFFF)
                .orElse(BRASS_HI & 0xFFFFFF);
    }

    /** The list column: rows in a scissored view, then the pick button and the note. / 列表栏：裁剪视口内的各行，其下为“选这个”按钮与说明。 */
    private void drawColumn(DrawContext context, int mouseX, int mouseY) {
        Rect column = frame.column();
        ExpressPaint.panel(context, column.x(), column.y(), column.width(), column.height());
        Rect list = frame.listView();
        int maxScroll = SelfSelectLayout.maxListScroll(frame, rows.size());
        listScroll = MathHelper.clamp(listScroll, 0, maxScroll);
        int hovered = SelfSelectLayout.rowAt(frame, rows.size(), listScroll, mouseX, mouseY);
        int rowRight = SelfSelectLayout.rowRight(frame, rows.size());
        context.enableScissor(list.x(), list.y(), list.right(), list.bottom());
        try {
            for (int i = 0; i < rows.size(); i++) {
                Rect row = SelfSelectLayout.row(frame, i, listScroll);
                if (row.bottom() > list.y() && row.y() < list.bottom()) {
                    drawRow(context, rows.get(i), row, rowRight, i == selected, i == hovered);
                }
            }
            if (rows.isEmpty()) {
                int y = list.y() + 4;
                for (OrderedText line : wrapNote(Text.translatable(KEY + "waiting"), list.width() - 4)) {
                    context.drawText(textRenderer, line, list.x() + 2, y, MUTED, false);
                    y += SelfSelectLayout.LINE;
                }
            }
        } finally {
            context.disableScissor();
        }
        Rect gutter = SelfSelectLayout.listScrollbar(frame, rows.size());
        if (gutter != null) {
            int total = rows.size() * SelfSelectLayout.ROW;
            int thumb = listThumb();
            int thumbY = ExpressPaint.thumbOffset(list.y(), list.height(), thumb, listScroll, list.height(), total);
            ExpressPaint.scrollbarDark(context, list.right() - 3, list.y(), list.height(), thumbY, thumb,
                    draggingList || gutter.contains(mouseX, mouseY));
        }
        Row current = selectedRow();
        boolean pickedCurrent = current != null && SelfSelectTabs.picked(view, phase, current);
        Rect button = frame.pickButton();
        if (button != null) {
            boolean enabled = canPick(current);
            pickDrawn = enabled ? current : null;
            boolean hot = enabled && button.contains(mouseX, mouseY);
            ExpressPaint.roundedFill(context, button.x(), button.y(), button.width(), button.height(),
                    enabled ? (hot ? BUTTON_HOVER : BAND) : WELL);
            ExpressPaint.roundedOutline(context, button.x(), button.y(), button.width(), button.height(),
                    enabled ? (hot ? COIN : BRASS_HI) : BRASS_LO);
            String label = fit(Text.translatable(KEY + (pickedCurrent ? "picked" : "pick")).getString(),
                    button.width() - 8);
            context.drawText(textRenderer, label, button.x() + (button.width() - textRenderer.getWidth(label)) / 2,
                    button.y() + (button.height() - 8) / 2, enabled ? (hot ? COIN : TEXT_HI)
                            : pickedCurrent ? READY_TEXT : FAINT, false);
        }
        Rect note = frame.note();
        if (note != null) {
            boolean unpicked = SelfSelectTabs.picking(view, phase) && SelfSelectTabs.choice(view) == null;
            List<OrderedText> lines = unpicked ? noteUnpicked : notePicked;
            for (int i = 0; i < Math.min(lines.size(), frame.noteLines()); i++) {
                context.drawText(textRenderer, lines.get(i), note.x() + 1, note.y() + i * SelfSelectLayout.LINE + 1,
                        unpicked ? ACTIVE_TEXT : MUTED, false);
            }
        }
    }

    private void drawRow(DrawContext context, Row row, Rect box, int right, boolean current, boolean hovered) {
        if (row.kind() == Kind.HEADER) {
            String caption = Text.translatable(KEY + "section." + row.section().name().toLowerCase(Locale.ROOT))
                    .getString();
            context.drawText(textRenderer, fit(caption, right - box.x() - 4), box.x() + 2, box.y() + 4, HEADING, false);
            context.fill(box.x() + 1, box.bottom() - 2, right - 1, box.bottom() - 1, RULE);
            return;
        }
        ExpressPaint.rowState(context, box.x(), box.y(), right, box.height(), hovered, current, false);
        Label label = label(row);
        ExpressPaint.gem(context, box.x() + 5, box.y() + 5, label.rgb(), current || hovered);
        int nameX = box.x() + SelfSelectLayout.NAME_INSET;
        int room = SelfSelectLayout.nameRoom(frame, rows.size(), 0);
        String name = row.kind() == Kind.STARTS_AS
                ? Text.translatable(KEY + "starts_as", label.name()).getString() : label.name();
        if (SelfSelectTabs.picked(view, phase, row)) {
            // The gilt chip marks the pick the server holds; without room for its label only the star is drawn.
            // 金箔徽记标出服务端记录的选择；放不下文字时只画星标。
            OrderedText chip = plain(Text.translatable(KEY + "picked_chip").getString());
            boolean whole = textRenderer.getWidth(name)
                    <= SelfSelectLayout.nameRoom(frame, rows.size(), ExpressPaint.chipWidth(textRenderer, chip));
            ExpressPaint.chip(context, textRenderer, whole ? chip : null, right - SelfSelectLayout.NAME_MARGIN,
                    box.y() + 2);
            room = SelfSelectLayout.nameRoom(frame, rows.size(),
                    ExpressPaint.chipWidth(textRenderer, whole ? chip : null));
        }
        String shown = fit(name, room);
        if (hovered && !shown.equals(name)) {
            tooltip = List.of(Text.literal(name));
        }
        context.drawText(textRenderer, shown, nameX, box.y() + 4, legible(label.rgb()), true);
    }

    /** The reader: a brass panel around the guide's paper sheet and the article painted by the guide's reader. / 阅读栏：黄铜面板包着指南的纸页，正文由指南的阅读器绘制。 */
    private void drawReader(DrawContext context, int mouseX, int mouseY) {
        Rect reader = frame.reader();
        ReaderPainter.Sheet sheet = sheet();
        context.draw(() -> {
            ExpressPaint.panel(context, reader.x(), reader.y(), reader.width(), reader.height());
            ReaderPainter.sheet(context, sheet);
        });
        Region viewport = sheet.viewport();
        if (viewport.width() <= 0 || viewport.height() <= 0) {
            return;
        }
        Article article = article(selectedRow());
        if (article == null) {
            context.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
            try {
                int y = viewport.y() + 10;
                for (OrderedText line : wrapNote(Text.translatable(KEY + "waiting"), frame.measure())) {
                    context.drawText(textRenderer, line, sheet.textLeft(), y, INK_MUTED, false);
                    y += SelfSelectLayout.LINE + 2;
                }
            } finally {
                context.disableScissor();
            }
            return;
        }
        int maxScroll = ReaderPainter.maxScroll(sheet, article.body(), false);
        articleScroll = MathHelper.clamp(articleScroll, 0, maxScroll);
        boolean thumbHot = draggingArticle || (maxScroll > 0 && sheet.scrollHit().contains(mouseX, mouseY));
        int scroll = articleScroll;
        context.draw(() -> ReaderPainter.content(context, textRenderer, sheet, article.header(), article.body(),
                scroll, thumbHot, false, null, false));
    }

    /** The faction column: who is in the faction and what each picks, then the faction chat. / 阵营栏：阵营成员及各自的选择，其下为阵营聊天。 */
    private void drawFaction(DrawContext context, int mouseX, int mouseY, float delta) {
        Rect panel = frame.faction();
        ExpressPaint.panel(context, panel.x(), panel.y(), panel.width(), panel.height());
        caption(context, frame.rosterLabel(), KEY + "roster", false);
        Rect roster = frame.roster();
        int maxRoster = SelfSelectLayout.maxRosterScroll(frame, members.size());
        rosterScroll = MathHelper.clamp(rosterScroll, 0, maxRoster);
        if (roster.height() > 0) {
            int right = roster.right() - (maxRoster > 0 ? 5 : 0);
            context.enableScissor(roster.x(), roster.y(), roster.right(), roster.bottom());
            try {
                for (int i = 0; i < members.size(); i++) {
                    Rect row = SelfSelectLayout.member(frame, i, rosterScroll);
                    if (row.bottom() > roster.y() && row.y() < roster.bottom()) {
                        drawMember(context, members.get(i), row, right);
                    }
                }
            } finally {
                context.disableScissor();
            }
            if (maxRoster > 0) {
                int total = members.size() * SelfSelectLayout.MEMBER_ROW;
                int thumb = Math.min(roster.height(), ExpressPaint.thumbSize(roster.height(), roster.height(), total));
                int thumbY = ExpressPaint.thumbOffset(roster.y(), roster.height(), thumb, rosterScroll,
                        roster.height(), total);
                ExpressPaint.scrollbarDark(context, roster.right() - 3, roster.y(), roster.height(), thumbY, thumb,
                        false);
            }
        }
        Rect log = frame.chatLog();
        List<SelfSelectChatLog.Line> lines = chat.lines(Math.max(1, log.width() - 4), textRenderer::getWidth);
        if (chatScroll > 0 && lines != chatLines) {
            // The log changed under a reader who scrolled back (a new line, the oldest dropped at the cap, another
            // width): they stay on the line they were reading.
            // 玩家往回翻看时记录发生了变化（来了新行、达到上限后最早的行被丢弃、宽度变了）：仍停在原来阅读的那一行。
            chatScroll = SelfSelectChatLog.scrollTo(lines, anchorMessage, anchorPart);
        }
        chatLines = lines;
        chatScroll = MathHelper.clamp(chatScroll, 0, SelfSelectLayout.maxChatScroll(frame, lines.size()));
        anchorChat();
        // Newer lines below are announced in the caption, where no chat text is drawn. / “下方还有更新的行”标在标题栏里，那里不画聊天文字。
        caption(context, frame.chatLabel(), KEY + "chat", chatScroll > 0);
        int visible = SelfSelectLayout.chatLines(frame);
        int first = Math.max(0, lines.size() - visible - chatScroll);
        context.enableScissor(log.x(), log.y(), log.right(), log.bottom());
        try {
            if (lines.isEmpty()) {
                int y = log.y() + 1;
                for (OrderedText line : wrapNote(Text.translatable(KEY + "chat.empty"), log.width() - 4)) {
                    context.drawText(textRenderer, line, log.x() + 2, y, FAINT, false);
                    y += SelfSelectLayout.LINE;
                }
            }
            for (int i = first; i < Math.min(lines.size(), first + visible); i++) {
                SelfSelectChatLog.Line line = lines.get(i);
                int y = log.y() + (i - first) * SelfSelectLayout.LINE + 1;
                String name = line.text().substring(0, line.nameChars());
                String rest = line.text().substring(line.nameChars());
                context.drawText(textRenderer, plain(name), log.x() + 2, y, line.self() ? COIN : BRASS_HI, false);
                context.drawText(textRenderer, plain(rest), log.x() + 2 + textRenderer.getWidth(plain(name)), y, TEXT,
                        false);
            }
        } finally {
            context.disableScissor();
        }
        Rect input = frame.chatInput();
        ExpressPaint.roundedFill(context, input.x(), input.y(), input.width(), input.height(), WELL);
        ExpressPaint.roundedOutline(context, input.x(), input.y(), input.width(), input.height(),
                typing() ? FOCUS : WELL_LIP);
        if (chatInput != null) {
            if (!typing() && chatInput.getText().isEmpty()) {
                // Drawn here, cut to the box: the widget's own placeholder is never cut and would run out of a narrow
                // column. / 在此绘制并按输入框截断：输入框自带的占位文字不会截断，栏窄时会画到框外。
                context.drawText(textRenderer, fit(Text.translatable(KEY + "chat.hint").getString(),
                        input.width() - 8), input.x() + 4, input.y() + 3, FAINT, false);
            }
            // Nothing of the widget (its caret, a glyph's shadow) is drawn outside the well.
            // 输入框的任何部分（光标、字形阴影）都不会画到输入槽之外。
            context.enableScissor(input.x() + 1, input.y() + 1, input.right() - 1, input.bottom() - 1);
            try {
                chatInput.render(context, mouseX, mouseY, delta);
            } finally {
                context.disableScissor();
            }
        }
    }

    /** Remembers the line now at the bottom of the scrolled-back log. / 记下往回翻看时位于记录底部的那一行。 */
    private void anchorChat() {
        int bottom = chatLines.size() - 1 - chatScroll;
        if (chatScroll > 0 && bottom >= 0) {
            anchorMessage = chatLines.get(bottom).message();
            anchorPart = chatLines.get(bottom).part();
        }
    }

    /** A caption with its rule; {@code more} adds the "newer lines below" mark at its right end. / 带分隔线的标题；{@code more} 时在右端加上“下方还有更新的行”标记。 */
    private void caption(DrawContext context, Rect box, String key, boolean more) {
        context.drawText(textRenderer, fit(Text.translatable(key).getString(), box.width() - 4 - (more ? 9 : 0)),
                box.x() + 2, box.y() + 1, HEADING, false);
        if (more) {
            ExpressPaint.chevron(context, box.right() - 8, box.y() + 3, true, COIN);
        }
        context.fill(box.x() + 1, box.bottom() - 2, box.right() - 1, box.bottom() - 1, RULE);
    }

    /** A roster row: the member's name, and under it what they pick or their role. / 名单的一行：成员名字，其下为所选身份或最终身份。 */
    private void drawMember(DrawContext context, Member member, Rect box, int right) {
        int x = box.x() + 2;
        String you = member.self() ? Text.translatable(KEY + "you").getString() : "";
        int youWidth = textRenderer.getWidth(you);
        String name = fit(member.name(), right - x - youWidth);
        context.drawText(textRenderer, plain(name), x, box.y() + 2, member.self() ? TEXT_HI : TEXT, false);
        if (!you.isEmpty()) {
            context.drawText(textRenderer, you, x + textRenderer.getWidth(plain(name)), box.y() + 2, MUTED, false);
        }
        int lineY = box.y() + 12;
        switch (member.status()) {
            case NOT_PICKED -> context.drawText(textRenderer,
                    fit(Text.translatable(KEY + "mate.not_picked").getString(), right - x - 8), x + 8, lineY, FAINT,
                    false);
            case UNKNOWN -> context.drawText(textRenderer, ExpressPaint.ELLIPSIS, x + 8, lineY, FAINT, false);
            case PICKING, FINAL -> {
                Label label = roleLabel(member.role());
                boolean decided = member.status() == SelfSelectChatLog.Status.FINAL;
                ExpressPaint.gem(context, x, lineY + 1, label.rgb(), decided);
                String text = decided ? label.name()
                        : Text.translatable(KEY + "mate.picking", label.name()).getString();
                context.drawText(textRenderer, fit(text, right - x - 8), x + 8, lineY,
                        decided ? legible(label.rgb()) : DecorPalette.mix(legible(label.rgb()), BODY, 0.3), false);
            }
        }
    }

    // ================================================================ input / 输入

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        follow();
        if (frame == null || button != 0) {
            return false;
        }
        if (stale()) {
            return true;
        }
        Rect input = frame.chatInput();
        if (input != null && chatInput != null && input.contains(mouseX, mouseY)) {
            focusChat();
            chatInput.mouseClicked(mouseX, mouseY, button);
            return true;
        }
        blurChat();
        Rect pick = frame.pickButton();
        Row current = selectedRow();
        if (pick != null && pick.contains(mouseX, mouseY)) {
            if (mayPick(current)) {
                sendPick(current);
            }
            return true;
        }
        int index = SelfSelectLayout.rowAt(frame, rows.size(), listScroll, mouseX, mouseY);
        if (index >= 0) {
            if (rows.get(index).selectable()) {
                read(index);
                click();
            }
            return true;
        }
        Rect gutter = SelfSelectLayout.listScrollbar(frame, rows.size());
        if (gutter != null && gutter.contains(mouseX, mouseY)) {
            draggingList = true;
            listScroll = SelfSelectLayout.listScrollAt(frame, rows.size(), listThumb(), mouseY);
            return true;
        }
        if (maxArticleScroll() > 0 && sheet().scrollHit().contains(mouseX, mouseY)) {
            draggingArticle = true;
            dragArticle(mouseY);
            return true;
        }
        return false;
    }

    /** Opens the guide of row {@code index}; picks nothing. / 打开第 {@code index} 行的指南；不做任何选择。 */
    private void read(int index) {
        if (index == selected || index < 0 || index >= rows.size() || !rows.get(index).selectable()) {
            return;
        }
        selected = index;
        articleScroll = 0;
        draggingArticle = false;
        listScroll = SelfSelectLayout.reveal(frame, rows.size(), index, listScroll);
    }

    private void sendPick(Row row) {
        // The chip follows when the server's record comes back. / 服务端记录回传后徽记随之更新。
        ClientPlayNetworking.send(new SelfSelectChoiceC2SPayload(row.option()));
        click();
    }

    private void click() {
        if (client != null) {
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private int listThumb() {
        int height = frame.listView().height();
        return Math.min(height, ExpressPaint.thumbSize(height, height, rows.size() * SelfSelectLayout.ROW));
    }

    /** Centre the thumb on the pointer, on the track the reader paints. / 滑块中心跟随指针，轨道与阅读器绘制的一致。 */
    private void dragArticle(double mouseY) {
        Article article = article(selectedRow());
        if (article == null) {
            return;
        }
        ReaderPainter.Sheet sheet = sheet();
        Region viewport = sheet.viewport();
        int track = viewport.height() - 4;
        int thumb = ExpressPaint.thumbSize(track, viewport.height(), ReaderPainter.contentHeight(article.body(), false));
        double fraction = (mouseY - (viewport.y() + 2) - thumb / 2.0) / Math.max(1, track - thumb);
        articleScroll = (int) Math.round(MathHelper.clamp(fraction, 0, 1)
                * ReaderPainter.maxScroll(sheet, article.body(), false));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button == 0 && draggingArticle && frame != null) {
            dragArticle(mouseY);
            return true;
        }
        if (button == 0 && draggingList && frame != null) {
            listScroll = SelfSelectLayout.listScrollAt(frame, rows.size(), listThumb(), mouseY);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            draggingArticle = false;
            draggingList = false;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        follow();
        if (frame == null || verticalAmount == 0) {
            return false;
        }
        if (frame.column().contains(mouseX, mouseY)) {
            listScroll = MathHelper.clamp(listScroll - (int) Math.round(verticalAmount * SelfSelectLayout.ROW), 0,
                    SelfSelectLayout.maxListScroll(frame, rows.size()));
        } else if (frame.reader().contains(mouseX, mouseY)) {
            articleScroll = MathHelper.clamp(articleScroll - (int) Math.round(verticalAmount * WHEEL_STEP), 0,
                    maxArticleScroll());
        } else if (frame.faction() != null && frame.faction().contains(mouseX, mouseY)) {
            if (mouseY < frame.chatLabel().y()) {
                rosterScroll = MathHelper.clamp(rosterScroll - (int) Math.round(verticalAmount * LINE_STEP), 0,
                        SelfSelectLayout.maxRosterScroll(frame, members.size()));
            } else {
                // Wheel up reads older lines. / 滚轮向上查看更早的行。
                chatScroll = MathHelper.clamp(chatScroll + (int) Math.signum(verticalAmount) * 2, 0,
                        SelfSelectLayout.maxChatScroll(frame, chatLines.size()));
                anchorChat();
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        follow();
        if (frame == null) {
            return false;
        }
        boolean enter = keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            // Esc never closes the opening. It leaves the input line; from there it opens the game menu, the one way
            // out of the server, and the opening is back as soon as the menu is left.
            // Esc 不会关闭开局界面：先退出输入行；不在输入时打开游戏菜单（离开服务器的唯一途径），离开菜单后开局界面立即回来。
            if (typing()) {
                blurChat();
            } else {
                SelfSelectClient.openGameMenu(client);
            }
            return true;
        }
        if (stale()) {
            return true;
        }
        if (typing()) {
            // While a line is being typed every key belongs to the input: none reaches the screen's own keys.
            // 输入文字时所有按键都归输入行：不会触发界面自己的按键。
            if (enter) {
                sendChat();
            } else {
                chatInput.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_UP -> read(SelfSelectTabs.step(rows, selected, -1));
            case GLFW.GLFW_KEY_DOWN -> read(SelfSelectTabs.step(rows, selected, 1));
            case GLFW.GLFW_KEY_TAB -> read(SelfSelectTabs.step(rows, selected, hasShiftDown() ? -1 : 1));
            case GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN -> articleScroll = MathHelper.clamp(articleScroll
                    + (keyCode == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1) * Math.max(1, sheet().viewport().height() - 12),
                    0, maxArticleScroll());
            case GLFW.GLFW_KEY_HOME -> articleScroll = 0;
            case GLFW.GLFW_KEY_END -> articleScroll = maxArticleScroll();
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                // Enter is the chat key where there is a chat; elsewhere it picks the role being read.
                // 有聊天的分组里回车是聊天键；其余分组里回车选择正在阅读的身份。
                if (chatInput != null) {
                    focusChat();
                } else if (mayPick(selectedRow())) {
                    sendPick(selectedRow());
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        // Only a focused input takes characters (Enter or a click focuses it): a movement key still held as the
        // opening begins repeats, and must not fill the line.
        // 只有获得焦点的输入行才接收字符（回车或点击获得焦点）：开局时仍按着的移动键会连发，不能让它填满输入行。
        follow();
        if (!typing()) {
            return false;
        }
        if (!stale()) {
            chatInput.charTyped(chr, modifiers);
        }
        return true;
    }

    private void sendChat() {
        if (chatInput == null) {
            return;
        }
        String text = SelfSelectChatLog.outgoing(chatInput.getText());
        if (text.isEmpty() || !canChat()) {
            return;
        }
        ClientPlayNetworking.send(new SelfSelectChatC2SPayload(text));
        chatInput.setText("");
        chatScroll = 0;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        // Esc never closes the opening (see keyPressed); SelfSelectClient takes the screen down. / Esc 不会关闭开局界面（见 keyPressed）；由 SelfSelectClient 撤下本界面。
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public Text getNarratedTitle() {
        if (phase == Phase.CHOOSING || phase == Phase.READING) {
            return ScreenTexts.joinSentences(this.title, Text.translatable(phaseKey()));
        }
        return this.title;
    }
}
