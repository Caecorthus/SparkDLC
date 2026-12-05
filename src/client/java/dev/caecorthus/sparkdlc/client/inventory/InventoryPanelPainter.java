package dev.caecorthus.sparkdlc.client.inventory;

import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * Paints the 背包 panel of the in-round inventory: an {@link ExpressUi#panel} titled 背包, a well behind every backpack
 * (27-35) and hotbar (36-44) slot, the engraved rule between the two rows and the {@link ExpressUi#selected} mark on
 * the selected hotbar slot. It replaces Wathe's strip texture and the former blue second-row recolour; Wathe still
 * draws the items on top, at their unchanged positions.
 * 绘制局内背包的“背包”面板：标题为“背包”的面板、每个背包（27-35）与快捷栏（36-44）槽位下的凹槽、两行之间的刻线，以及当前快捷栏
 * 格上的选中标记。它取代 Wathe 的热栏条贴图与原先的蓝色第二行；物品仍由 Wathe 在原位置画在上面。
 */
public final class InventoryPanelPainter {
    private static final String TITLE_KEY = "screen.sparkdlc.inventory.backpack";

    private InventoryPanelPainter() {
    }

    /**
     * Draws {@code panel}; {@code selectedHotbar} is the player's selected hotbar index (0..8), anything else draws no
     * selection. / 绘制面板；{@code selectedHotbar} 为玩家当前快捷栏序号（0..8），其他值不画选中。
     */
    public static void paint(DrawContext context, TextRenderer font, InventoryScreenLayout.InventoryPanel panel,
                             int selectedHotbar) {
        InventoryScreenLayout.Rect box = panel.bounds();
        ExpressUi.panel(context, font, box.x(), box.y(), box.width(), box.height(), Text.translatable(TITLE_KEY).getString(),
                null);
        if (!panel.backpackWells().isEmpty()) {
            InventoryScreenLayout.Point first = panel.backpackWells().getFirst();
            ExpressUi.wellRow(context, first.x(), first.y(), panel.backpackWells().size(), InventoryScreenLayout.SLOT_PITCH,
                    ExpressUi.WELL_SIZE);
        }
        if (panel.hasRule()) {
            ExpressUi.rule(context, panel.ruleX1(), panel.ruleX2(), panel.ruleY());
        }
        InventoryScreenLayout.Point hotbar = panel.hotbarWells().getFirst();
        ExpressUi.wellRow(context, hotbar.x(), hotbar.y(), panel.hotbarWells().size(), InventoryScreenLayout.SLOT_PITCH,
                ExpressUi.WELL_SIZE);
        if (selectedHotbar >= 0 && selectedHotbar < panel.hotbarWells().size()) {
            InventoryScreenLayout.Point selected = panel.hotbarWells().get(selectedHotbar);
            ExpressUi.selected(context, selected.x(), selected.y(), ExpressUi.WELL_SIZE);
        }
    }
}
