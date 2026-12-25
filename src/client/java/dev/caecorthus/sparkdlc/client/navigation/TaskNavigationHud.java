package dev.caecorthus.sparkdlc.client.navigation;

import dev.caecorthus.sparkdlc.client.compat.mapcontent.MapTaskGuidanceGlow;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTaskKind;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHud;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHudLayout;
import dev.caecorthus.sparkdlc.client.sabotage.BlackoutSightClient;
import dev.caecorthus.sparkdlc.client.text.HudFontOptions;
import dev.caecorthus.sparkdlc.navigation.NavigationStatus;
import dev.caecorthus.sparkdlc.navigation.TaskNavigationPackets;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.texture.Sprite;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Language;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * The RPG compass strip of the task navigation: a ribbon of bearing ticks across the top of the screen, a
 * centre notch for the direction the player faces, and the current tasks' icons riding the strip at the true
 * bearing of each goal — the real direction of the goal itself, never of the path's next corner. The primary
 * route's target keeps the gold distance text of the original single-goal compass; every other confirmed
 * target rides beside it with a parchment one. Icons use 12 logical pixels and distance text uses 0.7 scale;
 * the entire compass then grows by {@link #HUD_SCALE}, including its text, lines and marker spacing.
 * Colliding markers separate within the one row, see {@link MarkerCollision}.
 * The primary distance comes from the projection cache; the others use the server's walkable route estimates.
 * It reads only the per-tick cache of {@link NavigationSession};
 * the path itself is never walked on the render thread and no collision query ever happens here.
 * 任务导航的 RPG 方位刻度条：横贯屏幕顶部的方位刻度带，正中央一枚朝向刻线，当前各任务的图标按目标的真实方位浮在
 * 刻度带上——是目标本身的真实方向，绝不是路线上下一个拐角的方向。主路线目标保留原先单目标罗盘的金色距离文字，
 * 其余已确认目标以羊皮色相伴。图标以 12 逻辑像素、距离文字以 0.7 倍绘制，再通过 {@link #HUD_SCALE}
 * 整体放大罗盘的文字、线条和标记间距。碰撞标记在同一排内分开，见 {@link MarkerCollision}。
 * 主目标距离来自投影缓存，其余采用服务端可行走路线长度。
 * 它只读取 {@link NavigationSession} 的逐刻缓存；渲染线程绝不遍历路线，也绝不做任何碰撞查询。
 *
 * <p>Placement: the strip is centred on the screen when it fits right of the top-left corner (the health figure,
 * the mood flag and the task column: the wider of {@link TopLeftHud#rightEdge}, everything the corner can draw in
 * Wathe's own words, and {@link TopLeftHud#rowRight()}, the rows actually drawn this frame, which catches a row
 * another feature rewrote, such as a Master Planner recommendation); otherwise it moves right just far enough to
 * clear that corner, and only when not even a narrow strip fits beside the corner does it go under it. Its top
 * also stays below the round timer and the Depression countdown at the top centre. The goal icons and their
 * distances stay inside the strip's span and share its single row, so the strip's rectangle plus that one
 * row of markers is the whole compass.
 * 位置：刻度带放在左上角区块（健康示意图、心情旗帜与任务列：取 {@link TopLeftHud#rightEdge}——该角落以 Wathe 自身文本可能绘制的
 * 全部内容——与 {@link TopLeftHud#rowRight()}——本帧实际绘制的任务行，能覆盖被其他功能改写的行，例如规划大师的推荐——两者中
 * 较宽者）右侧放得下时居中；否则只向右平移到恰好避开该区块；只有连窄刻度带都放不下时才移到该区块下方。其上缘同样始终
 * 低于顶部正中的回合计时与抑郁倒计时。目标图标及其距离始终位于刻度带的横向范围内且共用同一排，因此刻度带的矩形加上
 * 这一排标记就是整个罗盘。</p>
 *
 * <p>Entrance and exit: switching navigation on fades the strip in over a fixed real-time span measured with the
 * wall clock — never stepped in ticks — sliding up a few pixels while the frame lines unfold from the centre
 * outward; switching it off plays the same motion in reverse over the last drawn content, which the HUD keeps as
 * its own cache because {@link NavigationSession#clearRouteView()} empties the session the moment the key is
 * pressed. The exit only plays while the player is alive, in an active round and free of visual restrictions;
 * death, a world or round change, blindness, spectator view and — above all — a killer blackout wipe the cache
 * and hide everything the very frame they appear. A blackout never touches the toggle intent either: the HUD
 * simply stops drawing while {@link BlackoutSightClient#isBlackoutActive()} holds.
 * 进出场：开启导航时刻度条在墙钟计量的固定真实时间跨度内淡入——绝不按 tick 步进——上浮数像素的同时边框细线自中央
 * 向两端展开；关闭时同一段运动在最后一次绘制的内容上倒放，该内容由 HUD 自行缓存，因为按键按下的瞬间
 * {@link NavigationSession#clearRouteView()} 就会清空会话。退场只在玩家存活、回合进行中且没有视觉限制时播放；
 * 死亡、世界或回合变化、失明、旁观以及最重要的杀手停电都会在出现的同一帧清掉缓存并隐藏一切。停电同样绝不触碰
 * 开关意图：{@link BlackoutSightClient#isBlackoutActive()} 成立期间 HUD 只是停止绘制。</p>
 *
 * <p>Like every {@code HudRenderCallback} row in this mod it steps aside with F1, with any open screen and while the
 * map hides the HUD (Wathe's {@code hasHud()}, set by {@code /wathe setVisual hud false}). SEARCHING and NO_ROUTE
 * change nothing on screen: a background search never writes a status line over the strip, so the compass the player
 * already has simply keeps scrolling while the route is recomputed — and the secondary markers no longer depend on
 * the primary route's projection at all, so a recompute of the main route never takes the other confirmed targets
 * down with it.
 * 与本模组所有 {@code HudRenderCallback} 行一样，它在 F1、任何打开的界面以及地图隐藏 HUD 时（Wathe 的 {@code hasHud()}，
 * 由 {@code /wathe setVisual hud false} 设置）收起。SEARCHING 与 NO_ROUTE 不改变任何画面：后台寻路不会在刻度带上写状态行，
 * 玩家已有的方位条在重新计算路线时只是照常滚动——次要标记也不再依赖主路线的投影，因此主路线的重算绝不会把其余已确认
 * 目标一并带走。</p>
 */
public final class TaskNavigationHud {
    /** Wathe's lobby gold, shared with the dust trail. / Wathe 大厅金色，与粒子引导一致。 */
    private static final int GOLD = 0xFFC5A244;
    private static final int DIM_GOLD = 0xFF8E7B4A;
    /** Tick and notch colour: a pale parchment that stays readable over sky and walls alike. / 刻线与刻痕颜色。 */
    private static final int PARCHMENT = 0xC0E8E0D2;
    private static final int PARCHMENT_DIM = 0x70E8E0D2;
    /** Scale the entire compass together, including text and spacing. / 整体放大罗盘，文字和间距同步缩放。 */
    private static final float HUD_SCALE = 1.25F;

    /**
     * Vertical placement of the strip's top edge as a fraction of the scaled window height, per the accepted plan
     * (ten to twelve percent down from the top), never above {@link #MIN_TOP}.
     * 刻度带上边缘的纵向位置，占缩放后窗口高度的比例，按已批准的方案（自顶部向下百分之十到十二），且绝不高于
     * {@link #MIN_TOP}。
     */
    private static final double TOP_FRACTION = 0.11;
    /**
     * Smallest y of the strip's top edge. The top centre holds Wathe's round timer (y 6) and the Depression countdown
     * under it (y 18), each one 9-pixel text line, so they end at y 27; the centre notch, one pixel above the top
     * edge, then leaves two blank rows under them.
     * 刻度带上边缘的最小 y。顶部正中是 Wathe 的回合计时（y 6）与其下方的抑郁倒计时（y 18），各为一行 9 像素高的文字，
     * 因此止于 y 27；位于上边缘上方一像素的中央刻线与它们之间留出两行空白。
     */
    private static final int MIN_TOP = 30;
    /**
     * Desired half span in compass coordinates: a quarter of the logical window width, capped at 120 before the
     * whole-compass scale. Beside a wide top-left corner it may get narrower, down to {@link #MIN_HALF_WIDTH}.
     * 罗盘坐标下期望的刻度带半宽：逻辑窗口宽度的四分之一，整体缩放前上限 120。左上角区块较宽时可收窄，最窄到
     * {@link #MIN_HALF_WIDTH}。
     */
    private static final int MAX_HALF_WIDTH = 120;
    private static final double WIDTH_FRACTION = 0.20 * HUD_SCALE;
    /** Narrowest half width worth placing beside the top-left corner. / 值得放在左上角区块旁边的最小半宽。 */
    private static final int MIN_HALF_WIDTH = 60;
    /**
     * Gap between the top-left corner's right edge (or its bottom, under it) and the strip; it also covers Wathe's
     * breakdown shake of a few pixels. / 刻度带与左上角区块右缘（或位于其下方时与其下缘）之间的间距，也容纳 Wathe 几像素的崩溃抖动。
     */
    private static final int CORNER_GAP = 8;
    /** Margin between the strip and the right edge of the screen. / 刻度带与屏幕右缘之间的留边。 */
    private static final int SCREEN_MARGIN = 8;
    /** Degrees of bearing the strip shows from centre to either edge. / 中心到任一边缘的方位角范围。 */
    private static final double HALF_SPAN_DEGREES = 90.0;
    /** Strip height in GUI pixels, notch top to frame bottom. / 刻度带高度（GUI 像素）。 */
    private static final int STRIP_HEIGHT = 10;

    /** Side of one task icon in GUI pixels; item models render at 16 and scale down. / 任务图标边长（GUI 像素）。 */
    private static final int ICON_SIZE = 12;
    /** Item icons are drawn at their native 16 pixels under this factor, landing on {@link #ICON_SIZE}. / 物品图标以此倍率绘制。 */
    private static final float ICON_SCALE = ICON_SIZE / 16.0F;
    /**
     * Distance of a goal icon's centre from either end of the strip at most: half the 12-pixel icon, so the icon
     * never leaves the strip — an out-of-span goal is pinned there, an in-span goal near the edge stops there.
     * 目标图标中心距刻度带任一端的最小距离：12 像素图标的一半，因此图标绝不越出刻度带——范围外的目标钉在这里，范围内
     * 靠近边缘的目标停在这里。
     */
    private static final int EDGE_PIN = ICON_SIZE / 2;
    /**
     * Width of the transparent dissolve at either end of the strip in GUI pixels: frame lines, ticks and cardinal
     * letters all fade by the same smoothstep over this zone so nothing hard-cuts at the frame's edge.
     * 刻度带两端透明消隐区的宽度（GUI 像素）：边框细线、刻痕与方位字母都在这个区间里按同一 smoothstep 渐隐，
     * 因此没有任何元素在边框边缘被生硬截断。
     */
    private static final int EDGE_FADE = 24;

    /** Scale the distance text renders at: seven tenths of the normal 9-pixel font, a small-caption look. / 距离文字的缩放。 */
    private static final float TEXT_SCALE = 0.7F;
    /** Blank rows between the strip's frame and the icon row. / 刻度带边框与图标排之间的空白行数。 */
    private static final int MARKER_GAP = 4;
    /**
     * Horizontal centre distance under which two markers would visually overlap, including their small distance
     * labels; collision resolution keeps at least this much room between any two icons, shrinking it only when
     * the strip is too narrow to hold all markers at the full separation.
     * 两个标记（连其缩小距离标签）视觉重叠的中心距阈值；碰撞解算让任意两个图标之间至少保持这个间距，
     * 仅在刻度带太窄、全间距放不下所有标记时才按比例缩小。
     */
    private static final double COLLISION_SEPARATION = 24.0;

    /**
     * Length of the entrance and exit animations in real milliseconds. The clock is the wall clock, so the pacing
     * is the same at 20 fps and at 240 fps and never depends on the tick rate.
     * 进出场动画的真实毫秒时长。时钟使用墙钟，因此 20 fps 与 240 fps 下节奏一致，且绝不依赖 tick 速率。
     */
    private static final long ANIMATION_MS = 240;
    /**
     * Largest frame step the animation integrates: a hitching frame or a screen that hid the HUD for a while
     * advances the motion by at most this much instead of jumping to its end.
     * 动画积分的最大单帧步长：卡顿的帧或遮挡 HUD 一段时间的界面最多推进这么多，而不是直接跳到结尾。
     */
    private static final long MAX_FRAME_MS = 100;
    /** Pixels the whole compass slides vertically over the entrance, upwards. / 入场时整个罗盘的纵向滑动距离。 */
    private static final float SLIDE_PX = 6.0F;
    /**
     * Width of the soft leading edge of the unfolding frame lines while the entrance plays, in GUI pixels.
     * 入场过程中展开的边框细线前沿软化宽度（GUI 像素）。
     */
    private static final float REVEAL_FADE_PX = 24.0F;

    /** Task icons: the goal's own imagery — the bed, food and drink. / 任务图标：目标自身的意象。 */
    private static final ItemStack ICON_SLEEP = WatheBlocks.WHITE_TRIMMED_BED.asItem().getDefaultStack();
    private static final ItemStack ICON_EAT = new ItemStack(Items.APPLE);
    private static final ItemStack ICON_DRINK = WatheItems.OLD_FASHIONED.getDefaultStack();
    /** Extra mood tasks and the separate scene-task bearing. / 扩展理智任务与独立的场景任务方位。 */
    private static final ItemStack ICON_READ_BOOK = new ItemStack(Items.BOOK);
    private static final ItemStack ICON_EXERCISE = new ItemStack(Items.LEATHER_BOOTS);
    private static final ItemStack ICON_BATHE = new ItemStack(Items.WATER_BUCKET);
    private static final ItemStack ICON_NOTE_BLOCK = new ItemStack(Items.NOTE_BLOCK);
    private static final ItemStack ICON_TOILET = new ItemStack(Items.PAPER);
    private static final ItemStack ICON_CHAIR = new ItemStack(Items.OAK_STAIRS);
    private static final int SCENE_MARKER = -1;
    private static final ItemStack ICON_SCENE = new ItemStack(Items.MAP);

    // Render-thread caches of the small distance lines, one slot per task ordinal: a Text is rebuilt only when the
    // metres it shows change, the language or font (renderer or glyph options) is replaced. The metres key alone
    // decides the content, so ordinal slots never need resetting for value changes. / 渲染线程的缩小距离文字缓存，
    // 每种任务一个槽位：仅在显示的米数、语言或字体（渲染器或字形选项）变化时重建。
    private static final Text[] cachedDistance = new Text[TaskNavigationPackets.MAX_TARGETS];
    private static final int[] cachedDistanceWidth = new int[TaskNavigationPackets.MAX_TARGETS];
    private static final int[] cachedMetres = new int[TaskNavigationPackets.MAX_TARGETS];

    static {
        Arrays.fill(cachedMetres, -1);
    }
    private static Language cachedLanguage;
    private static TextRenderer cachedRenderer;
    private static int cachedFontOptions = -1;
    // The top-left corner's right edge, measured once per corner layout, language and font. / 左上角区块的右缘，按区块
    // 布局、语言与字体各测量一次。
    private static int cachedCornerRight;
    private static TopLeftHudLayout cachedCornerLayout;
    private static Language cachedCornerLanguage;
    private static TextRenderer cachedCornerRenderer;
    private static int cachedCornerFontOptions = -1;

    // Animation state, render thread only. {@code openness} runs 0 → 1 while the strip is logically on and back to
    // 0 after it turns off; the exit plays over {@code exitTargets}, the last targets drawn while the strip was up.
    // 动画状态，仅渲染线程。{@code openness} 在刻度条逻辑开启期间走向 1，关闭后回到 0；退场播放于
    // {@code exitTargets} 之上——即刻度条仍在时最后绘制的那组目标。
    private static float openness;
    private static long animationClockMs = -1L;
    private static List<TargetView> exitTargets = List.of();
    private static boolean exitArrived;
    /** See {@link #reachBottom()}. / 见 {@link #reachBottom()}。 */
    private static int reachBottom;

    /**
     * One target as the strip draws it: the task ordinal, the goal centre, whether it is the primary route's own
     * target, and the metres its distance line showed. Frozen copies of these are what the exit animation replays.
     * 刻度条绘制的一个目标：任务序号、目标中心、是否为主路线自身的目标，以及其距离行显示的米数。
     * 退场动画重放的正是这些对象的冻结副本。
     */
    private record TargetView(int task, double goalX, double goalY, double goalZ, boolean main, int metres) {
    }

    private TaskNavigationHud() {
    }

    /**
     * How far down the screen the compass reached when it was last asked to draw: the screen y just under its strip,
     * or under its row of icons and distances when it has targets, growing with the entrance and shrinking with the
     * exit; 0 while it draws nothing. For a HUD element at the top centre that has to stand under the compass (the
     * Sack Ghost's realm timer panel). {@code HudRenderCallback} listeners run in registration order, so a reader
     * sees this frame's value or the previous frame's.
     * 罗盘最近一次被要求绘制时向下到达的位置：刻度带下方的屏幕 y，有目标时为图标与距离那一排的下方，随入场增大、随退场减小；
     * 不绘制时为 0。供需要排在罗盘下方的顶部正中 HUD 元素使用（布袋鬼里世界的倒计时面板）。{@code HudRenderCallback} 的监听者按
     * 注册顺序运行，因此读取方看到的是本帧或上一帧的值。
     */
    public static int reachBottom() {
        return reachBottom;
    }

    /** Drops the render-thread caches with the session, animation included. / 随会话丢弃渲染线程缓存，含动画。 */
    public static void reset() {
        for (int i = 0; i < cachedDistance.length; i++) {
            cachedDistance[i] = null;
            cachedDistanceWidth[i] = 0;
            cachedMetres[i] = -1;
        }
        cachedLanguage = null;
        cachedRenderer = null;
        cachedFontOptions = -1;
        cachedCornerRight = 0;
        cachedCornerLayout = null;
        cachedCornerLanguage = null;
        cachedCornerRenderer = null;
        cachedCornerFontOptions = -1;
        openness = 0.0F;
        animationClockMs = -1L;
        exitTargets = List.of();
        exitArrived = false;
        reachBottom = 0;
    }

    public static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        float tickDelta = tickCounter.getTickDelta(false);
        long now = Util.getMeasuringTimeMs();
        reachBottom = 0;
        long elapsed = animationClockMs < 0L ? 0L : Math.min(now - animationClockMs, MAX_FRAME_MS);
        animationClockMs = now;

        // The logical switch: the session has an enabled snapshot in a drawable status for this world, the round
        // is active, no blackout covers this world and the local player is in none of the special states. Everything
        // visual derives from this one bit — the animation never looks at the toggle key itself.
        // 逻辑开关：会话在当前世界持有已启用且状态可绘制的快照、回合进行中、本世界没有停电，且本地玩家不在特殊状态。
        // 一切视觉表现都从这一个位推导——动画绝不直接读取开关按键。
        boolean present = player != null && client.world != null;
        boolean hardHidden = present && hardBlocked(client, player);
        boolean roundActive = present && GameWorldComponent.KEY.get(client.world).getGameStatus()
                == GameWorldComponent.GameStatus.ACTIVE;
        boolean on = present && !hardHidden && roundActive && stripVisible(client);
        openness = StripAnimation.advance(openness, on, elapsed);
        if (hardHidden || !roundActive) {
            // Death, blindness, a blackout, a world change or the round's end hide the strip the frame they appear:
            // no exit plays over content that no longer belongs to this world, and the cache dies with it.
            // 死亡、失明、停电、世界变化或回合结束在出现的同一帧隐藏刻度条：退场不会覆盖在已不属于本世界的内容上播放，
            // 缓存随之销毁。
            openness = 0.0F;
            exitTargets = List.of();
        } else if (!on && openness <= 0.0F) {
            // A finished exit drops its cache too: the strip can turn on and off again entirely behind a screen or
            // F1, where nothing refreshes the cache, and must not then fold away over targets of an earlier period.
            // 退场播完后同样丢弃缓存：刻度条可能完全在界面或 F1 遮挡下再次开启又关闭，期间缓存不会刷新，届时不能在
            // 更早一段时间的目标上收起。
            exitTargets = List.of();
        }
        // The exit needs nothing but the cache: the last content actually drawn is refreshed in the drawing section
        // below on every frame the strip is up, so a manual off — whose clearRouteView empties the session before
        // this frame even runs — still folds away over exactly what the player last saw. / 退场只需要缓存：
        // 下方绘制段在刻度条显示的每一帧刷新它，因此手动关闭——其 clearRouteView 在本帧运行前就已清空会话——
        // 仍会在玩家最后所见的内容上收起。
        if (!present || client.options.hudHidden || client.currentScreen != null
                || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()
                || openness <= 0.0F) {
            return;
        }

        TextRenderer renderer = client.textRenderer;
        float eased = StripAnimation.easeOutCubic(openness);
        TopLeftHudLayout corner = TopLeftHud.layout();
        // HudRenderCallback fires at InGameHud#render TAIL, after the layered drawer ran renderMainHud, whose TAIL is
        // where Wathe draws the task rows: rowRight() is this frame's. / HudRenderCallback 在 InGameHud#render 的 TAIL
        // 触发，此时分层绘制器已运行过 renderMainHud，而 Wathe 正是在其 TAIL 绘制任务行，因此 rowRight() 是本帧的值。
        int cornerRight = (int) Math.ceil(Math.max(cornerRight(corner, renderer), TopLeftHud.rowRight()) / HUD_SCALE);
        int width = MathHelper.floor(context.getScaledWindowWidth() / HUD_SCALE);
        boolean beside = Placement.besideCorner(width, cornerRight);
        int halfWidth = Placement.halfWidth(width, cornerRight, beside);
        int centreX = Placement.centreX(width, cornerRight, halfWidth, beside);
        int top = Placement.top(MathHelper.floor(context.getScaledWindowHeight() / HUD_SCALE),
                (int) Math.ceil(Math.max(corner.maxBottom(), TopLeftHud.reachBottom()) / HUD_SCALE), beside);

        context.getMatrices().push();
        try {
            context.getMatrices().scale(HUD_SCALE, HUD_SCALE, 1.0F);
            // The slide: the whole compass — strip, ticks, icons, distances — floats up a few pixels as it fades in
            // and sinks back on the way out. / 滑动：整个罗盘——刻度条、刻痕、图标、距离——淡入时上浮数像素，退出时下沉。
            context.getMatrices().translate(0.0, (1.0F - eased) * SLIDE_PX, 0.0);
            // The compass itself is the visible enabled indicator, including an idle round without tasks and any
            // background search: neither SEARCHING nor NO_ROUTE ever writes a status line over it. / 刻度带本身就是
            // 唯一的开启指示，包括无任务的闲置回合与任何后台寻路：SEARCHING 与 NO_ROUTE 都不会在其上画状态行。
            drawStrip(context, centreX, top, player.getYaw(), halfWidth, eased);
            List<TargetView> targets;
            boolean arrived;
            if (on) {
                targets = liveTargets(player, tickDelta);
                arrived = NavigationSession.snapshotStatus == NavigationStatus.ARRIVED;
                exitTargets = List.copyOf(targets);
                exitArrived = arrived;
            } else {
                targets = exitTargets;
                arrived = exitArrived;
            }
            if (!targets.isEmpty()) {
                drawTargets(context, centreX, top, player, renderer, targets, arrived, halfWidth, tickDelta, eased);
            }
            reachBottom = Placement.reachBottom(top, !targets.isEmpty(), renderer.fontHeight, eased);
        } finally {
            context.getMatrices().pop();
        }
    }

    /**
     * The live marker list for this frame: every confirmed target of the snapshot, the primary route's first; an
     * empty list on the wire falls back to the legacy single goal while that route is still valid, so the first
     * moments of a session — before the server finished its first multi-target sweep — look exactly like they used
     * to. The primary target's metres come from the projection cache and are withheld while the projection is
     * stale; the other distances use the server's walkable-route lengths, updated by the bounded target sweep.
     * Secondary markers never depend on the primary projection.
     * 本帧的实时标记列表：快照中所有已确认目标，主路线目标在前；线上列表为空且原主路线仍有效时回退到旧的单目标，
     * 使会话最初片刻——服务端完成首轮多目标扫描之前——与过去完全一致。主目标的米数来自投影缓存，投影过期时不显示；
     * 其余距离采用服务端可行走路线长度，由有界的目标扫描更新。次要标记绝不依赖主路线投影。
     */
    private static List<TargetView> liveTargets(ClientPlayerEntity player, float tickDelta) {
        List<TargetView> result = new ArrayList<>(4);
        for (TaskNavigationPackets.Target target : NavigationSession.snapshotTargets) {
            boolean main = target.task() == NavigationSession.snapshotTask
                    && target.goal().equals(NavigationSession.snapshotGoal);
            double goalX = target.goal().getX() + 0.5;
            double goalY = target.goal().getY() + 0.5;
            double goalZ = target.goal().getZ() + 0.5;
            result.add(new TargetView(target.task(), goalX, goalY, goalZ, main,
                    main ? primaryMetres() : (int) Math.ceil(target.distance())));
        }
        if (result.isEmpty() && NavigationSession.snapshotTask >= 0 && goalShown(NavigationSession.snapshotStatus)) {
            result.add(new TargetView(NavigationSession.snapshotTask, NavigationSession.snapshotGoal.getX() + 0.5,
                    NavigationSession.snapshotGoal.getY() + 0.5, NavigationSession.snapshotGoal.getZ() + 0.5,
                    true, primaryMetres()));
        }
        // Scene guidance supplies a bearing even beyond client view distance, but no walkable route length.
        // 场景任务点在客户端视距外仍可指示方向，服务端没有给出步行距离。
        MapTaskGuidanceGlow.State scene = MapTaskGuidanceGlow.state();
        if (scene.present() && player.getWorld().getRegistryKey().getValue().equals(scene.world())) {
            result.add(new TargetView(SCENE_MARKER, scene.pos().getX() + 0.5, scene.pos().getY() + 0.5,
                    scene.pos().getZ() + 0.5, false, -1));
        }
        result.sort((a, b) -> Boolean.compare(b.main(), a.main()));
        return result;
    }

    /** The primary target's route remainder in whole metres, or -1 while the projection cannot answer. / 主目标剩余路程的整米数。 */
    private static int primaryMetres() {
        return NavigationSession.projectionFresh ? (int) Math.ceil(NavigationSession.remainingDistance) : -1;
    }

    /**
     * The states that hide the strip the very frame they appear, before any server answer could arrive — and with
     * no exit animation, because none of them is a deliberate dismissal: the true Blind role, a blindness effect,
     * death, feigned death in spectator mode, a remote viewpoint camera, a blackout over this world, a missing or
     * dead player entity. 出现的同一帧就隐藏刻度条的状态，早于任何服务端应答——且一律不放退场动画，因为它们都不是主动收起。
     */
    private static boolean hardBlocked(MinecraftClient client, ClientPlayerEntity player) {
        return BlackoutSightClient.isBlackoutActive()
                || player.isSpectator()
                || !player.isAlive()
                || player.hasStatusEffect(StatusEffects.BLINDNESS)
                || isTrueBlind(player)
                || client.getCameraEntity() != player;
    }

    /**
     * The session side of the logical switch: a snapshot that is enabled, for this dimension and in a drawable
     * status. OFF and PAUSED count as off — a pause is guidance made unavailable, and the strip folds away over
     * its last content instead of freezing in place.
     * 逻辑开关的会话部分：快照已开启、属于当前维度且状态可绘制。OFF 与 PAUSED 都按关闭计——暂停即引导暂时不可用，
     * 刻度条在最后一刻的内容上收起，而不是僵在原地。
     */
    private static boolean stripVisible(MinecraftClient client) {
        if (!NavigationSession.hasSnapshot || !NavigationSession.snapshotEnabled) {
            return false;
        }
        NavigationStatus status = NavigationSession.snapshotStatus;
        boolean drawableStatus = status == NavigationStatus.FOLLOWING
                || status == NavigationStatus.ARRIVED
                || status == NavigationStatus.SEARCHING
                || status == NavigationStatus.NO_ROUTE
                || status == NavigationStatus.IDLE;
        return drawableStatus && NavigationSession.snapshotWorld != null
                && NavigationSession.snapshotWorld.equals(client.world.getRegistryKey().getValue());
    }

    /**
     * The top-left corner's right edge for this frame's corner layout, re-measured only when the layout, the language
     * or the font changes. / 本帧区块布局下左上角区块的右缘；仅在布局、语言或字体变化时重新测量。
     */
    private static int cornerRight(TopLeftHudLayout corner, TextRenderer renderer) {
        Language language = Language.getInstance();
        int fontOptions = HudFontOptions.current();
        if (cachedCornerLayout != corner || cachedCornerLanguage != language || cachedCornerRenderer != renderer
                || cachedCornerFontOptions != fontOptions) {
            cachedCornerLayout = corner;
            cachedCornerLanguage = language;
            cachedCornerRenderer = renderer;
            cachedCornerFontOptions = fontOptions;
            cachedCornerRight = TopLeftHud.rightEdge(renderer);
        }
        return cachedCornerRight;
    }

    /**
     * Where the compass goes, as pure arithmetic over the scaled window and the top-left corner's bounds. The
     * compass occupies exactly its strip's span, {@code centreX ± halfWidth}, and the
     * rows from {@code top - 1} (the centre notch) to the bottom of the marker row's distance line.
     * 罗盘的位置，是对缩放后窗口与左上角区块边界的纯算术。罗盘恰好占据其刻度带的横向范围 {@code centreX ± halfWidth}，
     * 纵向从 {@code top - 1}（中央刻线）到标记排距离行的底部。
     */
    static final class Placement {
        private Placement() {
        }

        /**
         * Desired half width in compass coordinates, capped. / 罗盘坐标下期望的半宽，有上限。
         */
        static int desiredHalfWidth(int screenWidth) {
            return Math.min(MAX_HALF_WIDTH, (int) (screenWidth * WIDTH_FRACTION));
        }

        /**
         * Whether a strip with a half width of at least {@link #MIN_HALF_WIDTH} fits between the corner's right edge
         * and the right margin. / 左上角区块右缘与右侧留边之间是否放得下半宽至少 {@link #MIN_HALF_WIDTH} 的刻度带。
         */
        static boolean besideCorner(int screenWidth, int cornerRight) {
            return Math.min(desiredHalfWidth(screenWidth), room(screenWidth, cornerRight) / 2) >= MIN_HALF_WIDTH;
        }

        /** The span between the corner's right edge, with its gap, and the right margin. / 区块右缘（含间距）到右侧留边之间的跨度。 */
        private static int room(int screenWidth, int cornerRight) {
            return screenWidth - SCREEN_MARGIN - (cornerRight + CORNER_GAP);
        }

        /**
         * The half width: the desired one, narrowed to fit beside the corner; under the corner the desired one.
         * 半宽：期望值，放在区块旁边时收窄到放得下为止；位于区块下方时即期望值。
         */
        static int halfWidth(int screenWidth, int cornerRight, boolean beside) {
            int desired = desiredHalfWidth(screenWidth);
            return beside ? Math.min(desired, room(screenWidth, cornerRight) / 2) : desired;
        }

        /**
         * The strip's centre: the screen's centre, moved right only as far as the corner requires. / 刻度带中心：屏幕中心，
         * 仅在区块需要时向右平移到恰好避开为止。
         */
        static int centreX(int screenWidth, int cornerRight, int halfWidth, boolean beside) {
            int centre = screenWidth / 2;
            if (!beside) {
                return centre;
            }
            int lowest = cornerRight + CORNER_GAP + halfWidth;
            int highest = screenWidth - SCREEN_MARGIN - halfWidth;
            return Math.max(lowest, Math.min(highest, centre));
        }

        /**
         * The strip's top edge: eleven percent down, never above {@link #MIN_TOP}; under the corner, with the notch
         * {@link #CORNER_GAP} under the corner's deepest pixel. / 刻度带上边缘：自顶部向下百分之十一，且绝不高于
         * {@link #MIN_TOP}；位于区块下方时，中央刻线距区块最低像素 {@link #CORNER_GAP}。
         */
        static int top(int screenHeight, int cornerBottom, boolean beside) {
            int top = Math.max(MIN_TOP, (int) Math.round(screenHeight * TOP_FRACTION));
            return beside ? top : Math.max(top, cornerBottom + CORNER_GAP + 1);
        }

        /**
         * {@link TaskNavigationHud#reachBottom()} for a strip whose top edge is {@code top} (compass coordinates):
         * the frame's bottom hairline, or with targets the icon row and the distance line under it, in screen pixels,
         * scaled by the entrance's eased progress so that whatever stands under the compass gives way smoothly.
         * 上边缘为 {@code top}（罗盘坐标）的刻度带的 {@link TaskNavigationHud#reachBottom()}：边框下沿细线，有目标时为图标排及其下方
         * 的距离行，单位为屏幕像素，并乘以入场的缓动进度，使排在罗盘下方的元素平滑让位。
         */
        static int reachBottom(int top, boolean targets, int fontHeight, float eased) {
            int bottom = top + STRIP_HEIGHT + 1;
            if (targets) {
                bottom += MARKER_GAP - 1 + ICON_SIZE + 1 + MathHelper.ceil(fontHeight * TEXT_SCALE);
            }
            return MathHelper.ceil(bottom * HUD_SCALE * MathHelper.clamp(eased, 0.0F, 1.0F));
        }
    }

    /**
     * Whether the legacy single goal still counts as a valid route worth falling back to. Unchanged from the
     * original single-target compass: an unfresh projection withholds it, FOLLOWING and ARRIVED always keep it,
     * and a SEARCHING snapshot keeps it only while the session still carries the retained route — the recompute
     * continuation — while a first search with no route shows the bare strip and nothing else.
     * 旧的单目标是否仍算值得回退的有效路线。与原先的单目标罗盘一致：投影失效时不显示，FOLLOWING 与 ARRIVED 总是保留，
     * SEARCHING 快照仅在会话仍持有保留的路线时继续保留——即重算的延续期——而尚无路线的首次寻路只显示光秃的刻度带。
     */
    private static boolean goalShown(NavigationStatus status) {
        if (!NavigationSession.projectionFresh) {
            return false;
        }
        if (status == NavigationStatus.FOLLOWING || status == NavigationStatus.ARRIVED) {
            return true;
        }
        return status == NavigationStatus.SEARCHING && !NavigationSession.snapshotPath.isEmpty();
    }

    /**
     * The bearing ribbon itself: cardinal letters on their ticks, ordinals as small notches, everything scrolling
     * with the view yaw, and a gold centre notch for the exact heading. Minecraft yaw: 0 faces south (+Z), 90 faces
     * west, so the bearing of a cardinal direction reads off the same table vanilla maps use. While the entrance
     * plays the hairlines unfold from the centre outward — see {@link #revealFactor} — and everything fades with
     * the same eased progress; once the animation completes the static drawing takes over unchanged.
     * 方位刻度带本身：主方位字母落在其刻度上，次方位为小刻痕，一切随视线朝向滚动，正中央是表示精确朝向的金色刻线。
     * Minecraft 朝向：0 朝南（+Z），90 朝西，因此主方位的方位角与原版地图所用的表一致。入场播放时边框细线自中央
     * 向两端展开——见 {@link #revealFactor}——一切随同一缓动进度淡入；动画结束后静态绘制原样接管。
     */
    private static void drawStrip(DrawContext context, int centreX, int top, float yaw, int halfWidth, float eased) {
        int left = centreX - halfWidth;
        int right = centreX + halfWidth;
        int fade = edgeFadeWidth(halfWidth);
        float reach = halfWidth * eased;
        // The ribbon's frame: dim top and bottom hairlines, dissolving column by column into both ends — or, mid
        // animation, unfolding from the centre. / 刻度带的边框：上下两条细线，逐列消隐进两端——或在动画期间自中央展开。
        drawFadeLine(context, left, right, top, fade, centreX, reach, eased);
        drawFadeLine(context, left, right, top + STRIP_HEIGHT, fade, centreX, reach, eased);

        // Cardinal and ordinal marks every 45 degrees: a letter for the cardinals and intercardinals, a bare tick
        // for the ordinals, plus small ticks every 15 degrees, all dimming with the same edge dissolve.
        // 每 45 度的主方位与次方位标记，外加每 15 度的小刻痕，全部按同一边缘消隐渐暗。
        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        for (int degrees = 0; degrees < 360; degrees += 15) {
            double offset = MathHelper.wrapDegrees(degrees - yaw);
            if (offset < -HALF_SPAN_DEGREES || offset > HALF_SPAN_DEGREES) {
                continue;
            }
            int x = centreX + (int) Math.round(offset / HALF_SPAN_DEGREES * halfWidth);
            float fadeFactor = edgeFadeFactor(x, left, right, fade) * revealFactor(x, centreX, reach, eased);
            boolean cardinal = degrees % 90 == 0;
            boolean intercardinal = degrees % 45 == 0 && !cardinal;
            if (cardinal || intercardinal) {
                int tickColor = fadeColor(PARCHMENT, fadeFactor);
                if (tickColor != 0) {
                    context.fill(x, top + 1, x + 1, top + 4, tickColor);
                }
                String mark = cardinalMark(degrees);
                int textColor = fadeColor(PARCHMENT, fadeFactor);
                // TextRenderer forces alpha bytes 0-3 opaque, so a letter nearly dissolved is skipped instead.
                // TextRenderer 会把 0-3 的 alpha 字节强制改为不透明，因此几乎消隐的字母直接跳过。
                if ((textColor >>> 24) >= 4) {
                    context.drawTextWithShadow(renderer, mark, x - renderer.getWidth(mark) / 2, top + 5, textColor);
                }
            } else {
                int tickColor = fadeColor(PARCHMENT_DIM, fadeFactor);
                if (tickColor != 0) {
                    context.fill(x, top + 1, x + 1, top + 3, tickColor);
                }
            }
        }
        // The centre notch: where the player faces right now, never fading; it grows out of the frame while the
        // entrance plays. / 中央刻线：玩家当前的朝向，不参与渐隐；入场播放时从边框中生长出来。
        int notch = Math.round(5.0F * eased);
        if (notch > 0) {
            context.fill(centreX, top + 4 - notch, centreX + 1, top + 4, fadeColor(GOLD, eased));
        }
    }

    /** The dissolve width for this frame: one quarter of the half width at most, so narrow strips still fade gently. / 本帧的消隐宽度。 */
    private static int edgeFadeWidth(int halfWidth) {
        return Math.max(1, Math.min(EDGE_FADE, halfWidth / 4));
    }

    /**
     * How visible one column or tick is while the entrance unfolds: 1.0 once the animation is over, otherwise the
     * soft leading edge of the unfolding window, clipped hard outside the reach. Centre-outwards, so the gold notch
     * appears first and the parchment ends last.
     * 入场展开期间单列或刻痕的可见度：动画结束后恒为 1.0，否则为展开锋线的软化前沿，锋线之外硬裁剪。
     * 由中央向外，因此金色刻线最先出现、羊皮色的两端最后出现。
     */
    private static float revealFactor(int x, int centreX, float reach, float eased) {
        if (eased >= 1.0F) {
            return 1.0F;
        }
        float inside = reach - Math.abs(x + 0.5F - centreX);
        return MathHelper.clamp(inside / REVEAL_FADE_PX, 0.0F, 1.0F) * eased;
    }

    /**
     * A horizontal 1-pixel line. At rest the fully opaque middle is one fill and only the {@code fade} columns at
     * each end are drawn per column, smoothstepping to transparency; the clamp in {@link #edgeFadeWidth} keeps the
     * zones narrower than half the line, so the middle span always exists. Mid animation the line is drawn per
     * column inside the unfolding window instead, at the cost of a few hundred fills for a quarter of a second.
     * 一条水平 1 像素线。静止时完全不透明的中段合并为一次填充，只有两端各 {@code fade} 列逐列绘制，按 smoothstep 渐隐
     * 到透明；{@link #edgeFadeWidth} 的钳制保证消隐区窄于半条线的长度，因此中段始终存在。动画期间改为在展开窗口内
     * 逐列绘制，代价是四分之一秒内的几百次填充。
     */
    private static void drawFadeLine(DrawContext context, int left, int right, int y, int fade,
                                     int centreX, float reach, float eased) {
        if (eased < 1.0F) {
            int from = Math.max(left, (int) Math.ceil(centreX - reach));
            int to = Math.min(right, (int) Math.floor(centreX + reach) + 1);
            for (int x = from; x < to; x++) {
                int color = fadeColor(PARCHMENT_DIM,
                        edgeFadeFactor(x, left, right, fade) * revealFactor(x, centreX, reach, eased));
                if (color != 0) {
                    context.fill(x, y, x + 1, y + 1, color);
                }
            }
            return;
        }
        context.fill(left + fade, y, right - fade, y + 1, PARCHMENT_DIM);
        for (int x = left; x < left + fade; x++) {
            int color = fadeColor(PARCHMENT_DIM, edgeFadeFactor(x, left, right, fade));
            if (color != 0) {
                context.fill(x, y, x + 1, y + 1, color);
            }
        }
        for (int x = right - fade; x < right; x++) {
            int color = fadeColor(PARCHMENT_DIM, edgeFadeFactor(x, left, right, fade));
            if (color != 0) {
                context.fill(x, y, x + 1, y + 1, color);
            }
        }
    }

    /**
     * The dissolve strength of one column: 1.0 away from the ends, smoothstepping to 0.0 at the very last column,
     * so the ribbon has no hard edge at all.
     * 单列的消隐强度：远离两端处为 1.0，按 smoothstep 渐降至最外一列为 0.0，因此刻度带完全没有生硬的边缘。
     */
    private static float edgeFadeFactor(int x, int left, int right, int fade) {
        float t = Math.min((x - left) / (float) fade, (right - 1 - x) / (float) fade);
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /**
     * The colour with its alpha multiplied by the dissolve factor, zero once nothing would survive — the rounding
     * matches what text colours already do for low alpha. / alpha 乘以消隐强度后的颜色；不剩可见量时为零。
     */
    private static int fadeColor(int color, float factor) {
        int alpha = Math.round((color >>> 24) * factor);
        return alpha == 0 ? 0 : (alpha << 24) | (color & 0x00FFFFFF);
    }

    /**
     * Cardinal letters in the world's own order: south at 0, west at 90, north at 180, east at 270; the diagonals
     * take both letters in turn order. / 按世界自身顺序的主方位字母。
     */
    private static String cardinalMark(int degrees) {
        return switch (degrees) {
            case 0 -> "S";
            case 45 -> "SW";
            case 90 -> "W";
            case 135 -> "NW";
            case 180 -> "N";
            case 225 -> "NE";
            case 270 -> "E";
            case 315 -> "SE";
            default -> "";
        };
    }

    /**
     * Every target of this frame, each riding the strip at its goal's true bearing with its distance under it. A
     * goal outside the span pins its icon at the nearer edge — the pin itself is the direction hint, no extra
     * caret. Bearings are measured to the goal blocks, not to anything on the path: the strip answers "where is
     * it", the dust trail answers "how do I walk there". {@link MarkerCollision} keeps colliding markers readable
     * in the strip's single row; the primary distance keeps the gold of the original compass (dimmed once
     * ARRIVED), the secondary ones take the parchment of the ticks.
     * 本帧的所有目标，各自浮在目标真实方位处的刻度带上，下方是距离。超出范围的目标把图标钉在较近的边缘——钉住本身就是
     * 方向提示，不另加箭头。方位角量到目标方块，而不是路线上的任何点：刻度带回答“它在哪”，尘埃路线回答“怎么走”。
     * {@link MarkerCollision} 在刻度带单排内保证碰撞的标记可读；主目标距离保留原罗盘的金色（ARRIVED 后转暗金），
     * 次要目标取用刻痕的羊皮色。
     */
    private static void drawTargets(DrawContext context, int centreX, int top, ClientPlayerEntity player,
                                    TextRenderer renderer, List<TargetView> targets, boolean arrived,
                                    int halfWidth, float tickDelta, float eased) {
        int count = targets.size();
        double[] idealXs = new double[count];
        for (int i = 0; i < count; i++) {
            TargetView target = targets.get(i);
            idealXs[i] = centreX + MarkerMotion.offset(player.lastRenderX, player.lastRenderZ,
                    player.getX(), player.getZ(), target.goalX(), target.goalZ(), player.getYaw(), tickDelta, halfWidth);
        }
        double boundLow = centreX - halfWidth + EDGE_PIN;
        double boundHigh = centreX + halfWidth - EDGE_PIN;
        double[] xs = new double[count];
        MarkerCollision.resolve(idealXs, boundLow, boundHigh, xs);
        int iconTop = top + STRIP_HEIGHT + MARKER_GAP;

        // Draw in reverse priority order: the primary target lands last, so nothing ever covers it.
        // 按优先级的逆序绘制：主目标最后落笔，因此没有任何东西盖住它。
        for (int i = count - 1; i >= 0; i--) {
            TargetView target = targets.get(i);
            int color = target.main() ? (arrived ? DIM_GOLD : GOLD) : PARCHMENT;
            drawMarkerIcon(context, target.task(), xs[i], iconTop + ICON_SIZE / 2.0, eased);
            if (target.metres() >= 0) {
                drawDistance(context, renderer, target.task(), target.metres(), xs[i], iconTop + ICON_SIZE + 1,
                        boundLow, boundHigh, color, eased);
            }
        }
    }

    /**
     * One task icon, scaled from its native 16-pixel model or sprite down to {@link #ICON_SIZE} around its centre.
     * While the entrance plays the icon grows into place from just over half size — sprites and item models cannot
     * take an alpha tint, so the pop carries the motion instead. OUTSIDE is the one exception to the item imagery:
     * it rides the real water-breathing status effect sprite from the mob-effect atlas, the small bubble the
     * inventory effect list shows, because a grass block never read as "step outside".
     * 一个任务图标，以其中心为锚从原生 16 像素的模型或精灵缩放到 {@link #ICON_SIZE}。入场播放时图标从过半大小生长到位——
     * 精灵与物品模型无法调制 alpha，因此由缩放承担起场动效。OUTSIDE 是物品意象中唯一的例外：它使用效果图集中真正的
     * 水下呼吸状态效果精灵——背包效果列表里的那枚小气泡——因为草方块从来读不出“到外面去”。
     */
    /** The item imagery of a block goal's task. / 方块目标任务的物品图标。 */
    private static ItemStack icon(PlayerMoodComponent.Task task) {
        if (task == PlayerMoodComponent.Task.EAT) return ICON_EAT;
        if (task == PlayerMoodComponent.Task.DRINK) return ICON_DRINK;
        ExtraMoodTaskKind extra = ExtraMoodTasks.kind(task);
        if (extra == null) return ICON_SLEEP;
        return switch (extra) {
            case READ_BOOK -> ICON_READ_BOOK;
            case EXERCISE -> ICON_EXERCISE;
            case BATHE -> ICON_BATHE;
            case NOTE_BLOCK -> ICON_NOTE_BLOCK;
            case TOILET -> ICON_TOILET;
            default -> ICON_CHAIR;
        };
    }

    private static void drawMarkerIcon(DrawContext context, int task, double centreX, double centreY, float eased) {
        float scale = ICON_SCALE * (0.55F + 0.45F * eased);
        context.getMatrices().push();
        try {
            context.getMatrices().translate((float) centreX, (float) centreY, 0.0F);
            context.getMatrices().scale(scale, scale, 1.0F);
            if (task == SCENE_MARKER) {
                context.drawItem(ICON_SCENE, -8, -8);
                return;
            }
            PlayerMoodComponent.Task[] types = PlayerMoodComponent.Task.values();
            PlayerMoodComponent.Task kind = task >= 0 && task < types.length ? types[task] : PlayerMoodComponent.Task.SLEEP;
            if (kind == PlayerMoodComponent.Task.OUTSIDE) {
                Sprite sprite = MinecraftClient.getInstance().getStatusEffectSpriteManager()
                        .getSprite(StatusEffects.WATER_BREATHING);
                context.drawSprite(-8, -8, 0, 16, 16, sprite);
            } else {
                ItemStack icon = icon(kind);
                context.drawItem(icon, -8, -8);
            }
        } finally {
            context.getMatrices().pop();
        }
    }

    /**
     * One small distance line under its icon, centred on the marker and clamped inside the strip's span like the
     * icons, drawn at {@link #TEXT_SCALE} and faded with the animation. The texts are cached per task ordinal and
     * only rebuilt when the metres, the language or the font change.
     * 图标下方的一行缩小距离文字，以标记为中心并像图标一样钳制在刻度带范围内，按 {@link #TEXT_SCALE} 绘制并随动画淡入。
     * 文字按任务序号缓存，仅在米数、语言或字体变化时重建。
     */
    private static void drawDistance(DrawContext context, TextRenderer renderer, int task, int metres,
                                     double markerX, int textTop, double boundLow, double boundHigh, int color, float eased) {
        int slot = task >= 0 && task < cachedDistance.length ? task : 0;
        Language language = Language.getInstance();
        int fontOptions = HudFontOptions.current();
        if (cachedLanguage != language || cachedRenderer != renderer || cachedFontOptions != fontOptions) {
            // The language and the font are shared by all slots: a change must rebuild every slot's text and width,
            // not only the first one drawn afterwards. / 语言与字体由所有槽位共用：变化时必须重建每个槽位的文字与
            // 宽度，而不只是之后最先绘制的那一个。
            cachedLanguage = language;
            cachedRenderer = renderer;
            cachedFontOptions = fontOptions;
            Arrays.fill(cachedMetres, -1);
        }
        if (cachedMetres[slot] != metres) {
            cachedMetres[slot] = metres;
            cachedDistance[slot] = Text.translatable("hud.sparkdlc.navigation.distance", metres);
            cachedDistanceWidth[slot] = renderer.getWidth(cachedDistance[slot]);
        }
        int colorFaded = fadeColor(color, eased);
        if ((colorFaded >>> 24) < 4) {
            return;
        }
        double scaledWidth = cachedDistanceWidth[slot] * TEXT_SCALE;
        double textX = MathHelper.clamp(markerX - scaledWidth / 2.0, boundLow - EDGE_PIN,
                boundHigh + EDGE_PIN - scaledWidth);
        context.getMatrices().push();
        try {
            context.getMatrices().translate((float) textX, (float) textTop, 0.0F);
            context.getMatrices().scale(TEXT_SCALE, TEXT_SCALE, 1.0F);
            context.drawTextWithShadow(renderer, cachedDistance[slot], 0, 0, colorFaded);
        } finally {
            context.getMatrices().pop();
        }
    }

    /**
     * Frame-local target bearing: interpolate movement without delaying the current view yaw. The result stays
     * within {@link #EDGE_PIN} of either end of the strip.
     * 帧内的目标方位：插值玩家移动，但不延迟当前视线朝向。结果与刻度带两端至少相距 {@link #EDGE_PIN}。
     */
    static final class MarkerMotion {
        private MarkerMotion() {
        }

        static double offset(double previousX, double previousZ, double currentX, double currentZ,
                             double goalX, double goalZ, float yaw, float tickDelta, int halfWidth) {
            double dx = goalX - MathHelper.lerp(tickDelta, previousX, currentX);
            double dz = goalZ - MathHelper.lerp(tickDelta, previousZ, currentZ);
            double bearing = Math.toDegrees(Math.atan2(-dx, dz));
            double offset = MathHelper.wrapDegrees(bearing - yaw);
            double limit = halfWidth - EDGE_PIN;
            if (offset < -HALF_SPAN_DEGREES || offset > HALF_SPAN_DEGREES) {
                return offset < 0 ? -limit : limit;
            }
            return MathHelper.clamp(offset / HALF_SPAN_DEGREES * halfWidth, -limit, limit);
        }
    }

    /**
     * The collision resolution of one frame's markers, pure arithmetic over their ideal positions. Every marker
     * stays in the strip's single horizontal row — there are no stacked lanes — so colliding markers spread
     * sideways within the pin bounds: they are settled in array order (the caller sorts the primary target
     * first), and each one takes the feasible position closest to its true bearing, feasible meaning at least
     * {@link #COLLISION_SEPARATION} away from every earlier marker. Whenever the span can hold all markers at
     * full separation some feasible position always exists mathematically, yet settling in array order can
     * still paint itself into a corner on a narrow strip; in that rare case the whole row is rearranged once,
     * in bearing order and packed as close to the bearings as the separation allows — see {@link #compact}.
     * A strip too narrow even for the full separation shrinks the separation to whatever fits, so a single
     * separated row is guaranteed at any width.
     * 一帧标记的碰撞解算，对理想位置的纯算术。所有标记都留在刻度带同一水平排上——没有叠层——因此碰撞的标记在钉住范围内
     * 横向分开：按数组顺序落定（调用方把主目标排在最前），每个标记取离真实方位最近的可行位置，可行即与所有更早的标记
     * 保持至少 {@link #COLLISION_SEPARATION} 的间距。只要跨度能容纳全间距下的所有标记，数学上总存在可行位置，但按数组顺序
     * 落定在窄刻度带上仍可能走进死角；这种罕见情形下整排按方位排序、在间距允许内尽量贴近方位重排一次——见 {@link #compact}。
     * 连全间距都放不下的窄刻度带会把间距缩到恰好放得下，因此任何宽度下都保证是分离的单排。
     */
    static final class MarkerCollision {
        private MarkerCollision() {
        }

        /**
         * Resolves {@code idealXs} into final centre positions {@code xs}, pre-sized to the same length.
         * {@code boundLow} and {@code boundHigh} are the pin bounds of the strip.
         * 将 {@code idealXs} 解算为最终中心位置 {@code xs}（须与输入等长）。
         */
        static void resolve(double[] idealXs, double boundLow, double boundHigh, double[] xs) {
            int count = idealXs.length;
            double separation = count > 1
                    ? Math.min(COLLISION_SEPARATION, (boundHigh - boundLow) / (count - 1)) : COLLISION_SEPARATION;
            for (int i = 0; i < count; i++) {
                double ideal = MathHelper.clamp(idealXs[i], boundLow, boundHigh);
                double x = spread(i, ideal, xs, boundLow, boundHigh, separation);
                if (Double.isNaN(x)) {
                    compact(idealXs, boundLow, boundHigh, xs, separation);
                    return;
                }
                xs[i] = x;
            }
        }

        /**
         * The sideways spread of one marker: candidates are its bearing, the pin bounds and one separation step
         * off either side of every earlier marker, all clamped into the strip; the feasible candidate nearest
         * the bearing wins, ties preferring the one further right so clusters grow clockwise. NaN when nothing
         * in the strip satisfies the separation — the solver then rearranges the whole row.
         * 单个标记的横向分离：候选位置为其方位、钉住范围两端，以及每个更早标记两侧各一步间距处，全部钳进刻度带；
         * 取离方位最近的可行候选，平局时偏好靠右者，使簇朝顺时针方向生长。刻度带内没有满足间距的位置时返回 NaN，
         * 由解算器重排整排。
         */
        private static double spread(int index, double ideal, double[] xs, double boundLow, double boundHigh,
                                     double separation) {
            double best = Double.NaN;
            double bestDistance = Double.MAX_VALUE;
            for (int c = 0; c < 1 + index * 2 + 2; c++) {
                double candidate;
                if (c == 0) {
                    candidate = ideal;
                } else if (c <= index * 2) {
                    int j = (c - 1) / 2;
                    candidate = (c - 1) % 2 == 0 ? xs[j] - separation : xs[j] + separation;
                } else {
                    candidate = c % 2 == 0 ? boundHigh : boundLow;
                }
                candidate = MathHelper.clamp(candidate, boundLow, boundHigh);
                if (!feasible(candidate, index, xs, separation)) {
                    continue;
                }
                double distance = Math.abs(candidate - ideal);
                // Prefer the right-hand candidate of an exact tie: IEEE equality is fine here, candidates are few.
                // 精确平局时偏好右侧候选。
                if (distance < bestDistance || (distance == bestDistance && !Double.isNaN(best) && candidate > best)) {
                    best = candidate;
                    bestDistance = distance;
                }
            }
            return best;
        }

        /** Whether {@code candidate} keeps the separation from every marker already settled. / 候选位置是否与所有已落定标记保持间距。 */
        private static boolean feasible(double candidate, int index, double[] xs, double separation) {
            for (int j = 0; j < index; j++) {
                if (Math.abs(candidate - xs[j]) < separation - 1e-9) {
                    return false;
                }
            }
            return true;
        }

        /**
         * The whole row rearranged when settling in array order left no room: markers are laid out in bearing
         * order, packed as tightly as the separation allows — a forward pass from each marker's clamped ideal,
         * then a backward pass pulling the row back inside the strip — and scattered back into array order.
         * The separation never exceeds what the span can hold, so the backward pass cannot push the row out at
         * the other end. Every earlier marker may move here; that is exactly why this is only a fallback.
         * 按数组顺序落定走入死角时对整排的重排：标记按方位排序后按间距尽量紧凑地铺开——先从各自钳制后的理想位置前向扫描，
         * 再反向把整排拉回到刻度带内——最后散回数组顺序。间距绝不会超过跨度可容纳的值，因此反向扫描不会把整排推出另一端。
         * 这里每个已落定的标记都可能移动，这正是它只作兜底的原因。
         */
        private static void compact(double[] idealXs, double boundLow, double boundHigh, double[] xs,
                                    double separation) {
            int count = idealXs.length;
            Integer[] order = new Integer[count];
            for (int i = 0; i < count; i++) {
                order[i] = i;
            }
            Arrays.sort(order, Comparator.comparingDouble(i -> idealXs[i]));
            double[] packed = new double[count];
            for (int k = 0; k < count; k++) {
                double ideal = MathHelper.clamp(idealXs[order[k]], boundLow, boundHigh);
                packed[k] = k == 0 ? ideal : Math.max(ideal, packed[k - 1] + separation);
            }
            packed[count - 1] = Math.min(packed[count - 1], boundHigh);
            for (int k = count - 2; k >= 0; k--) {
                packed[k] = Math.min(packed[k], packed[k + 1] - separation);
            }
            for (int k = 0; k < count; k++) {
                xs[order[k]] = packed[k];
            }
        }
    }

    /**
     * The real-time progress of the entrance and exit. The strip is a binary state machine — logically on or
     * logically off — and the openness chases the state at a fixed rate of one full swing per {@link #ANIMATION_MS}
     * wall-clock milliseconds, clamping each frame's step so a stall never fast-forwards the motion. Interrupting
     * one direction with the other reverses from wherever the progress currently stands, the standard behaviour
     * for a HUD that can be flicked faster than its own animation.
     * 进出场动画的真实时间进度。刻度条是二态状态机——逻辑开或逻辑关——openness 以每 {@link #ANIMATION_MS} 墙钟毫秒
     * 一个全程的固定速率追随该状态，并钳制每帧步长使卡顿绝不会快进动画。一个方向被另一个打断时从当前进度直接反转，
     * 是这种能被快速连续拨动的 HUD 的标准行为。
     */
    static final class StripAnimation {
        private StripAnimation() {
        }

        /**
         * Advances {@code openness} toward 1 while {@code on} holds and toward 0 otherwise, by {@code elapsedMs}
         * real milliseconds. / 按 {@code elapsedMs} 真实毫秒推进。
         */
        static float advance(float openness, boolean on, long elapsedMs) {
            float step = elapsedMs / (float) ANIMATION_MS;
            return on ? Math.min(1.0F, openness + step) : Math.max(0.0F, openness - step);
        }

        /**
         * The easing of the motion: a cubic ease-out, so the strip snaps awake and settles softly — reversed on the
         * way out, where the same curve reads as an accelerating collapse into the centre.
         * 运动的缓动：三次缓出，使刻度条敏捷地醒来、柔和地落定——退出时反向，同一曲线读作向中心加速收拢。
         */
        static float easeOutCubic(float t) {
            float inverse = 1.0F - t;
            return 1.0F - inverse * inverse * inverse;
        }
    }

    /**
     * The true Blind never navigates: his disability is the role itself, and the synced role id settles it without
     * waiting for a status effect. Raw role, like every other role gate in the mod.
     * 真正的盲人职业从不导航：他的不便就是职业本身，同步的职业 id 无需等待状态效果即可判定。与模组中其他职业门槛
     * 一样使用原始职业。
     */
    private static boolean isTrueBlind(ClientPlayerEntity player) {
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        return BlindRules.isBlind(role);
    }
}
