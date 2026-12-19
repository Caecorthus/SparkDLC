package dev.caecorthus.sparkdlc.client.hud.topleft;

import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.hud.moodflag.MoodFlags;
import dev.caecorthus.sparkdlc.client.voice.VoiceGroupHudArea;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.client.gui.MoodRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.Window;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The thin, stateful half of the top-left corner ({@link TopLeftHudLayout} is the pure half): picks the layout of the
 * frame, remembers how present the task rows are, and draws the two things Wathe does not draw itself, the task-list
 * header and the mood percentage or Psycho timer. Wathe 1.5.6 {@code MoodRenderer} stays the driver; the mixin
 * {@code client.mixin.health.TopLeftHudMoodRendererMixin} calls in here from Wathe's own draw calls, and the features
 * that pin a line to that corner read {@link #layout()} and {@link #rowPresence()}; a feature laid out beside the
 * corner reads {@link #rightEdge} and {@link #rowRight()}.
 * <p>The only state is {@link #rowPresence} and {@link #rowRight}, rebuilt on every {@code renderHud}: reset at its
 * HEAD, raised by every row drawn ({@link #rowPresence} by Wathe's rows, the Abyss pseudo row and 夏目安安's
 * special-task rows, {@link #rowRight} by Wathe's rows, whatever text another feature left in them, and by those
 * special-task rows). A reader outside {@code renderHud} must run after
 * Wathe's main HUD in the same frame, like the readers of {@code MoodRenderer.moodOffset}. Besides, {@link #layout()}
 * remembers where Simple Voice Chat's group heads were for the current client tick and screen size, so the many
 * calls of one frame read that mod's settings once.
 * <p>A feature that must keep the local player's mood percentage off the corner registers a
 * {@link MoodPercentVeto} at start-up (Noa's client registers hers: she never sees her sanity value); this class names
 * no role.
 * <p>Display only: nothing here changes game state, and on a server that is not a confirmed SparkDLC one
 * {@link #layout()} is {@link TopLeftHudLayout#WATHE} and nothing is drawn.
 * <p>左上角的轻量、有状态部分（纯函数部分为 {@link TopLeftHudLayout}）：决定本帧的布局，记录任务行的存在度，并绘制 Wathe
 * 自身不绘制的两样内容：任务清单标题与理智百分比或疯魔倒计时。该角落仍由 Wathe 1.5.6 {@code MoodRenderer} 驱动；mixin
 * {@code client.mixin.health.TopLeftHudMoodRendererMixin} 从 Wathe 自身的绘制调用处调用本类，在该角落固定一行文本的功能
 * 读取 {@link #layout()} 与 {@link #rowPresence()}；排在该角落旁边的功能读取 {@link #rightEdge} 与 {@link #rowRight()}。
 * <p>唯一的状态是 {@link #rowPresence} 与 {@link #rowRight}，每次 {@code renderHud} 都会重建：在其 HEAD 处清零，每绘制一行即抬高
 * （{@link #rowPresence} 由 Wathe 的任务行、深渊临时任务行与夏目安安的特殊任务行抬高，{@link #rowRight} 由 Wathe 的任务行
 * 抬高，无论其他功能在其中留下了什么文本，也由这些特殊任务行抬高）。{@code renderHud} 之外的读取方必须在同一帧 Wathe 主 HUD 之后运行，与
 * {@code MoodRenderer.moodOffset} 的读取方相同。此外 {@link #layout()} 按当前客户端刻与屏幕尺寸记住 Simple Voice Chat 群组头像的
 * 位置，使一帧中的多次调用只读取一次该模组的设置。
 * <p>需要让本地玩家的理智百分比不出现在该角落的功能，在启动时注册一个 {@link MoodPercentVeto}（诺亚的客户端注册了她的：她从不
 * 看到自己的理智值）；本类不点名任何职业。
 * <p>仅用于展示：此处不改变任何游戏状态；在未确认为 SparkDLC 的服务器上 {@link #layout()} 为
 * {@link TopLeftHudLayout#WATHE}，且不绘制任何内容。
 */
public final class TopLeftHud {
    public static final String TASK_LIST_KEY = "hud.sparkdlc.task_list";
    /** Wathe's breakdown warning under the rows. / Wathe 任务行下方的崩溃警告。 */
    private static final String BREAKDOWN_WARNING_KEY = "hud.mood.breakdown_warning";

    private static final Text HEADER = Text.translatable(TASK_LIST_KEY);
    // Render-thread cache of "-100%".."100%", so a frame allocates none. / 渲染线程上 "-100%".."100%" 的缓存，使每帧不产生分配。
    private static final String[] PERCENTS = new String[201];

    /** Largest alpha among the task rows drawn in the current {@code renderHud}. / 当前 {@code renderHud} 中已绘制任务行的最大透明度。 */
    private static float rowPresence;
    /**
     * Largest x a task row's text reached in the current {@code renderHud} (exclusive, shadow included), 0 without rows.
     * 当前 {@code renderHud} 中任务行文本到达的最大 x（不含，含阴影），没有任务行时为 0。
     */
    private static int rowRight;

    // layout()'s memo of Simple Voice Chat's group heads: the base layout and the tick and screen size it was read for,
    // and the layout handed out, kept as the same instance while it does not move (readers cache by identity).
    // layout() 对 Simple Voice Chat 群组头像的缓存：基础布局、读取时的刻与屏幕尺寸，以及交出的布局；布局不移动时保持同一实例
    // （读取方按实例缓存）。
    private static @Nullable TopLeftHudLayout memoBase;
    private static int memoTick = Integer.MIN_VALUE, memoWidth = -1, memoHeight = -1;
    private static TopLeftHudLayout memoLayout = TopLeftHudLayout.WATHE;

    /**
     * A rule that keeps the local player's mood percentage off the corner: the flag is still drawn, only the number
     * right of it is left out. Asked every frame the percentage would be drawn, so it must be cheap and read synced
     * state only.
     * 让本地玩家的理智百分比不出现在该角落的规则：旗帜照常绘制，只省去其右侧的数字。每帧在本应绘制百分比时询问，因此必须开销
     * 很小且只读同步状态。
     */
    @FunctionalInterface
    public interface MoodPercentVeto {
        /** Whether {@code player}'s percentage must not be shown. / 是否不得显示 {@code player} 的百分比。 */
        boolean hides(PlayerEntity player);
    }

    private static final List<MoodPercentVeto> MOOD_PERCENT_VETOES = new CopyOnWriteArrayList<>();

    private TopLeftHud() {
    }

    /**
     * Adds a mood percentage veto (client initializer). Any veto that answers yes hides the percentage.
     * 添加一条理智百分比否决规则（客户端初始化时）。任何一条规则回答“是”都会隐藏百分比。
     */
    public static void registerMoodPercentVeto(MoodPercentVeto veto) {
        MOOD_PERCENT_VETOES.add(veto);
    }

    /**
     * The layout of this frame. The re-layout applies only on a confirmed SparkDLC server; the figure decides which
     * of the two re-laid layouts, and the re-laid corner steps around Simple Voice Chat's group heads
     * ({@link VoiceGroupHudArea}, {@link TopLeftHudLayout#clearOf}): a player in a voice group (a team's voice, the
     * spectators') has them at the top-left by default, over the figure and the flag. Cheapest check first, so any
     * other server leaves before a component lookup. Render thread only.
     * 本帧的布局。只有已确认的 SparkDLC 服务器才重排；示意图是否显示决定使用两种重排布局中的哪一种，重排后的角落会避开
     * Simple Voice Chat 的群组头像（{@link VoiceGroupHudArea}、{@link TopLeftHudLayout#clearOf}）：处于语音群组（团队语音、旁观者
     * 语音）中的玩家默认在左上角有这些头像，会压在示意图与旗帜上。先做开销最小的判断，其他服务器在任何组件查询之前返回。仅限渲染线程。
     */
    public static TopLeftHudLayout layout() {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return TopLeftHudLayout.WATHE;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        return clearOfVoiceGroupHud(client, TopLeftHudLayout.select(true, BodyHealthHudRules.visible(client)));
    }

    /**
     * {@code base} moved clear of Simple Voice Chat's group heads, read again only on a new client tick, a new screen
     * size or a new base layout. / {@code base} 移开 Simple Voice Chat 群组头像后的布局；只在新的客户端刻、新的屏幕尺寸或新的
     * 基础布局时重新读取。
     */
    private static TopLeftHudLayout clearOfVoiceGroupHud(MinecraftClient client, TopLeftHudLayout base) {
        Window window = client.getWindow();
        int width = window.getScaledWidth();
        int height = window.getScaledHeight();
        int tick = client.inGameHud.getTicks();
        if (base == memoBase && tick == memoTick && width == memoWidth && height == memoHeight) {
            return memoLayout;
        }
        VoiceGroupHudArea.Area area = VoiceGroupHudArea.area(width, height);
        TopLeftHudLayout moved = area == null ? base : base.clearOf(area.x(), area.y(), area.width(), area.height());
        if (base != memoBase || moved.shiftX() != memoLayout.shiftX() || moved.shiftY() != memoLayout.shiftY()) {
            memoLayout = moved;
        }
        memoBase = base;
        memoTick = tick;
        memoWidth = width;
        memoHeight = height;
        return memoLayout;
    }

    /** HEAD of Wathe's {@code renderHud}: no row is drawn yet. / Wathe {@code renderHud} 的 HEAD：尚未绘制任何任务行。 */
    public static void beginFrame() {
        rowPresence = 0.0F;
        rowRight = 0;
    }

    /** A task row was drawn at this alpha (0..1). / 以该透明度（0..1）绘制了一行任务。 */
    public static void rowShown(float alpha) {
        if (alpha > rowPresence) {
            rowPresence = Math.min(1.0F, alpha);
        }
    }

    /**
     * A task row's text was drawn ending at {@code right} (exclusive, shadow included, screen x): the value
     * {@code DrawContext#drawTextWithShadow} returns. / 一行任务的文本绘制结束于 {@code right}（不含，含阴影，屏幕 x），即
     * {@code DrawContext#drawTextWithShadow} 的返回值。
     */
    public static void rowDrawn(int right) {
        if (right > rowRight) {
            rowRight = right;
        }
    }

    /**
     * How far the task rows drawn in this frame reach: the largest x their text ended at (exclusive, shadow
     * included), 0 without rows. Unlike {@link #rightEdge}, it sees rows whose text another feature replaced (a Master
     * Planner recommendation, a Bell Echo). Same frame rule as {@link #rowPresence()}.
     * 本帧已绘制任务行到达的位置：其文本结束处的最大 x（不含，含阴影），没有任务行时为 0。与 {@link #rightEdge} 不同，它能看到
     * 文本被其他功能替换过的任务行（规划大师的推荐、敲钟回响）。帧内时序要求与 {@link #rowPresence()} 相同。
     */
    public static int rowRight() {
        return rowRight;
    }

    /**
     * How present the task rows are in this frame: 0 without rows (also in Psycho mode and while Wathe skips its
     * block), else the largest row alpha.
     * 本帧任务行的存在度：没有任务行时为 0（疯魔模式以及 Wathe 跳过其区块时同样如此），否则为最大的行透明度。
     */
    public static float rowPresence() {
        return rowPresence;
    }

    /**
     * Deepest pixel the corner reaches in this frame ({@link TopLeftHudLayout#reachBottom}): {@link
     * TopLeftHudLayout#maxBottom()} while at most four rows are drawn (or none), deeper while more rows are, so a line
     * pinned under the corner clears 夏目安安's special tasks and the Abyss Listener's pseudo task. Same frame rule as
     * {@link #rowPresence()}.
     * 该角落在本帧到达的最低像素（{@link TopLeftHudLayout#reachBottom}）：绘制不超过四行任务（或没有任务行）时为
     * {@link TopLeftHudLayout#maxBottom()}，行数更多时更深，使固定在角落下方的行避开夏目安安的特殊任务与深渊聆听者的临时任务。
     * 帧内时序要求与 {@link #rowPresence()} 相同。
     */
    public static int reachBottom() {
        TopLeftHudLayout layout = layout();
        return rowPresence > 0.0F ? layout.reachBottom(MoodRenderer.moodOffset) : layout.maxBottom();
    }

    /**
     * The header line 「任务清单」 above the rows, only in a re-laid layout and only while at least one row is drawn; it
     * fades with the rows.
     * 任务行上方的标题行「任务清单」，仅在重排布局中、且至少绘制了一行任务时显示，并随任务行淡入淡出。
     */
    public static void renderHeader(DrawContext context, TextRenderer textRenderer) {
        TopLeftHudLayout layout = layout();
        if (!layout.relaid()) {
            return;
        }
        int color = TopLeftHudLayout.headerColor(rowPresence);
        if (color == 0) {
            return;
        }
        context.drawTextWithShadow(textRenderer, HEADER, layout.headerX(), layout.headerY(), color);
    }

    /**
     * The signed mood percentage right of the flag Wathe just drew at ({@code flagX}, {@code flagY}) in the current
     * matrix, so it follows the flag's position and its breakdown shake. Only in a re-laid layout. The value is
     * Wathe's smoothed {@code moodRender} as a fraction of the local player's mood range
     * ({@code SparkTraitsApi.displayedMoodFraction}, -100% .. 100%), asked once per frame: the only caller is the wrap
     * of {@code renderCivilian}'s single icon draw, which Wathe reaches only for an effective REAL mood. Not drawn
     * while a {@link MoodPercentVeto} hides it (Noa).
     * 在当前矩阵下，于 Wathe 刚绘制的旗帜（{@code flagX}, {@code flagY}）右侧绘制带符号的理智百分比，因此它跟随旗帜的位置与
     * 崩溃抖动。仅在重排布局中绘制。数值为 Wathe 平滑后的 {@code moodRender} 占本地玩家理智范围的比例
     * （{@code SparkTraitsApi.displayedMoodFraction}，-100% .. 100%），每帧只询问一次：唯一的调用方是对 {@code renderCivilian}
     * 中唯一一次图标绘制的包装，而 Wathe 只在有效理智类型为 REAL 时才进入该方法。有 {@link MoodPercentVeto} 隐藏它时（诺亚）不绘制。
     */
    public static void renderMoodPercent(DrawContext context, int flagX, int flagY) {
        if (!layout().relaid()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || moodPercentVetoed(client.player)) {
            return;
        }
        float fraction = SparkTraitsApi.displayedMoodFraction(client.player, Role.MoodType.REAL, MoodRenderer.moodRender);
        context.drawTextWithShadow(
                client.textRenderer,
                percentText(TopLeftHudLayout.moodPercent(fraction)),
                flagX + TopLeftHudLayout.percentDx(),
                flagY + TopLeftHudLayout.percentDy(),
                TopLeftHudLayout.moodPercentColor(fraction));
    }

    /**
     * Wathe returns before drawing mood in Psycho mode. Draw in screen space after the jittering trail and its clip.
     * 疯魔时 Wathe 会在绘制理智前返回。等抖动的残影及其裁剪结束后，按屏幕坐标绘制倒计时。
     */
    public static void renderPsychoTimer(DrawContext context, TextRenderer textRenderer, TopLeftHudLayout layout,
                                         PlayerEntity player, int watheTicks) {
        int ticks = MoodFlags.psychoTicks(player, watheTicks);
        if (ticks > 0) {
            context.drawTextWithShadow(textRenderer, TopLeftHudLayout.psychoTimeText(ticks),
                    layout.percentX(), layout.percentY(), TopLeftHudLayout.PSYCHO_TIMER_RGB);
        }
    }

    /**
     * Right edge (exclusive) of the corner in this frame's layout ({@link TopLeftHudLayout#rightEdge}) for the widest
     * line it can draw in the current language: each Wathe task row with either prefix (felt or faked), the breakdown
     * warning, the header and the widest percentage. It does not depend on the rows present this frame, so a feature
     * laid out beside the corner does not jump as tasks come and go. Wathe builds a row as {@code task.feel} or
     * {@code task.fake} followed by {@code task.<name>}, the name being the lower-case task type. Rows other features
     * put in the column for a while are not measured here: {@link #rowRight()} reports the rows actually drawn (a
     * Master Planner recommendation, a Bell Echo), and the Abyss line is narrower than Wathe's rows in both shipped
     * languages. The widest percentage stays reserved where none is drawn (a killer's flag, a vetoed one such as
     * Noa's): the edge does not depend on the role, so a feature beside the corner does not jump when the role
     * changes. Measures text on every call: a caller on the render thread caches the result per language and font.
     * 本帧布局下该角落的右缘（不含，见 {@link TopLeftHudLayout#rightEdge}），按当前语言中它可能绘制的最宽一行计算：每种 Wathe
     * 任务行配两种前缀（真实或伪装）、崩溃警告、标题与最宽的百分比。它不取决于本帧实际有哪些任务行，因此排在该角落旁边的
     * 功能不会随任务出现与完成而跳动。Wathe 的任务行由 {@code task.feel} 或 {@code task.fake} 加上 {@code task.<name>} 组成，
     * name 为小写的任务类型。其他功能临时放入该列的行不在此测量：{@link #rowRight()} 报告实际绘制的任务行（规划大师的推荐、
     * 敲钟回响），而深渊行在两种随附语言中都比 Wathe 的任务行窄。不绘制百分比的情况下（杀手的旗帜、被否决的旗帜如诺亚的）仍为
     * 最宽的百分比预留位置：右缘不取决于职业，因此职业变化时排在该角落旁边的功能不会跳动。每次调用都会测量文本：渲染线程上的
     * 调用方应按语言与字体缓存结果。
     */
    public static int rightEdge(TextRenderer textRenderer) {
        int widest = Math.max(textRenderer.getWidth(HEADER),
                textRenderer.getWidth(Text.translatable(BREAKDOWN_WARNING_KEY)));
        for (PlayerMoodComponent.Task task : PlayerMoodComponent.Task.values()) {
            Text name = Text.translatable("task." + task.name().toLowerCase(Locale.ROOT));
            widest = Math.max(widest, textRenderer.getWidth(Text.translatable("task.feel").append(name)));
            widest = Math.max(widest, textRenderer.getWidth(Text.translatable("task.fake").append(name)));
        }
        return layout().rightEdge(widest, textRenderer.getWidth(percentText(-100)));
    }

    /** Whether a registered veto hides {@code player}'s percentage. / 是否有已注册的否决规则隐藏 {@code player} 的百分比。 */
    private static boolean moodPercentVetoed(PlayerEntity player) {
        for (MoodPercentVeto veto : MOOD_PERCENT_VETOES) {
            if (veto.hides(player)) {
                return true;
            }
        }
        return false;
    }

    /** {@code percent} is -100..100. / {@code percent} 取值 -100..100。 */
    private static String percentText(int percent) {
        int index = percent + 100;
        String cached = PERCENTS[index];
        if (cached == null) {
            cached = percent + "%";
            PERCENTS[index] = cached;
        }
        return cached;
    }
}
