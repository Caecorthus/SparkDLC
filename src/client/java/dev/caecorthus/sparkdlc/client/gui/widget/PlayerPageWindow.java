package dev.caecorthus.sparkdlc.client.gui.widget;

import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionRow;
import net.minecraft.client.gui.widget.ClickableWidget;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * The page window of a paged player row ({@link PlayerPageLayout#PLAYERS_PER_PAGE} to a page): the buttons of the
 * current page are visible and active, the others hidden; the page is clamped and handed to {@code store} (the role's
 * page memory, {@link PlayerSelectionPageState}) every time it is applied, exactly as the rows did one by one before.
 * It is the row's {@link InventoryActionRow.Pager}: the 技能 panel's header arrows turn it.
 * 分页玩家行的页窗口（每页 {@link PlayerPageLayout#PLAYERS_PER_PAGE} 个）：当前页的按钮可见且可用，其余隐藏；每次应用时页码先被
 * 夹紧再交给 {@code store}（职业的页码记忆 {@link PlayerSelectionPageState}），与以前各行各自实现的做法完全相同。它就是该行的
 * {@link InventoryActionRow.Pager}，由“技能”面板的标题箭头翻页。
 */
public final class PlayerPageWindow implements InventoryActionRow.Pager {
    private final List<? extends ClickableWidget> buttons;
    private final IntConsumer store;
    private int page;

    /**
     * A window over {@code buttons} starting on {@code load}'s page; call {@link #apply()} once the buttons exist.
     * 以 {@code load} 给出的页开始的页窗口；按钮建好后调用一次 {@link #apply()}。
     */
    public PlayerPageWindow(List<? extends ClickableWidget> buttons, IntSupplier load, IntConsumer store) {
        this.buttons = List.copyOf(buttons);
        this.store = store;
        this.page = load.getAsInt();
    }

    /** Clamps and stores the page and shows its buttons. / 夹紧并保存页码，显示该页的按钮。 */
    public void apply() {
        page = Math.clamp(page, 0, pages() - 1);
        store.accept(page);
        int start = page * PlayerPageLayout.PLAYERS_PER_PAGE;
        int end = Math.min(start + PlayerPageLayout.PLAYERS_PER_PAGE, buttons.size());
        for (int i = 0; i < buttons.size(); i++) {
            ClickableWidget button = buttons.get(i);
            boolean visible = i >= start && i < end;
            button.visible = visible;
            button.active = visible;
        }
    }

    /** Hides every button (the Professor's serum step). / 隐藏全部按钮（教授选择试剂时）。 */
    public void hide() {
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
        return PlayerPageLayout.getTotalPageCount(buttons.size());
    }

    @Override
    public void turn(int delta) {
        page += delta;
        apply();
    }
}
