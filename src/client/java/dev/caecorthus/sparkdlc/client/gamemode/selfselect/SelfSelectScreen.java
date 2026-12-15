package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Caption;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Member;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectInputGuard.Deal;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Frame;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Page;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Rect;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Kind;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Row;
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
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmote;
import dev.caecorthus.sparkdlc.guidebook.GuidebookCatalog;
import dev.caecorthus.sparkdlc.guidebook.GuidebookEntry;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookBlock;
import dev.caecorthus.sparkdlc.guidebook.content.GuidebookPage;
import dev.caecorthus.sparkdlc.guidebook.decor.DecorPalette;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
 * The opening screen of a self-select round: a pure black screen, one layout for every seat, styled as a
 * night train ticket. The phase sits above the list on the right (the player's role and traits, or the group's
 * offer). To its left the guidebook's own renderer lays out and paints the open article. All three faction
 * seats see the team, picks and emotes on the left. Only the two named teams get text and voice.
 * The clock stays centred for every seat.
 * <p>
 * Reading and picking are two actions on purpose: clicking a row only opens its guide, and the "pick this" button
 * under the list sends the pick, so browsing the guides never changes a pick by accident. The mark of the picked row
 * is the pick the server holds ({@code View.choice}), never a local guess. Everything shown is read from the synced
 * {@link SelfSelectComponent} each frame; geometry and hit testing come from {@link SelfSelectLayout}, the rows from
 * {@link SelfSelectTabs}. The screen never closes itself, and Esc only leads to the game menu (the way out of the
 * server), from which the player comes straight back: {@link SelfSelectClient} takes the screen down.
 * <p>
 * 自选局的开局界面：纯黑背景，所有分组共用一套布局，以夜车票为主题。阶段标题在右侧列表（自己的身份与词条，或本分组的
 * 可选身份）上方。列表左边显示当前所读那一行的指南正文，由指南自己的排版与绘制代码完成。三个阵营都在最左侧显示成员、选择和表情。
 * 仅显示人名的阵营有文字和语音。所有分组的倒计时均居中。
 * 阅读与选择特意分成两个动作：点击某行只打开其指南，列表下方的“选这个”按钮才发送选择，因此翻看指南不会误改选择。已选标记取自
 * 服务端记录的选择（{@code View.choice}），绝不使用本地推测。显示的一切都逐帧读取同步的 {@link SelfSelectComponent}；几何与
 * 点击判定来自 {@link SelfSelectLayout}，各行来自 {@link SelfSelectTabs}。本界面从不自行关闭，Esc 只通向游戏菜单
 * （离开服务器的途径），离开菜单后立即回到本界面：由 {@link SelfSelectClient} 撤下。
 */
public final class SelfSelectScreen extends Screen {
    static final String TITLE_KEY = "gamemode.sparkdlc.self_select_murder";
    private static final String KEY = "screen.sparkdlc.self_select.";
    private static final int WHEEL_STEP = 22;
    private static final int CARET_ROOM = 6;
    private static final int BANNER_ACCENT_ROOM = 4;
    private static final int BLACK = 0xFF000000;
    private static final int NIGHT = 0xFF101C28;
    private static final int SLATE = 0xFF213649;
    private static final int RULE = 0xFF364D61;
    private static final int MUTED = 0xFF9DB6C9;
    private static final int TEXT = 0xFFEDF4F7;
    private static final int AMBER = 0xFFFFC96A;
    private static final int MINT = 0xFF75EAC1;
    private static final int CORAL = 0xFFFF887A;
    private static final int PAPER = 0xFFF2F1E8;
    private static final int INK = 0xFF162637;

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
    // The choice/result stays in view while the list scrolls. / 滚动列表时仍看得到自己的选择或抽签结果。
    private List<OrderedText> headline = List.of();
    private List<OrderedText> detail = List.of();
    private int noteColor;
    private List<OrderedText> promotion = List.of();

    private int listScroll;
    private int articleScroll;
    private int rosterScroll;
    private int chatScroll;
    // The wrapped chat lines last drawn, and the line kept at the bottom of the log while the reader is scrolled back.
    // 上次绘制的换行后聊天行，以及玩家往回翻看时保持在记录底部的那一行。
    private List<SelfSelectChatLog.Line> chatLines = List.of();
    private @Nullable SelfSelectChatLog.Line anchor;
    private List<SelfSelectChatLog.Line> wrappedChat = List.of();
    private int emoteRevision = -1;
    private boolean speaking;
    private final SelfSelectEmotePicker picker = new SelfSelectEmotePicker();
    private boolean pickerKeyHeld;
    private boolean pickerEnterHeld;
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
    private record Article(String title, GuidebookContentRenderer.Layout body) {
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
        emoteRevision = -1;
        pickerKeyHeld = false;
        pickerEnterHeld = false;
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
        // Follow both logs before rendering or accepting input, even between the sync and the next client tick.
        // 同步到下一客户端刻之间也要先更新两份记录，避免画出上一组的表情或发错分组。
        SelfSelectChatLog.Group nextGroup = SelfSelectEmoteLog.group(view);
        SelfSelectClient.emotes().enter(nextGroup);
        chat.enter(view.seat().talks() ? nextGroup : null);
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
            rosterScroll = 0;
            anchor = null;
            chatLines = List.of();
            wrappedChat = List.of();
            emoteRevision = -1;
            speaking = false;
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
        listScroll = SelfSelectLayout.settle(frameBefore, frame, selectedBefore, selected, moved, listScroll);
        if (guard.synced(dealBefore, deal())) {
            draggingList = false;
            picker.close();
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
        Seat seat = view.seat();
        // The list column's width does not depend on the note, so a first pass gives the width to wrap it to.
        // 列表栏的宽度与说明无关，先排一遍即可得到说明的换行宽度。
        int noteWidth = SelfSelectLayout.frame(new SelfSelectLayout.Spec(width, height, picking, seat, 0,
                members.size(), rows.size())).column().width() - 2 * SelfSelectLayout.NOTE_PAD;
        int noteLines = prepareNote(noteWidth);
        frame = SelfSelectLayout.frame(new SelfSelectLayout.Spec(width, height, picking, seat, noteLines,
                members.size(), rows.size()));
        preparePromotion();
        listScroll = MathHelper.clamp(listScroll, 0, SelfSelectLayout.maxListScroll(frame));
        rosterScroll = MathHelper.clamp(rosterScroll, 0, SelfSelectLayout.maxRosterScroll(frame, members.size()));
        if (frame.measure() != articleMeasure) {
            articles.clear();
        }
        placeChatInput();
    }

    /**
     * Reserve the tallest hint so an acknowledgement or a teammate's pick cannot move the list or the button.
     * The draw can wrap both role names in full, even when the player goes on to read a trait.
     * 按最高的提示预留，选择回传或队友选择时列表与按钮不会移位。抽签后可以换行显示两个完整身份名，切到词条也看得到。
     */
    private int prepareNote(int room) {
        headline = List.of();
        detail = List.of();
        Identifier chosen = SelfSelectTabs.choice(view);
        if (SelfSelectTabs.picking(view, phase)) {
            List<OrderedText> pending = wrapNote(Text.translatable(KEY + "hint_unpicked"), room);
            List<OrderedText> picked = wrapNote(Text.translatable(KEY + "hint_picked"), room);
            List<OrderedText> shared = view.seat().signals()
                    ? wrapNote(Text.translatable(KEY + "hint_shared"), room) : List.of();
            String title = chosen == null ? tr("pending") : tr("picked_chip") + " " + roleLabel(chosen).name();
            headline = List.of(plain(fit(title, room)));
            detail = chosen == null ? pending : SelfSelectTabs.contested(view, rows, members) ? shared : picked;
            noteColor = chosen == null ? AMBER : MINT;
            return 1 + Math.max(shared.size(), Math.max(pending.size(), picked.size()));
        }
        SelfSelectTabs.Result result = SelfSelectTabs.result(view, phase);
        if (result == SelfSelectTabs.Result.NONE) {
            return 0;
        }
        noteColor = switch (result) {
            case WON -> MINT;
            case LOST -> CORAL;
            default -> AMBER;
        };
        Text title = result == SelfSelectTabs.Result.LOST
                ? Text.translatable(KEY + "result.lost", roleLabel(chosen).name())
                : Text.translatable(KEY + (result == SelfSelectTabs.Result.WON ? "result.won" : "result.random"));
        headline = wrapNote(title, room);
        String role = roleLabel(view.role()).name();
        detail = wrapNote(Text.translatable(KEY + "result.role", role), room);
        return headline.size() + detail.size();
    }

    private void preparePromotion() {
        SelfSelectTabs.Promotion path = SelfSelectTabs.promotion(view, phase, selectedRow());
        promotion = path == null ? List.of() : wrapNote(Text.translatable(KEY + "starts_as_note",
                roleLabel(path.start()).name(), roleLabel(path.target()).name()), frame.measure());
    }

    private Page page() {
        return frame.page(promotion.size());
    }

    private static String tr(String key, Object... args) {
        return Text.translatable(KEY + key, args).getString();
    }

    private List<OrderedText> wrapNote(Text text, int wrapWidth) {
        // The same line-break rules apply beside the sender, on the ticket and in the draw result.
        // 聊天正文、票面说明和抽签结果共用标点避头尾规则。
        return SelfSelectChatLog.wrap(text.getString(), Math.max(1, wrapWidth), textRenderer::getWidth)
                .stream().map(SelfSelectScreen::plain).toList();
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
            chatInput = new TextFieldWidget(textRenderer, box.x() + 4, box.y() + 4, chatInputWidth(box), 9,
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
            chatInput.setY(box.y() + 4);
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
            return new Label(name, role == null ? MUTED & 0xFFFFFF : role.color() & 0xFFFFFF);
        });
    }

    // Both the preview and the echo use the same identity ink as the role list, even without a local offer.
    // 预览和回传都用身份列表的颜色，即使本地没有可选名单也一样。
    private Caption emoteCaption(SelfSelectEmote emote, @Nullable Identifier role) {
        if (role == null || !emote.namesRole()) {
            return new Caption(Text.translatable(emote.translationKey()).getString());
        }
        Label label = roleLabel(role);
        Text name = Text.literal(label.name()).withColor(legible(label.rgb()) & 0xFFFFFF);
        return Caption.translated(Text.translatable(emote.roleTranslationKey(), name));
    }

    private Label traitLabel(Identifier id) {
        return labels.computeIfAbsent("t:" + id, key -> {
            Trait trait = TraitRegistry.get(id);
            String nameKey = trait != null ? trait.nameTranslationKey()
                    : "trait." + id.getNamespace() + "." + id.getPath() + ".name";
            return new Label(Text.translatableWithFallback(nameKey, id.getPath()).getString(),
                    trait == null ? MUTED & 0xFFFFFF : trait.color() & 0xFFFFFF);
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
        return articles.computeIfAbsent((row.trait() ? "t:" : "r:") + row.id(), key -> {
            TranslationStorage chinese = GuidebookResources.chineseTranslations(client);
            Function<String, String> translate = value -> chinese.hasTranslation(value)
                    ? chinese.get(value) : Text.translatable(value).getString();
            GuidebookEntry entry = catalog.find(row.id().toString()).orElse(null);
            Label label = label(row);
            String title = entry == null ? label.name() : translate.apply(entry.nameKey());
            List<GuidebookBlock> blocks = entry == null
                    ? List.of(GuidebookArticles.paragraph(KEY + "no_guide")) : GuidebookArticles.blocks(entry);
            GuidebookContentRenderer.Layout body = GuidebookContentRenderer.layout(new GuidebookPage(blocks),
                    textRenderer, Math.max(24, (int) Math.floor(measure / scale)), translate).scaled(scale);
            return new Article(title, body);
        });
    }

    private int maxArticleScroll() {
        Article article = article(selectedRow());
        return article == null ? 0 : page().maxScroll(article.body().displayHeight());
    }

    // ================================================================ drawing / 绘制

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Pure black, as the owner asked: no world, no blur, no dimmed scrim. / 按所有者要求为纯黑：不显示世界，不模糊，不压暗。
        context.fill(0, 0, this.width, this.height, BLACK);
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
        if (frame.faction() != null) {
            drawFaction(context, mouseX, mouseY, delta);
        }
        drawReader(context, mouseX, mouseY);
        drawColumn(context, mouseX, mouseY);
        if (tooltip != null && !picker.open()) {
            drawTooltip(context, mouseX, mouseY, tooltip);
        }
        guard.drawn(pickDrawn);
    }

    /** Even a long name can never cover the clock. / 即使是长名字的提示也不会挡住时钟。 */
    private void drawTooltip(DrawContext c, int mouseX, int mouseY, List<Text> lines) {
        Rect tip = frame.tooltip(mouseX, mouseY, ExpressPaint.tooltipWidth(textRenderer, lines) + 8,
                lines.size() * 11 + 7, promotion.size());
        int x = tip.x() + 4;
        int y = tip.y() + 4;
        c.getMatrices().push();
        c.getMatrices().translate(0, 0, 400);
        c.fill(tip.x(), tip.y(), tip.right(), tip.bottom(), RULE);
        c.fill(tip.x() + 1, tip.y() + 1, tip.right() - 1, tip.bottom() - 1, NIGHT);
        for (Text line : lines) {
            c.drawText(textRenderer, plain(fit(line.getString(), tip.width() - 8)), x, y, TEXT, false);
            y += 11;
        }
        c.getMatrices().pop();
    }

    private String fit(String text, int maxWidth) {
        return SelfSelectChatLog.ellipsize(text, Math.max(0, maxWidth), textRenderer::getWidth);
    }

    private static OrderedText plain(String text) {
        // Drawn with an empty style and no formatting-code parsing. / 以空样式绘制，不解析格式代码。
        return OrderedText.styledForwardsVisitedString(text, Style.EMPTY);
    }

    private int secondsLeft() {
        return (Math.max(0, phase == Phase.CHOOSING ? chooseTicksLeft : ticksLeft) + 19) / 20;
    }

    /** A fixed pair of departure-board digits. The lamps fill from the left: each lit segment is one server
     * second of this phase that has passed, so a full bar means time is up (owner, 2026-12-14).
     * 发车牌固定两位数。灯条从左往右亮：每亮一段代表本阶段已经过去的一秒，亮满即时间到（所有者 2026-12-14），
     * 只认服务端的时间。 */
    private void drawHeader(DrawContext c) {
        Rect box = frame.header();
        Rect clock = frame.clock();
        int x = box.x();
        int y = box.y();
        int seconds = secondsLeft();
        int light = seconds <= 5 ? CORAL : phase == Phase.CHOOSING ? AMBER : MINT;
        int total = (phase == Phase.CHOOSING ? SelfSelectComponent.CHOOSE_TICKS : SelfSelectComponent.READ_TICKS) / 20;

        // Build the right heading back from the phase. Drop the mode first, keeping the lock and clock clear.
        // 从最右侧的阶段名向左排，空间不足时先省略模式名，保留锁与倒计时。
        String mode = title.getString();
        boolean locked = phase == Phase.CHOOSING && view.seat().signals() && !view.picks();
        int textStart = clock.right() + 4 + 22;
        int lockWidth = locked ? 11 : 0;
        String phaseName = fit(tr(SelfSelectTabs.phaseKey(view, phase)), box.right() - textStart - lockWidth);
        int phaseX = box.right() - textRenderer.getWidth(phaseName);
        int modeX = phaseX - (locked ? 15 : 12) - textRenderer.getWidth(mode);
        boolean showMode = modeX >= textStart;
        c.draw(() -> {
            trainBadge(c, (showMode ? modeX : phaseX - lockWidth) - 21, y + 3);
            // Equal lamps with a wider gap every five seconds. / 灯格等宽，每五秒多留一段空隙。
            int lamps = box.width() - (total - 1) - 3 * ((total - 1) / 5);
            int lit = DecorPalette.mix(light, NIGHT, 0.17);
            for (int i = 0; i < total; i++) {
                int base = x + i + 3 * (i / 5);
                c.fill(base + lamps * i / total, box.bottom() - 2, base + lamps * (i + 1) / total, box.bottom(),
                        i < total - seconds ? lit : SLATE);
            }
        });
        int cx = clock.x() + clock.width() / 2;
        digit(c, cx - 17, y, seconds / 10, light);
        digit(c, cx + 1, y, seconds % 10, light);
        c.drawText(textRenderer, fit(tr("seconds"), 9), cx + 19, y + 7, light, false);

        if (showMode) {
            c.drawText(textRenderer, mode, modeX, y + 7, MUTED, false);
            if (!locked) {
                chevron(c, phaseX - 8, y + 8, MUTED, false);
            }
        }
        if (locked) {
            // Mark the fixed assignment beside the phase, leaving the role itself open for reading.
            // 锁标在阶段旁，表示身份已定，身份行仍可打开阅读。
            int start = phaseX - lockWidth;
            c.fill(start + 1, y + 6, start + 6, y + 10, MUTED);
            c.fill(start + 2, y + 7, start + 5, y + 10, BLACK);
            c.fill(start, y + 9, start + 7, y + 15, MUTED);
            c.fill(start + 3, y + 11, start + 4, y + 13, NIGHT);
        }
        c.drawText(textRenderer, phaseName, phaseX, y + 7, phase == Phase.READING ? MINT : TEXT, false);

        // A locked member keeps the team ticket. A viewer has only their own role, never a guessed faction.
        // 已定身份的成员保留阵营票签。观看者只标本人的身份，不推测阵营。
        Label seat = null;
        if (view.concerns() && view.seat().signals()) {
            String team = tr("seat." + view.seat().name().toLowerCase(Locale.ROOT));
            if (view.selfNumber() > 0) {
                // The ticket stays visible even when the local row scrolls away. / 本人那行滚出名单后，票签上仍有自己的编号。
                team += " · " + SelfSelectEmotePicker.numberLabel(view.selfNumber());
            }
            seat = new Label(team, seatColour(view.seat()));
        } else if (view.role() != null) {
            seat = roleLabel(view.role());
        }
        if (seat != null) {
            int color = legible(seat.rgb());
            String name = fit(seat.name(), clock.x() - x - 26);
            ticket(c, x, y + 3, x + textRenderer.getWidth(name) + 18, y + 18, DecorPalette.mix(color, NIGHT, 0.82));
            c.fill(x + 5, y + 6, x + 7, y + 15, color);
            c.drawText(textRenderer, name, x + 11, y + 7, color, false);
        }
    }

    private void digit(DrawContext c, int x, int y, int value, int color) {
        c.fill(x, y, x + 16, y + 10, SLATE);
        c.fill(x, y + 11, x + 16, y + 21, NIGHT);
        c.fill(x + 1, y, x + 15, y + 1, RULE);
        String number = Integer.toString(value);
        doubleText(c, number, x + 9 - textRenderer.getWidth(number), y + 4, color);
    }

    private void doubleText(DrawContext c, String value, int x, int y, int color) {
        c.getMatrices().push();
        c.getMatrices().translate(x, y, 0);
        c.getMatrices().scale(2, 2, 1);
        c.drawText(textRenderer, value, 0, 0, color, false);
        c.getMatrices().pop();
    }

    private static void trainBadge(DrawContext c, int x, int y) {
        c.fill(x + 3, y, x + 12, y + 1, AMBER);
        c.fill(x + 2, y + 1, x + 13, y + 11, AMBER);
        c.fill(x + 1, y + 1, x + 14, y + 2, AMBER);
        c.fill(x + 3, y + 3, x + 12, y + 7, SLATE);
        c.fill(x + 2, y + 8, x + 13, y + 11, 0xFFBA7632);
        c.fill(x + 3, y + 8, x + 5, y + 10, TEXT);
        c.fill(x + 10, y + 8, x + 12, y + 10, TEXT);
        for (int i = 0; i < 4; i++) {
            c.fill(x + 4 - i, y + 11 + i, x + 6 - i, y + 12 + i, AMBER);
            c.fill(x + 9 + i, y + 11 + i, x + 11 + i, y + 12 + i, AMBER);
        }
        c.fill(x + 3, y + 13, x + 12, y + 14, AMBER);
    }

    private static void ticket(DrawContext c, int x, int y, int right, int bottom, int color) {
        int mid = (y + bottom) / 2;
        c.fill(x, y, right, bottom, color);
        c.fill(x, mid - 2, x + 1, mid + 2, BLACK);
        c.fill(x, mid - 1, x + 2, mid + 1, BLACK);
        c.fill(right - 1, mid - 2, right, mid + 2, BLACK);
        c.fill(right - 2, mid - 1, right, mid + 1, BLACK);
    }

    private static void chevron(DrawContext c, int x, int y, int color, boolean left) {
        for (int i = 0; i < 3; i++) {
            int px = x + (left ? 2 - i : i);
            c.fill(px, y + i, px + 2, y + i + 1, color);
            c.fill(px, y + 4 - i, px + 2, y + 5 - i, color);
        }
    }

    private static int seatColour(Seat seat) {
        Identifier faction = switch (seat) {
            case WITCH -> SparkDlcFactions.WITCH;
            case JIAHAO -> SparkDlcFactions.JIAHAO;
            default -> FactionIds.KILLER;
        };
        return SparkFactionApi.getFaction(faction).map(definition -> definition.color() & 0xFFFFFF)
                .orElse(MUTED & 0xFFFFFF);
    }

    /** Scroll only the route. Keep the choice or the result visible. / 仅滚动列表，选择或抽签结果保持可见。 */
    private void drawColumn(DrawContext context, int mouseX, int mouseY) {
        Rect list = frame.listView();
        int maxScroll = SelfSelectLayout.maxListScroll(frame);
        listScroll = MathHelper.clamp(listScroll, 0, maxScroll);
        int hovered = SelfSelectLayout.rowAt(frame, listScroll, mouseX, mouseY);
        int rowRight = SelfSelectLayout.rowRight(frame);
        if (frame.listLabel() != null) {
            caption(context, frame.listLabel(), KEY + "section.options", false);
        }
        context.enableScissor(list.x(), list.y(), list.right(), list.bottom());
        try {
            context.draw(() -> {
                for (int i = frame.firstRow(); i < rows.size(); i++) {
                    Rect row = SelfSelectLayout.row(frame, i, listScroll);
                    if (row.bottom() > list.y() && row.y() < list.bottom()) {
                        drawRow(context, i, row, rowRight, i == selected, i == hovered);
                    }
                }
                if (rows.isEmpty()) {
                    int y = list.y() + 4;
                    for (OrderedText line : wrapNote(Text.translatable(KEY + "waiting"), list.width() - 4)) {
                        context.drawText(textRenderer, line, list.x() + 2, y, MUTED, false);
                        y += SelfSelectLayout.LINE;
                    }
                }
            });
        } finally {
            context.disableScissor();
        }
        Rect gutter = SelfSelectLayout.listScrollbar(frame);
        if (gutter != null) {
            int total = frame.listHeight();
            int thumb = listThumb();
            int thumbY = ExpressPaint.thumbOffset(list.y(), list.height(), thumb, listScroll, list.height(), total);
            scrollbar(context, gutter, thumbY, thumb, draggingList || gutter.contains(mouseX, mouseY));
        }
        Row current = selectedRow();
        boolean pickedCurrent = current != null && SelfSelectTabs.picked(view, phase, current);
        Rect button = frame.pickButton();
        if (button != null) {
            boolean enabled = canPick(current);
            pickDrawn = enabled ? current : null;
            boolean hot = enabled && button.contains(mouseX, mouseY);
            int color = enabled ? (hot ? 0xFFFFE6A6 : AMBER) : pickedCurrent ? 0xFF153B36 : SLATE;
            ticket(context, button.x(), button.y(), button.right(), button.bottom(), color);
            String key = pickedCurrent ? "picked" : SelfSelectTabs.choice(view) == null ? "pick" : "change";
            // Spell out the target while browsing away from the held pick. Keep a complete verb on narrow seats.
            // 浏览其他身份时写明按钮要选谁；窄栏放不下全名就用完整短句。
            int room = button.width() - SelfSelectLayout.BUTTON_MARGINS;
            String label = tr(key);
            if (!pickedCurrent && current != null) {
                String named = tr(key + "_role", label(current).name());
                if (textRenderer.getWidth(named) <= room) {
                    label = named;
                } else if (hot) {
                    tooltip = List.of(Text.literal(named));
                }
            }
            label = fit(label, room);
            int x = button.x() + (button.width() - textRenderer.getWidth(label) - (enabled ? 9 : 0)) / 2;
            int y = button.y() + (button.height() - 8) / 2;
            if (enabled) {
                // Point to the open guide. The mode breadcrumb still reads left to right.
                // 箭头指向当前指南，顶部的模式与阶段仍从左向右读。
                chevron(context, x, y + 1, NIGHT, true);
                x += 9;
            }
            context.drawText(textRenderer, label, x, y, enabled ? NIGHT : pickedCurrent ? MINT : MUTED, false);
        }
        Rect note = frame.note();
        if (note != null) {
            int x = note.x() + SelfSelectLayout.NOTE_PAD;
            int y = note.y() + SelfSelectLayout.NOTE_PAD - 1
                    + Math.max(0, frame.noteLines() - headline.size() - detail.size()) * SelfSelectLayout.LINE / 2;
            context.fill(note.x(), note.y(), note.right(), note.bottom(),
                    DecorPalette.mix(noteColor, NIGHT, button == null ? 0.88 : 0.96));
            context.fill(note.x(), note.y(), note.x() + 2, note.bottom(), noteColor);
            if (button != null) {
                Identifier chosen = SelfSelectTabs.choice(view);
                if (chosen != null && note.contains(mouseX, mouseY)) {
                    tooltip = List.of(Text.literal(roleLabel(chosen).name()));
                }
            }
            context.enableScissor(note.x(), note.y(), note.right(), note.bottom());
            try {
                for (OrderedText line : headline) {
                    context.drawText(textRenderer, line, x, y, noteColor, false);
                    y += SelfSelectLayout.LINE;
                }
                y += 2;
                for (OrderedText line : detail) {
                    context.drawText(textRenderer, line, x, y, button == null ? TEXT : MUTED, false);
                    y += SelfSelectLayout.LINE;
                }
            } finally {
                context.disableScissor();
            }
        }
    }

    /** Reading moves the lit stop. The mint check belongs to the server pick, and the gold head counts only mates.
     * 亮起的站点是正在阅读的行，绿勾表示服务端记录的选择，金色人像只统计队友。 */
    private void drawRow(DrawContext c, int index, Rect box, int right, boolean current, boolean hovered) {
        Row row = rows.get(index);
        int x = box.x();
        int y = box.y() + (box.height() - SelfSelectLayout.ROW) / 2;
        if (row.kind() == Kind.HEADER) {
            caption(c, new Rect(x, box.y(), right - x, SelfSelectLayout.LABEL),
                    KEY + "section." + row.section().name().toLowerCase(Locale.ROOT), false);
            return;
        }
        Label label = label(row);
        int color = legible(label.rgb());
        boolean picked = SelfSelectTabs.picked(view, phase, row);
        boolean unlimited = SelfSelectTabs.unlimited(view, row);
        int others = SelfSelectTabs.wantedByOthers(row, members);
        boolean reference = row.kind() == Kind.KILLER_OPTION;
        if (current || hovered) {
            c.fill(x, box.y() + 1, right, box.bottom(), current ? DecorPalette.mix(color, NIGHT, 0.84) : NIGHT);
        }
        if (current) {
            c.fill(x, box.y() + 1, x + 2, box.bottom(), color);
        }
        if (unlimited) {
            for (int px = x + 2; px < right - 2; px += 4) {
                c.fill(px, box.y(), px + 2, box.y() + 1, RULE);
            }
        }

        // Keep the route by the paper, badges on the outside. Only the open guide fills a stop.
        // 线路贴着纸面，徽记靠外。只有正在读的站点填实。
        // The Undercover's reference list has no selectable route. / 卧底看的杀手名单是资料，不连接成自选线路。
        int node = x + 7;
        if (unlimited) {
            infinity(c, node - 1, y + 8, color);
        } else if (reference) {
            c.fill(node - 2, y + 8, node + 3, y + 9, color);
        } else {
            if (index > 0 && rows.get(index - 1).selectable()) {
                c.fill(node, box.y(), node + 1, y + 6, RULE);
            }
            if (index + 1 < rows.size() && rows.get(index + 1).selectable()
                    && !SelfSelectTabs.unlimited(view, rows.get(index + 1))) {
                c.fill(node, y + 11, node + 1, box.bottom(), RULE);
            }
            c.fill(node - 2, y + 6, node + 3, y + 11, color);
            if (current) {
                c.fill(x + 2, y + 8, node - 2, y + 9, color);
            } else {
                c.fill(node - 1, y + 7, node + 2, y + 10, hovered ? NIGHT : BLACK);
            }
        }

        String name = row.kind() == Kind.STARTS_AS ? tr("starts_as", label.name()) : label.name();
        int end = right - SelfSelectLayout.NAME_MARGIN;
        int cursor = end;
        if (picked) {
            cursor -= SelfSelectLayout.PICK_MARK;
            checkMark(c, cursor, y + 5);
        }
        if (others > 0) {
            if (picked) {
                cursor -= SelfSelectLayout.MARK_GAP;
            }
            cursor -= SelfSelectLayout.MATE_MARK;
            person(c, cursor + 1, y + 5, AMBER);
            String count = others < 10 ? Integer.toString(others) : "+";
            c.drawText(textRenderer, count, cursor + 7, y + 5, AMBER, false);
        }
        if (unlimited) {
            String tag = tr("unlimited");
            int size = textRenderer.getWidth(tag) + (cursor == end ? 0 : SelfSelectLayout.MARK_GAP);
            if (textRenderer.getWidth(name) <= SelfSelectLayout.nameRoom(frame, end - cursor + size)) {
                cursor -= size;
                c.drawText(textRenderer, tag, cursor, y + 5, MUTED, false);
            }
        }
        int room = SelfSelectLayout.nameRoom(frame, end - cursor);
        String shown = fit(name, room);
        if (hovered && (!shown.equals(name) || others > 0 || unlimited)) {
            List<Text> lines = new ArrayList<>();
            lines.add(Text.literal(name));
            if (others > 0) {
                lines.add(Text.translatable(KEY + "wanted", others));
            }
            if (unlimited) {
                lines.add(Text.translatable(KEY + "unlimited_hint"));
            }
            tooltip = lines;
        }
        int ink = current ? TEXT : reference ? MUTED : color;
        c.drawText(textRenderer, shown, x + SelfSelectLayout.NAME_INSET, y + 5, ink, false);
    }

    private static void person(DrawContext c, int x, int y, int color) {
        c.fill(x + 1, y, x + 4, y + 3, color);
        c.fill(x, y + 4, x + 5, y + 7, color);
    }

    private static void infinity(DrawContext c, int x, int y, int color) {
        for (int side = -1; side <= 1; side += 2) {
            int loop = x + side * 3;
            int inner = Math.min(loop, loop - side);
            c.fill(inner, y - 2, inner + 2, y - 1, color);
            c.fill(inner, y + 2, inner + 2, y + 3, color);
            c.fill(loop + side, y - 1, loop + side + 1, y + 2, color);
            c.fill(x + side, y - 1, x + side + 1, y, color);
            c.fill(x + side, y + 1, x + side + 1, y + 2, color);
        }
        c.fill(x, y, x + 1, y + 1, color);
    }

    private static void checkMark(DrawContext c, int x, int y) {
        for (int i = 0; i < 3; i++) {
            c.fill(x + i, y + 3 + i, x + i + 2, y + 5 + i, MINT);
        }
        for (int i = 0; i < 6; i++) {
            c.fill(x + 2 + i, y + 5 - i, x + 4 + i, y + 7 - i, MINT);
        }
    }

    /** The ticket head and promotion stay put. Only the guide's laid body and its scrollbar move.
     * 票头与晋升说明固定，只有指南排好的正文与滑块滚动。 */
    private void drawReader(DrawContext c, int mouseX, int mouseY) {
        Row row = selectedRow();
        Article article = article(row);
        Page page = page();
        Rect sheet = frame.sheet();
        Rect text = page.text();
        Rect notice = page.notice();
        c.draw(() -> {
            c.fill(sheet.x(), sheet.y(), sheet.right(), sheet.bottom(), PAPER);
            if (row != null && article != null) {
                drawBanner(c, frame.banner(), article.title(), legible(label(row).rgb()), row.kind() == Kind.KILLER_OPTION);
            }
            if (notice != null) {
                c.fill(notice.x(), notice.y(), notice.right(), notice.bottom(), 0xFFE4DDF1);
                c.fill(notice.x(), notice.bottom() - 1, notice.right(), notice.bottom(), 0xFFC0B5D5);
                int y = notice.y() + 3;
                for (OrderedText line : promotion) {
                    if (y + 9 > notice.bottom()) {
                        break;
                    }
                    c.drawText(textRenderer, line, text.x(), y, 0xFF463361, false);
                    y += SelfSelectLayout.LINE;
                }
            }
        });
        if (article == null) {
            c.drawText(textRenderer, fit(tr("waiting"), text.width()), text.x(), text.y(), INK, false);
            return;
        }

        int total = article.body().displayHeight();
        int max = page.maxScroll(total);
        articleScroll = MathHelper.clamp(articleScroll, 0, max);
        int top = text.y() - articleScroll;
        c.enableScissor(text.x(), text.y(), text.right(), text.bottom());
        try {
            c.draw(() -> ReaderPainter.body(c, textRenderer, article.body(), text.x(), top,
                    text.y(), text.bottom(), null));
        } finally {
            c.disableScissor();
        }
        // A shallow edge fade leaves most of the last Chinese line at full contrast.
        // 窄渐隐只覆盖行边，末行汉字仍能看清。
        if (articleScroll > 0) {
            c.fillGradient(text.x(), text.y(), text.right(), text.y() + 4, 1, PAPER, PAPER & 0xFFFFFF);
        }
        if (articleScroll < max) {
            c.fillGradient(text.x(), text.bottom() - 4, text.right(), text.bottom(), 1, PAPER & 0xFFFFFF, PAPER);
        }
        if (max > 0) {
            Rect track = page.scrollHit();
            int thumb = ExpressPaint.thumbSize(track.height(), text.height(), total);
            int y = ExpressPaint.thumbOffset(track.y(), track.height(), thumb, articleScroll, text.height(), total);
            c.fill(track.x() + 2, track.y(), track.x() + 3, track.bottom(), 0xFFC4C8C4);
            c.fill(track.x() + 1, y, track.x() + 4, y + thumb,
                    draggingArticle || track.contains(mouseX, mouseY) ? INK : 0xFF607481);
        }
    }

    /** The title owns the space first. Fit the landscape to the remaining pixels, dropping carriages on short tickets.
     * 先给标题留足宽度，再按余量绘制夜景，窄车票少画几节车厢。 */
    private void drawBanner(DrawContext c, Rect box, String title, int color, boolean reference) {
        int x = box.x();
        int y = box.y();
        int end = box.right();
        int room = box.width() - 16;
        boolean large = textRenderer.getWidth(title) * 2 <= room;
        String shown = fit(title, room);
        int art = room - textRenderer.getWidth(shown) * (large ? 2 : 1) - BANNER_ACCENT_ROOM;
        // An Undercover can scroll the reference heading out of sight. Keep the open guide distinct from their role.
        // 卧底翻看资料时，右侧的只看标题可能滚出视野。票头另标明当前页不是本人的身份。
        String tag = reference ? tr("reference") : "";
        int tagWidth = textRenderer.getWidth(tag) + 8;
        boolean showTag = reference && art >= tagWidth + 8;
        if (showTag) {
            art -= tagWidth + 8;
        }
        c.fillGradient(x, y, end, box.bottom(), 0xFF112237, 0xFF315467);
        if (art >= 48) {
            nightTrain(c, box, art);
        }
        c.fill(x, box.bottom() - 3, end, box.bottom(), 0xFF0C1825);
        int mid = y + box.height() / 2 - 1;
        if (showTag) {
            int left = x + 15 + textRenderer.getWidth(shown) * (large ? 2 : 1);
            ExpressPaint.roundedFill(c, left, mid - 7, tagWidth, 13, NIGHT);
            c.drawText(textRenderer, tag, left + 4, mid - 4, MUTED, false);
        }
        // Pair the ticket's colour with the open stop across the gap, clear of the locomotive.
        // 票头色条与对面正在阅读的站点同色，和车头留出间距。
        c.fill(end - 3, mid - 9, end, mid + 9, color);
        if (large) {
            doubleText(c, shown, x + 9, mid - 8, TEXT);
        } else {
            c.drawText(textRenderer, shown, x + 9, mid - 4, TEXT, false);
        }
    }

    /** The wheels stay on the rail. In a low window shrink the sky and move the moon clear of the chimney.
     * 车轮始终贴着轨道。矮窗口压低天空，把月亮移到烟囱旁。 */
    private static void nightTrain(DrawContext c, Rect box, int width) {
        int end = box.right() - BANNER_ACCENT_ROOM;
        int top = box.y();
        int y = box.bottom() - SelfSelectLayout.BANNER;
        boolean low = box.height() < SelfSelectLayout.BANNER;
        int night = 0xFF0C1825;
        int sky = 0xFF729AA5;
        int moon = 0xFFFFDF9A;
        int left = end - width;
        for (int i = 6; i < width - 4; i += 17) {
            int sy = top + 2 + i * 7 % (low ? 6 : 11);
            c.fill(end - i, sy, end - i + 1, sy + 1, i % 2 == 0 ? TEXT : sky);
        }
        int mx = end - 22;
        if (low) {
            c.fill(mx - 2, top + 1, mx + 2, top + 10, moon);
            c.fill(mx - 4, top + 2, mx + 4, top + 9, moon);
            c.fill(mx - 5, top + 4, mx + 5, top + 7, moon);
            c.fill(mx + 2, top + 5, mx + 12, top + 6, sky);
        } else {
            c.fill(mx - 3, y + 3, mx + 3, y + 17, moon);
            c.fill(mx - 5, y + 4, mx + 5, y + 16, moon);
            c.fill(mx - 6, y + 5, mx + 6, y + 15, moon);
            c.fill(mx - 7, y + 7, mx + 7, y + 13, moon);
            c.fill(mx + 1, y + 12, mx + 12, y + 13, sky);
            c.fill(mx + 6, y + 10, mx + 15, y + 11, sky);
        }

        // Distant ridges, then the near pines. / 远山与近处的松林。
        int ridge = Math.min(width, low ? 128 : 180);
        for (int i = 0; i < ridge / 32; i++) {
            int peak = end - 8 - i * 32;
            int h = (i % 2 == 0 ? 10 : 14) - (low ? 4 : 0);
            for (int j = 0; j < h; j++) {
                c.fill(Math.max(left, peak - j * 2), y + 22 - h + j, Math.min(end, peak + j * 2 + 2),
                        y + 23 - h + j, 0xFF507586);
            }
        }
        for (int i = 4; i < ridge - 7; i += 9) {
            int pine = end - i;
            int h = (low ? 3 : 4) + (i / 9) % 3;
            for (int j = 0; j < h; j++) {
                c.fill(pine - j, y + 23 - 2 * (h - j), Math.min(end, pine + j + 1),
                        y + 25 - 2 * (h - j), 0xFF1D394C);
            }
            c.fill(pine, y + 23, pine + 1, y + 29, 0xFF1D394C);
        }
        // Boiler, chimney and cab, with the last light in each window. / 锅炉、烟囱、驾驶室与车窗灯火。
        int nose = end - 6;
        c.fill(nose - 20, y + 19, nose, y + 26, night);
        c.fill(nose - 6, y + 15, nose - 3, y + 20, night);
        c.fill(nose - 7, y + 14, nose - 2, y + 16, night);
        c.fill(nose - 12, y + 17, nose - 9, y + 20, night);
        c.fill(nose - 21, y + 15, nose - 12, y + 17, night);
        c.fill(nose - 20, y + 16, nose - 13, y + 20, night);
        c.fill(nose - 18, y + 17, nose - 15, y + 20, AMBER);
        c.fill(nose - 1, y + 20, nose + 1, y + 22, moon);
        c.fill(nose - 20, y + 24, nose, y + 25, 0xFF96523C);
        c.fill(nose - 21, y + 26, nose + 2, y + 27, night);
        for (int i = nose - 18; i < nose; i += 5) {
            c.fill(i, y + 27, i + 3, y + 29, night);
        }
        for (int car = nose - 22; car - 19 >= Math.max(left, end - (low ? 88 : 128)); car -= 20) {
            c.fill(car - 18, y + 17, car - 1, y + 18, night);
            c.fill(car - 19, y + 18, car, y + 27, night);
            c.fill(car - 19, y + 24, car, y + 25, 0xFF96523C);
            for (int i = 0; i < 4; i++) {
                c.fill(car - 17 + i * 4, y + 20, car - 15 + i * 4, y + 23, i == 1 ? sky : AMBER);
            }
            c.fill(car - 16, y + 27, car - 13, y + 29, night);
            c.fill(car - 6, y + 27, car - 3, y + 29, night);
        }
    }

    /** The faction column: who is in the faction and what each picks, then the faction chat. / 阵营栏：阵营成员及各自的选择，其下为阵营聊天。 */
    private void drawFaction(DrawContext context, int mouseX, int mouseY, float delta) {
        drawRoster(context, mouseX, mouseY);
        long now = SelfSelectEmoteLog.now();
        boolean enabled = SelfSelectClient.emotes().maySend(now);
        Set<UUID> voices = view.seat().talks() ? SelfSelectClient.talkers().talking(SelfSelectTalkers.now()) : Set.of();
        speaking = !voices.isEmpty();
        int above;
        if (picker.open()) {
            var tray = frame.picker(speaking);
            int option = SelfSelectTabs.emoteOption(view, selectedRow(), picker.focused());
            Identifier role = option < 0 ? null : view.options().get(option);
            picker.drawTray(context, textRenderer, tray, enabled, emoteCaption(picker.focused(), role));
            above = tray.panel().y();
        } else {
            above = drawConversation(context, frame.log(speaking));
        }
        SelfSelectEmotePicker.drawPops(context, textRenderer, frame, above, now);
        Rect strip = frame.heads(speaking);
        if (strip != null) {
            SelfSelectHeads.draw(context, textRenderer, strip, view, voices);
        }
        picker.drawLauncher(context, textRenderer, frame, enabled, frame.overLauncher(mouseX, mouseY));
        Rect input = frame.chatInput();
        if (input != null) {
            drawChatInput(context, input, mouseX, mouseY, delta);
        }
    }

    private void drawRoster(DrawContext context, int mouseX, int mouseY) {
        Rect roster = frame.roster();
        int maxRoster = SelfSelectLayout.maxRosterScroll(frame, members.size());
        rosterScroll = MathHelper.clamp(rosterScroll, 0, maxRoster);
        Rect heading = frame.rosterLabel();
        if (maxRoster > 0) {
            // Your number may be off screen. Show which part of the team is visible beside the scroll thumb.
            // 自己的编号可能不在视野内，配合滑块标明当前显示了全队的哪几行。
            int first = rosterScroll / frame.memberHeight() + 1;
            int last = Math.ceilDiv(rosterScroll + roster.height(), frame.memberHeight());
            String range = first + "–" + last + "/" + members.size();
            int x = heading.right() - 2 - textRenderer.getWidth(range);
            if (x >= heading.x() + SelfSelectLayout.ROSTER_TITLE) {
                context.drawText(textRenderer, range, x, heading.y() + 3, MUTED, false);
                heading = new Rect(heading.x(), heading.y(), x - heading.x() - 2, heading.height());
            }
        }
        caption(context, heading, KEY + "roster", false);
        if (roster.height() > 0) {
            Rect gutter = SelfSelectLayout.rosterScrollbar(frame, members.size());
            boolean overRows = roster.contains(mouseX, mouseY) && (gutter == null || !gutter.contains(mouseX, mouseY));
            context.enableScissor(roster.x(), roster.y(), roster.right(), roster.bottom());
            try {
                for (int i = 0; i < members.size(); i++) {
                    Rect row = SelfSelectLayout.member(frame, i, rosterScroll);
                    if (row.bottom() > roster.y() && row.y() < roster.bottom()) {
                        drawMember(context, members.get(i), row, overRows && row.contains(mouseX, mouseY));
                    }
                }
            } finally {
                context.disableScissor();
            }
            if (gutter != null) {
                int total = members.size() * frame.memberHeight();
                int thumb = Math.min(roster.height(), ExpressPaint.thumbSize(roster.height(), roster.height(), total));
                int thumbY = ExpressPaint.thumbOffset(roster.y(), roster.height(), thumb, rosterScroll,
                        roster.height(), total);
                scrollbar(context, gutter, thumbY, thumb, false);
            }
        }
    }

    private int drawConversation(DrawContext context, Rect log) {
        int width = Math.max(1, log.width() - 4);
        var emotes = SelfSelectClient.emotes();
        var wrapped = chat.lines(width, textRenderer::getWidth);
        if (wrapped != wrappedChat || emoteRevision != emotes.revision()) {
            wrappedChat = wrapped;
            emoteRevision = emotes.revision();
            chatLines = SelfSelectChatLog.merge(wrapped, emotes.lines(), width, textRenderer::getWidth,
                    SelfSelectEmotePicker::numberLabel, line -> emoteCaption(line.emote(), line.role()));
            // A rewrap or a new message in either log keeps the bottom item of a scrolled-back conversation.
            // 两份记录中任一份换行或收到新消息，都保留回滚时底部的那一行。
            if (chatScroll > 0 && anchor != null) {
                chatScroll = SelfSelectChatLog.scrollTo(chatLines, anchor);
            }
        }
        var lines = chatLines;
        chatScroll = MathHelper.clamp(chatScroll, 0, SelfSelectLayout.maxChatScroll(log, lines.size()));
        anchorChat();
        int visible = SelfSelectLayout.chatLines(log);
        int end = lines.size() - chatScroll;
        int first = Math.max(0, end - visible);
        int breaks = 0;
        for (int i = first + 1; i < end; i++) {
            if (lines.get(i).part() == 0) {
                breaks++;
            }
        }
        String empty = view.seat().talks() ? "chat.empty" : "team_emotes.empty";
        List<OrderedText> hint = lines.isEmpty()
                ? wrapNote(Text.translatable(KEY + empty), log.width() - 4) : List.of();
        SelfSelectLayout.Conversation conversation = SelfSelectLayout.conversation(log,
                lines.isEmpty() ? hint.size() : end - first, breaks);
        // Newer lines below are announced in the caption, where no chat text is drawn. / “下方还有更新的行”标在标题栏里，那里不画聊天文字。
        caption(context, conversation.heading(), KEY + (view.seat().talks() ? "chat" : "team_emotes"), chatScroll > 0);
        context.enableScissor(log.x(), log.y(), log.right(), log.bottom());
        try {
            int y = conversation.top() + (conversation.lineHeight() - 8) / 2;
            for (OrderedText line : hint) {
                context.drawText(textRenderer, line, log.x() + 2, y, MUTED, false);
                y += conversation.lineHeight();
            }
            for (int i = first; i < end; i++) {
                SelfSelectChatLog.Line line = lines.get(i);
                if (i > first && line.part() == 0) {
                    y += conversation.messageGap();
                }
                drawChatLine(context, line, log.x() + 2, y);
                y += conversation.lineHeight();
            }
        } finally {
            context.disableScissor();
        }
        return conversation.heading().y();
    }

    /** Line content is independent of wrapping, scroll anchoring and the input field.
     * 行内绘制与换行、滚动定位和输入框彼此独立。 */
    private void drawChatLine(DrawContext context, SelfSelectChatLog.Line line, int x, int y) {
        if (!line.prefix().isEmpty()) {
            context.drawText(textRenderer, plain(line.prefix()), x, y, line.self() ? MINT : AMBER, false);
        }
        int start = x + line.bodyX();
        if (line.icon() != null) {
            SelfSelectEmoteArt.draw(context, line.icon().id(), start - SelfSelectChatLog.ICON_WIDTH, y - 1,
                    SelfSelectChatLog.ICON_WIDTH - 2);
        }
        if (line.emote()) {
            SelfSelectEmotePicker.drawCaption(context, textRenderer, line.body(), start, y);
        } else {
            context.drawText(textRenderer, plain(line.body().text()), start, y, TEXT, false);
        }
    }

    private void drawChatInput(DrawContext context, Rect input, int mouseX, int mouseY, float delta) {
        ExpressPaint.roundedFill(context, input.x(), input.y(), input.width(), input.height(), NIGHT);
        ExpressPaint.roundedOutline(context, input.x(), input.y(), input.width(), input.height(),
                typing() ? MINT : RULE);
        if (chatInput != null) {
            if (!typing() && chatInput.getText().isEmpty()) {
                // Drawn here, cut to the box: the widget's own placeholder is never cut and would run out of a narrow
                // column. / 在此绘制并按输入框截断：输入框自带的占位文字不会截断，栏窄时会画到框外。
                String hint = tr("chat.hint");
                if (textRenderer.getWidth(hint) > input.width() - 8) {
                    hint = tr("chat.enter");
                }
                context.drawText(textRenderer, fit(hint, input.width() - 8), input.x() + 4, input.y() + 4, MUTED, false);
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
            anchor = chatLines.get(bottom);
        }
    }

    /** A caption with its rule. Reserve the far end for newer lines below. / 标题带分隔线，右端预留“下方有新消息”标记。 */
    private void caption(DrawContext c, Rect box, String key, boolean more) {
        int y = box.y() + (box.height() - 8) / 2;
        int end = box.right() - (more ? 10 : 2);
        String text = fit(Text.translatable(key).getString(), end - box.x() - 2);
        c.drawText(textRenderer, text, box.x() + 2, y, MUTED, false);
        int start = box.x() + textRenderer.getWidth(text) + 7;
        if (start < end) {
            c.fill(start, y + 3, end, y + 4, RULE);
        }
        if (more) {
            ExpressPaint.chevron(c, box.right() - 8, y + 1, true, AMBER);
        }
    }

    private static void scrollbar(DrawContext c, Rect gutter, int thumbY, int thumb, boolean hot) {
        int x = gutter.x() + gutter.width() / 2;
        c.fill(x, gutter.y(), x + 1, gutter.bottom(), SLATE);
        c.fill(x - 1, thumbY, x + 2, thumbY + thumb, hot ? AMBER : MUTED);
    }

    /** Both live requests and settled roles share one row with the name. / 意向和最终身份都与名字同一行。 */
    private void drawMember(DrawContext c, Member member, Rect row, boolean hovered) {
        String status;
        int color = MUTED;
        if (member.role() != null) {
            Label label = roleLabel(member.role());
            color = legible(label.rgb());
            status = member.status() == SelfSelectChatLog.Status.FINAL ? label.name() : tr("mate.picking", label.name());
        } else if (member.status() == SelfSelectChatLog.Status.UNNAMED_PICK) {
            status = tr("picked_chip");
            color = MINT;
        } else {
            status = member.status() == SelfSelectChatLog.Status.NOT_PICKED ? tr("mate.not_picked") : "…";
        }
        SelfSelectLayout.Cells cells = SelfSelectLayout.cells(frame, members.size(), row, textRenderer.getWidth(status));
        String who = SelfSelectChatLog.sender(member.name(), member.number(), SelfSelectEmotePicker::numberLabel);
        boolean numbered = member.number() > 0;
        int y = row.y() + (row.height() - 8) / 2;
        int x = cells.name().x();
        if (member.self()) {
            c.fill(x - 2, row.y(), row.right(), row.bottom(), 0xFF153833);
            c.fill(x - 2, row.y() + 1, x - 1, row.bottom() - 1, MINT);
        } else if (hovered) {
            c.fill(x - 2, row.y(), row.right(), row.bottom(), NIGHT);
        }
        // Match the people counted on the right. Align numbers before "you", keeping the number in a tight cell.
        // 与右栏人数共用人形标记。编号靠前对齐，窄栏优先保留完整编号。
        if (numbered && textRenderer.getWidth(who) + 8 <= cells.name().width()) {
            person(c, x + 1, y, member.self() ? MINT : MUTED);
            x += 8;
        }
        int room = cells.name().right() - x;
        String name = who;
        if (member.self()) {
            String own = numbered ? who + " " + tr("you") : tr("you") + " " + who;
            if (!numbered || textRenderer.getWidth(own) <= room) {
                name = own;
            }
        }
        String shown = fit(name, room);
        String value = fit(status, cells.status().width());
        c.drawText(textRenderer, plain(shown), x, y, member.self() ? MINT : TEXT, false);
        c.drawText(textRenderer, value, cells.status().right() - textRenderer.getWidth(value), y, color, false);
        if (hovered && (!shown.equals(name) || !value.equals(status))) {
            tooltip = List.of(Text.literal(who), Text.literal(status));
        }
    }

    // ================================================================ input / 输入

    private void togglePicker() {
        blurChat();
        draggingArticle = false;
        draggingList = false;
        picker.toggle();
        click();
    }

    private void sendEmote() {
        SelfSelectEmote emote = picker.focused();
        int option = SelfSelectTabs.emoteOption(view, selectedRow(), emote);
        if (SelfSelectClient.emotes().send(emote, option)) {
            picker.close();
            chatScroll = 0;
            click();
        }
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (picker.open() && frame != null && !stale()) {
            picker.hover(frame.picker(speaking).at(mouseX, mouseY));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        follow();
        if (frame == null || button != 0) {
            return false;
        }
        if (stale()) {
            return true;
        }
        if (frame.overLauncher(mouseX, mouseY)) {
            togglePicker();
            return true;
        }
        if (picker.open()) {
            var tray = frame.picker(speaking);
            if (tray.panel().contains(mouseX, mouseY)) {
                int cell = tray.at(mouseX, mouseY);
                if (cell >= 0) {
                    picker.hover(cell);
                    sendEmote();
                }
                return true;
            }
            picker.close();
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
        int index = SelfSelectLayout.rowAt(frame, listScroll, mouseX, mouseY);
        if (index >= 0) {
            if (rows.get(index).selectable()) {
                read(index);
                click();
            }
            return true;
        }
        Rect gutter = SelfSelectLayout.listScrollbar(frame);
        if (gutter != null && gutter.contains(mouseX, mouseY)) {
            draggingList = true;
            listScroll = SelfSelectLayout.listScrollAt(frame, listThumb(), mouseY);
            return true;
        }
        if (maxArticleScroll() > 0 && page().scrollHit().contains(mouseX, mouseY)) {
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
        preparePromotion();
        articleScroll = 0;
        draggingArticle = false;
        listScroll = SelfSelectLayout.reveal(frame, index, listScroll);
    }

    private void sendPick(Row row) {
        // The check follows when the server's record comes back. / 服务端记录回传后勾选标记随之更新。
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
        return Math.min(height, ExpressPaint.thumbSize(height, height, frame.listHeight()));
    }

    /** Centre the thumb on the pointer, on the track the reader paints. / 滑块中心跟随指针，轨道与阅读器绘制的一致。 */
    private void dragArticle(double mouseY) {
        Article article = article(selectedRow());
        if (article == null) {
            return;
        }
        Page page = page();
        Rect track = page.scrollHit();
        int total = article.body().displayHeight();
        int thumb = ExpressPaint.thumbSize(track.height(), page.text().height(), total);
        double fraction = (mouseY - track.y() - thumb / 2.0) / Math.max(1, track.height() - thumb);
        articleScroll = (int) Math.round(MathHelper.clamp(fraction, 0, 1) * page.maxScroll(total));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button == 0 && draggingArticle && frame != null) {
            dragArticle(mouseY);
            return true;
        }
        if (button == 0 && draggingList && frame != null) {
            listScroll = SelfSelectLayout.listScrollAt(frame, listThumb(), mouseY);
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
            listScroll = MathHelper.clamp(listScroll - (int) Math.round(verticalAmount * frame.rowHeight()), 0,
                    SelfSelectLayout.maxListScroll(frame));
        } else if (frame.reader().contains(mouseX, mouseY)) {
            articleScroll = MathHelper.clamp(articleScroll - (int) Math.round(verticalAmount * WHEEL_STEP), 0,
                    maxArticleScroll());
        } else if (frame.faction() != null && frame.faction().contains(mouseX, mouseY)) {
            if (mouseY < frame.chatLabel().y()) {
                int step = (int) Math.round(verticalAmount * frame.memberHeight());
                rosterScroll = MathHelper.clamp(rosterScroll - step, 0,
                        SelfSelectLayout.maxRosterScroll(frame, members.size()));
            } else if (!picker.open()) {
                // Wheel up reads older lines. / 滚轮向上查看更早的行。
                chatScroll = MathHelper.clamp(chatScroll + (int) Math.signum(verticalAmount) * 2, 0,
                        SelfSelectLayout.maxChatScroll(frame.log(speaking), chatLines.size()));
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
            // Esc leaves the picker or chat first. Otherwise it opens the menu, the one way out of the server.
            // Esc 先收起表情盘或退出输入行。其他时候打开游戏菜单（离开服务器的唯一途径）。
            if (picker.open()) {
                picker.close();
            } else if (typing()) {
                blurChat();
            } else {
                SelfSelectClient.openGameMenu(client);
            }
            return true;
        }
        if (stale()) {
            return true;
        }
        // A held Enter that sent an emote must not go on to pick a role or focus chat on key repeat.
        // 按住回车发送表情后，重复按键不能顺带选身份或进入聊天。
        if (enter && pickerEnterHeld) {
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
        if (keyCode == GLFW.GLFW_KEY_B && frame.launcher() != null) {
            if (!pickerKeyHeld) {
                pickerKeyHeld = true;
                togglePicker();
            }
            return true;
        }
        if (picker.open() && pickerKey(keyCode)) {
            return true;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_UP -> read(SelfSelectTabs.step(rows, selected, -1));
            case GLFW.GLFW_KEY_DOWN -> read(SelfSelectTabs.step(rows, selected, 1));
            case GLFW.GLFW_KEY_TAB -> read(SelfSelectTabs.step(rows, selected, hasShiftDown() ? -1 : 1));
            case GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN -> articleScroll = MathHelper.clamp(articleScroll
                    + (keyCode == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1) * Math.max(1, page().text().height() - 12),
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

    private boolean pickerKey(int keyCode) {
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT -> picker.move(-1, 0);
            case GLFW.GLFW_KEY_RIGHT -> picker.move(1, 0);
            case GLFW.GLFW_KEY_UP -> picker.move(0, -1);
            case GLFW.GLFW_KEY_DOWN -> picker.move(0, 1);
            case GLFW.GLFW_KEY_TAB -> picker.step(hasShiftDown() ? -1 : 1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                pickerEnterHeld = true;
                sendEmote();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_B) {
            pickerKeyHeld = false;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            pickerEnterHeld = false;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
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
            return ScreenTexts.joinSentences(this.title, Text.translatable(KEY + SelfSelectTabs.phaseKey(view, phase)),
                    Text.translatable(KEY + "countdown", secondsLeft()));
        }
        return this.title;
    }
}
