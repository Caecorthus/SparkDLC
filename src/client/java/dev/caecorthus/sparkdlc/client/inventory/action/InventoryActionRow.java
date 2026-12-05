package dev.caecorthus.sparkdlc.client.inventory.action;

import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * One role's row of action buttons in the 技能 panel of the in-round inventory, as the role's own {@code init} handler
 * describes it ({@link InventoryActionPanel#row()}): its buttons in order, how many of the first ones form rows of
 * their own, its pager (its own page state and page memory), its prompt line and a hook that runs before every layout.
 * The role keeps its candidate list, filters, gates, cooldown checks, packets and page memory; it decides which of its
 * buttons are visible. The panel only places the visible ones on the layout's wells, draws the frame, the header
 * arrows and the prompt. A row with a pager is told every frame how many buttons fit on a page ({@link Pager#fit}) and
 * pages by no more; a row without a pager is paged by the panel itself when its buttons do not fit on screen
 * (display only: NoellesRoles' unpaged grids). Either way the panel pages instead of running off screen.
 * 局内背包“技能”面板中某个职业的一行动作按钮，由该职业自己的 {@code init} 处理描述（{@link InventoryActionPanel#row()}）：按顺序的
 * 按钮、前几个是否自成一行、翻页器（职业自己的页码状态与页码记忆）、提示文字，以及每次布局前执行的钩子。职业保留自己的候选列表、
 * 过滤、门槛、冷却判断、数据包与页码记忆，并决定哪些按钮可见；面板只把可见按钮放到布局的凹槽上，绘制边框、标题箭头与提示。
 * 有翻页器的行每帧都会被告知一页能放下多少按钮（{@link Pager#fit}），每页不超过此数；没有翻页器的行在屏幕放不下时由面板自行
 * 分页（仅显示层面：NoellesRoles 不分页的网格）。两种情况下面板都改为翻页，而不会超出屏幕。
 */
public final class InventoryActionRow {
    /**
     * The row's own page state: the header arrows call {@link #turn}; the row applies it to its buttons' visibility.
     * 行自己的分页状态：标题箭头调用 {@link #turn}，由行把它应用到按钮的可见性上。
     */
    public interface Pager {
        int page();

        int pages();

        void turn(int delta);

        /**
         * Called by the panel before every layout with how many of the row's paged (non-lead) buttons fit on one page
         * at the current screen size ({@code InventoryScreenLayout.actionPageCapacity}, a multiple of 7, at least 7).
         * The pager must then show at most that many per page, re-paging (keeping the first shown button on screen)
         * when it showed more, so a short screen pages the row instead of letting the panel run off screen. Display
         * only: the page memory stays the role's.
         * 面板在每次布局前调用，告知当前界面尺寸下一页能容纳本行多少个分页（非前导）按钮
         * （{@code InventoryScreenLayout.actionPageCapacity}，7 的倍数，至少为 7）。翻页器此后每页至多显示这么多；原先显示更多时
         * 重新分页（保持原先第一个显示的按钮仍在屏幕上），使矮屏幕上该行改为翻页，而不是让面板超出屏幕。仅为显示：页码记忆仍归职业。
         */
        void fit(int capacity);

        /** A pager from four functions. / 由四个函数组成的翻页器。 */
        static Pager of(IntSupplier page, IntSupplier pages, IntConsumer turn, IntConsumer fit) {
            return new Pager() {
                @Override
                public int page() {
                    return page.getAsInt();
                }

                @Override
                public int pages() {
                    return pages.getAsInt();
                }

                @Override
                public void turn(int delta) {
                    turn.accept(delta);
                }

                @Override
                public void fit(int capacity) {
                    fit.accept(capacity);
                }
            };
        }
    }

    private Supplier<? extends List<? extends ClickableWidget>> buttons = List::of;
    private int lead;
    @Nullable
    private Pager pager;
    private Supplier<@Nullable Text> prompt = () -> null;
    private Runnable beforeLayout = () -> {
    };

    InventoryActionRow() {
    }

    /** A fixed list of buttons, in order. / 固定的按钮列表（按顺序）。 */
    public InventoryActionRow buttons(List<? extends ClickableWidget> list) {
        List<? extends ClickableWidget> copy = List.copyOf(list);
        this.buttons = () -> copy;
        return this;
    }

    /** Buttons read again before every layout (a list that grows with live candidates). / 每次布局前重新读取的按钮列表。 */
    public InventoryActionRow buttons(Supplier<? extends List<? extends ClickableWidget>> source) {
        this.buttons = source;
        return this;
    }

    /** The first {@code count} visible buttons form rows of their own. / 前 {@code count} 个可见按钮自成一行或数行。 */
    public InventoryActionRow lead(int count) {
        this.lead = Math.max(0, count);
        return this;
    }

    public InventoryActionRow pager(@Nullable Pager value) {
        this.pager = value;
        return this;
    }

    /** The MUTED line under the buttons, or null for none. / 按钮下方的 MUTED 提示行；null 表示没有。 */
    public InventoryActionRow prompt(Supplier<@Nullable Text> value) {
        this.prompt = value;
        return this;
    }

    /**
     * Runs at the head of every frame before the layout reads the row (live candidate refresh).
     * 每帧开头、布局读取本行之前执行（实时刷新候选人）。
     */
    public InventoryActionRow beforeLayout(Runnable hook) {
        this.beforeLayout = hook;
        return this;
    }

    List<? extends ClickableWidget> buttons() {
        return buttons.get();
    }

    int lead() {
        return lead;
    }

    @Nullable Pager pager() {
        return pager;
    }

    @Nullable Text prompt() {
        return prompt.get();
    }

    void runBeforeLayout() {
        beforeLayout.run();
    }
}
