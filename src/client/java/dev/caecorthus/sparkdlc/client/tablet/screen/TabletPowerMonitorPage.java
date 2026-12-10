package dev.caecorthus.sparkdlc.client.tablet.screen;

import dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.EmptyIcon;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.Grid;
import dev.caecorthus.sparkdlc.tablet.TabletFeature;
import dev.caecorthus.sparkdlc.tablet.TabletLayout.Rect;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.GRID_GAP;
import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.KEY;

/**
 * The Conductor's power monitor section (owner 2026-12-09): the system cards on top (lights, and the engine on a map
 * that has one), then the junction boxes as a scrolling list. Read-only: painted, no widgets, nothing is sent.
 * 列车长的配电监控分区（所有者 2026-12-09）：上方是系统卡片（灯光，以及有动力装置的地图上的动力），下方是可滚动的接线箱列表。
 * 只读：只绘制，没有控件，也不发送任何东西。
 */
final class TabletPowerMonitorPage implements TabletPage {
    private final TabletScreen screen;

    TabletPowerMonitorPage(TabletScreen screen) {
        this.screen = screen;
    }

    @Override
    public void prepare(TabletSnapshot snapshot) {
        clampRows(snapshot);
    }

    @Override
    public void onSnapshot(TabletSnapshot snapshot, boolean laidOut) {
        if (laidOut) {
            clampRows(snapshot);
        }
    }

    private void clampRows(TabletSnapshot snapshot) {
        screen.session().clampPower(boxRows(snapshot).size(), boxGrid(snapshot).visibleRows());
    }

    @Override
    public boolean mouseScrolled(TabletSnapshot snapshot, double x, double y, double verticalAmount) {
        Grid grid = boxGrid(snapshot);
        if (grid.area().contains(x, y)) {
            screen.session().scrollPower(verticalAmount, boxRows(snapshot).size(), grid.visibleRows());
            return true;
        }
        return false;
    }

    /** Red "fault" chip while anything is off, else the monitor's own live chip. / 有任何异常时为红色「有异常」胶囊，否则为监控自己的实时胶囊。 */
    @Override
    public int paintHeaderChip(TabletSnapshot snapshot, int right, int centerY, int maxWidth, long now) {
        boolean fault = false;
        for (TabletSnapshot.PowerRow row : rows(snapshot)) {
            fault |= row.stateWire() != TabletSnapshot.PowerRow.NORMAL;
        }
        int base = fault ? TabletTheme.DANGER : TabletTheme.POWER.base();
        return screen.chrome().paintPill(right, centerY, maxWidth,
                Text.translatable(KEY + (fault ? "power_monitor.fault" : "power_monitor.live")).getString(),
                fault ? TabletTheme.KILLER.pale() : TabletTheme.POWER.pale(), TabletTheme.withAlpha(base, 0x2E), 0,
                (canvas, x, y, size, color) -> screen.chrome().paintPulseDot(x + size / 2f, y + size / 2f, 3f, color, now),
                base);
    }

    @Override
    public void paintBadge(TabletSnapshot snapshot, Rect icon, long now) {
        // A state that got worse since the page was last on screen. 自上次显示本页以来变糟的状态。
        if (TabletClientState.hasUnreadPower(snapshot)) {
            screen.chrome().paintBadgeDot(icon, TabletTheme.DANGER);
        }
    }

    @Override
    public void paintBody(TabletSnapshot snapshot, int hoverX, int hoverY, long now) {
        TabletCanvas c = screen.canvas();
        TextRenderer textRenderer = screen.textRenderer();
        Rect area = screen.layout().bodyNoFooter();
        List<TabletSnapshot.PowerRow> systems = systemRows(snapshot);
        List<TabletSnapshot.PowerRow> boxes = boxRows(snapshot);
        if (systems.isEmpty() && boxes.isEmpty()) {
            // Before the round's map is scanned. 本局地图扫描完成之前。
            TabletSectionPainter.emptyState(c, textRenderer, area, EmptyIcon.METER,
                    Text.translatable(KEY + "power_monitor.empty"), Text.translatable(KEY + "power_monitor.empty_hint"));
            return;
        }
        // The cards are on screen whatever the list is scrolled to, so every change has been seen.
        // 无论列表滚到哪里卡片都在屏幕上，因此每个变化都算已看到。
        TabletClientState.markPowerSeen(snapshot);
        int columns = Math.max(1, systems.size());
        int cardW = Math.max(0, (area.width() - (columns - 1) * GRID_GAP) / columns);
        for (int index = 0; index < systems.size(); index++) {
            TabletPowerMonitorPainter.systemCard(c, textRenderer, area.x() + index * (cardW + GRID_GAP), area.y(), cardW,
                    systems.get(index), now);
        }
        Grid grid = boxGrid(snapshot);
        if (boxes.isEmpty()) {
            c.text(textRenderer, TabletCanvas.trim(textRenderer,
                            Text.translatable(KEY + "power_monitor.no_boxes").getString(), grid.area().width() - 4),
                    grid.area().x() + 2, grid.area().y() + 5, TabletTheme.TEXT_3);
            return;
        }
        int first = screen.session().powerFirstRow();
        for (int row = 0; row < grid.visibleRows() && first + row < boxes.size(); row++) {
            TabletPowerMonitorPainter.boxRow(c, textRenderer, grid.area().x(), grid.rowY(row), grid.area().width(),
                    boxes.get(first + row));
        }
        TabletSectionPainter.scrollThumb(c, screen.chrome().scrollTrack(grid.area()), first, grid.visibleRows(),
                boxes.size());
    }

    /** The list area under the system cards. / 系统卡片下方的列表区域。 */
    private Grid boxGrid(TabletSnapshot snapshot) {
        Rect body = screen.layout().bodyNoFooter();
        int top = systemRows(snapshot).isEmpty() ? 0 : Math.min(body.height(), TabletPowerMonitorPainter.SYSTEM_STEP);
        return Grid.of(new Rect(body.x(), body.y() + top, body.width(), body.height() - top), 1,
                TabletPowerMonitorPainter.BOX_ROW_H, TabletPowerMonitorPainter.BOX_ROW_STEP);
    }

    private static List<TabletSnapshot.PowerRow> rows(TabletSnapshot snapshot) {
        return snapshot.hasFeature(TabletFeature.POWER_MONITOR) ? snapshot.power() : List.of();
    }

    private static List<TabletSnapshot.PowerRow> systemRows(TabletSnapshot snapshot) {
        return filter(rows(snapshot), false);
    }

    private static List<TabletSnapshot.PowerRow> boxRows(TabletSnapshot snapshot) {
        return filter(rows(snapshot), true);
    }

    private static List<TabletSnapshot.PowerRow> filter(List<TabletSnapshot.PowerRow> rows, boolean box) {
        List<TabletSnapshot.PowerRow> kept = new ArrayList<>(rows.size());
        for (TabletSnapshot.PowerRow row : rows) {
            if (row.box() == box) {
                kept.add(row);
            }
        }
        return kept;
    }
}
