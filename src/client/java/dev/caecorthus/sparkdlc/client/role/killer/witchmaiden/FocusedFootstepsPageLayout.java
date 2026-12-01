package dev.caecorthus.sparkdlc.client.role.killer.witchmaiden;

/**
 * Player-avatar pagination owned by Witch Maiden: ten heads to a page (fewer when the 技能 panel has less room). Where
 * the heads go is the inventory's 技能 panel's ({@code InventoryScreenLayout}).
 * 巫女自有的玩家头像分页：每页十个头像（技能面板空间不足时更少）。头像的位置由背包“技能”面板（{@code InventoryScreenLayout}）决定。
 */
public final class FocusedFootstepsPageLayout {
    public static final int PLAYERS_PER_PAGE = 10;

    private FocusedFootstepsPageLayout() {
    }

    public static PageWindow window(int candidateCount, int requestedPage) {
        return window(candidateCount, requestedPage, PLAYERS_PER_PAGE);
    }

    /**
     * The window at {@code perPage} heads a page (1..{@link #PLAYERS_PER_PAGE}): fewer than ten when the inventory's
     * 技能 panel has no room for two rows on a short screen.
     * 每页 {@code perPage} 个头像（1..{@link #PLAYERS_PER_PAGE}）时的页窗口：矮屏幕上背包“技能”面板放不下两行时少于十个。
     */
    public static PageWindow window(int candidateCount, int requestedPage, int perPage) {
        int size = Math.clamp(perPage, 1, PLAYERS_PER_PAGE);
        int normalizedCount = Math.max(0, candidateCount);
        int pages = Math.max(1, Math.ceilDiv(normalizedCount, size));
        int page = Math.clamp(requestedPage, 0, pages - 1);
        int start = Math.min(normalizedCount, page * size);
        int end = Math.min(normalizedCount, start + size);
        return new PageWindow(page, pages, start, end, page > 0, page < pages - 1);
    }

    public record PageWindow(
            int page,
            int pageCount,
            int startIndex,
            int endIndex,
            boolean showPrevious,
            boolean showNext
    ) {
        public int visibleCount() {
            return endIndex - startIndex;
        }
    }
}
