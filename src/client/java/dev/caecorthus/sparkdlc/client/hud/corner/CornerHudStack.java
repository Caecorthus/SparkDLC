package dev.caecorthus.sparkdlc.client.hud.corner;

import dev.caecorthus.sparkdlc.role.civilian.saint.SaintHudLayoutRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * The bottom-right HUD portal: the one layout of the bottom-right corner, in two zones stacked from the bottom edge
 * up. The {@link Zone#SKILL} zone is at the bottom and holds every active-skill / cooldown / role-status line; the
 * {@link Zone#EQUIPMENT} zone sits directly above it and holds readouts of the item in hand (owner, 2026-12-10:
 * equipment on top, skills below). A new corner line registers an {@link Element} here ({@link #register}) and asks its
 * {@link Slot} for a row; it never computes its height from other features' lines.
 * 右下角 HUD 接口：右下角唯一的布局，两个区域自底边向上堆叠。{@link Zone#SKILL} 技能区在底部，容纳所有主动技能 / 冷却 /
 * 职业状态行；{@link Zone#EQUIPMENT} 装备区紧贴其上方，容纳手中物品的读数（所有者 2026-12-10：装备在上，技能在下）。新的
 * 角落行在此注册一个 {@link Element}（{@link #register}），并向其 {@link Slot} 申请一行；不得根据其他功能的行自行推算高度。
 *
 * <p>Registered elements are drawn by the portal once per frame at {@code InGameHud.render} TAIL
 * ({@link #renderElements}), skill zone first, each zone in ascending {@code order}, so a lower order sits nearer the
 * bottom edge. The skill lines that predate the portal still draw themselves from three seams of the same pass, in no
 * fixed order, and only report their top ({@link #reportSkill}); the portal stacks every registered row above the
 * highest of those reports from this frame or the last. A vanished line therefore frees its space one frame late, which
 * is invisible at play frame rates. Rows NoellesRoles draws itself cannot report and are reserved by role
 * ({@link SaintHudLayoutRules#noellesRolesReservedHeight}).
 * 已注册的元素由本接口每帧在 {@code InGameHud.render} TAIL 统一绘制（{@link #renderElements}），先技能区后装备区，区内按
 * {@code order} 升序，order 越小越靠近底边。早于本接口的技能行仍在同一流程的三个接缝中以不固定的顺序自行绘制，只上报其顶部
 * （{@link #reportSkill}）；本接口把所有已注册的行叠在本帧或上一帧上报的最高值之上。因此消失的行晚一帧释放空间，游戏帧率下看
 * 不出来。NoellesRoles 自行绘制的行无法上报，按职业预留（{@link SaintHudLayoutRules#noellesRolesReservedHeight}）。
 *
 * <p>Heights are kept as distances from the bottom edge, so a window resize between two frames does not misplace the
 * carried-over frame. Render thread only; register during client initialisation.
 * 高度以距底边的距离保存，因此两帧之间调整窗口大小不会让沿用的上一帧错位。仅限渲染线程；在客户端初始化时注册。
 */
public final class CornerHudStack {
    /** Gap between two rows of the stack. / 堆叠中两行之间的间距。 */
    public static final int ROW_GAP = 2;
    /** Bottom padding of the first row when nothing lies below it. / 下方没有任何行时首行的底部边距。 */
    public static final int BOTTOM_PADDING = 5;

    private static final List<Registration> ELEMENTS = new ArrayList<>();
    private static List<Registration> skillElements = List.of();
    private static List<Registration> equipmentElements = List.of();

    private static int currentReportedHeight;
    private static int previousReportedHeight;

    private CornerHudStack() {
    }

    /** The two zones, bottom first. / 两个区域，自底部起。 */
    public enum Zone {
        /** Active skills, cooldowns and role status; nearest the bottom edge. / 主动技能、冷却与职业状态；最靠近底边。 */
        SKILL,
        /** Readouts of the item in hand; above every skill row. / 手中物品的读数；位于所有技能行之上。 */
        EQUIPMENT
    }

    /**
     * One corner feature. It checks its own gates (role, held item, round, Wathe HUD) and, when it has something to
     * show, asks the slot for a row and draws there; drawing nothing and asking for nothing takes no space. F1 and a
     * missing player are checked by the portal.
     * 一个角落功能。自行检查门槛（职业、手持物品、对局、Wathe HUD），有内容时向槽位申请一行并在该处绘制；不申请也不绘制则
     * 不占空间。F1 与玩家不存在由本接口检查。
     */
    @FunctionalInterface
    public interface Element {
        void render(Slot slot);
    }

    /**
     * What an element gets for one frame: the draw context, the tick counter, and rows of its zone.
     * 元素在一帧中得到的内容：绘制上下文、刻计数器以及所在区域的行。
     */
    public static final class Slot {
        private final DrawContext context;
        private final RenderTickCounter tickCounter;
        private int height;

        private Slot(DrawContext context, RenderTickCounter tickCounter, int height) {
            this.context = context;
            this.tickCounter = tickCounter;
            this.height = height;
        }

        public DrawContext context() {
            return context;
        }

        public RenderTickCounter tickCounter() {
            return tickCounter;
        }

        /** {@link #row(int, int)} with no lower limit. / 不设下限的 {@link #row(int, int)}。 */
        public int row(int rowHeight) {
            return row(rowHeight, 0);
        }

        /**
         * Claims a row of {@code rowHeight} above everything already in the stack this frame and returns its top y. The
         * row's bottom is no lower than {@code ceilingBottom} px above the bottom edge (0 for none), which a wide row
         * uses to clear the hotbar column; the rows claimed after it stack above it.
         * 在本帧堆叠中已有的一切之上申请高度为 {@code rowHeight} 的一行，返回其顶部 y。该行底部不低于距底边
         * {@code ceilingBottom} 像素（0 为不限），较宽的行用它避开快捷栏列；之后申请的行叠在其上。
         */
        public int row(int rowHeight, int ceilingBottom) {
            int bottom = Math.max(height > 0 ? height + ROW_GAP : BOTTOM_PADDING, ceilingBottom);
            height = bottom + Math.max(0, rowHeight);
            return context.getScaledWindowHeight() - height;
        }
    }

    /**
     * Registers a corner element. {@code id} names it for errors and must be unique; {@code order} places it within its
     * zone, lower nearer the bottom edge (ties keep registration order).
     * 注册一个角落元素。{@code id} 用于报错且必须唯一；{@code order} 决定其在区域内的位置，越小越靠近底边（相同时按注册顺序）。
     */
    public static synchronized void register(Identifier id, Zone zone, int order, Element element) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(element, "element");
        for (Registration existing : ELEMENTS) {
            if (existing.id().equals(id)) {
                throw new IllegalStateException("Corner HUD element registered twice: " + id);
            }
        }
        ELEMENTS.add(new Registration(id, zone, order, element));
        skillElements = sorted(Zone.SKILL);
        equipmentElements = sorted(Zone.EQUIPMENT);
    }

    /**
     * Starts a HUD frame ({@code InGameHud.render} HEAD): this frame's reports become the carried-over ones.
     * 开始一个 HUD 帧（{@code InGameHud.render} HEAD）：本帧的上报成为沿用的上一帧。
     */
    public static void beginFrame() {
        previousReportedHeight = currentReportedHeight;
        currentReportedHeight = 0;
    }

    /**
     * A skill line that draws itself (not a registered element) drew with its top at {@code top} (GUI px). Lines lifted
     * above the hotbar report too, which keeps the registered rows above them.
     * 一个自行绘制（非注册元素）的技能行在 {@code top}（GUI 像素）处绘制了顶部。抬升到快捷栏之上的行也上报，使已注册的行保持在
     * 它们之上。
     */
    public static void reportSkill(DrawContext context, int top) {
        currentReportedHeight = Math.max(currentReportedHeight, context.getScaledWindowHeight() - top);
    }

    /**
     * Draws every registered element ({@code InGameHud.render} TAIL, after the role panels): the skill zone above the
     * self-drawn skill lines, then the equipment zone above it. Hidden under F1, like the rest of the HUD text.
     * 绘制所有已注册元素（{@code InGameHud.render} TAIL，职业面板之后）：技能区位于自行绘制的技能行之上，装备区再位于其上。
     * F1 时与其余 HUD 文字一样隐藏。
     */
    public static void renderElements(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options.hudHidden || client.player == null || client.world == null) {
            return;
        }
        Slot slot = new Slot(context, tickCounter, reservedSkillHeight(client.player));
        for (Registration registration : skillElements) {
            registration.element().render(slot);
        }
        for (Registration registration : equipmentElements) {
            registration.element().render(slot);
        }
    }

    /**
     * Height from the bottom edge of the self-drawn skill lines: the highest report of this frame or the last, and
     * never below the rows NoellesRoles draws for the local player's role.
     * 自行绘制的技能行距底边的高度：本帧或上一帧上报的最高值，且不低于 NoellesRoles 为本地玩家职业绘制的行。
     */
    private static int reservedSkillHeight(ClientPlayerEntity player) {
        int reported = Math.max(currentReportedHeight, previousReportedHeight);
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        int noellesRoles = role == null ? 0 : SaintHudLayoutRules.noellesRolesReservedHeight(role.identifier(),
                MinecraftClient.getInstance().textRenderer.fontHeight);
        return Math.max(reported, noellesRoles);
    }

    private static List<Registration> sorted(Zone zone) {
        return ELEMENTS.stream()
                .filter(registration -> registration.zone() == zone)
                .sorted(Comparator.comparingInt(Registration::order))
                .toList();
    }

    private record Registration(Identifier id, Zone zone, int order, Element element) {
    }
}
