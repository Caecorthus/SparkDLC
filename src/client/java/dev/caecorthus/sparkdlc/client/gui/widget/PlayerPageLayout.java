package dev.caecorthus.sparkdlc.client.gui.widget;

/**
 * 玩家头像分页的页大小：背包“技能”面板里分页的职业行（验尸官、大嗓门、幽灵、教授、记者、魔术师）共用这一个类。
 * 头像的位置由 {@code InventoryScreenLayout} 的技能面板决定，这里只决定每页有几个、共几页。
 * The page size of the paged player rows in the inventory's 技能 panel (Coroner, Noisemaker, Phantom, Professor,
 * Reporter, Magician); the former {@code InventoryButtonLayout} was the same class and is folded in here. Where the
 * heads go is the 技能 panel's ({@code InventoryScreenLayout}); this only decides how many go on a page.
 */
public final class PlayerPageLayout {
    /**
     * 每页最多显示 10 个玩家头像（屏幕放不下时更少，见 {@code PlayerPageWindow#fit}）。 / At most ten heads on a page (fewer
     * when the screen has no room, see {@code PlayerPageWindow#fit}).
     */
    public static final int PLAYERS_PER_PAGE = 10;

    private PlayerPageLayout() {
    }

    public static int getTotalPageCount(int totalPlayers) {
        return getTotalPageCount(totalPlayers, PLAYERS_PER_PAGE);
    }

    /**
     * 每页 {@code perPage} 个时的页数（至少 1 页）；矮屏幕上“技能”面板放不下两行时每页会少于十个。
     * Pages at {@code perPage} heads a page (at least one); fewer than ten a page when the 技能 panel has no room for
     * two rows on a short screen.
     */
    public static int getTotalPageCount(int totalPlayers, int perPage) {
        return Math.max(1, Math.ceilDiv(Math.max(0, totalPlayers), Math.max(1, perPage)));
    }
}
