package dev.caecorthus.sparkdlc.client.gui.widget;

import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Paint shared by the role buttons of the inventory's 技能 panel (player heads, serums, Magician actions, the
 * Professor's back button): each is a 16x16 widget whose face sits 2 px inside an {@link ExpressUi#wideWell}. One
 * look for all of them: the well under the face, then {@link ExpressUi#selected} for a first choice or an active
 * pick, {@link ExpressUi#veil} for a cooldown or an unavailable button (with the seconds left), {@link ExpressUi#hover}
 * for the hovered one; the name goes into the screen's tooltip at the mouse (Wathe's brass tooltip). Each widget keeps
 * its own trigger conditions (hover, first choice, cooldown) and click handling.
 * 背包“技能”面板中职业按钮（玩家头像、试剂、魔术师动作、教授的返回按钮）共用的绘制：每个都是 16x16 控件，头像位于
 * {@link ExpressUi#wideWell} 内 2 像素处。统一外观：头像下的凹槽，首选或当前选择用 {@link ExpressUi#selected}，冷却或不可用用
 * {@link ExpressUi#veil}（带剩余秒数），悬停用 {@link ExpressUi#hover}；名字进入界面在鼠标处的提示框（Wathe 的黄铜提示框）。触发条件
 * （悬停、首选、冷却）与点击逻辑仍由各控件自己决定。
 */
public final class InventoryWidgetPaint {
    /** The face's inset in its wide well. / 头像在宽凹槽内的缩进。 */
    public static final int FACE_INSET = 2;

    private InventoryWidgetPaint() {
    }

    /** The wide well around the 16 px face at ({@code faceX}, {@code faceY}). / 位于头像四周的宽凹槽。 */
    public static void well(DrawContext context, int faceX, int faceY) {
        ExpressUi.wideWell(context, faceX - FACE_INSET, faceY - FACE_INSET);
    }

    /**
     * The state overlays over the face, in order: veil ({@code unavailable} or {@code cooldownTicks > 0}, the seconds
     * shown only while cooling down), selected (after the veil, which would darken its inner ring), hover.
     * 头像上的状态叠层，依次为：遮罩（{@code unavailable} 或 {@code cooldownTicks > 0}，仅冷却时显示秒数）、选中（画在遮罩之后，
     * 否则遮罩会压暗其内圈）、悬停。
     */
    public static void states(DrawContext context, int faceX, int faceY, boolean hovered, boolean selected,
                              boolean unavailable, int cooldownTicks) {
        int x = faceX - FACE_INSET;
        int y = faceY - FACE_INSET;
        if (unavailable || cooldownTicks > 0) {
            ExpressUi.veil(context, MinecraftClient.getInstance().textRenderer, x, y, ExpressUi.WIDE_WELL_SIZE,
                    Math.max(0, cooldownTicks));
        }
        if (selected) {
            ExpressUi.selected(context, x, y, ExpressUi.WIDE_WELL_SIZE);
        }
        if (hovered) {
            ExpressUi.hover(context, x, y, ExpressUi.WIDE_WELL_SIZE);
        }
    }

    /**
     * Shows {@code text} in the open screen's tooltip at the mouse, drawn after the whole screen (over the inventory's
     * items); null shows nothing.
     * 在当前界面鼠标处的提示框中显示 {@code text}，在整个界面之后绘制（位于背包物品之上）；null 时不显示。
     */
    public static void tooltip(@Nullable Text text) {
        var screen = MinecraftClient.getInstance().currentScreen;
        if (text != null && screen != null) {
            screen.setTooltip(text);
        }
    }
}
