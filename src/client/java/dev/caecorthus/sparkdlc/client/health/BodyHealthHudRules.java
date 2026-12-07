package dev.caecorthus.sparkdlc.client.health;

import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHud;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHudLayout;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Layout, colours and visibility of the body health figure: a standing paper-doll in the top-left corner of the
 * in-round HUD, one cell per {@link BodyPart}, drawn after the health panel of "Casualties: Unknown" (owner
 * 2026-12-05): each cell a BLACK block in a one-pixel WHITE outline with its corners cut, the inside turning red as the
 * part loses health ({@link #fillColor}), a destroyed part grey ({@link #outlineColor}); no number is drawn. Every cell
 * is drawn one pixel short on its right and bottom ({@link #box}), so neighbouring cells are one pixel apart.
 * The figure has the proportions of the vanilla player model at two GUI pixels per skin pixel (head 8x8, torso 8x12,
 * arms and legs 4x12), the torso split into an 11-pixel chest above a 13-pixel abdomen, so the abdomen reads a little
 * taller, and each leg split into a 20-pixel leg above a 4-pixel foot. Those are display choices only: the hitboxes
 * ({@code health.hitbox}) still split the torso 6:4, and the foot's hitbox is a smaller share of the leg. It is seen from
 * the FRONT, like a
 * player facing the viewer: the player's RIGHT arm and leg are on the LEFT of the screen. All rectangles are GUI
 * pixels; cell rectangles are relative to the figure origin, at home ({@link #FIGURE_X}, {@link #FIGURE_Y}). The
 * top-left corner ({@code client.hud.topleft}) places the figure: it moves the figure together with the flag and task
 * column beside it out from under Simple Voice Chat's group heads, so the on-screen origin is the corner layout's
 * ({@link #figure()}, {@code TopLeftHudLayout.figureX/Y}). The figure's
 * rectangle is reserved for it while {@link #visible} holds: Wathe's mood flag and task rows are moved out of it by
 * their own feature ({@code client.hud.topleft}), which reads these constants. The figure stays on screen while the
 * in-round inventory screen is open; that screen points at its cells ({@link #partAt}) for the part tooltip and the
 * inventory medical use. Display only: nothing here changes state.
 * 身体健康示意图的布局、配色与可见性：对局 HUD 左上角的站立纸娃娃，每个 {@link BodyPart} 一个格子，仿照《Casualties: Unknown》的
 * 健康面板绘制（所有者 2026-12-05）：每格为切去四角的 1 像素白色轮廓内的黑色方块，内部随部位失去血量变红（{@link #fillColor}），
 * 归零部位为灰色（{@link #outlineColor}）；不绘制数字。每格右侧与底部各少画 1 像素（{@link #box}），因此相邻格子之间相隔 1 像素。
 * 示意图采用原版玩家模型的比例，每个皮肤像素对应两个 GUI 像素（头 8x8、躯干 8x12、手臂与腿 4x12），躯干分为上方 11 像素的胸部与
 * 下方 13 像素的腹部，使腹部看起来略高一些；每条腿分为上方 20 像素的腿与下方 4 像素的脚。这些只是显示上的选择：命中箱
 * （{@code health.hitbox}）仍按 6:4 划分躯干，脚的命中箱在腿中所占的比例也更小。示意图为正视（如同面向观察者的玩家）：玩家的右臂与右腿位于屏幕左侧。所有矩形单位为 GUI 像素；各格矩形
 * 相对于示意图原点，原位为（{@link #FIGURE_X}、{@link #FIGURE_Y}）。示意图的位置由左上角（{@code client.hud.topleft}）决定：
 * 它让示意图连同旁边的旗帜与任务列一起避开 Simple Voice Chat 的群组头像，因此屏幕上的原点取自角落布局（{@link #figure()}、
 * {@code TopLeftHudLayout.figureX/Y}）。{@link #visible} 成立时，示意图的矩形保留给它：Wathe 的心情
 * 旗帜与任务行由其自身功能（{@code client.hud.topleft}）读取这些常量后移出该区域。局内背包界面打开时示意图仍显示；该界面按其格子
 * （{@link #partAt}）显示部位提示并进行背包医疗使用。仅用于展示：此处不改变任何状态。
 */
public final class BodyHealthHudRules {
    /** Figure origin and size on screen. / 示意图在屏幕上的原点与尺寸。 */
    public static final int FIGURE_X = 6, FIGURE_Y = 6, FIGURE_WIDTH = 32, FIGURE_HEIGHT = 64;

    /** Inside of an unhurt part. / 未受伤部位的内部。 */
    public static final int FILL = 0xFF000000;
    /** Outline of a living part. / 存活部位的轮廓。 */
    public static final int OUTLINE = 0xFFFFFFFF;
    /** Inside of a part at (almost) no health. / 血量将尽部位的内部。 */
    public static final int DAMAGED_FILL_RGB = 0xC41E1E;
    /** Outline and inside of a destroyed part (0 health). / 归零部位（血量为 0）的轮廓与内部。 */
    public static final int DESTROYED_OUTLINE = 0xFF5C5C5C, DESTROYED_FILL = 0xFF141414;
    /** Outline of the part under the mouse on the inventory screen. / 背包界面上鼠标下部位的轮廓。 */
    public static final int HOVERED_OUTLINE = 0xFFFFD84A;
    /**
     * Left edge of a tooltip about a part, one pixel right of the figure's own reserved rectangle, from the figure's
     * left edge.
     * 关于部位的提示框左边缘相对示意图左缘的距离，位于示意图保留矩形右侧 1 像素处。
     */
    private static final int TOOLTIP_LEFT = FIGURE_WIDTH + 2;
    /**
     * Vanilla's {@code HoveredTooltipPositioner} puts a tooltip's text at the mouse plus (12, -12); its box reaches
     * 4 px round the text.
     * 原版 {@code HoveredTooltipPositioner} 把提示框文字放在鼠标加 (12, -12) 处；框体在文字四周再延伸 4 像素。
     */
    private static final int TOOLTIP_SHIFT = 12, TOOLTIP_FRAME = 4;

    /** Health colour of a part at zero: black. / 归零部位的健康色：黑色。 */
    public static final int DESTROYED_COLOR = 0xFF0B0B0D;
    /** Hue of a full part (green) in degrees; an almost empty part is at 0 (red). / 满血部位的色相（绿色，单位为度）；将尽的部位为 0（红色）。 */
    private static final float FULL_HUE_DEGREES = 120.0F;
    private static final float FRAME_SATURATION = 0.90F;
    private static final float FRAME_VALUE = 0.95F;

    // Front view: the player's right side is on the left of the screen. / 正视：玩家的右侧位于屏幕左侧。
    private static final Cell HEAD_CELL = new Cell(8, 0, 16, 16);
    private static final Cell CHEST_CELL = new Cell(8, 16, 16, 11);
    private static final Cell ABDOMEN_CELL = new Cell(8, 27, 16, 13);
    private static final Cell RIGHT_ARM_CELL = new Cell(0, 16, 8, 24);
    private static final Cell LEFT_ARM_CELL = new Cell(24, 16, 8, 24);
    // The feet are the lowest 4 of the legs' 24 pixels (20:4, the spectator card portrait's 10:2 skin rows): drawn one
    // pixel short ({@link #box}) that still leaves a 1-pixel inside within the outline, so a foot reads as a cell and
    // not a bar.
    // 双脚是腿部 24 像素中最下方的 4 像素（20:4，即旁观者卡正面像 10:2 的皮肤行）：少画 1 像素（{@link #box}）后轮廓内仍留出 1 像素
    // 的内部，使脚看起来仍是格子而不是一根横条。
    private static final Cell RIGHT_LEG_CELL = new Cell(8, 40, 8, 20);
    private static final Cell LEFT_LEG_CELL = new Cell(16, 40, 8, 20);
    private static final Cell RIGHT_FOOT_CELL = new Cell(8, 60, 8, 4);
    private static final Cell LEFT_FOOT_CELL = new Cell(16, 60, 8, 4);

    private BodyHealthHudRules() {
    }

    /** One part's rectangle, relative to the figure origin. / 单个部位的矩形，相对于示意图原点。 */
    public record Cell(int x, int y, int width, int height) {
    }

    /**
     * True only on a confirmed SparkDLC server with the health mode on, while the local player is playing and alive
     * with Wathe's train HUD shown and F1 off. The round gates are exactly those of Wathe's own mood flag (train HUD
     * and playing-and-alive, no ACTIVE or fade term), so the figure appears and leaves together with the flag that is
     * moved aside for it and the flag never jumps mid-round. Cheapest exits first; the world-wide mode flag is read
     * before any round state. While it holds, the figure is drawn and its rectangle is reserved (the flag row and task
     * rows move right of it, the inventory screen publishes it as an obstacle and points at its cells).
     * 仅在已确认的 SparkDLC 服务器上、健康模式开启、本地玩家参与且存活、Wathe 列车 HUD 显示且未按 F1 时为真。回合门槛与
     * Wathe 自身的心情旗帜完全一致（列车 HUD 与参与且存活，不含 ACTIVE 与淡入条件），因此示意图与为它让位的旗帜同时出现、
     * 同时消失，旗帜不会在回合中途跳动。先做开销最小的判断；先读全局模式开关，再读回合状态。它成立时示意图被绘制且其矩形被保留
     * （旗帜行与任务行移到其右侧，背包界面把它作为障碍发布，并按其格子定位部位）。
     */
    public static boolean visible(MinecraftClient client) {
        if (client == null || client.options.hudHidden || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || !HealthModeComponent.isEnabled(client.world)) {
            return false;
        }
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        return shows(true, true, false, trainHudActive, GameFunctions.isPlayerPlayingAndAlive(player));
    }

    /**
     * Pure form of {@link #visible}: every gate as a value.
     * {@link #visible} 的纯函数形式：每个门槛都以值传入。
     */
    public static boolean shows(boolean confirmedServer, boolean healthMode, boolean hudHidden,
                                boolean trainHudActive, boolean playingAndAlive) {
        return confirmedServer && healthMode && !hudHidden && trainHudActive && playingAndAlive;
    }

    /**
     * The part's cell, relative to the figure origin. The switch is exhaustive on purpose: a new body part must get a
     * cell here before the mod compiles.
     * 该部位的格子，相对于示意图原点。此 switch 有意写成穷尽形式：新增身体部位时必须先在此处给出格子，模组才能编译。
     */
    public static Cell cell(BodyPart part) {
        return switch (part) {
            case HEAD -> HEAD_CELL;
            case CHEST -> CHEST_CELL;
            case ABDOMEN -> ABDOMEN_CELL;
            case LEFT_ARM -> LEFT_ARM_CELL;
            case RIGHT_ARM -> RIGHT_ARM_CELL;
            case LEFT_LEG -> LEFT_LEG_CELL;
            case RIGHT_LEG -> RIGHT_LEG_CELL;
            case LEFT_FOOT -> LEFT_FOOT_CELL;
            case RIGHT_FOOT -> RIGHT_FOOT_CELL;
        };
    }

    /**
     * The figure's rectangle on screen in this frame: its origin from the top-left corner's layout
     * ({@code TopLeftHud.layout()}, which steps around Simple Voice Chat's group heads) and its size. Render thread
     * only. / 本帧示意图在屏幕上的矩形：原点取自左上角的布局（{@code TopLeftHud.layout()}，会避开 Simple Voice Chat 的群组
     * 头像），尺寸不变。仅限渲染线程。
     */
    public static Cell figure() {
        TopLeftHudLayout corner = TopLeftHud.layout();
        return new Cell(corner.figureX(), corner.figureY(), FIGURE_WIDTH, FIGURE_HEIGHT);
    }

    /**
     * The rectangle a part is drawn in, on screen this frame ({@link #figure()}). / 本帧部位在屏幕上的绘制矩形
     * （{@link #figure()}）。
     */
    public static Cell box(BodyPart part) {
        Cell figure = figure();
        return box(part, figure.x(), figure.y());
    }

    /**
     * The rectangle a part is drawn in, on screen: its cell at the figure origin ({@code originX}, {@code originY}), one
     * pixel short on the right and the bottom, so neighbouring cells keep a one-pixel gap.
     * 部位在屏幕上的绘制矩形：其格子置于示意图原点（{@code originX}, {@code originY}）处，右侧与底部各少 1 像素，使相邻格子之间
     * 保留 1 像素空隙。
     */
    public static Cell box(BodyPart part, int originX, int originY) {
        Cell cell = cell(part);
        return new Cell(originX + cell.x(), originY + cell.y(), cell.width() - 1, cell.height() - 1);
    }

    /**
     * The part under the screen point on the figure as placed this frame ({@link #figure()}), or null.
     * 本帧位置上（{@link #figure()}）示意图中该屏幕点下的部位；没有时为 null。
     */
    public static @Nullable BodyPart partAt(double screenX, double screenY) {
        Cell figure = figure();
        return partAt(screenX, screenY, figure.x(), figure.y());
    }

    /**
     * The part whose cell holds the screen point on a figure at ({@code originX}, {@code originY}), or null (outside the
     * figure). A cell's one-pixel gap counts as its own, so the figure has no dead pixels between parts. The caller
     * checks {@link #visible}.
     * 示意图位于（{@code originX}, {@code originY}）时屏幕点所在格子的部位；不在示意图上时为 null。格子的 1 像素空隙也算该格，因此
     * 部位之间没有点不到的像素。由调用方检查 {@link #visible}。
     */
    public static @Nullable BodyPart partAt(double screenX, double screenY, int originX, int originY) {
        double x = screenX - originX;
        double y = screenY - originY;
        for (BodyPart part : BodyPart.values()) {
            Cell cell = cell(part);
            if (x >= cell.x() && x < cell.x() + cell.width() && y >= cell.y() && y < cell.y() + cell.height()) {
                return part;
            }
        }
        return null;
    }

    /**
     * {@link #tooltipMouseX(int)} for the figure as placed this frame ({@link #figure()}).
     * 按本帧示意图位置（{@link #figure()}）计算的 {@link #tooltipMouseX(int)}。
     */
    public static int tooltipMouseX() {
        return tooltipMouseX(figure().x());
    }

    /**
     * The mouse x to hand vanilla's {@code drawTooltip} so that the box of a tooltip about a part starts
     * {@link #TOOLTIP_LEFT} px right of the figure's left edge {@code originX}, right of the figure (vanilla flips it
     * left only when it would leave the screen); the caller passes the real mouse y, so the tooltip follows the mouse up
     * and down.
     * 传给原版 {@code drawTooltip} 的鼠标 x，使关于部位的提示框框体从示意图左缘 {@code originX} 向右 {@link #TOOLTIP_LEFT} 像素处
     * 开始、位于示意图右侧（原版只在超出屏幕时把它翻到左侧）；调用方传入真实的鼠标 y，提示框随鼠标上下移动。
     */
    public static int tooltipMouseX(int originX) {
        return originX + TOOLTIP_LEFT + TOOLTIP_FRAME - TOOLTIP_SHIFT;
    }

    /** White while the part lives, grey once destroyed. / 部位存活时为白色，归零后为灰色。 */
    public static int outlineColor(int current) {
        return current <= 0 ? DESTROYED_OUTLINE : OUTLINE;
    }

    /**
     * Black at full health, towards {@link #DAMAGED_FILL_RGB} as health is lost; the first quarter of the way is
     * reached at the first point of damage, so a light wound already shows. A part without a positive maximum counts
     * as full unless it is at zero.
     * 满血为黑色，随血量减少向 {@link #DAMAGED_FILL_RGB} 过渡；受到第一点伤害即走完前四分之一，轻伤也看得出来。最大值不为正的部位，
     * 只要不为零即视为满血。
     */
    public static int fillColor(int current, int max) {
        if (current <= 0) {
            return DESTROYED_FILL;
        }
        float damage = max <= 0 ? 0.0F : 1.0F - Math.min(1.0F, current / (float) max);
        float t = damage <= 0.0F ? 0.0F : 0.25F + 0.75F * damage;
        return 0xFF000000 | lerpRgb(FILL & 0xFFFFFF, DAMAGED_FILL_RGB, t);
    }

    private static int lerpRgb(int from, int to, float t) {
        int r = lerp((from >> 16) & 0xFF, (to >> 16) & 0xFF, t);
        int g = lerp((from >> 8) & 0xFF, (to >> 8) & 0xFF, t);
        int b = lerp(from & 0xFF, to & 0xFF, t);
        return (r << 16) | (g << 8) | b;
    }

    private static int lerp(int from, int to, float t) {
        return Math.round(from + (to - from) * Math.max(0.0F, Math.min(1.0F, t)));
    }

    /**
     * Opaque ARGB health colour of a part, used for the HP text of the part tooltip and by the spectator health card
     * (the figure's cells drew their frame in it until 2026-12-05): a continuous hue from the greenest (full) to the
     * reddest (almost empty), linear in {@code current / max}; a part at zero is the black {@link #DESTROYED_COLOR}. A
     * part without a positive maximum counts as full unless it is at zero.
     * 部位的不透明 ARGB 健康色，用于部位提示框的 HP 文字与旁观者血量卡（2026-12-05 之前示意图格子的边框也用它）：色相随
     * {@code current / max} 线性地从最绿（满血）连续变化到最红（将尽）；归零的部位为黑色 {@link #DESTROYED_COLOR}。最大值不为正的
     * 部位，只要不为零即视为满血。
     */
    public static int frameColor(int current, int max) {
        if (current <= 0) {
            return DESTROYED_COLOR;
        }
        float ratio = max <= 0 ? 1.0F : Math.min(1.0F, current / (float) max);
        return 0xFF000000 | hsvToRgb(FULL_HUE_DEGREES * ratio, FRAME_SATURATION, FRAME_VALUE);
    }

    /** RGB of a hue in degrees at the given saturation and value. / 给定饱和度与明度下某色相（度）的 RGB。 */
    private static int hsvToRgb(float hueDegrees, float saturation, float value) {
        float h = ((hueDegrees % 360.0F) + 360.0F) % 360.0F / 60.0F;
        int sector = (int) h;
        float f = h - sector;
        float p = value * (1.0F - saturation);
        float q = value * (1.0F - saturation * f);
        float t = value * (1.0F - saturation * (1.0F - f));
        float r;
        float g;
        float b;
        switch (sector) {
            case 0 -> { r = value; g = t; b = p; }
            case 1 -> { r = q; g = value; b = p; }
            case 2 -> { r = p; g = value; b = t; }
            case 3 -> { r = p; g = q; b = value; }
            case 4 -> { r = t; g = p; b = value; }
            default -> { r = value; g = p; b = q; }
        }
        return (Math.round(r * 255.0F) << 16) | (Math.round(g * 255.0F) << 8) | Math.round(b * 255.0F);
    }
}
