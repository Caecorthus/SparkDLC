package dev.caecorthus.sparkdlc.client.role.civilian.prophet;

import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetLayout.Prophecy;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetLayout.Rect;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.Label;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.Mark;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetProphecyClientRules.VictimStatus;
import dev.caecorthus.sparkdlc.net.OpenProphecyS2CPacket.Candidate;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetDeathCauseGroup;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent.ProphecyRecord;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetRules;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.ALERT;
import static dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.CREAM;
import static dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.DIM;
import static dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.GOLD;
import static dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.INK;
import static dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.MUTED;
import static dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.RED;
import static dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.RULE;

/** A cloth roster and a facing page of causes. Fitted labels follow the synced records and current choice.
 * 布面名册与对页死因表。按同步记录和当前选择缓存裁好的文字。 */
final class ProphetProphecyPaint {
    private static final String KEY = "gui.sparkdlc.prophecy.";
    private static final int COST = ProphetRules.PROPHECY_COIN_COST;
    private static final ProphetDeathCauseGroup[] GROUPS = ProphetDeathCauseGroup.values();

    private record Row(@Nullable ProphecyRecord record, VictimStatus status, Label name, Label detail) {
    }

    private record CauseLabel(List<OrderedText> lines, List<OrderedText> crossed, int width) {
    }

    private final Prophecy layout;
    private final ProphetPaint paint;
    private final TextRenderer font;
    private final Function<UUID, Identifier> skin;
    private final List<Candidate> candidates;
    private final Row[] rows;
    private final CauseLabel[] causes = new CauseLabel[GROUPS.length];
    private final Label title;
    private final Label victims;
    private final List<OrderedText> empty;
    private final Label confirm;
    private final Label cancel;
    private final Rect clipList;
    private final Rect clipGrid;

    private @Nullable Candidate victim;
    private @Nullable ProphetDeathCauseGroup cause;
    private @Nullable ProphecyRecord record;
    private boolean solved;
    private int coins;
    private int seconds;
    private Label balance;
    private Label hint;
    private Label heading;
    private Label time;

    ProphetProphecyPaint(Prophecy layout, TextRenderer font, Text title, List<Candidate> candidates,
                         Function<UUID, Identifier> skin) {
        this.layout = layout;
        this.paint = new ProphetPaint(layout.frame, "prophecy_" + layout.frame.w(), font);
        this.font = font;
        this.skin = skin;
        this.candidates = candidates;
        rows = new Row[candidates.size()];
        clipList = layout.frame.screen(layout.list);
        clipGrid = layout.frame.screen(layout.grid);
        this.title = paint.fit(title, 49);
        victims = paint.fit(Text.translatable(KEY + "victims"), layout.list.w() - 8);
        empty = font.wrapLines(Text.translatable(KEY + "empty"), layout.list.w() - 5);
        confirm = paint.fit(Text.translatable(KEY + "confirm", COST), layout.confirm.w() - 8);
        cancel = paint.fit(Text.translatable(KEY + "cancel"), layout.cancel.w() - 4);
        for (int i = 0; i < GROUPS.length; i++) {
            int width = layout.cell(i, 0).w() - Prophecy.LABEL_INSET - 3;
            causes[i] = causeLabel(Text.translatable(GROUPS[i].translationKey()), width);
        }
    }

    /** On the pocket sheet, wrap long names at a word boundary when two lines suffice.
     * 小册页的长死因名称在能排下两行时按词换行。 */
    private CauseLabel causeLabel(Text text, int width) {
        String name = text.getString();
        int measured = font.getWidth(name);
        if (measured > width) {
            List<OrderedText> wrapped = font.wrapLines(text, width);
            if (wrapped.size() == 2 && (name.contains(" ") || name.contains("/"))) {
                return new CauseLabel(wrapped, font.wrapLines(Text.literal(name).formatted(Formatting.STRIKETHROUGH),
                        width), width);
            }
            Label clipped = paint.fit(text, width);
            name = clipped.text();
            measured = clipped.width();
        }
        return new CauseLabel(List.of(Text.literal(name).asOrderedText()),
                List.of(Text.literal(name).formatted(Formatting.STRIKETHROUGH).asOrderedText()), measured);
    }

    void victim(int i, @Nullable ProphecyRecord value) {
        if (rows[i] != null && rows[i].record == value) {
            return;
        }
        VictimStatus status = ProphetProphecyClientRules.status(value);
        Text detail = switch (status) {
            case SOLVED_KILLER -> Text.translatable(KEY + "status.killer",
                    value == null || value.killerName() == null ? "?" : value.killerName());
            case SOLVED_NO_KILLER -> Text.translatable(KEY + "status.no_killer");
            case PENDING -> Text.translatable(KEY + "status.excluded", value == null ? 0 : value.excluded().size());
            case UNGUESSED -> Text.translatable(KEY + "status.unguessed");
        };
        int space = layout.rowWidth - Prophecy.NAME_INSET - 3;
        rows[i] = new Row(value, status, paint.fit(Text.literal(candidates.get(i).name()), space),
                paint.fit(detail, space));
    }

    void selection(@Nullable Candidate selected, @Nullable ProphetDeathCauseGroup group,
                   @Nullable ProphecyRecord value, boolean allSolved, int money) {
        record = value;
        if (hint != null && victim == selected && cause == group && solved == allSolved && coins == money) {
            return;
        }
        victim = selected;
        cause = group;
        solved = allSolved;
        coins = money;
        balance = paint.fit(Text.translatable(KEY + "balance", coins), layout.list.w() - 27);
        heading = paint.fit(victim == null ? Text.translatable(KEY + "causes")
                : Text.translatable(KEY + "causes_for", victim.name()), layout.grid.w() - 4);
        hint = paint.fit(hintText(), layout.grid.w() - 2);
    }

    private Text hintText() {
        if (victim == null) {
            return Text.translatable(KEY + (solved ? "hint.all_solved" : "hint.choose_victim"));
        }
        if (cause == null) {
            return Text.translatable(KEY + "hint.choose_cause");
        }
        if (!ProphetProphecyClientRules.hasEnoughMoney(coins)) {
            return Text.translatable(KEY + "hint.not_enough_money", COST);
        }
        // The heading already names the victim. Keep the full cause in the priced preview when it fits.
        // 标题已有死者姓名，付费确认前尽量显示完整死因。
        Text answer = Text.translatable(cause.translationKey());
        int room = layout.grid.w() - 2 - font.getWidth(Text.translatable(KEY + "hint.ready", "", answer));
        String name = room >= 24 ? paint.fit(Text.literal(victim.name()), room).text() : victim.name();
        return Text.translatable(KEY + "hint.ready", name, answer);
    }

    void draw(DrawContext c, double x, double y, int listScroll, int gridScroll, int left, boolean active) {
        if (left != seconds) {
            seconds = left;
            time = paint.fit(Text.translatable(KEY + "time_left", seconds), 42);
        }
        paint.draw(c, () -> {
            drawFrame(c, x, y, active);
            drawRows(c, listScroll, layout.rowAt(x, y, listScroll));
            drawCauses(c, gridScroll, layout.cellAt(x, y, gridScroll));
        });
    }

    private void drawFrame(DrawContext c, double x, double y, boolean active) {
        Rect list = layout.list;
        Rect grid = layout.grid;
        boolean enough = ProphetProphecyClientRules.hasEnoughMoney(coins);
        boolean hot = active && layout.confirm.contains(x, y);
        boolean cancelHot = layout.cancel.contains(x, y);
        int centerY = (grid.y() - 16) / 2;
        ProphetPaint.batch(c, () -> {
            c.fill(list.x() + victims.width() + 10, list.y() - 8, list.right(), list.y() - 7, 0xFF685275);
            int end = victim == null ? grid.right() - 19 : grid.right();
            if (grid.x() + heading.width() + 8 < end) {
                c.fill(grid.x() + heading.width() + 8, grid.y() - 8, end, grid.y() - 7, RULE);
            }
            ProphetPaint.fill(c, layout.cancel, cancelHot ? 0xFFE8C17F : 0xFFEEDABB);
            if (active) {
                ProphetPaint.ribbon(c, layout.confirm, hot ? 0xFF763765 : 0xFF542C5C);
            } else {
                ProphetPaint.fill(c, layout.confirm, 0xFF62566A);
            }
            if (cancelHot || hot) {
                Rect r = hot ? layout.confirm : layout.cancel;
                c.fill(r.x() + 5, r.bottom() - 2, r.right() - 5, r.bottom() - 1, hot ? GOLD : INK);
            }
        });
        paint.title(c, title, 56, centerY - 8);
        if (seconds > 0) {
            int tx = layout.frame.w() - 15 - time.width();
            ProphetPaint.mark(c, seconds <= 10 ? Mark.WARNING : Mark.TIME, tx - 20, centerY - 8);
            paint.text(c, time, tx, centerY - 4, seconds <= 10 ? ALERT : GOLD);
        }
        paint.text(c, victims, list.x() + 4, list.y() - 12, GOLD);
        paint.text(c, heading, grid.x() + 2, grid.y() - 12, INK);
        if (victim == null) {
            ProphetPaint.mark(c, Mark.CLOSED_EYE, grid.right() - 16, grid.y() - 16);
        }
        int bottom = layout.frame.h() - 22;
        ProphetPaint.mark(c, enough ? Mark.COINS : Mark.WARNING, list.x() + 4, bottom - 8);
        paint.text(c, balance, list.x() + 25, bottom - 4, enough ? GOLD : ALERT);
        paint.text(c, hint, grid.x() + 1, grid.bottom() + 4, cause != null && !enough ? RED : INK);
        paint.centered(c, cancel, layout.cancel, INK);
        int spare = layout.confirm.w() - confirm.width();
        if (active && spare >= 30) {
            int quill = layout.confirm.x() + (spare - 20) / 2;
            ProphetPaint.mark(c, Mark.QUILL, quill, bottom - 8);
            paint.text(c, confirm, quill + 20, bottom - 4, GOLD);
        } else {
            paint.centered(c, confirm, layout.confirm, active ? GOLD : CREAM);
        }
    }

    private void drawRows(DrawContext c, int scroll, int hovered) {
        if (rows.length == 0) {
            for (int i = 0; i < empty.size(); i++) {
                c.drawText(font, empty.get(i), layout.list.x() + 4, layout.list.y() + 8 + i * 11, MUTED, false);
            }
            return;
        }
        int first = scroll / Prophecy.ROW_HEIGHT;
        int end = Math.min(rows.length, Math.ceilDiv(scroll + layout.list.h(), Prophecy.ROW_HEIGHT));
        c.enableScissor(clipList.x(), clipList.y(), clipList.right(), clipList.bottom());
        try {
            ProphetPaint.batch(c, () -> {
                scrollbar(c, layout.list, scroll, layout.maxListScroll);
                for (int i = first; i < end; i++) {
                    if (victim == candidates.get(i)) {
                        ProphetPaint.ribbon(c, layout.row(i, scroll), GOLD);
                    } else if (hovered == i && !rows[i].status.solved()) {
                        Rect row = layout.row(i, scroll);
                        ProphetPaint.fill(c, row, ProphetPaint.HOVER);
                        c.fill(row.x(), row.y() + 2, row.x() + 2, row.bottom() - 2, CREAM);
                    }
                }
            });
            for (int i = first; i < end; i++) {
                drawRow(c, layout.row(i, scroll), rows[i], candidates.get(i));
            }
        } finally {
            c.disableScissor();
        }
    }

    private void drawRow(DrawContext c, Rect area, Row row, Candidate candidate) {
        int x = area.x() + Prophecy.NAME_INSET;
        int y = area.y() + 4;
        boolean selected = victim == candidate;
        int detail = switch (row.status) {
            case SOLVED_KILLER, SOLVED_NO_KILLER -> GOLD;
            case PENDING -> selected ? RED : ALERT;
            case UNGUESSED -> selected ? INK : MUTED;
        };
        if (row.status.solved()) {
            c.setShaderColor(0.65F, 0.65F, 0.65F, 1.0F);
        }
        PlayerSkinDrawer.draw(c, skin.apply(candidate.player()), area.x() + 5, y + 1, 16);
        if (row.status.solved()) {
            c.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            ProphetPaint.mark(c, Mark.STAR, area.x() + 11, y + 8);
        }
        paint.text(c, row.name, x, y, selected ? INK : row.status.solved() ? MUTED : CREAM);
        paint.text(c, row.detail, x, y + 10, detail);
    }

    private void drawCauses(DrawContext c, int scroll, int hovered) {
        boolean open = victim != null && !ProphetProphecyClientRules.status(record).solved();
        c.enableScissor(clipGrid.x(), clipGrid.y(), clipGrid.right(), clipGrid.bottom());
        try {
            ProphetPaint.batch(c, () -> {
                scrollbar(c, layout.grid, scroll, layout.maxGridScroll);
                for (int i = 0; i < GROUPS.length; i++) {
                    Rect cell = layout.cell(i, scroll);
                    boolean selectable = ProphetProphecyClientRules.isCauseSelectable(open, record, GROUPS[i]);
                    if (selectable && cause == GROUPS[i]) {
                        ProphetPaint.ribbon(c, cell, GOLD);
                    } else if (selectable && hovered == i) {
                        ProphetPaint.fill(c, cell, 0xFFF2DCB2);
                        c.fill(cell.x(), cell.y() + 2, cell.x() + 2, cell.bottom() - 2, INK);
                    }
                    c.fill(cell.x() + 1, cell.bottom() - 1, cell.right(), cell.bottom(), RULE);
                }
            });
            for (int i = 0; i < GROUPS.length; i++) {
                Rect cell = layout.cell(i, scroll);
                int y = cell.y() + cell.h() / 2;
                boolean excluded = ProphetProphecyClientRules.isExcluded(record, GROUPS[i]);
                int x = cell.x() + Prophecy.LABEL_INSET;
                ProphetPaint.symbol(c, i, excluded || !open ? 1 : 0, cell.x() + 3, y - 8);
                List<OrderedText> label = excluded ? causes[i].crossed : causes[i].lines;
                int top = label.size() == 1 ? y - 4 : y - 9;
                for (int j = 0; j < label.size(); j++) {
                    c.drawText(font, label.get(j), x, top + j * 9, excluded ? RED : open ? INK : DIM, false);
                }
                if (cell.right() - x - causes[i].width() >= 15) {
                    if (excluded) {
                        ProphetPaint.mark(c, Mark.CROSS, cell.right() - 16, y - 8);
                    } else if (open && cause == GROUPS[i]) {
                        ProphetPaint.mark(c, Mark.CHECK, cell.right() - 16, y - 8);
                    }
                }
            }
        } finally {
            c.disableScissor();
        }
    }

    private static void scrollbar(DrawContext c, Rect area, int scroll, int maxScroll) {
        if (maxScroll > 0) {
            Rect thumb = Prophecy.thumb(area, scroll, maxScroll);
            c.fill(thumb.x() + 1, area.y(), thumb.right() - 1, area.bottom(), 0xFF806985);
            ProphetPaint.fill(c, thumb, 0xFFFFAB93);
        }
    }
}
