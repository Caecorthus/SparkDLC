package dev.caecorthus.sparkdlc.client.gui.widget;

import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionRow;
import net.minecraft.client.gui.widget.ClickableWidget;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * The page window of a paged player row ({@link PlayerPageLayout#PLAYERS_PER_PAGE} to a page, fewer when the 技能
 * panel has less room on a short screen, {@link #fit}): the buttons of the
 * current page are visible and active, the others hidden; the page is clamped and handed to {@code store} (the role's
 * page memory, {@link PlayerSelectionPageState}) every time it is applied, exactly as the rows did one by one before.
 * It is the row's {@link InventoryActionRow.Pager}: the 技能 panel's header arrows turn it.
 * 分页玩家行的页窗口（每页 {@link PlayerPageLayout#PLAYERS_PER_PAGE} 个；矮屏幕上“技能”面板空间不足时更少，见 {@link #fit}）：当前页的按钮可见且可用，其余隐藏；每次应用时页码先被
 * 夹紧再交给 {@code store}（职业的页码记忆 {@link PlayerSelectionPageState}），与以前各行各自实现的做法完全相同。它就是该行的
 * {@link InventoryActionRow.Pager}，由“技能”面板的标题箭头翻页。
 */
public final class PlayerPageWindow implements InventoryActionRow.Pager {
    private final List<? extends ClickableWidget> buttons;
    private final IntConsumer store;
    private int page;
    /**
     * The page the role remembered when the window was built. Until the first {@link #fit} the page size is not known
     * yet, so {@link #apply} clamps only what it shows and leaves the memory alone; the first fit starts from this.
     * 构建页窗口时职业记忆的页码。第一次 {@link #fit} 之前尚不知道页大小，因此 {@link #apply} 只夹紧显示的页、不改动页码记忆；
     * 第一次调整从此值开始。
     */
    private final int remembered;
    /** Heads a page: ten, fewer when the 技能 panel has less room ({@link #fit}). / 每页头像数：十个，面板空间不足时更少。 */
    private int perPage = PlayerPageLayout.PLAYERS_PER_PAGE;
    /** Every button hidden by {@link #hide} (the Professor's serum step). / 已由 {@link #hide} 隐藏全部按钮（教授选择试剂时）。 */
    private boolean hidden;
    /** {@link #fit} has run once on this window. / 本页窗口已执行过一次 {@link #fit}。 */
    private boolean fitted;

    /**
     * A window over {@code buttons} starting on {@code load}'s page; call {@link #apply()} once the buttons exist.
     * 以 {@code load} 给出的页开始的页窗口；按钮建好后调用一次 {@link #apply()}。
     */
    public PlayerPageWindow(List<? extends ClickableWidget> buttons, IntSupplier load, IntConsumer store) {
        this.buttons = List.copyOf(buttons);
        this.store = store;
        this.remembered = load.getAsInt();
        this.page = remembered;
    }

    /**
     * Clamps and stores the page and shows its buttons. Before the first {@link #fit} (a role's {@code init}) the page
     * is clamped at ten a page for the buttons only and not stored, so a page that exists only at the smaller page
     * size of a short GUI is not lost before the first fit sets that size.
     * 夹紧并保存页码，显示该页的按钮。第一次 {@link #fit} 之前（职业的 {@code init} 中）只按每页十个夹紧用于显示，不保存，
     * 因此矮屏幕上只在较小页大小下才存在的页码不会在第一次调整设定页大小之前丢失。
     */
    public void apply() {
        hidden = false;
        page = Math.clamp(page, 0, pages() - 1);
        if (fitted) {
            store.accept(page);
        }
        int start = page * perPage;
        int end = Math.min(start + perPage, buttons.size());
        for (int i = 0; i < buttons.size(); i++) {
            ClickableWidget button = buttons.get(i);
            boolean visible = i >= start && i < end;
            button.visible = visible;
            button.active = visible;
        }
    }

    /** Hides every button (the Professor's serum step). / 隐藏全部按钮（教授选择试剂时）。 */
    public void hide() {
        hidden = true;
        for (ClickableWidget button : buttons) {
            button.visible = false;
            button.active = false;
        }
    }

    @Override
    public int page() {
        return page;
    }

    @Override
    public int pages() {
        return PlayerPageLayout.getTotalPageCount(buttons.size(), perPage);
    }

    @Override
    public void turn(int delta) {
        page += delta;
        apply();
    }

    /**
     * At most {@code capacity} heads a page (never more than ten). The first fit (the first frame after the screen
     * opened) goes back to the page the role remembered ({@link #remembered}, stored at the same screen size) and
     * clamps and stores it at the new page size; a later change of the page size (the prompt grew a line) moves to
     * the page holding the first head shown before. The page is shown again unless the window is
     * {@link #hide hidden} (then the next {@link #apply} stores it).
     * 每页至多 {@code capacity} 个头像（不超过十个）。第一次调整（界面打开后的第一帧）回到职业记忆的页码（{@link #remembered}，在同一
     * 界面尺寸下保存），按新的页大小夹紧并保存；之后页大小再变化（提示多了一行）时，改到包含原先第一个显示头像的那一页。除非页窗口处于
     * {@link #hide 隐藏} 状态（此时由下一次 {@link #apply} 保存），否则重新显示。
     */
    @Override
    public void fit(int capacity) {
        int size = Math.clamp(capacity, 1, PlayerPageLayout.PLAYERS_PER_PAGE);
        if (fitted) {
            if (size == perPage) {
                return;
            }
            page = page * perPage / size;
        } else {
            fitted = true;
            page = remembered;
        }
        perPage = size;
        if (hidden) {
            page = Math.clamp(page, 0, pages() - 1);
        } else {
            apply();
        }
    }
}
