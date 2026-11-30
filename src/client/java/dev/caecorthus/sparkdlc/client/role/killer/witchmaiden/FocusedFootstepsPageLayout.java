package dev.caecorthus.sparkdlc.client.role.killer.witchmaiden;

/**
 * Player-avatar pagination owned by Witch Maiden: ten heads to a page. Where the heads go is the inventory's 技能
 * panel's ({@code InventoryScreenLayout}).
 * 巫女自有的玩家头像分页：每页十个头像。头像的位置由背包“技能”面板（{@code InventoryScreenLayout}）决定。
 */
public final class FocusedFootstepsPageLayout {
    public static final int PLAYERS_PER_PAGE = 10;

    private FocusedFootstepsPageLayout() {
    }

    public static PageWindow window(int candidateCount, int requestedPage) {
        int normalizedCount = Math.max(0, candidateCount);
        int pages = Math.max(1, (normalizedCount + PLAYERS_PER_PAGE - 1) / PLAYERS_PER_PAGE);
        int page = Math.clamp(requestedPage, 0, pages - 1);
        int start = Math.min(normalizedCount, page * PLAYERS_PER_PAGE);
        int end = Math.min(normalizedCount, start + PLAYERS_PER_PAGE);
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
