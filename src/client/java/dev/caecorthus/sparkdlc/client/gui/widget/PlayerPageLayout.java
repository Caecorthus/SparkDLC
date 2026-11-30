package dev.caecorthus.sparkdlc.client.gui.widget;

/**
 * 玩家头像分页的页大小：背包“技能”面板里分页的职业行（验尸官、大嗓门、幽灵、教授、记者、魔术师）共用这一个类。
 * 头像的位置由 {@code InventoryScreenLayout} 的技能面板决定，这里只决定每页有几个、共几页。
 * The page size of the paged player rows in the inventory's 技能 panel (Coroner, Noisemaker, Phantom, Professor,
 * Reporter, Magician); the former {@code InventoryButtonLayout} was the same class and is folded in here. Where the
 * heads go is the 技能 panel's ({@code InventoryScreenLayout}); this only decides how many go on a page.
 */
public final class PlayerPageLayout {
    /** 每页最多显示 10 个玩家头像。 / At most ten heads on a page. */
    public static final int PLAYERS_PER_PAGE = 10;

    private PlayerPageLayout() {
    }

    public static int getTotalPageCount(int totalPlayers) {
        return Math.max(1, (Math.max(0, totalPlayers) + PLAYERS_PER_PAGE - 1) / PLAYERS_PER_PAGE);
    }
}
