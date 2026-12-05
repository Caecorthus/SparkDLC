package dev.caecorthus.sparkdlc.client.navigation;

import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHud;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHudLayout;
import dev.caecorthus.sparkdlc.client.text.HudFontOptions;
import dev.caecorthus.sparkdlc.navigation.NavigationStatus;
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
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Language;
import net.minecraft.util.math.MathHelper;

/**
 * The RPG compass strip of the task navigation: a ribbon of bearing ticks across the top of the screen, a
 * centre notch for the direction the player faces, and the current task's icon riding the strip at the true
 * bearing of the goal — the real direction of the goal itself, never of the path's next corner. The remaining
 * route length sits under the icon; a goal outside the strip's span leaves its icon pinned at the nearer edge.
 * It reads only the per-tick cache of {@link NavigationSession}; the path itself is never walked on the render
 * thread and no collision query ever happens here.
 * 任务导航的 RPG 方位刻度条：横贯屏幕顶部的方位刻度带，正中央一枚朝向刻线，当前任务的图标按目标的真实方位浮在
 * 刻度带上——是目标本身的真实方向，绝不是路线上下一个拐角的方向。剩余路程位于图标下方；目标超出刻度带视野时，
 * 图标钉在较近的一端边缘作为方向提示。它只读取 {@link NavigationSession} 的逐刻缓存；渲染线程绝不遍历路线，
 * 也绝不做任何碰撞查询。
 *
 * <p>Placement: the strip is centred on the screen when it fits right of the top-left corner (the health figure,
 * the mood flag and the task column: the wider of {@link TopLeftHud#rightEdge}, everything the corner can draw in
 * Wathe's own words, and {@link TopLeftHud#rowRight()}, the rows actually drawn this frame, which catches a row
 * another feature rewrote, such as a Master Planner recommendation); otherwise it moves right just far enough to
 * clear that corner, and only when not even a narrow strip fits beside the corner does it go under it. Its top
 * also stays below the round timer and the Depression countdown at the top centre. The goal icon and its distance
 * stay inside the strip's span, so the strip's rectangle is the whole compass.
 * 位置：刻度带放在左上角区块（健康示意图、心情旗帜与任务列：取 {@link TopLeftHud#rightEdge}——该角落以 Wathe 自身文本可能绘制的
 * 全部内容——与 {@link TopLeftHud#rowRight()}——本帧实际绘制的任务行，能覆盖被其他功能改写的行，例如规划大师的推荐——两者中
 * 较宽者）右侧放得下时居中；否则只向右
 * 平移到恰好避开该区块；只有连窄刻度带都放不下时才移到该区块下方。其上缘同样始终低于顶部正中的回合计时与抑郁倒计时。
 * 目标图标及其距离始终位于刻度带的横向范围内，因此刻度带的矩形就是整个罗盘的范围。</p>
 *
 * <p>Like every {@code HudRenderCallback} row in this mod it steps aside with F1, with any open screen and while the
 * map hides the HUD (Wathe's {@code hasHud()}, set by {@code /wathe:setVisual hud false}). The special
 * states (the true Blind role, a blindness effect, death, feigned death in spectator mode, a remote viewpoint camera)
 * hide it the same tick they appear, before the server's PAUSED answer can arrive. SEARCHING and NO_ROUTE change
 * nothing on screen: a background search never writes a status line over the strip, so the compass the player already
 * has simply keeps scrolling while the route is recomputed.
 * 与本模组所有 {@code HudRenderCallback} 行一样，它在 F1、任何打开的界面以及地图隐藏 HUD 时（Wathe 的 {@code hasHud()}，
 * 由 {@code /wathe:setVisual hud false} 设置）收起。特殊状态（真正的盲人职业、失明
 * 效果、死亡、旁观模式下的假死、远程视点镜头）出现的同一刻就把它隐藏，早于服务端 PAUSED 应答到达。SEARCHING 与
 * NO_ROUTE 不改变任何画面：后台寻路不会在刻度带上写状态行，玩家已有的方位条在重新计算路线时只是照常滚动。</p>
 */
public final class TaskNavigationHud {
    /** Wathe's lobby gold, shared with the dust trail. / Wathe 大厅金色，与粒子引导一致。 */
    private static final int GOLD = 0xFFC5A244;
    private static final int DIM_GOLD = 0xFF8E7B4A;
    /** Tick and notch colour: a pale parchment that stays readable over sky and walls alike. / 刻线与刻痕颜色。 */
    private static final int PARCHMENT = 0xC0E8E0D2;
    private static final int PARCHMENT_DIM = 0x70E8E0D2;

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
     * Desired half of the strip's span in GUI pixels: a fifth of the window's scaled width, capped at 120. Beside a
     * wide top-left corner on a narrow window it may get narrower, down to {@link #MIN_HALF_WIDTH}.
     * 期望的刻度带半宽（GUI 像素）：窗口缩放宽度的五分之一，上限 120。窄窗口上左上角区块较宽时可以更窄，最窄到
     * {@link #MIN_HALF_WIDTH}。
     */
    private static final int MAX_HALF_WIDTH = 120;
    private static final double WIDTH_FRACTION = 0.20;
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
    /**
     * Distance of the goal icon's centre from either end of the strip at most: half the 16-pixel icon, so the icon
     * never leaves the strip — an out-of-span goal is pinned there, an in-span goal near the edge stops there.
     * 目标图标中心距刻度带任一端的最小距离：16 像素图标的一半，因此图标绝不越出刻度带——范围外的目标钉在这里，范围内
     * 靠近边缘的目标停在这里。
     */
    private static final int EDGE_PIN = 8;
    /**
     * Width of the transparent dissolve at either end of the strip in GUI pixels: frame lines, ticks and cardinal
     * letters all fade by the same smoothstep over this zone so nothing hard-cuts at the frame's edge.
     * 刻度带两端透明消隐区的宽度（GUI 像素）：边框细线、刻痕与方位字母都在这个区间里按同一 smoothstep 渐隐，
     * 因此没有任何元素在边框边缘被生硬截断。
     */
    private static final int EDGE_FADE = 24;

    /** Task icons: the goal's own imagery — the bed, the open field, food and drink. / 任务图标：目标自身的意象。 */
    private static final ItemStack ICON_SLEEP = WatheBlocks.WHITE_TRIMMED_BED.asItem().getDefaultStack();
    private static final ItemStack ICON_OUTSIDE = new ItemStack(Items.GRASS_BLOCK);
    private static final ItemStack ICON_EAT = new ItemStack(Items.BREAD);
    private static final ItemStack ICON_DRINK = WatheItems.COSMOPOLITAN.getDefaultStack();

    // Render-thread cache keyed by primitive fields: Texts are rebuilt only when what they show changes, when the
    // language or font (renderer or glyph options) is replaced. / 渲染线程缓存按原始字段作键：显示内容、语言或字体
    // （渲染器或字形选项）变化时才重建文本。
    private static Text cachedDistance;
    private static int cachedDistanceWidth;
    private static NavigationStatus cachedStatus;
    private static int cachedTask = -2;
    private static int cachedMetres = -1;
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

    private TaskNavigationHud() {
    }

    /** Drops the render-thread caches with the session. / 随会话丢弃渲染线程缓存。 */
    public static void reset() {
        cachedDistance = null;
        cachedDistanceWidth = 0;
        cachedStatus = null;
        cachedTask = -2;
        cachedMetres = -1;
        cachedLanguage = null;
        cachedRenderer = null;
        cachedFontOptions = -1;
        cachedCornerRight = 0;
        cachedCornerLayout = null;
        cachedCornerLanguage = null;
        cachedCornerRenderer = null;
        cachedCornerFontOptions = -1;
    }

    public static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden || client.currentScreen != null
                || WatheClient.trainComponent == null || !WatheClient.trainComponent.hasHud()
                || !visible(client, player)) return;
        TextRenderer renderer = client.textRenderer;
        refreshTexts(player, renderer);
        TopLeftHudLayout corner = TopLeftHud.layout();
        // HudRenderCallback fires at InGameHud#render TAIL, after the layered drawer ran renderMainHud, whose TAIL is
        // where Wathe draws the task rows: rowRight() is this frame's. / HudRenderCallback 在 InGameHud#render 的 TAIL
        // 触发，此时分层绘制器已运行过 renderMainHud，而 Wathe 正是在其 TAIL 绘制任务行，因此 rowRight() 是本帧的值。
        int cornerRight = Math.max(cornerRight(corner, renderer), TopLeftHud.rowRight());
        int width = context.getScaledWindowWidth();
        boolean beside = Placement.besideCorner(width, cornerRight);
        int halfWidth = Placement.halfWidth(width, cornerRight, beside);
        int centreX = Placement.centreX(width, cornerRight, halfWidth, beside);
        int top = Placement.top(context.getScaledWindowHeight(), TopLeftHud.reachBottom(), beside);
        NavigationStatus status = NavigationSession.snapshotStatus;
        // The compass itself is the visible enabled indicator, including an idle round without tasks and any
        // background search: neither SEARCHING nor NO_ROUTE ever writes a status line over it. / 刻度带本身就是
        // 唯一的开启指示，包括无任务的闲置回合与任何后台寻路：SEARCHING 与 NO_ROUTE 都不会在其上画状态行。
        drawStrip(context, centreX, top, player.getYaw(), halfWidth);
        if (goalShown(status)) {
            drawGoal(context, centreX, top, player, renderer, status, halfWidth, tickCounter.getTickDelta(false));
        }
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
     * compass occupies exactly its strip's span, {@code centreX ± halfWidth}, and the rows from {@code top - 1} (the
     * centre notch) to {@code top + 42} (the bottom of the distance line).
     * 罗盘的位置，是对缩放后窗口与左上角区块边界的纯算术。罗盘恰好占据其刻度带的横向范围 {@code centreX ± halfWidth}，
     * 纵向从 {@code top - 1}（中央刻线）到 {@code top + 42}（距离行的底部）。
     */
    static final class Placement {
        private Placement() {
        }

        /**
         * The desired half width for the window: a fifth of its width, capped. / 该窗口下期望的半宽：宽度的五分之一，有上限。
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
    }

    /**
     * Whether the goal icon and its distance ride the strip this frame. An unfresh projection always withholds them;
     * otherwise FOLLOWING and ARRIVED always draw, and a SEARCHING snapshot keeps them only while the session still
     * carries the retained route — the recompute continuation — while a first search with no route shows the bare
     * strip and nothing else.
     * 本帧是否在刻度带上绘制目标图标与距离。投影失效时一律不画；否则 FOLLOWING 与 ARRIVED 总是绘制，SEARCHING 快照
     * 仅在会话仍持有保留的路线时继续绘制——即重算的延续期——而尚无路线的首次寻路只显示光秃的刻度带。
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
     * west, so the bearing of a cardinal direction reads off the same table vanilla maps use.
     * 方位刻度带本身：主方位字母落在其刻度上，次方位为小刻痕，一切随视线朝向滚动，正中央是表示精确朝向的金色刻线。
     * Minecraft 朝向：0 朝南（+Z），90 朝西，因此主方位的方位角与原版地图所用的表一致。
     */
    private static void drawStrip(DrawContext context, int centreX, int top, float yaw, int halfWidth) {
        int left = centreX - halfWidth;
        int right = centreX + halfWidth;
        int fade = edgeFadeWidth(halfWidth);
        // The ribbon's frame: dim top and bottom hairlines, dissolving column by column into both ends.
        // 刻度带的边框：上下两条细线，逐列消隐进两端。
        drawFadeLine(context, left, right, top, fade);
        drawFadeLine(context, left, right, top + STRIP_HEIGHT, fade);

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
            float fadeFactor = edgeFadeFactor(x, left, right, fade);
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
        // The centre notch: where the player faces right now, never fading. / 中央刻线：玩家当前的朝向，不参与渐隐。
        context.fill(centreX, top - 1, centreX + 1, top + 4, GOLD);
    }

    /** The dissolve width for this frame: one quarter of the half width at most, so narrow strips still fade gently. / 本帧的消隐宽度。 */
    private static int edgeFadeWidth(int halfWidth) {
        return Math.max(1, Math.min(EDGE_FADE, halfWidth / 4));
    }

    /**
     * A horizontal 1-pixel line: the fully opaque middle is one fill, and only the {@code fade} columns at each end
     * are drawn per column, smoothstepping to transparency. The clamp in {@link #edgeFadeWidth} keeps the zones
     * narrower than half the line, so the middle span always exists.
     * 一条水平 1 像素线：完全不透明的中段合并为一次填充，只有两端各 {@code fade} 列逐列绘制，按 smoothstep 渐隐
     * 到透明。{@link #edgeFadeWidth} 的钳制保证消隐区窄于半条线的长度，因此中段始终存在。
     */
    private static void drawFadeLine(DrawContext context, int left, int right, int y, int fade) {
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
     * The task icon riding the strip at the goal's true bearing, with the remaining route length under it. A goal
     * outside the span pins the icon at the nearer edge — the pin itself is the direction hint, no extra caret. The
     * bearing is measured to the goal block, not to anything on the path: the strip answers "where is it", the dust
     * trail answers "how do I walk there". The distance text is kept inside the strip's span like the icon.
     * 浮在刻度带上、位于目标真实方位处的任务图标，下方是剩余路程。超出范围的目标把图标钉在较近的边缘——钉住本身
     * 就是方向提示，不另加箭头。方位角量到目标方块，而不是路线上的任何点：刻度带回答“它在哪”，尘埃路线回答“怎么走”。
     * 距离文字与图标一样保持在刻度带的横向范围内。
     */
    private static void drawGoal(DrawContext context, int centreX, int top, ClientPlayerEntity player,
                                 TextRenderer renderer, NavigationStatus status, int halfWidth, float tickDelta) {
        double markerX = centreX + MarkerMotion.offset(player.lastRenderX, player.lastRenderZ,
                player.getX(), player.getZ(), NavigationSession.snapshotGoal.getX() + 0.5,
                NavigationSession.snapshotGoal.getZ() + 0.5, player.getYaw(), tickDelta, halfWidth);
        int x = (int) Math.floor(markerX);
        context.getMatrices().push();
        context.getMatrices().translate(markerX - x, 0.0, 0.0);

        ItemStack icon = taskIcon(NavigationSession.snapshotTask);
        int iconX = x - 8;
        int iconY = top + STRIP_HEIGHT + 5;
        context.drawItem(icon, iconX, iconY);
        if (cachedDistance != null) {
            int color = status == NavigationStatus.ARRIVED ? DIM_GOLD : GOLD;
            int textX = MathHelper.clamp(x - cachedDistanceWidth / 2, centreX - halfWidth,
                    centreX + halfWidth - cachedDistanceWidth);
            context.drawTextWithShadow(renderer, cachedDistance, textX, iconY + 18, color);
        }
        context.getMatrices().pop();
    }

    /**
     * Frame-local target bearing: interpolate movement without delaying the current view yaw. The result stays
     * within {@link #EDGE_PIN} of either end of the strip.
     * 帧内的目标方位：插值玩家移动，但不延迟当前视线朝向。结果与刻度带两端至少相距 {@link #EDGE_PIN}。
     */
    static final class MarkerMotion {
        private MarkerMotion() {}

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

    /** The icon of one task kind, or the bed for anything unknown — the oldest task of them all. / 一种任务的图标。 */
    private static ItemStack taskIcon(int taskOrdinal) {
        PlayerMoodComponent.Task[] types = PlayerMoodComponent.Task.values();
        if (taskOrdinal < 0 || taskOrdinal >= types.length) {
            return ICON_SLEEP;
        }
        return switch (types[taskOrdinal]) {
            case SLEEP -> ICON_SLEEP;
            case OUTSIDE -> ICON_OUTSIDE;
            case EAT -> ICON_EAT;
            case DRINK -> ICON_DRINK;
        };
    }

    /**
     * Rebuilds the distance text only when one of the primitive values it depends on changes, so a steady state
     * costs no allocation.
     * 仅在其依赖的原始值之一变化时重建距离文本，因此稳定状态下不产生分配。
     */
    private static void refreshTexts(ClientPlayerEntity player, TextRenderer renderer) {
        NavigationStatus status = NavigationSession.snapshotStatus;
        boolean distanceShown = goalShown(status);
        int metres = distanceShown ? (int) Math.ceil(NavigationSession.remainingDistance) : 0;
        Language language = Language.getInstance();
        int fontOptions = HudFontOptions.current();
        boolean fresh = cachedStatus == status
                && cachedTask == NavigationSession.snapshotTask
                && cachedMetres == metres
                && cachedLanguage == language
                && cachedRenderer == renderer
                && cachedFontOptions == fontOptions;
        if (fresh) {
            return;
        }
        cachedStatus = status;
        cachedTask = NavigationSession.snapshotTask;
        cachedMetres = metres;
        cachedLanguage = language;
        cachedRenderer = renderer;
        cachedFontOptions = fontOptions;
        cachedDistance = distanceShown
                ? Text.translatable("hud.sparkdlc.navigation.distance", metres)
                : null;
        cachedDistanceWidth = cachedDistance == null ? 0 : renderer.getWidth(cachedDistance);
    }

    /**
     * The visibility gate shared by the strip: a snapshot that is enabled, for this dimension and in a drawable
     * status, and a local player in none of the special states. An enabled IDLE, SEARCHING or NO_ROUTE session keeps
     * the bare compass without a task marker; OFF and PAUSED remain hidden under the existing viewer rules.
     * 刻度条共用的可见性门槛：快照已开启、属于当前维度且状态可绘制，本地玩家不在特殊状态。开启但暂无任务、正在寻路
     * 或暂时无路时继续显示光秃的方位条，不画任务标记；关闭和暂停仍沿用已有视角规则。
     */
    private static boolean visible(MinecraftClient client, ClientPlayerEntity player) {
        if (!NavigationSession.hasSnapshot || !NavigationSession.snapshotEnabled) {
            return false;
        }
        NavigationStatus status = NavigationSession.snapshotStatus;
        boolean drawableStatus = status == NavigationStatus.FOLLOWING
                || status == NavigationStatus.ARRIVED
                || status == NavigationStatus.SEARCHING
                || status == NavigationStatus.NO_ROUTE
                || status == NavigationStatus.IDLE;
        if (!drawableStatus) {
            return false;
        }
        if (NavigationSession.snapshotWorld == null
                || !NavigationSession.snapshotWorld.equals(client.world.getRegistryKey().getValue())) {
            return false;
        }
        // The projection never gates the strip itself: an unfresh projection only withholds the goal icon and its
        // distance for the frame, while the bare compass stays up — exactly what a background search should look
        // like, and what keeps the ribbon stable across a stale snapshot tick.
        // 投影绝不决定刻度条本身：投影失效的一帧只是不画目标图标与距离，光秃的方位条照常保留——这正是后台寻路
        // 应有的画面，也让刻度带在过期快照的一刻保持稳定。
        return !player.isSpectator()
                && player.isAlive()
                && !player.hasStatusEffect(StatusEffects.BLINDNESS)
                && !isTrueBlind(player)
                && client.getCameraEntity() == player;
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
