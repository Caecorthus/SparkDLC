package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectChatC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmote;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The faction chat of the self-select opening as the client keeps it, and the faction roster next to it: plain data and
 * rules, no client class, so the game tests run it on the server.
 * <p>
 * Every line is plain text. What arrives from the server is never read as a formatting code, a translation key or a
 * component: control characters and the section sign are dropped on arrival, and the screen draws the result with an
 * empty style. The log keeps the last {@link #MAX_MESSAGES} lines.
 * <p>
 * 客户端保存的自选开局阵营聊天及其旁边的阵营名单：纯数据与规则，不含客户端类，因此游戏测试可以在服务端运行。每一行都是纯文本：
 * 服务端发来的内容绝不当作格式代码、翻译键或文本组件解读——控制字符与分节符在到达时即被丢弃，界面再以空样式绘制。日志只保留
 * 最近 {@link #MAX_MESSAGES} 行。
 */
public final class SelfSelectChatLog {
    /** Lines kept; older ones are dropped. / 保留的行数，更早的被丢弃。 */
    public static final int MAX_MESSAGES = 100;
    /** Longest name shown, in code points (the wire allows 64). / 显示的名字最长码点数（传输上限为 64）。 */
    public static final int MAX_NAME = 24;
    /** Ten pixels for the inline icon, two for the gap. / 行内图标十像素，另留两像素间距。 */
    public static final int ICON_WIDTH = 12;
    private static final String SEPARATOR = ": ";
    private static final String OPENING = "「『（《【〈〔“‘([{";
    private static final String CLOSING = "，。！？、；：」』）》】〉〕…％”’,.!?;:%)]}";

    /**
     * One chat line as received. {@code number} counts the lines of this log from its start and is never reused, so
     * it still names the line after older ones were dropped.
     * 收到的一行聊天。{@code number} 自日志创建起累计编号且从不复用，因此更早的行被丢弃后它仍指向同一行。
     */
    public record Message(String name, String text, boolean self, long number) {
    }

    /** Half-open UTF-16 range within the body, excluding the sender. / 正文内的 UTF-16 左闭右开区间，不含发送者。 */
    public record RoleSpan(int start, int end, int rgb) {
    }

    /** Only the local translation's role argument supplies colour. Chat from the wire stays plain.
     * 仅本地翻译中的身份参数带颜色，网络传来的聊天始终是纯文本。 */
    public record Caption(String text, @Nullable RoleSpan role) {
        public Caption(String text) {
            this(text, null);
        }

        public static Caption translated(Text caption) {
            // Mark the translated argument itself, even if the sender or another word has the very same spelling.
            // 按翻译参数自身的位置标记，即使发送者或句中其他字词也叫这个名字。
            StringBuilder prefix = new StringBuilder();
            Optional<RoleSpan> span = caption.visit((style, run) -> {
                if (style.getColor() != null) {
                    return Optional.of(new RoleSpan(prefix.length(), prefix.length() + run.length(),
                            style.getColor().getRgb()));
                }
                prefix.append(run);
                return Optional.empty();
            }, Style.EMPTY);
            return new Caption(caption.getString(), span.orElse(null));
        }

        private Caption slice(int start, int end) {
            String part = text.substring(start, end).stripTrailing();
            int limit = start + part.length();
            if (role == null || start >= role.end() || limit <= role.start()) {
                return new Caption(part);
            }
            return new Caption(part, new RoleSpan(Math.max(start, role.start()) - start,
                    Math.min(limit, role.end()) - start, role.rgb()));
        }

        public List<Caption> wrap(int width, ToIntFunction<String> measure) {
            return SelfSelectChatLog.wrap(this, width, measure, 0, 0);
        }
    }

    /**
     * A wrapped line, with the sender prefix and icon only on part zero. The body starts at bodyX on every part.
     * 换行后的每行正文都从 bodyX 开始，只有首行（第 0 行）带发送者前缀与图标。
     */
    public record Line(String prefix, Caption body, int bodyX, boolean self, long message, int part,
                       long sequence, @Nullable SelfSelectEmote icon) {
        // Plain chat comes first (-1), then all emotes that followed it, each with its own wrapped parts.
        // 普通聊天排在最前（-1），后面按序排跟随它的表情。每条消息独立编号续行。
        private static final Comparator<Line> ORDER = Comparator.comparingLong(Line::message)
                .thenComparingLong(Line::sequence).thenComparingInt(Line::part);

        public String text() {
            return prefix + body.text();
        }

        public int nameChars() {
            return prefix.length();
        }

        public boolean emote() {
            return sequence >= 0;
        }
    }

    /**
     * Who a chat line can reach: the seat and the faction's members. Two views with the same group share one chat;
     * a re-deal into another group (or one that changes the members) starts a new one.
     * 一行聊天能到达的范围：分组与阵营成员。分组相同的两个视图共用一份聊天；重新发牌换了分组（或成员变了）则开始新的一份。
     */
    public record Group(Seat seat, Set<UUID> members) {
    }

    private final List<Message> messages = new ArrayList<>();
    private @Nullable Group group;
    private long nextNumber;
    private int revision;
    // Wrapped lines of the current revision at one width. / 当前版本在某一宽度下的换行结果。
    private List<Line> wrapped = List.of();
    private int wrappedRevision = -1;
    private int wrappedWidth = -1;

    /** Adds a received line; a line with no text left after cleaning is ignored. / 加入收到的一行；清理后没有文字的行被忽略。 */
    public void add(@Nullable UUID sender, String name, String text, @Nullable UUID self) {
        String cleanText = clean(text, SelfSelectChatC2SPayload.MAX_CHARS).strip();
        if (cleanText.isEmpty()) {
            return;
        }
        String cleanName = clean(name, MAX_NAME).strip();
        messages.add(new Message(cleanName.isEmpty() ? "?" : cleanName, cleanText,
                sender != null && sender.equals(self), nextNumber++));
        while (messages.size() > MAX_MESSAGES) {
            messages.remove(0);
        }
        revision++;
    }

    public void clear() {
        group = null;
        if (!messages.isEmpty()) {
            messages.clear();
            revision++;
        }
    }

    /**
     * The communication group of {@code view}, null for a view that does not talk.
     * {@code view} 的交流分组；不可交流的视图为 null。
     */
    public static @Nullable Group group(View view) {
        if (!view.concerns() || !view.seat().talks()) {
            return null;
        }
        Set<UUID> members = new TreeSet<>();
        view.mates().forEach(mate -> members.add(mate.id()));
        return new Group(view.seat(), Set.copyOf(members));
    }

    /**
     * Tells the log which group the local player is in now. Lines of another group are forgotten: after a re-deal
     * from one faction into another (the board never closed in between) nobody reads what the old faction said.
     * Returns whether the group changed.
     * 告知日志本地玩家当前所在的分组。其他分组的行会被清除：从一个阵营重新发牌到另一个阵营（其间告示板从未关闭）之后，谁也读不到
     * 旧阵营说过的话。返回分组是否发生了变化。
     */
    public boolean enter(@Nullable Group next) {
        if (Objects.equals(group, next)) {
            return false;
        }
        clear();
        group = next;
        return true;
    }

    public List<Message> messages() {
        return List.copyOf(messages);
    }

    /** Changes whenever the log does. / 日志变化时随之变化。 */
    public int revision() {
        return revision;
    }

    /** Forget the cached wrap (the font changed). / 丢弃缓存的换行结果（字体变了）。 */
    public void invalidateWrap() {
        wrappedRevision = -1;
    }

    /**
     * Every message wrapped to {@code width}, oldest first; {@code measure} gives the width of a string.
     * 所有消息按 {@code width} 换行，最早的在前；{@code measure} 给出字符串宽度。
     */
    public List<Line> lines(int width, ToIntFunction<String> measure) {
        if (wrappedRevision == revision && wrappedWidth == width) {
            return wrapped;
        }
        List<Line> lines = new ArrayList<>();
        for (Message message : messages) {
            append(lines, message.name(), new Caption(message.text()), message.self(), message.number(),
                    -1, null, width, measure);
        }
        wrapped = List.copyOf(lines);
        wrappedRevision = revision;
        wrappedWidth = width;
        return wrapped;
    }

    /** Sort by the two server-echo positions, never by wall time. Either log may have dropped older messages.
     * 按回传时的聊天位置和表情序号合并，不看时钟。任一记录都可能已丢弃早期消息。 */
    public static List<Line> merge(List<Line> chat, List<SelfSelectEmoteLog.Line> emotes, int width,
                                   ToIntFunction<String> measure, IntFunction<String> numberLabel,
                                   Function<SelfSelectEmoteLog.Line, Caption> caption) {
        if (emotes.isEmpty()) {
            return chat;
        }
        List<Line> lines = new ArrayList<>(chat);
        for (var emote : emotes) {
            String who = sender(emote.name(), emote.number(), numberLabel);
            append(lines, who, caption.apply(emote), emote.self(), emote.afterChat(),
                    emote.sequence(), emote.emote(), width, measure);
        }
        lines.sort(Line.ORDER);
        return List.copyOf(lines);
    }

    private static void append(List<Line> lines, String name, Caption caption, boolean self, long number,
                               long sequence, @Nullable SelfSelectEmote icon, int width, ToIntFunction<String> measure) {
        // Wrap only the body. The space in ": " must never strand the sender on a line by itself.
        // 只对正文换行，避免在名字后的冒号和空格处断行，让发送者独占一行。
        String body = caption.text();
        int inset = icon == null ? 0 : ICON_WIDTH;
        int separatorWidth = measure.applyAsInt(SEPARATOR);
        int shortestPrefix = measure.applyAsInt("…" + SEPARATOR) + inset;
        // Make room beside the name for a whole opening group such as 「好！」.
        // 名字旁要留出完整的首组文字（如「好！」），不能只容下左引号。
        int firstEnd = body.isEmpty() ? 0 : body.offsetByCodePoints(0, 1);
        while (firstEnd < body.length() && !canBreak(body, firstEnd)) {
            firstEnd = body.offsetByCodePoints(firstEnd, 1);
        }
        int firstWidth = measure.applyAsInt(body.substring(0, firstEnd));
        if (!body.isEmpty() && firstWidth + shortestPrefix > width) {
            // Even a run of punctuation wider than the available text must not hide the sender.
            // 即使一串标点长到放不下，也不能挤掉发送者。
            firstWidth = measure.applyAsInt(body.substring(0, body.offsetByCodePoints(0, 1)));
        }
        int nameRoom = Math.min(width / 2, width - inset - separatorWidth - firstWidth);
        String prefix = ellipsize(name, nameRoom, measure) + SEPARATOR;
        int prefixWidth = measure.applyAsInt(prefix) + inset;
        if (prefixWidth + firstWidth > width) {
            // Even "…: " will not fit. / 连“…”和分隔符也放不下。
            prefix = "";
            prefixWidth = inset;
        }
        // Hang under the caption, but leave at least half the column to a long role beside a long player name.
        // 表情续行与说明对齐。人名过长时仍至少留半栏给长身份名。
        int indent = icon == null ? 0 : Math.min(prefixWidth, width / 2);
        if (caption.role() != null) {
            // A short step back towards the icon can save the whole name on a narrow screen.
            // 窄栏上允许续行向图标退让，能放下时保留完整身份名。
            int spare = width - measure.applyAsInt(body.substring(caption.role().start()));
            if (spare >= prefixWidth - ICON_WIDTH) {
                indent = Math.min(indent, spare);
            }
        }
        int part = 0;
        for (Caption line : wrap(caption, width, measure, prefixWidth, indent)) {
            lines.add(new Line(part == 0 ? prefix : "", line, part == 0 ? prefixWidth : indent,
                    self, number, part, sequence, part == 0 ? icon : null));
            part++;
        }
    }

    /**
     * How far {@code lines} must be scrolled back from the newest line to keep line {@code part} of message
     * {@code message} at the bottom of the view. The reader stays on what they were reading whatever happens to the
     * list: new lines below, the oldest lines dropped at the cap, or a new width that wraps the message differently
     * (then its nearest earlier part). If the message itself was dropped, the oldest line left.
     * 为了让消息 {@code message} 的第 {@code part} 行保持在视口底部，{@code lines} 需要从最新一行回滚多少行。无论列表如何变化
     * （下方新增了行、达到上限后最早的行被丢弃、宽度变化导致该消息换行不同——此时取其最接近的较早一行），读者都停在原来阅读的位置。
     * 若该消息本身已被丢弃，则停在剩下的最早一行。
     */
    public static int scrollTo(List<Line> lines, long message, int part) {
        return scrollTo(lines, new Line("", new Caption(""), 0, false, message, part, -1, null));
    }

    /** The emote sequence distinguishes requests after the very same chat line, even before the first message.
     * 同一条聊天后面（甚至第一条聊天之前）的多条表情，靠序号区分滚动锚点。 */
    public static int scrollTo(List<Line> lines, Line anchor) {
        int found = -1;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            if (Line.ORDER.compare(line, anchor) > 0) {
                if (found < 0) {
                    found = i;
                }
                break;
            }
            if (line.message() == anchor.message() && line.sequence() == anchor.sequence()) {
                found = i;
            }
        }
        return found < 0 ? 0 : lines.size() - 1 - found;
    }

    /**
     * What typing {@code draft} and pressing Enter sends: cleaned, trimmed and cut to the wire limit; empty means
     * nothing is sent. 输入 {@code draft} 并按回车后发送的内容：清理、去首尾空白并截到传输上限；为空表示不发送。
     */
    public static String outgoing(String draft) {
        return clean(draft, SelfSelectChatC2SPayload.MAX_CHARS).strip();
    }

    /**
     * {@code raw} without control and invisible characters and without legacy formatting codes (a section sign and
     * the character after it, as vanilla strips them), cut to {@code max} chars without splitting a surrogate pair.
     * 去掉控制字符、不可见字符与旧式格式代码（分节符及其后一个字符，与原版的剥离方式相同）的 {@code raw}，截到 {@code max} 个字符
     * 且不拆开代理对。
     */
    public static String clean(@Nullable String raw, int max) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(Math.min(raw.length(), max));
        for (int i = 0; i < raw.length(); ) {
            int codePoint = raw.codePointAt(i);
            int length = Character.charCount(codePoint);
            i += length;
            if (codePoint == '§') {
                if (i < raw.length()) {
                    i += Character.charCount(raw.codePointAt(i));
                }
                continue;
            }
            if (Character.isISOControl(codePoint)
                    || Character.getType(codePoint) == Character.SURROGATE
                    || Character.getType(codePoint) == Character.FORMAT
                    || Character.getType(codePoint) == Character.LINE_SEPARATOR
                    || Character.getType(codePoint) == Character.PARAGRAPH_SEPARATOR) {
                continue;
            }
            if (out.length() + length > max) {
                break;
            }
            out.appendCodePoint(codePoint);
        }
        return out.toString();
    }

    /**
     * Wrap one plain paragraph for chat, notes, hints and results. Keep opening marks with the next glyph and closing
     * marks with the previous one. Prefer a space or an ideograph boundary to splitting a word.
     * 聊天、说明、提示和抽签结果共用的纯文本换行。前引号等跟随后一字，后引号等紧贴前一字。优先在空格或汉字间断行，再拆单词。
     */
    public static List<String> wrap(String text, int width, ToIntFunction<String> measure) {
        return new Caption(text).wrap(width, measure).stream().map(Caption::text).toList();
    }

    private static List<Caption> wrap(Caption caption, int width, ToIntFunction<String> measure, int prefixWidth,
                                      int indent) {
        List<Caption> lines = new ArrayList<>();
        String text = caption.text();
        RoleSpan role = caption.role();
        int start = skipSpaces(text, 0);
        do {
            int room = width - (lines.isEmpty() ? prefixWidth : indent);
            int wordEnd = start;
            int allowedEnd = start;
            int end = start;
            while (end < text.length()) {
                int next = text.offsetByCodePoints(end, 1);
                int advance = measure.applyAsInt(text.substring(end, next));
                if (end > start && advance > room) {
                    // Only a group wider than the available text area forces a split at an arbitrary code point.
                    // 只有一组文字比可用宽度还宽，才不得不按码点硬拆。
                    if (wordEnd > start) {
                        end = wordEnd;
                    } else if (allowedEnd > start) {
                        end = allowedEnd;
                    }
                    break;
                }
                room -= advance;
                end = next;
                if (end < text.length() && canBreak(text, end)) {
                    allowedEnd = end;
                    if (Character.isWhitespace(text.codePointAt(end)) || Character.isIdeographic(text.codePointAt(end))
                            || Character.isIdeographic(text.codePointBefore(end))) {
                        wordEnd = end;
                    }
                }
            }
            // Prefer the entire role and its punctuation on the next line if possible. Otherwise split as usual.
            // 下一行能装下完整身份名和标点时一起移下去，否则按原规则拆行。
            if (role != null && start < role.start() && end > role.start() && end < role.end()
                    && measure.applyAsInt(text.substring(role.start())) <= width - indent) {
                int split = text.substring(0, role.start()).stripTrailing().length();
                if (split > start && canBreak(text, split)) {
                    end = split;
                }
            }
            lines.add(caption.slice(start, end));
            start = skipSpaces(text, end);
        } while (start < text.length());
        return lines;
    }

    private static boolean canBreak(String text, int end) {
        int before = text.codePointBefore(end);
        if (Character.isWhitespace(before)) {
            return false;
        }
        int next = skipSpaces(text, end);
        return next == text.length() || (OPENING.indexOf(before) < 0 && CLOSING.indexOf(text.codePointAt(next)) < 0);
    }

    private static int skipSpaces(String text, int start) {
        while (start < text.length() && Character.isWhitespace(text.charAt(start))) {
            start++;
        }
        return start;
    }

    /**
     * {@code text} cut to {@code maxWidth} with a trailing "…" when it does not fit (the ellipsis counts; a space
     * before it is dropped). The rule of {@code ExpressPaint.ellipsize}, with the width as a function.
     * 放不下时把 {@code text} 截到 {@code maxWidth} 并加“…”（省略号计入宽度；其前的空格去掉）。与 {@code ExpressPaint.ellipsize}
     * 同一规则，宽度以函数给出。
     */
    public static String ellipsize(String text, int maxWidth, ToIntFunction<String> measure) {
        if (measure.applyAsInt(text) <= maxWidth) {
            return text;
        }
        StringBuilder kept = new StringBuilder();
        for (int codePoint : text.codePoints().toArray()) {
            int before = kept.length();
            kept.appendCodePoint(codePoint);
            if (measure.applyAsInt(kept + "…") > maxWidth) {
                kept.setLength(before);
                break;
            }
        }
        return kept.toString().stripTrailing() + "…";
    }

    // ================================================================ roster / 名单

    /** What a faction member is doing, as the recipient may know it. / 接收者可知的阵营成员状态。 */
    public enum Status {
        /** Picks are open and this member has picked nothing. / 选择开放中，尚未选择。 */
        NOT_PICKED,
        /** Picks are open and this member currently picks {@code role}. / 选择开放中，当前选的是 {@code role}。 */
        PICKING,
        /** There is a pick, but this recipient has no offer to resolve it. / 队友已选，接收者没有对应身份名单。 */
        UNNAMED_PICK,
        /** {@code role} is this member's role for the round. / {@code role} 是其本局身份。 */
        FINAL,
        /** Nothing to say (the draw's result has not arrived). / 无可显示（抽签结果尚未到达）。 */
        UNKNOWN
    }

    /** One row of the faction roster. / 阵营名单的一行。 */
    public record Member(String name, boolean self, Status status, @Nullable Identifier role, int number) {
    }

    /** Roster, log and pop use the same anonymous label. A numbered entry never borrows a name.
     * 名单、记录与弹出表情共用同一匿名标签。有编号时永远不用人名。 */
    public static String sender(String name, int number, IntFunction<String> numberLabel) {
        return number > 0 ? numberLabel.apply(number) : name;
    }

    /**
     * The roster of {@code view}'s faction, in the server's order: a member whose role is known shows it (a member who
     * keeps the dealt role shows it from the first tick); while picks are open the others show their live pick, or
     * just whether they picked when the recipient has no offer. 由 {@code view} 得出的阵营名单，保持服务端顺序：身份已知的成员显示其
     * 身份（保留发到身份的成员从第一刻起就显示）；选择开放期间其余成员显示当前选择，接收者本人不自选时只显示队友是否已选。
     */
    public static List<Member> roster(View view, Phase phase, @Nullable UUID self) {
        List<Member> members = new ArrayList<>(view.mates().size());
        for (var mate : view.mates()) {
            String name = clean(mate.name(), MAX_NAME).strip();
            Status status;
            Identifier role = null;
            if (mate.role() != null) {
                status = Status.FINAL;
                role = mate.role();
            } else if (phase != Phase.CHOOSING) {
                status = Status.UNKNOWN;
            } else if (!view.picks()) {
                // A member who does not pick holds no offer, so a mate's pick (an index into it) cannot be named.
                // 不自选的成员手里没有可选名单，因此无法说出队友所选（名单下标）是哪个身份。
                status = mate.choice() >= 0 ? Status.UNNAMED_PICK : Status.NOT_PICKED;
            } else if (mate.choice() >= 0 && mate.choice() < view.options().size()) {
                status = Status.PICKING;
                role = view.options().get(mate.choice());
            } else {
                status = Status.NOT_PICKED;
            }
            boolean own = mate.numbered() ? mate.number() == view.selfNumber() : mate.id().equals(self);
            members.add(new Member(mate.numbered() ? "" : name.isEmpty() ? "?" : name, own, status, role,
                    mate.number()));
        }
        return List.copyOf(members);
    }
}
