package dev.caecorthus.sparkdlc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Line;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Member;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Status;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Frame;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Rect;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Spec;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Kind;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Row;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Section;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectChatC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Mate;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * The opening screen of the self-select mode, as pure rules (no client class is loaded: this runs on the test server):
 * the rows of the list column for every seat and phase and which one is read after each sync, what may be picked, the
 * screen's geometry for small and large windows and short and long offers (nothing overlaps, everything stays on
 * screen, a click lands on the row drawn there), the faction roster, the chat log (plain text, wrapping, limits), long
 * names cut with an ellipsis, and that every text the screen shows exists in both languages with the arguments it
 * passes. What the screen draws with these (the painting itself) is not covered here.
 * 自选模式的开局界面，以纯规则测试（不加载任何客户端类：运行在测试服务端上）：各分组各阶段列表栏的行及每次同步后阅读哪一行、
 * 哪些可以选、大小窗口与长短名单下的界面几何（互不重叠、不出屏幕、点击落在画在那里的行上）、阵营名单、聊天记录（纯文本、换行、
 * 上限）、过长名字以省略号截断，以及界面显示的每条文字在两种语言中都存在且参数个数一致。界面据此进行的绘制本身不在此覆盖。
 */
public final class SelfSelectClientGameTest implements FabricGameTest {
    private static final String KEY = "screen.sparkdlc.self_select.";
    private static final Identifier CIVILIAN = Identifier.of("wathe", "civilian");
    private static final Identifier UNDERCOVER = Identifier.of("noellesroles", "undercover");
    private static final Identifier KILLER = Identifier.of("wathe", "killer");
    private static final Identifier NINJA = Identifier.of("sparkdlc", "ninja");
    private static final Identifier BOMBER = Identifier.of("sparkdlc", "bomber");
    private static final Identifier GRAND_WITCH = Identifier.of("sparkdlc", "grand_witch");
    private static final Identifier ABYSS = Identifier.of("sparkdlc", "abyss_listener");
    private static final Identifier ACCOMPLICE = Identifier.of("sparkdlc", "accomplice");
    private static final Identifier BEWITCHED = Identifier.of("sparkdlc", "bewitched");
    private static final Identifier TRAIT_A = Identifier.of("sparkdlc", "seasoned");
    private static final Identifier TRAIT_B = Identifier.of("sparkdlc", "conscience");

    /** A fake font: 6 px for a Latin glyph, 9 px for anything wider. / 假字体：拉丁字符 6 像素，其余 9 像素。 */
    private static final ToIntFunction<String> FONT = text -> text.codePoints().map(c -> c < 0x2E80 ? 6 : 9).sum();

    private static View viewer(Identifier role, List<Identifier> traits, List<Identifier> killerOptions) {
        return new View(Seat.VIEWER, List.of(), -1, role, null, traits, List.of(), killerOptions);
    }

    private static View picker(Seat seat, List<Identifier> options, int choice, List<Mate> mates) {
        return new View(seat, options, choice, null, null, List.of(), mates, List.of());
    }

    private static View drawn(Seat seat, List<Identifier> options, int choice, Identifier role, Identifier startsAs,
                              List<Identifier> traits, List<Mate> mates) {
        return new View(seat, options, choice, role, startsAs, traits, mates, List.of());
    }

    private static List<Kind> kinds(List<Row> rows) {
        return rows.stream().map(Row::kind).toList();
    }

    // ---- Rows / 列表行 ----

    /**
     * A viewer reads their role and one tab per trait in both phases; the Undercover also gets the killers' offer; a
     * player the opening does not concern has no rows.
     * 观看者在两个阶段都阅读自己的身份，每个词条一个标签；卧底还能看到杀手的可选名单；与开局阶段无关的玩家没有任何行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aViewerReadsTheirRoleAndTraits(TestContext context) {
        check(SelfSelectTabs.rows(View.NONE, Phase.CHOOSING).isEmpty(), "a player outside the opening has no rows");
        check(SelfSelectTabs.select(List.of(), null, View.NONE, Phase.CHOOSING) == -1, "and nothing is selected");

        View civilian = viewer(CIVILIAN, List.of(TRAIT_A, TRAIT_B, TRAIT_A), List.of());
        for (Phase phase : new Phase[]{Phase.CHOOSING, Phase.READING}) {
            List<Row> rows = SelfSelectTabs.rows(civilian, phase);
            check(kinds(rows).equals(List.of(Kind.HEADER, Kind.ROLE, Kind.HEADER, Kind.TRAIT, Kind.TRAIT)),
                    "a viewer in " + phase + ": role, then one tab per trait (a repeated trait once): " + kinds(rows));
            check(rows.get(0).section() == Section.YOUR_ROLE && rows.get(2).section() == Section.YOUR_TRAITS,
                    "captioned as the role and the traits");
            check(CIVILIAN.equals(rows.get(1).id()) && TRAIT_A.equals(rows.get(3).id())
                    && TRAIT_B.equals(rows.get(4).id()) && rows.get(3).trait() && !rows.get(1).trait(),
                    "the rows name the role and the traits in order");
            check(SelfSelectTabs.select(rows, null, civilian, phase) == 1, "the role is read first");
            check(!SelfSelectTabs.picking(civilian, phase), "a viewer never picks");
            check(rows.stream().noneMatch(row -> SelfSelectTabs.canPick(civilian, phase, row)),
                    "no row of a viewer can be picked");
        }
        check(kinds(SelfSelectTabs.rows(viewer(CIVILIAN, List.of(), List.of()), Phase.READING))
                .equals(List.of(Kind.HEADER, Kind.ROLE)), "no trait section without traits");

        View undercover = viewer(UNDERCOVER, List.of(TRAIT_A), List.of(NINJA, BOMBER, KILLER));
        List<Row> rows = SelfSelectTabs.rows(undercover, Phase.CHOOSING);
        check(kinds(rows).equals(List.of(Kind.HEADER, Kind.ROLE, Kind.HEADER, Kind.TRAIT, Kind.HEADER,
                Kind.KILLER_OPTION, Kind.KILLER_OPTION, Kind.KILLER_OPTION)), "the Undercover: " + kinds(rows));
        check(rows.get(4).section() == Section.KILLER_OPTIONS && KILLER.equals(rows.get(7).id()),
                "the killers' offer is listed under its own caption, in the server's order");
        check(rows.stream().noneMatch(row -> SelfSelectTabs.canPick(undercover, Phase.CHOOSING, row)),
                "the Undercover reads the killers' offer but picks nothing");
        context.complete();
    }

    /**
     * A picker sees the offer while picks are open and may pick any offered role but the one already held; reading a
     * row is never a pick.
     * 选择开放期间自选者看到可选名单，可以选除已选之外的任何可选身份；阅读某行从不等于选择。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPickerSeesTheOfferWhilePicksAreOpen(TestContext context) {
        List<Identifier> offer = List.of(NINJA, BOMBER, KILLER);
        View fresh = picker(Seat.KILLER, offer, -1, List.of());
        List<Row> rows = SelfSelectTabs.rows(fresh, Phase.CHOOSING);
        check(kinds(rows).equals(List.of(Kind.HEADER, Kind.OPTION, Kind.OPTION, Kind.OPTION)),
                "one row per offered role: " + kinds(rows));
        check(rows.get(0).section() == Section.OPTIONS && rows.get(1).option() == 0 && rows.get(3).option() == 2
                && KILLER.equals(rows.get(3).id()), "rows carry the option index the server expects");
        check(SelfSelectTabs.picking(fresh, Phase.CHOOSING) && !SelfSelectTabs.picking(fresh, Phase.READING)
                && !SelfSelectTabs.picking(fresh, Phase.READY), "picks are open in CHOOSING only");
        check(SelfSelectTabs.select(rows, null, fresh, Phase.CHOOSING) == 1, "the first option is read first");
        check(SelfSelectTabs.choice(fresh) == null, "nothing is picked yet");
        check(!SelfSelectTabs.canPick(fresh, Phase.CHOOSING, rows.get(0)) && !SelfSelectTabs.canPick(fresh,
                Phase.CHOOSING, null), "a caption or no row cannot be picked");
        for (int i = 1; i < rows.size(); i++) {
            check(SelfSelectTabs.canPick(fresh, Phase.CHOOSING, rows.get(i))
                    && !SelfSelectTabs.picked(fresh, Phase.CHOOSING, rows.get(i)), "every option can be picked");
            check(!SelfSelectTabs.canPick(fresh, Phase.READING, rows.get(i)), "but not once picks are closed");
        }

        View chosen = picker(Seat.KILLER, offer, 2, List.of());
        List<Row> chosenRows = SelfSelectTabs.rows(chosen, Phase.CHOOSING);
        check(SelfSelectTabs.select(chosenRows, null, chosen, Phase.CHOOSING) == 3,
                "a screen opened later starts on the pick the server holds");
        check(SelfSelectTabs.select(chosenRows, rows.get(1), chosen, Phase.CHOOSING) == 1,
                "a pick does not move the row being read");
        check(SelfSelectTabs.picked(chosen, Phase.CHOOSING, chosenRows.get(3))
                && !SelfSelectTabs.canPick(chosen, Phase.CHOOSING, chosenRows.get(3))
                && SelfSelectTabs.canPick(chosen, Phase.CHOOSING, chosenRows.get(1)),
                "the held pick is marked and cannot be sent again; another role can still be picked");
        check(KILLER.equals(SelfSelectTabs.choice(chosen)), "the held pick resolves to its role");
        check(SelfSelectTabs.choice(picker(Seat.KILLER, offer, 7, List.of())) == null,
                "a pick outside the offer is no pick");
        context.complete();
    }

    /**
     * The draw replaces the offer by the final role and selects it; a witch who starts as the Bewitched gets a second
     * tab for it; a re-deal keeps the row being read when it is still offered.
     * 抽签把可选名单换成最终身份并选中它；以魔化使开局的魔女多一个开局身份标签；重新发牌后正在阅读的行若仍在名单中则保持选中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDrawAndARedealMoveTheSelection(TestContext context) {
        List<Identifier> offer = List.of(NINJA, BOMBER, KILLER);
        View choosing = picker(Seat.KILLER, offer, 0, List.of());
        List<Row> before = SelfSelectTabs.rows(choosing, Phase.CHOOSING);
        Row reading = before.get(2);

        View killer = drawn(Seat.KILLER, offer, 0, BOMBER, null, List.of(TRAIT_A), List.of());
        List<Row> after = SelfSelectTabs.rows(killer, Phase.READING);
        check(kinds(after).equals(List.of(Kind.HEADER, Kind.ROLE, Kind.HEADER, Kind.TRAIT)),
                "after the draw: the final role, then the traits: " + kinds(after));
        check(SelfSelectTabs.select(after, reading, killer, Phase.READING) == 1 && BOMBER.equals(after.get(1).id()),
                "the final role is selected although the same role was being read as an option");
        check(SelfSelectTabs.select(after, after.get(3), killer, Phase.READING) == 3,
                "a trait being read stays selected through later syncs");

        View witch = drawn(Seat.WITCH, List.of(GRAND_WITCH, ABYSS, ACCOMPLICE), 1, ABYSS, BEWITCHED, List.of(),
                List.of());
        List<Row> witchRows = SelfSelectTabs.rows(witch, Phase.READING);
        check(kinds(witchRows).equals(List.of(Kind.HEADER, Kind.ROLE, Kind.STARTS_AS)),
                "a witch who starts as the Bewitched sees both: " + kinds(witchRows));
        check(ABYSS.equals(witchRows.get(1).id()) && BEWITCHED.equals(witchRows.get(2).id())
                && SelfSelectTabs.select(witchRows, null, witch, Phase.READING) == 1,
                "the picked role first and selected, the starting role second");
        View grand = drawn(Seat.WITCH, List.of(GRAND_WITCH, ACCOMPLICE), 0, GRAND_WITCH, GRAND_WITCH, List.of(),
                List.of());
        check(kinds(SelfSelectTabs.rows(grand, Phase.READING)).equals(List.of(Kind.HEADER, Kind.ROLE)),
                "no second tab when the starting role is the role");

        View late = picker(Seat.KILLER, offer, 1, List.of());
        List<Row> lateRows = SelfSelectTabs.rows(late, Phase.READING);
        check(kinds(lateRows).equals(List.of(Kind.HEADER, Kind.OPTION, Kind.OPTION, Kind.OPTION))
                && lateRows.stream().noneMatch(row -> SelfSelectTabs.canPick(late, Phase.READING, row)),
                "READING without a final role yet keeps the offer readable, with nothing to pick");

        // A re-deal: the offer changes while the screen is up. / 重新发牌：界面打开期间可选名单变化。
        View redealt = picker(Seat.KILLER, List.of(KILLER, BOMBER), -1, List.of());
        List<Row> redealtRows = SelfSelectTabs.rows(redealt, Phase.CHOOSING);
        check(SelfSelectTabs.select(redealtRows, reading, redealt, Phase.CHOOSING) == 2,
                "the role being read is followed to its new place in the offer");
        check(SelfSelectTabs.select(redealtRows, before.get(1), redealt, Phase.CHOOSING) == 1,
                "a role no longer offered falls back to the first option");

        List<Row> stepped = SelfSelectTabs.rows(viewer(CIVILIAN, List.of(TRAIT_A), List.of()), Phase.READING);
        check(SelfSelectTabs.step(stepped, 1, 1) == 3 && SelfSelectTabs.step(stepped, 3, -1) == 1,
                "the arrow keys skip captions");
        check(SelfSelectTabs.step(stepped, 3, 1) == 3 && SelfSelectTabs.step(stepped, 1, -1) == 1,
                "and stay put at either end");
        check(SelfSelectTabs.step(stepped, -1, 1) == 1 && SelfSelectTabs.step(stepped, -1, -1) == 3
                && SelfSelectTabs.step(List.of(), -1, 1) == -1, "from nothing: the first or the last row");
        context.complete();
    }

    // ---- Geometry / 几何 ----

    /**
     * For small and large windows, short and long offers, with and without the pick button and the faction column:
     * every box is on screen and has a size, the columns do not overlap, each column's parts stay inside it without
     * overlapping, the guide keeps a readable measure, and a click on a visible row finds that row.
     * 对大小窗口、长短名单、有无“选这个”按钮与阵营栏的各种组合：每个区域都在屏幕内且有大小，各栏互不重叠，栏内各部分不出栏也
     * 互不重叠，指南保持可读的版心宽度，点击可见的行能找到该行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLayoutNeverOverlapsAndStaysOnScreen(TestContext context) {
        int[][] windows = {{427, 240}, {854, 480}, {1280, 720}, {1920, 1080}, {640, 360}, {480, 270}, {3840, 2160}};
        int[] offers = {2, 5, 12};
        for (int[] window : windows) {
            for (int options : offers) {
                for (boolean picking : new boolean[]{false, true}) {
                    for (boolean faction : new boolean[]{false, true}) {
                        for (int noteLines : new int[]{0, 2, 3}) {
                            int members = faction ? (options == 12 ? 8 : 3) : 0;
                            Spec spec = new Spec(window[0], window[1], picking, faction, noteLines, members);
                            checkFrame(spec, 1 + options, members);
                        }
                    }
                }
            }
        }
        // The block is capped on a huge window, so a line of the guide stays readable. / 大窗口下整体有上限，指南的一行保持可读。
        Frame huge = SelfSelectLayout.frame(new Spec(3840, 2160, true, false, 2, 0));
        check(huge.measure() <= 520 && huge.bounds().height() <= 720, "capped on a huge window: " + huge.bounds());
        Rect bounds = huge.bounds();
        check(Math.abs(bounds.x() - (3840 - bounds.right())) <= 1 && Math.abs(bounds.y() - (2160 - bounds.bottom())) <= 1,
                "and centred");
        // The note never changes the columns, so picking (which swaps the note) moves nothing sideways.
        // 说明不影响各栏宽度，因此选择（会更换说明）不会让任何东西左右移动。
        Frame plain = SelfSelectLayout.frame(new Spec(854, 480, true, true, 0, 3));
        Frame noted = SelfSelectLayout.frame(new Spec(854, 480, true, true, 3, 3));
        check(plain.column().equals(noted.column()) && plain.reader().equals(noted.reader())
                && plain.listView().width() == noted.listView().width() && plain.pickButton().width()
                == noted.pickButton().width(), "the note changes no width");
        // A window too small to use still yields boxes with a size (nothing is drawn with a negative width).
        // 小到无法使用的窗口仍给出有大小的区域（不会以负宽度绘制）。
        for (int[] tiny : new int[][]{{200, 120}, {120, 60}, {40, 30}, {1, 1}}) {
            Frame frame = SelfSelectLayout.frame(new Spec(tiny[0], tiny[1], true, true, 3, 4));
            for (Rect rect : new Rect[]{frame.column(), frame.listView(), frame.reader(), frame.sheet(),
                    frame.faction(), frame.chatLog(), frame.chatInput()}) {
                check(rect.width() >= 1 && rect.height() >= 1, "a tiny window " + tiny[0] + "x" + tiny[1] + ": " + rect);
            }
            check(frame.measure() >= 24, "the measure keeps its floor");
        }
        context.complete();
    }

    private static void checkFrame(Spec spec, int rows, int members) {
        String at = " at " + spec;
        Frame frame = SelfSelectLayout.frame(spec);
        Rect screen = new Rect(0, 0, spec.width(), spec.height());
        check(frame.bounds().inside(screen), "the block is on screen" + at);

        List<Rect> columns = new ArrayList<>(List.of(frame.header(), frame.column(), frame.reader()));
        if (spec.faction()) {
            check(frame.faction() != null && frame.roster() != null && frame.rosterLabel() != null
                    && frame.chatLabel() != null && frame.chatLog() != null && frame.chatInput() != null,
                    "a seat that talks has the faction column" + at);
            columns.add(frame.faction());
        } else {
            check(frame.faction() == null && frame.roster() == null && frame.chatLog() == null
                    && frame.chatInput() == null, "no faction column for a seat that does not talk" + at);
        }
        disjointInside(columns, frame.bounds(), "the header and the columns", at);
        check(frame.column().y() == frame.reader().y() && frame.column().height() == frame.reader().height(),
                "the columns share one height" + at);
        check(frame.header().height() == SelfSelectLayout.HEADER, "the header has its full height" + at);

        // The list column. / 列表栏。
        List<Rect> listParts = new ArrayList<>(List.of(frame.listView()));
        check((frame.pickButton() != null) == spec.picking(), "the pick button exists exactly while picking" + at);
        if (frame.pickButton() != null) {
            listParts.add(frame.pickButton());
            check(frame.pickButton().height() == SelfSelectLayout.BUTTON, "the pick button keeps its height" + at);
        }
        check(frame.noteLines() == spec.noteLines(), "every asked note line fits these windows" + at);
        check((frame.note() != null) == (spec.noteLines() > 0), "the note exists exactly when asked for" + at);
        if (frame.note() != null) {
            listParts.add(frame.note());
            check(frame.note().height() == frame.noteLines() * SelfSelectLayout.LINE, "the note fits its lines" + at);
        }
        disjointInside(listParts, frame.column(), "the list, the button and the note", at);
        check(frame.listView().height() >= 4 * SelfSelectLayout.ROW, "at least four rows show at once" + at);
        check(frame.listView().width() >= 60, "a row has room for a name" + at);

        // Rows: stacked without gaps, clipped to the view, and found again by a click. / 各行：紧密排列、裁剪在视口内，点击能找回。
        int maxScroll = SelfSelectLayout.maxListScroll(frame, rows);
        check(maxScroll == Math.max(0, rows * SelfSelectLayout.ROW - frame.listView().height()), "the list scroll" + at);
        for (int scroll : new int[]{0, maxScroll / 2, maxScroll}) {
            Rect previous = null;
            for (int i = 0; i < rows; i++) {
                Rect row = SelfSelectLayout.row(frame, i, scroll);
                check(previous == null || (row.y() == previous.bottom() && !row.intersects(previous)),
                        "rows are stacked" + at);
                previous = row;
                Rect visible = row.clip(frame.listView());
                if (visible == null) {
                    continue;
                }
                check(visible.inside(frame.listView()), "a row is drawn inside the list view" + at);
                int cx = visible.x() + visible.width() / 2;
                int cy = visible.y() + visible.height() / 2;
                check(SelfSelectLayout.rowAt(frame, rows, scroll, cx, cy) == i, "a click on row " + i + " finds it" + at);
                check(SelfSelectLayout.rowAt(frame, rows, scroll, visible.x(), visible.y()) == i
                        && SelfSelectLayout.rowAt(frame, rows, scroll, visible.right() - 1, visible.bottom() - 1) == i,
                        "also at its corners" + at);
            }
            if (frame.pickButton() != null) {
                Rect button = frame.pickButton();
                check(SelfSelectLayout.rowAt(frame, rows, scroll, button.x() + 2, button.y() + 2) == -1,
                        "the pick button is no row" + at);
            }
            check(SelfSelectLayout.rowAt(frame, rows, scroll, frame.listView().x() - 1, frame.listView().y()) == -1
                    && SelfSelectLayout.rowAt(frame, rows, scroll, frame.listView().x(), frame.listView().bottom()) == -1,
                    "outside the list view is no row" + at);
        }
        for (int i = 0; i < rows; i++) {
            int revealed = SelfSelectLayout.reveal(frame, rows, i, i % 2 == 0 ? 0 : maxScroll);
            Rect row = SelfSelectLayout.row(frame, i, revealed);
            check(revealed >= 0 && revealed <= maxScroll && row.inside(frame.listView()),
                    "the arrow keys bring row " + i + " wholly into view" + at);
        }
        check(SelfSelectLayout.reveal(frame, rows, 0, 0) == 0, "a visible row does not move the list" + at);

        // The reader. / 阅读栏。
        check(frame.sheet().inside(frame.reader()) && frame.sheet().width() < frame.reader().width(),
                "the sheet lies inside the reader panel" + at);
        check(frame.reader().width() >= SelfSelectLayout.MIN_READER_WIDTH,
                "the reader keeps a readable width: " + frame.reader().width() + at);
        check(frame.measure() == frame.sheet().width() - SelfSelectLayout.SHEET_MARGINS && frame.measure() >= 110,
                "the guide's measure: " + frame.measure() + at);
        check(frame.sheet().height() >= 150, "the sheet shows a good part of a page" + at);

        if (!spec.faction()) {
            return;
        }
        // The faction column. / 阵营栏。
        disjointInside(List.of(frame.rosterLabel(), frame.roster(), frame.chatLabel(), frame.chatLog(),
                frame.chatInput()), frame.faction(), "the parts of the faction column", at);
        check(frame.chatInput().height() == SelfSelectLayout.INPUT && frame.chatInput().width() >= 80,
                "the input line has room to type" + at);
        check(SelfSelectLayout.chatLines(frame) >= 3 && SelfSelectLayout.chatLines(frame) * SelfSelectLayout.LINE
                <= frame.chatLog().height(), "the log shows at least three whole lines" + at);
        check(frame.roster().height() >= Math.min(members, 2) * SelfSelectLayout.MEMBER_ROW,
                "the roster shows at least two members" + at);
        int rosterScroll = SelfSelectLayout.maxRosterScroll(frame, members);
        check(rosterScroll == Math.max(0, members * SelfSelectLayout.MEMBER_ROW - frame.roster().height()),
                "the roster scroll" + at);
        Rect last = SelfSelectLayout.member(frame, members - 1, rosterScroll);
        check(last.inside(frame.roster()), "the last member can be scrolled into view" + at);
        check(SelfSelectLayout.maxChatScroll(frame, 0) == 0 && SelfSelectLayout.maxChatScroll(frame,
                SelfSelectLayout.chatLines(frame) + 4) == 4, "the chat scrolls back by the lines that do not fit" + at);
    }

    private static void disjointInside(List<Rect> rects, Rect outer, String what, String at) {
        for (int i = 0; i < rects.size(); i++) {
            Rect rect = rects.get(i);
            check(rect.width() > 0 && rect.height() > 0, what + ": " + rect + " has a size" + at);
            check(rect.inside(outer), what + ": " + rect + " stays inside " + outer + at);
            for (int j = i + 1; j < rects.size(); j++) {
                check(!rect.intersects(rects.get(j)), what + ": " + rect + " overlaps " + rects.get(j) + at);
            }
        }
    }

    // ---- Roster and chat / 名单与聊天 ----

    /**
     * The roster shows each member's live pick while picks are open and their role once known, marks the local player
     * and keeps the server's order.
     * 名单在选择开放期间显示每名成员当前的选择，身份已知后显示身份，标出本地玩家，并保持服务端顺序。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRosterShowsPicksThenRoles(TestContext context) {
        UUID self = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID locked = UUID.randomUUID();
        List<Identifier> offer = List.of(GRAND_WITCH, ABYSS, ACCOMPLICE);
        List<Mate> mates = List.of(new Mate(other, "Alex", 1, null), new Mate(self, "Steve", -1, null),
                new Mate(locked, "Lo\u00A7cck\ned", -1, GRAND_WITCH), new Mate(UUID.randomUUID(), "", 9, null));
        List<Member> choosing = SelfSelectChatLog.roster(picker(Seat.WITCH, offer, -1, mates), Phase.CHOOSING, self);
        check(choosing.size() == 4 && choosing.get(0).name().equals("Alex") && !choosing.get(0).self()
                && choosing.get(0).status() == Status.PICKING && ABYSS.equals(choosing.get(0).role()),
                "a mate's live pick resolves to the offered role");
        check(choosing.get(1).self() && choosing.get(1).status() == Status.NOT_PICKED && choosing.get(1).role() == null,
                "the local player is marked; no pick yet");
        check(choosing.get(2).status() == Status.FINAL && GRAND_WITCH.equals(choosing.get(2).role())
                && choosing.get(2).name().equals("Locked"),
                "a member whose role is known shows it, and a name is plain text: " + choosing.get(2).name());
        check(choosing.get(3).status() == Status.NOT_PICKED && choosing.get(3).name().equals("?"),
                "a pick outside the offer is no pick; an empty name still shows something");

        List<Mate> done = List.of(new Mate(other, "Alex", 1, ABYSS), new Mate(self, "Steve", -1, null));
        List<Member> reading = SelfSelectChatLog.roster(drawn(Seat.WITCH, offer, -1, ACCOMPLICE, BEWITCHED,
                List.of(), done), Phase.READING, self);
        check(reading.get(0).status() == Status.FINAL && ABYSS.equals(reading.get(0).role()),
                "after the draw a mate shows the final role");
        check(reading.get(1).status() == Status.UNKNOWN, "a mate without a role after the draw shows nothing made up");
        check(SelfSelectChatLog.roster(picker(Seat.KILLER, List.of(NINJA, KILLER), 0, List.of()), Phase.CHOOSING,
                self).isEmpty(), "a killer has no roster");
        context.complete();
    }

    /**
     * Chat lines are plain text: nothing from the payload is read as formatting; the log wraps to its width, marks
     * the name prefix, drops empty lines and keeps only the newest lines.
     * 聊天行是纯文本：来自数据包的内容都不当作格式解读；记录按宽度换行、标出名字前缀、丢弃空行，并只保留最新的若干行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theChatLogIsPlainWrappedAndBounded(TestContext context) {
        UUID self = UUID.randomUUID();
        check(SelfSelectChatLog.clean("\u00A7cred\u00A7r \u00A7kx\u00A7", 256).equals("red x"),
                "formatting codes are dropped whole: " + SelfSelectChatLog.clean("\u00A7cred\u00A7r \u00A7kx\u00A7", 256));
        check(SelfSelectChatLog.clean("a\nb\tc\u0000d\u007Fe\u200Ef\u2028g", 256).equals("abcdefg"),
                "control, line-break and invisible direction characters are dropped");
        check(SelfSelectChatLog.clean(null, 8).isEmpty() && SelfSelectChatLog.clean("abcdef", 4).equals("abcd"),
                "null is empty; the cut is by length");
        check(SelfSelectChatLog.clean("ab\uD83D\uDE00cd", 3).equals("ab"), "a cut never splits a surrogate pair");
        check(SelfSelectChatLog.clean("ab\uD83D\uDE00cd", 4).equals("ab\uD83D\uDE00"), "and keeps a whole one");

        check(SelfSelectChatLog.outgoing("   ").isEmpty() && SelfSelectChatLog.outgoing("").isEmpty()
                && SelfSelectChatLog.outgoing("\u00A7\n").isEmpty(), "an empty line is not sent");
        check(SelfSelectChatLog.outgoing("  hi there ").equals("hi there"), "a sent line is trimmed");
        check(SelfSelectChatLog.outgoing("x".repeat(400)).length() == SelfSelectChatC2SPayload.MAX_CHARS,
                "a sent line is cut to the wire limit");

        SelfSelectChatLog log = new SelfSelectChatLog();
        log.add(UUID.randomUUID(), "Alex", "   ", self);
        log.add(UUID.randomUUID(), "Alex", "\u00A7c", self);
        check(log.messages().isEmpty() && log.revision() == 0, "a line with no text is ignored");
        log.add(UUID.randomUUID(), "Al\u00A7lex", "{\"translate\":\"chat.type.text\"} %s \u00A7lbold", self);
        check(log.messages().size() == 1 && log.messages().get(0).name().equals("Alex")
                && log.messages().get(0).text().equals("{\"translate\":\"chat.type.text\"} %s bold")
                && !log.messages().get(0).self(),
                "JSON and placeholders arrive as the characters they are, codes are gone: " + log.messages());
        log.add(self, "Steve", "hello", self);
        check(log.messages().get(1).self(), "the local player's own line is marked");
        log.add(null, "", "x", self);
        check(log.messages().get(2).name().equals("?") && !log.messages().get(2).self(), "a nameless line still shows");
        check(log.messages().get(0).name().length() <= SelfSelectChatLog.MAX_NAME, "names are bounded");
        log.add(UUID.randomUUID(), "N".repeat(64), "y", self);
        check(log.messages().get(3).name().length() == SelfSelectChatLog.MAX_NAME, "a long name is cut");

        // Wrapping. / 换行。
        for (int width : new int[]{60, 104, 200}) {
            List<Line> lines = log.lines(width, FONT);
            check(lines == log.lines(width, FONT), "the wrap is cached while nothing changes");
            int names = 0;
            for (Line line : lines) {
                check(FONT.applyAsInt(line.text()) <= width || line.text().codePointCount(0, line.text().length()) == 1,
                        "a chat line fits " + width + ": '" + line.text() + "'");
                check(!line.text().isEmpty() && line.nameChars() >= 0 && line.nameChars() <= line.text().length(),
                        "the name prefix lies inside its line");
                if (line.nameChars() > 0) {
                    names++;
                }
            }
            check(names >= log.messages().size(), "every message starts with its name at width " + width);
        }
        List<Line> wide = log.lines(10_000, FONT);
        check(wide.size() == 4 && wide.get(1).text().equals("Steve: hello") && wide.get(1).nameChars() == 7
                && wide.get(1).self(), "an unwrapped line is 'name: text' with the prefix marked: " + wide.get(1));

        check(SelfSelectChatLog.wrap("aaa bbb ccc", 42, FONT).equals(List.of("aaa bbb", "ccc")),
                "Latin text breaks at a space, which is dropped: " + SelfSelectChatLog.wrap("aaa bbb ccc", 42, FONT));
        check(SelfSelectChatLog.wrap("aaaaaaaaaa", 24, FONT).equals(List.of("aaaa", "aaaa", "aa")),
                "a long word breaks where it must");
        check(SelfSelectChatLog.wrap("你好世界你好", 30, FONT)
                .equals(List.of("你好世", "界你好")), "CJK text breaks anywhere");
        check(SelfSelectChatLog.wrap("ab", 1, FONT).equals(List.of("a", "b")) && SelfSelectChatLog.wrap("", 50, FONT)
                .equals(List.of("")), "every line holds at least one character, whatever the width");
        check(SelfSelectChatLog.wrap("aaaa bbbbbbbb", 48, FONT).equals(List.of("aaaa", "bbbbbbbb")),
                "a word that fits a line of its own is not split");
        String text = "the quick brown fox 跳过了那只懒狗 and ran away";
        check(String.join(" ", SelfSelectChatLog.wrap(text, 70, FONT)).replace(" ", "")
                .equals(text.replace(" ", "")), "wrapping loses no character but the spaces it breaks at");

        // The bound. / 上限。
        for (int i = 0; i < SelfSelectChatLog.MAX_MESSAGES + 20; i++) {
            log.add(self, "Steve", "line " + i, self);
        }
        check(log.messages().size() == SelfSelectChatLog.MAX_MESSAGES
                && log.messages().get(SelfSelectChatLog.MAX_MESSAGES - 1).text()
                .equals("line " + (SelfSelectChatLog.MAX_MESSAGES + 19)), "only the newest lines are kept");
        int revision = log.revision();
        log.clear();
        check(log.messages().isEmpty() && log.revision() != revision && log.lines(104, FONT).isEmpty(),
                "the log is emptied when the opening ends");
        context.complete();
    }

    /**
     * A name too long for its place is cut with an ellipsis and fits; one that fits is left alone. Checked with long
     * role names of both languages at the narrowest row.
     * 放不下的名字以省略号截断后能放下；放得下的保持原样。用两种语言的长身份名在最窄的行上检查。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void longNamesAreCutWithAnEllipsis(TestContext context) {
        Frame narrow = SelfSelectLayout.frame(new Spec(427, 240, true, true, 2, 3));
        // A row's name starts 14 px in and ends 3 px before the row's right edge. / 行内名字自左 14 像素起，止于行右缘前 3 像素。
        int room = narrow.listView().width() - 17;
        for (String name : new String[]{"Scarlet Devil Mansion's Head Maid Sakuya Izayoi", "Schr\u00F6dinger's Cat",
                "红魔馆的女仆长十六夜咲夜大小姐",
                "薛定谔之猫", "Killer", "杀手"}) {
            String shown = SelfSelectChatLog.ellipsize(name, room, FONT);
            check(FONT.applyAsInt(shown) <= room, "'" + shown + "' fits " + room + " px");
            if (FONT.applyAsInt(name) <= room) {
                check(shown.equals(name), "a name that fits is left alone: " + name);
            } else {
                check(shown.endsWith("\u2026") && !shown.endsWith(" \u2026")
                        && name.startsWith(shown.substring(0, shown.length() - 1)),
                        "a cut name keeps its start and ends with an ellipsis: " + shown);
                check(FONT.applyAsInt(shown) > room - 16, "and uses the room it has: " + shown);
            }
        }
        check(SelfSelectChatLog.ellipsize("Team Jiahao", 0, FONT).equals("\u2026"), "no room leaves the ellipsis alone");
        context.complete();
    }

    // ---- Texts / 文字 ----

    /**
     * Every text the screen shows exists in both languages with the arguments the screen passes, including one seat
     * name per seat that picks and one caption per section.
     * 界面显示的每条文字在两种语言中都存在且参数个数与界面传入的一致，包括每个可自选分组的名称与每个分组标题。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyTextExistsInBothLanguages(TestContext context) {
        for (String language : new String[]{"zh_cn", "en_us"}) {
            JsonObject lang = lang(language);
            expect(lang, language, "gamemode.sparkdlc.self_select_murder", 0);
            expect(lang, language, KEY + "phase.choosing", 0);
            expect(lang, language, KEY + "phase.reading", 0);
            expect(lang, language, KEY + "countdown", 1);
            for (Seat seat : Seat.values()) {
                if (seat.picks()) {
                    expect(lang, language, KEY + "seat." + seat.name().toLowerCase(java.util.Locale.ROOT), 0);
                }
            }
            for (Section section : Section.values()) {
                expect(lang, language, KEY + "section." + section.name().toLowerCase(java.util.Locale.ROOT), 0);
            }
            expect(lang, language, KEY + "starts_as", 1);
            expect(lang, language, KEY + "pick", 0);
            expect(lang, language, KEY + "picked", 0);
            expect(lang, language, KEY + "picked_chip", 0);
            expect(lang, language, KEY + "hint_unpicked", 0);
            expect(lang, language, KEY + "hint_picked", 0);
            expect(lang, language, KEY + "starts_as_note", 2);
            expect(lang, language, KEY + "roster", 0);
            expect(lang, language, KEY + "you", 0);
            expect(lang, language, KEY + "mate.not_picked", 0);
            expect(lang, language, KEY + "mate.picking", 1);
            expect(lang, language, KEY + "chat", 0);
            expect(lang, language, KEY + "chat.hint", 0);
            expect(lang, language, KEY + "chat.empty", 0);
            expect(lang, language, KEY + "no_guide", 0);
            expect(lang, language, KEY + "waiting", 0);
            // Only seats that pick are named (Conscience killers are viewers, with no seat of their own).
            // 只有可自选的分组有名称（善良杀手是观看者，没有自己的分组）。
            long seats = lang.keySet().stream().filter(key -> key.startsWith(KEY + "seat.")).count();
            check(seats == 3, language + " names " + seats + " seats; three seats pick");
        }
        context.complete();
    }

    private static void expect(JsonObject lang, String language, String key, int arguments) {
        check(lang.has(key), language + " lacks " + key);
        String text = lang.get(key).getAsString();
        check(!text.isBlank(), language + " " + key + " is empty");
        check(placeholders(text) == arguments, language + " " + key + " takes " + arguments + " argument(s)");
    }

    private static JsonObject lang(String language) {
        Path path = FabricLoader.getInstance().getModContainer("sparkdlc").orElseThrow()
                .findPath("assets/sparkdlc/lang/" + language + ".json")
                .orElseThrow(() -> new GameTestException("no lang file " + language));
        try {
            return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException exception) {
            throw new GameTestException("cannot read lang file " + language + ": " + exception);
        }
    }

    /** Counts {@code %s} and positional {@code %n$s} placeholders. / 统计 {@code %s} 与带序号的 {@code %n$s} 占位符。 */
    private static int placeholders(String text) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("%(\\d+\\$)?s").matcher(text);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
