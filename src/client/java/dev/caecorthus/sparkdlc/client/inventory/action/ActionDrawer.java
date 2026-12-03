package dev.caecorthus.sparkdlc.client.inventory.action;

import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;

/**
 * A role widget that takes the whole action zone with its own look instead of the 技能 panel (the Medium's 招魂
 * drawer): the panel refreshes it, asks its size for the zone's width and places it on the zone, once per frame before
 * anything is drawn. It draws itself and handles its own input.
 * 以自身外观占据整个技能区域、取代“技能”面板的职业控件（通灵师的招魂抽屉）：面板每帧在任何绘制之前刷新它、按区域宽度询问其
 * 尺寸并把它放到区域上。它自行绘制并处理自己的输入。
 */
public interface ActionDrawer {
    /** Re-checks the gate and the candidates; returns whether the drawer shows. / 重新检查门槛与候选人；返回是否显示。 */
    boolean refresh();

    /**
     * The drawer's size at {@code width} with its top at {@code top} on a {@code screenHeight} tall screen.
     * 宽 {@code width}、顶边位于 {@code top}、屏幕高 {@code screenHeight} 时抽屉的尺寸。
     */
    InventoryScreenLayout.Size size(int width, int top, int screenHeight);

    /** Moves the drawer onto the zone. / 把抽屉移到区域上。 */
    void place(InventoryScreenLayout.Rect zone, int screenHeight);
}
