package dev.caecorthus.sparkdlc.client.inventory.action;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.gui.widget.RoleFactionBands;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The 技能 · role panel of one open in-round inventory (Wathe's {@code LimitedInventoryScreen}): every role action row
 * under the 背包 panel in one {@link ExpressUi#panel}, or the Medium's drawer in its place. A role registers its row
 * ({@link #row()}) or its drawer ({@link #drawer}) in its own {@code init} handler; NoellesRoles' player grids are found
 * among the screen's children ({@link NoellesActionRow}). Each frame, at the head of {@code render},
 * {@code InventoryScreenZones} asks the panel what the action zone holds ({@link #contribute}), computes the layout and
 * hands the zone back ({@link #place}): the visible buttons are moved onto the layout's wide wells (16 px face 2 px
 * inside), the header arrows onto the header tail, the drawer onto the zone. {@link #paint} draws the frame, the page
 * text and the prompt from Wathe's {@code drawBackground}, under the buttons. A page never holds more rows than fit
 * under the 背包 panel ({@link InventoryScreenLayout#actionPageCapacity}): a row's own pager is told that capacity
 * ({@link InventoryActionRow.Pager#fit}), a row without one is paged here, so the panel pages instead of running off
 * screen. Display only: the role keeps its candidates, gates, cooldown checks, packets and page memory.
 * 一个打开中的局内背包（Wathe 的 {@code LimitedInventoryScreen}）的“技能 · 职业”面板：背包面板下方的所有职业动作行合为一个
 * {@link ExpressUi#panel}，或在该位置放通灵师的抽屉。职业在自己的 {@code init} 处理中注册行（{@link #row()}）或抽屉
 * （{@link #drawer}）；NoellesRoles 的玩家网格从界面子元素中找到（{@link NoellesActionRow}）。每帧在 {@code render} 开头，
 * {@code InventoryScreenZones} 询问面板技能区域的内容（{@link #contribute}），计算布局后把区域交回（{@link #place}）：可见按钮移到
 * 布局的宽凹槽上（16 像素头像位于其内 2 像素处），标题箭头移到标题尾部，抽屉移到区域上。{@link #paint} 在 Wathe 的
 * {@code drawBackground} 中、按钮之下绘制边框、页码与提示。一页的行数绝不超过背包面板下方放得下的行数
 * （{@link InventoryScreenLayout#actionPageCapacity}）：有自身翻页器的行会被告知该容量（{@link InventoryActionRow.Pager#fit}），
 * 没有的由这里分页，因此面板改为翻页而不会超出屏幕。仅为显示：候选人、门槛、冷却判断、数据包与页码记忆仍归职业所有。
 */
public final class InventoryActionPanel {
    /**
     * Implemented by Wathe's {@code LimitedInventoryScreen} through {@code LimitedInventoryScreenActionPanelMixin}.
     * 由 {@code LimitedInventoryScreenActionPanelMixin} 为 Wathe 的 {@code LimitedInventoryScreen} 实现。
     */
    public interface Holder {
        @Nullable InventoryActionPanel sparkdlc$actionPanel();
    }

    private static final String TITLE_KEY = "screen.sparkdlc.inventory.skills";

    private final LimitedInventoryScreen screen;
    private final ActionPageArrow previous;
    private final ActionPageArrow next;
    @Nullable
    private InventoryActionRow row;
    @Nullable
    private InventoryActionRow discovered;
    @Nullable
    private ActionDrawer drawer;
    /** This frame: the row being shown (registered or discovered). / 本帧显示的行（注册的或找到的）。 */
    @Nullable
    private InventoryActionRow shownRow;
    private List<ClickableWidget> shown = List.of();
    private List<OrderedText> promptLines = List.of();
    private int page;
    private int pages = 1;
    /** Display page of a row without its own pager. / 没有自身翻页器的行的显示页。 */
    private int displayPage;
    @Nullable
    private InventoryScreenLayout.ActionPanel placed;

    private InventoryActionPanel(LimitedInventoryScreen screen) {
        this.screen = screen;
        this.previous = new ActionPageArrow(ExpressUi.Direction.PREVIOUS, () -> turn(-1));
        this.next = new ActionPageArrow(ExpressUi.Direction.NEXT, () -> turn(1));
    }

    /**
     * A new panel for {@code screen}, its two header arrows handed to {@code addChild}. Called at the head of Wathe's
     * {@code init}, before any role's {@code init} handler registers its row.
     * 为 {@code screen} 新建面板，其两个标题箭头交给 {@code addChild}。在 Wathe {@code init} 的开头调用，早于任何职业的
     * {@code init} 处理注册其行。
     */
    public static InventoryActionPanel create(LimitedInventoryScreen screen, Consumer<ClickableWidget> addChild) {
        InventoryActionPanel panel = new InventoryActionPanel(screen);
        addChild.accept(panel.previous);
        addChild.accept(panel.next);
        return panel;
    }

    /** The panel of {@code screen}, or null on any other screen. / {@code screen} 的面板；其他界面为 null。 */
    public static @Nullable InventoryActionPanel of(Screen screen) {
        return screen instanceof Holder holder ? holder.sparkdlc$actionPanel() : null;
    }

    /**
     * The role row of this screen, created on first use; the role's {@code init} handler fills it.
     * 本界面的职业行，首次使用时创建；由职业的 {@code init} 处理填写。
     */
    public InventoryActionRow row() {
        if (row == null) {
            row = new InventoryActionRow();
        }
        return row;
    }

    /** Puts {@code value} in the action zone instead of a panel. / 让 {@code value} 取代面板占据技能区域。 */
    public void drawer(ActionDrawer value) {
        this.drawer = value;
    }

    /**
     * Adds this frame's action zone to {@code contents}: the drawer's size when a drawer shows, else the shown row's
     * visible buttons, prompt lines and pages; {@code contents} unchanged when there is nothing to show.
     * 把本帧的技能区域加入 {@code contents}：抽屉显示时为其尺寸，否则为当前行的可见按钮、提示行与页数；没有可显示内容时原样返回。
     */
    public InventoryScreenLayout.Contents contribute(InventoryScreenLayout.Contents contents) {
        shownRow = null;
        shown = List.of();
        promptLines = List.of();
        page = 0;
        pages = 1;
        int sy = (screen.height - InventoryScreenLayout.STRIP_HEIGHT) / 2;
        if (drawer != null && drawer.refresh()) {
            int top = InventoryScreenLayout.actionTop(sy, contents.backpackRow());
            return contents.withMediumDrawer(drawer.size(InventoryScreenLayout.ACTION_WIDTH, top, screen.height));
        }
        InventoryActionRow source = row;
        if (source == null) {
            if (discovered == null) {
                discovered = NoellesActionRow.discover(screen);
            }
            source = discovered;
        }
        if (source == null) {
            return contents;
        }
        source.runBeforeLayout();
        Text prompt = source.prompt();
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        promptLines = prompt == null ? List.of() : font.wrapLines(prompt, InventoryScreenLayout.ACTION_CONTENT_WIDTH);
        List<? extends ClickableWidget> buttons = source.buttons();
        InventoryActionRow.Pager pager = source.pager();
        List<ClickableWidget> visible = new ArrayList<>(buttons.size());
        // One page holds as many rows as fit under the 背包 panel on this screen, after the lead rows; rows past that
        // page, never run off screen. 一页容纳本界面背包面板下方放得下的行（扣除前导行）；超出的行翻页，绝不超出屏幕。
        int capacity = InventoryScreenLayout.actionPageCapacity(screen.height, sy, contents.backpackRow(),
                promptLines.size(), source.lead());
        if (pager != null) {
            pager.fit(capacity);
            for (ClickableWidget button : buttons) {
                if (button.visible) {
                    visible.add(button);
                }
            }
            page = pager.page();
            pages = Math.max(1, pager.pages());
        } else {
            // Display paging (NoellesRoles' grids have none of their own): as many rows as fit on screen.
            // 显示分页（NoellesRoles 的网格自身不分页）：屏幕放得下多少行就放多少行。
            int perPage = capacity;
            pages = Math.max(1, Math.ceilDiv(buttons.size(), perPage));
            displayPage = Math.clamp(displayPage, 0, pages - 1);
            page = displayPage;
            for (int i = 0; i < buttons.size(); i++) {
                ClickableWidget button = buttons.get(i);
                boolean onPage = i / perPage == displayPage;
                button.visible = onPage;
                button.active = onPage;
                if (onPage) {
                    visible.add(button);
                }
            }
        }
        if (visible.isEmpty() && promptLines.isEmpty()) {
            return contents;
        }
        shownRow = source;
        shown = List.copyOf(visible);
        int lead = Math.min(source.lead(), shown.size());
        return contents.withAction(new InventoryScreenLayout.Action(shown.size(), InventoryScreenLayout.ACTION_PER_ROW,
                lead, promptLines.size(), pages));
    }

    /**
     * Moves the shown buttons, the header arrows or the drawer onto {@code zone} (this frame's layout), or hides the
     * arrows when there is no panel.
     * 把当前按钮、标题箭头或抽屉移到 {@code zone}（本帧布局）上；没有面板时隐藏箭头。
     */
    public void place(@Nullable InventoryScreenLayout.ActionPanel zone) {
        placed = zone;
        boolean paged = zone != null && !zone.drawer() && zone.pages() != null;
        previous.visible = paged;
        next.visible = paged;
        previous.active = paged && page > 0;
        next.active = paged && page < pages - 1;
        if (zone == null) {
            return;
        }
        if (zone.drawer()) {
            if (drawer != null) {
                drawer.place(zone.bounds(), screen.height);
            }
            return;
        }
        for (int i = 0; i < shown.size() && i < zone.buttons().size(); i++) {
            InventoryScreenLayout.Point well = zone.buttons().get(i);
            ClickableWidget button = shown.get(i);
            button.setX(well.x() + 2);
            button.setY(well.y() + 2);
        }
        if (paged) {
            InventoryScreenLayout.Pages arrows = zone.pages();
            previous.setX(arrows.previous().x());
            previous.setY(arrows.previous().y());
            next.setX(arrows.next().x());
            next.setY(arrows.next().y());
        }
    }

    /**
     * Draws the panel (frame, 技能 · role title, page text, prompt lines); the buttons and arrows draw themselves over
     * it. Nothing when the zone is the drawer or absent.
     * 绘制面板（边框、“技能 · 职业”标题、页码、提示行）；按钮与箭头在其上自行绘制。区域为抽屉或不存在时不绘制。
     */
    public void paint(DrawContext context, TextRenderer font) {
        InventoryScreenLayout.ActionPanel zone = placed;
        if (zone == null || zone.drawer() || shownRow == null) {
            return;
        }
        InventoryScreenLayout.Rect box = zone.bounds();
        InventoryScreenLayout.Pages arrows = zone.pages();
        int tailInset = arrows == null ? 0 : InventoryScreenLayout.PAGE_TAIL_WIDTH + InventoryScreenLayout.GAP;
        ExpressUi.panel(context, font, box.x(), box.y(), box.width(), box.height(), title().getString(), null,
                tailInset);
        if (arrows != null) {
            String text = (page + 1) + "/" + pages;
            context.drawText(font, text, arrows.text().x() - font.getWidth(text) / 2, arrows.text().y(),
                    InventoryCardPaint.MUTED, false);
        }
        InventoryScreenLayout.Rect prompt = zone.prompt();
        if (prompt != null) {
            for (int i = 0; i < promptLines.size(); i++) {
                OrderedText line = promptLines.get(i);
                context.drawText(font, line, prompt.x() + (prompt.width() - font.getWidth(line)) / 2,
                        prompt.y() + i * InventoryScreenLayout.PROMPT_LINE, InventoryCardPaint.MUTED, false);
            }
        }
    }

    /** 技能 · the local player's role name. / “技能 · 本地玩家职业名”。 */
    private Text title() {
        Role role = screen.player == null ? null
                : GameWorldComponent.KEY.get(screen.player.getWorld()).getRole(screen.player);
        return Text.translatable(TITLE_KEY, role == null ? Text.empty() : RoleFactionBands.roleName(role));
    }

    private void turn(int delta) {
        InventoryActionRow current = shownRow;
        if (current == null) {
            return;
        }
        InventoryActionRow.Pager pager = current.pager();
        if (pager != null) {
            pager.turn(delta);
        } else {
            displayPage = Math.clamp(displayPage + delta, 0, Math.max(0, pages - 1));
        }
    }
}
