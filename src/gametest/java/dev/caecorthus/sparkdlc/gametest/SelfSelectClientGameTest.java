package dev.caecorthus.sparkdlc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Caption;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Group;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Line;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Member;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.RoleSpan;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectChatLog.Status;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectEmoteLog;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectHeads.Pack;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectInputGuard;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectInputGuard.Deal;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Frame;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Picker;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Rect;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Spec;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectMenuPath;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectMenuPath.Shown;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Kind;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Promotion;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Result;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Row;
import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectTabs.Section;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectChatC2SPayload;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Mate;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Phase;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.Seat;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectEmote;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * The opening screen of the self-select mode, as pure rules (no client class is loaded: this runs on the test server):
 * the rows of the list column for every seat and phase and which one is read after each sync, what may be picked, that
 * a pick is sent only for the button the player saw enabled, which screens the opening covers again and which it
 * leaves alone (the game menu and where the player went from it), the screen's geometry for small and large windows
 * and short and long offers (nothing overlaps, everything stays on screen, a click lands on the row drawn there), the
 * faction roster, the chat log (plain text, wrapping, limits), long names cut with an ellipsis, and that every text
 * the screen shows exists in both languages with the arguments it passes. What the screen draws with these (the
 * painting itself) is not covered here.
 * 自选模式的开局界面，以纯规则测试（不加载任何客户端类：运行在测试服务端上）：各分组各阶段列表栏的行及每次同步后阅读哪一行、
 * 哪些可以选、只有玩家看到为可用的按钮才会发送选择、开局界面会重新盖住哪些界面又放过哪些（游戏菜单以及玩家从它进入的界面）、
 * 大小窗口与长短名单下的界面几何（互不重叠、不出屏幕、点击落在画在那里的行上）、阵营名单、聊天记录（纯文本、换行、上限）、
 * 过长名字以省略号截断，以及界面显示的每条文字在两种语言中都存在且参数个数一致。界面据此进行的绘制本身不在此覆盖。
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
        check(SelfSelectTabs.unlimited(undercover, rows.get(7)) && !SelfSelectTabs.unlimited(undercover, rows.get(1)),
                "the Undercover sees the unlimited killer, never a mark on their own role");
        check(rows.stream().noneMatch(row -> SelfSelectTabs.canPick(undercover, Phase.CHOOSING, row)),
                "the Undercover reads the killers' offer but picks nothing");
        context.complete();
    }

    /**
     * A member of a talking faction who keeps the dealt role (an admin decided for them) has the faction seat but no
     * offer: the screen gives them the viewer's rows (role, traits) in both phases and nothing to pick, and still the
     * faction's communication group and roster. On that roster a mate who keeps the dealt role shows it from the first
     * tick. A mate's live pick can be marked but cannot be named until the draw: the reader holds no offer.
     * 保留发到身份的可交流阵营成员（管理员已替其决定）拥有阵营分组但没有可选名单：界面在两个阶段都给他观看者的行（身份、词条），
     * 没有可选的内容，同时仍有本阵营的交流分组与名单。名单上保留发到身份的队友从第一刻起显示其身份，绝不显示“还没选”；自选的
     * 队友在抽签前只显示是否已选，因为读者手里没有用来解读其选择的名单。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFactionMemberWhoKeepsTheDealtRoleReadsAndTalks(TestContext context) {
        UUID self = UUID.randomUUID();
        UUID mate = UUID.randomUUID();
        List<Mate> mates = List.of(new Mate(mate, "Alex", 1, null), new Mate(self, "Steve", -1, GRAND_WITCH));
        View locked = new View(Seat.WITCH, List.of(), -1, GRAND_WITCH, null, List.of(TRAIT_A), mates, List.of());
        check(SelfSelectTabs.phaseKey(locked, Phase.CHOOSING).equals("phase.choosing_locked")
                && SelfSelectTabs.phaseKey(locked, Phase.READING).equals("phase.reading"),
                "a locked member sees an assigned role, then the reading phase");
        check(locked.seat().picks() && !locked.picks(), "the seat picks, this member does not");
        check(picker(Seat.WITCH, List.of(GRAND_WITCH, ACCOMPLICE), -1, mates).picks()
                && !viewer(CIVILIAN, List.of(), List.of()).picks() && !View.NONE.picks(),
                "a member with an offer picks; a viewer and an outsider do not");
        for (Phase phase : new Phase[]{Phase.CHOOSING, Phase.READING}) {
            List<Row> rows = SelfSelectTabs.rows(locked, phase);
            check(kinds(rows).equals(List.of(Kind.HEADER, Kind.ROLE, Kind.HEADER, Kind.TRAIT)),
                    "in " + phase + " the member reads the role and the traits: " + kinds(rows));
            check(GRAND_WITCH.equals(rows.get(1).id()) && TRAIT_A.equals(rows.get(3).id()),
                    "the dealt role and its traits");
            check(SelfSelectTabs.result(locked, phase) == Result.NONE
                    && SelfSelectTabs.promotion(locked, phase, rows.get(1)) == null,
                    "a locked member never gets a lottery result or a promotion preview");
            check(!SelfSelectTabs.picking(locked, phase), "never picking in " + phase);
            check(rows.stream().noneMatch(row -> SelfSelectTabs.canPick(locked, phase, row)),
                    "no row can be picked in " + phase);
            check(SelfSelectTabs.select(rows, null, locked, phase) == 1, "the role is read first");
        }
        SelfSelectChatLog.Group group = SelfSelectChatLog.group(locked);
        check(group != null && group.seat() == Seat.WITCH && group.members().equals(Set.of(self, mate)),
                "the member is in the faction's communication group: " + group);

        List<Member> own = SelfSelectChatLog.roster(locked, Phase.CHOOSING, self);
        check(own.size() == 2 && own.get(1).self() && own.get(1).status() == Status.FINAL
                && GRAND_WITCH.equals(own.get(1).role()), "the member's own row shows the kept role: " + own);
        check(own.get(0).status() == Status.UNNAMED_PICK && own.get(0).role() == null,
                "a mate's pick cannot be named without an offer, and is not called 'not picked': " + own.get(0));

        View pending = new View(Seat.WITCH, List.of(), -1, GRAND_WITCH, null, List.of(),
                List.of(new Mate(mate, "Alex", -1, null)), List.of());
        check(SelfSelectChatLog.roster(pending, Phase.CHOOSING, self).getFirst().status() == Status.NOT_PICKED,
                "a locked member can still distinguish no pick from a pick with an unknown name");

        // The same faction as a picking mate sees it. / 自选的队友眼中的同一个阵营。
        View picking = picker(Seat.WITCH, List.of(ABYSS, ACCOMPLICE), 1, mates);
        List<Member> seen = SelfSelectChatLog.roster(picking, Phase.CHOOSING, mate);
        check(seen.get(1).status() == Status.FINAL && GRAND_WITCH.equals(seen.get(1).role()),
                "a mate with no pick but a known role shows the role while picks are open: " + seen.get(1));
        check(seen.get(0).self() && seen.get(0).status() == Status.PICKING && ACCOMPLICE.equals(seen.get(0).role()),
                "next to the picker's own live pick");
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
        View redealt = picker(Seat.KILLER, List.of(KILLER, ABYSS, BOMBER), -1, List.of());
        List<Row> redealtRows = SelfSelectTabs.rows(redealt, Phase.CHOOSING);
        check(before.indexOf(reading) == 2 && SelfSelectTabs.select(redealtRows, reading, redealt, Phase.CHOOSING) == 3
                && BOMBER.equals(redealtRows.get(3).id()),
                "the role being read is followed to its new place in the offer");
        check(SelfSelectTabs.select(redealtRows, before.get(1), redealt, Phase.CHOOSING) == 1,
                "a role no longer offered falls back to the first option");

        // The list follows the row to its new place, and only then. / 列表跟着该行到新位置，且只在这种时候才动。
        Frame small = SelfSelectLayout.frame(new Spec(427, 240, true, Seat.KILLER, 2, 3, 13));
        int maxScroll = SelfSelectLayout.maxListScroll(small);
        check(maxScroll > 0 && !SelfSelectLayout.row(small, 11, 0).intersects(small.listView()),
                "twelve options do not fit the smallest window: row 11 starts out of view");
        int settled = SelfSelectLayout.settle(small, small, 1, 11, false, 0);
        check(SelfSelectLayout.row(small, 11, settled).inside(small.listView()),
                "a re-deal that moves the row being read out of view scrolls it back in");
        check(SelfSelectLayout.settle(small, small, 1, 1, false, maxScroll) == maxScroll,
                "a sync that moves nothing leaves the player's own scrolling alone");
        check(SelfSelectLayout.row(small, 1, SelfSelectLayout.settle(small, small, 1, 1, true, maxScroll))
                .inside(small.listView()), "another row at the same place is shown");
        Frame shorter = SelfSelectLayout.frame(new Spec(427, 240, true, Seat.KILLER, 6, 3, 13));
        check(shorter.listView().height() < small.listView().height()
                && !SelfSelectLayout.row(shorter, 11, settled).inside(shorter.listView())
                && SelfSelectLayout.row(shorter, 11, SelfSelectLayout.settle(small, shorter, 11, 11, false,
                settled)).inside(shorter.listView()), "a smaller view keeps the row being read in it");
        check(SelfSelectLayout.row(small, 11, SelfSelectLayout.settle(null, small, -1, 11, false, 0))
                .inside(small.listView()), "the first layout shows the selected row");
        check(SelfSelectLayout.settle(small, small, 1, -1, true, 999) == maxScroll,
                "nothing selected: the scroll is only kept in range");

        List<Row> stepped = SelfSelectTabs.rows(viewer(CIVILIAN, List.of(TRAIT_A), List.of()), Phase.READING);
        check(SelfSelectTabs.step(stepped, 1, 1) == 3 && SelfSelectTabs.step(stepped, 3, -1) == 1,
                "the arrow keys skip captions");
        check(SelfSelectTabs.step(stepped, 3, 1) == 3 && SelfSelectTabs.step(stepped, 1, -1) == 1,
                "and stay put at either end");
        check(SelfSelectTabs.step(stepped, -1, 1) == 1 && SelfSelectTabs.step(stepped, -1, -1) == 3
                && SelfSelectTabs.step(List.of(), -1, 1) == -1, "from nothing: the first or the last row");
        context.complete();
    }

    /**
     * Preview the role being read. After the draw, resolve the original pick against the final role, not the start.
     * 预览跟随阅读行；抽签后用最终身份而非开局身份对照原选择。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTicketShowsThePromotionAndDraw(TestContext context) {
        List<Identifier> offer = List.of(GRAND_WITCH, ABYSS, ACCOMPLICE);
        UUID self = UUID.randomUUID();
        View choosing = picker(Seat.WITCH, offer, 1, List.of(new Mate(self, "Steve", 1, null),
                new Mate(UUID.randomUUID(), "Lumi", 1, null), new Mate(UUID.randomUUID(), "Alex", -1, ABYSS)));
        List<Row> rows = SelfSelectTabs.rows(choosing, Phase.CHOOSING);
        check(SelfSelectTabs.phaseKey(choosing, Phase.CHOOSING).equals("phase.choosing")
                && SelfSelectTabs.phaseKey(viewer(CIVILIAN, List.of(), List.of()), Phase.CHOOSING)
                .equals("phase.choosing_viewer"), "picker and viewer captions differ");
        check(SelfSelectTabs.promotion(choosing, Phase.CHOOSING, rows.get(1)) == null,
                "no promotion on the Grand Witch even when a special accomplice was picked");
        for (int i : new int[]{2, 3}) {
            Row row = rows.get(i);
            check(new Promotion(BEWITCHED, row.id()).equals(SelfSelectTabs.promotion(choosing, Phase.CHOOSING, row)),
                    "special and plain accomplices both start as Bewitched");
            check(SelfSelectTabs.unlimited(choosing, row) == (i == 3), "only the last option is unlimited");
        }
        // A faction of one is offered its leading role alone (owner 2026-12-14): the only row, taken, not unlimited.
        // 只有一名成员的阵营只会看到核心身份（所有者 2026-12-14）：唯一的一行，已选，并非不限人数。
        View alone = picker(Seat.WITCH, List.of(GRAND_WITCH), 0, List.of(new Mate(self, "Steve", 0, null)));
        List<Row> only = SelfSelectTabs.rows(alone, Phase.CHOOSING);
        Row leader = only.getLast();
        check(GRAND_WITCH.equals(leader.id()) && leader.option() == 0 && !SelfSelectTabs.unlimited(alone, leader)
                        && SelfSelectTabs.promotion(alone, Phase.CHOOSING, leader) == null,
                "the lone witch's Grand Witch row is no unlimited role and starts as itself");
        List<Member> roster = SelfSelectChatLog.roster(choosing, Phase.CHOOSING, self);
        check(SelfSelectTabs.wantedByOthers(rows.get(2), roster) == 1
                && SelfSelectTabs.picked(choosing, Phase.CHOOSING, rows.get(2))
                && SelfSelectTabs.wantedByOthers(rows.get(1), roster) == 0,
                "a shared pick carries both marks, excluding self and a member with a final role from the count");
        check(SelfSelectTabs.contested(choosing, rows, roster)
                && !SelfSelectTabs.contested(picker(Seat.WITCH, offer, 0, List.of()), rows, roster)
                && !SelfSelectTabs.contested(choosing, rows, List.of()),
                "only a visible request for the held special triggers the draw hint");
        View sharedBlank = picker(Seat.WITCH, offer, 2, List.of(new Mate(UUID.randomUUID(), "Lumi", 2, null)));
        List<Member> blankRoster = SelfSelectChatLog.roster(sharedBlank, Phase.CHOOSING, self);
        check(SelfSelectTabs.wantedByOthers(rows.getLast(), blankRoster) == 1
                && !SelfSelectTabs.contested(sharedBlank, rows, blankRoster), "unlimited picks never compete");
        check(SelfSelectTabs.result(choosing, Phase.CHOOSING) == Result.NONE
                && SelfSelectTabs.result(choosing, Phase.READING) == Result.NONE, "no result until a role arrives");
        View won = drawn(Seat.WITCH, offer, 1, ABYSS, BEWITCHED, List.of(TRAIT_A), List.of());
        Row trait = SelfSelectTabs.rows(won, Phase.READING).getLast();
        check(SelfSelectTabs.result(won, Phase.READING) == Result.WON
                && new Promotion(BEWITCHED, ABYSS).equals(SelfSelectTabs.promotion(won, Phase.READING, trait)),
                "the promotion survives browsing traits and does not turn a win into a loss");
        View lost = drawn(Seat.KILLER, List.of(NINJA, KILLER), 0, BOMBER, null, List.of(), List.of());
        check(SelfSelectTabs.result(lost, Phase.READING) == Result.LOST && NINJA.equals(SelfSelectTabs.choice(lost))
                && BOMBER.equals(lost.role()), "the replacement need not come from the offer");
        View random = drawn(Seat.JIAHAO, List.of(NINJA, BOMBER), -1, NINJA, null, List.of(), List.of());
        check(SelfSelectTabs.result(random, Phase.READING) == Result.RANDOM
                && SelfSelectTabs.result(viewer(CIVILIAN, List.of(), List.of()), Phase.READING) == Result.NONE,
                "a skipped pick gets a draw, a viewer does not");
        check(SelfSelectTabs.promotion(picker(Seat.JIAHAO, offer, 1, List.of()), Phase.CHOOSING, rows.get(2)) == null,
                "only the Witch seat gets a preview");
        context.complete();
    }

    // ---- Input against the frame last drawn / 输入与上一帧 ----

    /** The deal of {@code view} with row {@code selected} read, as the screen builds it. / 按界面的方式构建：{@code view} 在阅读第 {@code selected} 行时的发牌内容。 */
    private static Deal deal(View view, Phase phase, int selected, Frame frame) {
        return new Deal(SelfSelectTabs.rows(view, phase), selected, SelfSelectTabs.picking(view, phase),
                SelfSelectEmoteLog.group(view), frame);
    }

    /** One frame: the pick button is drawn enabled exactly when the row being read can be picked. / 绘制一帧：“选这个”按钮恰在所读的行可选时绘制为可用。 */
    private static void draw(SelfSelectInputGuard guard, View view, Phase phase, Row reading) {
        guard.drawn(SelfSelectTabs.canPick(view, phase, reading) ? reading : null);
    }

    /** What a click on the pick button does with {@code reading} under {@code view}. / 在 {@code view} 下对 {@code reading} 点击“选这个”按钮的结果。 */
    private static boolean click(SelfSelectInputGuard guard, View view, Phase phase, Row reading) {
        return guard.mayPick(reading, SelfSelectTabs.canPick(view, phase, reading));
    }

    /**
     * A pick is sent only for the button the player saw enabled. With A the held pick, the player sends B and reads A
     * again: its button is drawn disabled ("picked"). When the server's record moves to B just before a click on that
     * button, the click sends nothing, although A can be picked by then; the next frame draws the button enabled and
     * the click after it picks. Syncs that change nothing the player acts on (a faction member's picks, however
     * often) swallow no click, and after every sync that does, one frame makes the button usable again.
     * 只有玩家看到为可用的按钮才会发送选择。已选 A 时，玩家发送 B 后又回到 A：其按钮绘制为不可用（“已选”）。若服务端记录在点击该
     * 按钮前一刻换成了 B，这次点击不发送任何内容，尽管此时 A 已可选；下一帧把按钮绘制为可用，其后的点击才生效。不改变玩家所操作
     * 内容的同步（阵营成员的选择，无论多频繁）不会吞掉点击；每一次确实改变了的同步之后，只需一帧按钮就恢复可用。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPickActsOnlyOnTheButtonThePlayerSaw(TestContext context) {
        Phase phase = Phase.CHOOSING;
        List<Identifier> offer = List.of(GRAND_WITCH, ABYSS, ACCOMPLICE);
        UUID self = UUID.randomUUID();
        UUID mate = UUID.randomUUID();
        List<Mate> mates = List.of(new Mate(self, "Steve", 0, null), new Mate(mate, "Alex", -1, null));
        Frame frame = SelfSelectLayout.frame(new Spec(854, 480, true, Seat.WITCH, 2, mates.size(), offer.size() + 1));
        View heldA = picker(Seat.WITCH, offer, 0, mates);
        List<Row> rows = SelfSelectTabs.rows(heldA, phase);
        Row a = rows.get(1);
        Row b = rows.get(2);
        SelfSelectInputGuard guard = new SelfSelectInputGuard();
        check(guard.stale() && !click(guard, heldA, phase, b), "nothing is picked before the first frame");

        // A is held; the player reads B and picks it. / 已选 A；玩家阅读 B 并选择它。
        draw(guard, heldA, phase, b);
        check(!guard.stale() && click(guard, heldA, phase, b), "the button drawn enabled for B picks B");
        check(!click(guard, heldA, phase, a), "and no other row: A was not what the button showed");

        // Back on A before the server answers: the button is drawn disabled. / 服务端回应之前回到 A：按钮绘制为不可用。
        draw(guard, heldA, phase, a);
        check(!click(guard, heldA, phase, a), "the held pick cannot be sent again");
        // The record moves to B: the deal the player sees is unchanged, but A could now be picked.
        // 记录换成了 B：玩家看到的发牌内容没变，但 A 此刻变得可选了。
        View heldB = picker(Seat.WITCH, offer, 1, List.of(new Mate(self, "Steve", 1, null), mates.get(1)));
        check(!guard.synced(deal(heldA, phase, 1, frame), deal(heldB, phase, 1, frame)) && !guard.stale(),
                "the server's record of a pick does not change the deal");
        check(SelfSelectTabs.canPick(heldB, phase, a), "A can be picked once B is held");
        check(!click(guard, heldB, phase, a), "but the click lands on the button the player saw: disabled");
        draw(guard, heldB, phase, a);
        check(click(guard, heldB, phase, a), "one frame later the button is enabled, and it picks");

        // The other way round: drawn enabled, no longer pickable when the click arrives.
        // 反过来：绘制为可用，但点击到达时已不可选。
        draw(guard, heldA, phase, b);
        check(!click(guard, heldB, phase, b), "a row that became the held pick is not sent again");

        // A row moved to with a key is picked only after its button was drawn. / 用按键移到的行，要等其按钮绘制之后才能选。
        draw(guard, heldA, phase, b);
        Row c = rows.get(3);
        check(!click(guard, heldA, phase, c), "Down then Enter inside one frame picks nothing");
        draw(guard, heldA, phase, c);
        check(click(guard, heldA, phase, c), "after the frame it does");

        // A faction member picking over and over (a sync every tick) swallows nothing.
        // 阵营成员反复改选（每刻一次同步）不会吞掉任何输入。
        draw(guard, heldA, phase, b);
        View before = heldA;
        for (int i = 0; i < 200; i++) {
            View after = picker(Seat.WITCH, offer, 0, List.of(mates.get(0), new Mate(mate, "Alex", i % 3, null)));
            check(!after.equals(before), "each sync is a new view");
            check(!guard.synced(deal(before, phase, 2, frame), deal(after, phase, 2, frame)) && !guard.stale(),
                    "a mate's pick " + i + " leaves the player's inputs alone");
            check(click(guard, after, phase, b), "and the pick button still picks after sync " + i);
            before = after;
        }

        // A sync that changes the deal swallows inputs until the next frame, and never longer.
        // 改变发牌内容的同步会吞掉下一帧之前的输入，但不会更久。
        List<List<Identifier>> offers = List.of(List.of(ABYSS, GRAND_WITCH, ACCOMPLICE), offer);
        View shown = heldA;
        int shownSelected = 2;
        for (int i = 0; i < 40; i++) {
            View redealt = picker(Seat.WITCH, offers.get(i % 2), -1, mates);
            List<Row> redealtRows = SelfSelectTabs.rows(redealt, phase);
            int selected = SelfSelectTabs.select(redealtRows, b, redealt, phase);
            Row reading = redealtRows.get(selected);
            check(guard.synced(deal(shown, phase, shownSelected, frame), deal(redealt, phase, selected, frame))
                    && guard.stale(), "re-deal " + i + " changes the deal");
            check(!click(guard, redealt, phase, reading), "an input before the next frame is swallowed");
            draw(guard, redealt, phase, reading);
            check(!guard.stale() && click(guard, redealt, phase, reading), "the frame after re-deal " + i
                    + " makes the pick button usable again");
            shown = redealt;
            shownSelected = selected;
            b = reading;
        }
        // Another window size is another deal too (the boxes moved). / 窗口尺寸变了也算发牌内容变了（区域移位）。
        Frame resized = SelfSelectLayout.frame(new Spec(640, 360, true, Seat.WITCH, 2, mates.size(), shown.options().size() + 1));
        check(guard.synced(deal(shown, phase, shownSelected, frame), deal(shown, phase, shownSelected, resized))
                && guard.stale(), "boxes elsewhere make an input stale");

        // Picks closed: nothing is drawn enabled, nothing is sent. / 选择关闭后：没有按钮可用，也不会发送任何内容。
        draw(guard, heldA, Phase.READING, a);
        check(!click(guard, heldA, Phase.READING, a) && !guard.mayPick(null, true), "no pick outside CHOOSING or without a row");
        context.complete();
    }

    /**
     * The opening covers again whatever replaces it, except the vanilla screens it must not fight and the game menu
     * the player opened with Esc together with the screens the player went to from it. A screen joins that path only
     * by a click or a key on a screen already on it; one that appears over the menu any other way (the server's sign
     * editor) is covered, and the exemption ends with the menu instead of outliving it.
     * 开局界面会重新盖住任何替换它的界面，但不包括不能与之争抢的原版界面，以及玩家按 Esc 打开的游戏菜单和玩家从它进入的界面。只有
     * 在已在路径上的界面上点击或按键才能让另一个界面加入路径；以其他方式出现在菜单之上的界面（服务端的告示牌编辑界面）会被盖住，
     * 豁免随菜单结束，而不会在菜单消失后继续存在。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMenuExemptionEndsWithTheMenu(TestContext context) {
        SelfSelectMenuPath path = new SelfSelectMenuPath();
        Object opening = "opening";
        Object menu = new Object();
        Object options = new Object();
        Object video = new Object();
        Object signEditor = new Object();
        Object prompt = new Object();
        Object chest = new Object();

        check(path.covers(null, Shown.NOTHING) && path.covers(signEditor, Shown.OTHER) && path.covers(menu, Shown.OTHER)
                && path.covers(chest, Shown.CONTAINER), "without the menu everything that replaces the opening is covered");
        check(!path.covers(opening, Shown.OPENING) && !path.covers(prompt, Shown.PROTECTED),
                "but never the opening itself or a protected vanilla screen");
        check(!path.went(signEditor, options) && path.covers(options, Shown.OTHER),
                "an input on a screen outside the path adopts nothing");

        // Esc: the menu, and where the player goes from it. / Esc：游戏菜单，以及玩家从它进入的界面。
        path.open(menu);
        check(path.holds(menu) && !path.covers(menu, Shown.OTHER), "the game menu is left alone");
        check(!path.went(menu, menu) && !path.went(menu, null), "an input that opens nothing adds nothing");
        check(path.went(menu, options) && !path.covers(options, Shown.OTHER), "the options the player opened are left alone");
        check(path.went(options, video) && !path.covers(video, Shown.OTHER), "and what is under them");
        check(!path.went(video, options) && !path.covers(options, Shown.OTHER) && !path.covers(menu, Shown.OTHER),
                "going back stays on the path");

        // A prompt over the menu is protected, and the menu it returns to is still the player's.
        // 菜单之上的提示受保护，提示结束后回到的菜单仍是玩家打开的那个。
        check(!path.covers(prompt, Shown.PROTECTED) && path.holds(menu) && !path.covers(menu, Shown.OTHER),
                "a protected screen over the menu keeps the path");

        // The server opens a sign editor over the menu: no input of the player led there.
        // 服务端在菜单之上打开告示牌编辑界面：并非玩家的输入所致。
        check(!path.holds(signEditor), "a screen that just appears is not on the path");
        check(path.covers(signEditor, Shown.OTHER), "the opening comes back over a screen the server put over the menu");
        check(!path.holds(menu) && !path.holds(options) && path.covers(options, Shown.OTHER),
                "and the menu exemption is over");
        check(!path.went(menu, video), "an old menu adopts nothing either");

        // The same from the options, and for a container. / 在选项界面中同理；容器亦然。
        path.open(menu);
        path.went(menu, options);
        check(path.covers(signEditor, Shown.OTHER) && !path.holds(options), "also when the player was in the options");
        path.open(menu);
        check(path.covers(chest, Shown.CONTAINER) && !path.holds(menu), "a container over the menu is covered");
        path.open(menu);
        check(path.went(menu, chest) && path.covers(chest, Shown.CONTAINER), "a container is never exempt");

        // Leaving the menu (no screen) or being back in the opening ends the path; Esc starts a new one.
        // 离开菜单（没有界面）或回到开局界面都会结束路径；再按 Esc 开始新的路径。
        path.open(menu);
        path.went(menu, options);
        check(path.covers(null, Shown.NOTHING) && !path.holds(menu) && !path.holds(options), "back in the game: covered, path forgotten");
        path.open(menu);
        check(!path.covers(opening, Shown.OPENING) && !path.holds(menu), "the opening on screen forgets the path");
        Object secondMenu = new Object();
        for (int i = 0; i < 5; i++) {
            path.open(secondMenu);
            check(!path.covers(secondMenu, Shown.OTHER) && !path.holds(menu),
                    "the player can always get to the menu again (" + i + "), and only to the new one");
            check(path.covers(signEditor, Shown.OTHER), "whatever was covered in between");
        }
        path.open(menu);
        path.leave();
        check(!path.holds(menu) && path.covers(menu, Shown.OTHER), "the end of the opening forgets the path");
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
        // 320x240 is the smallest window the game scales to (GUI scale 1 on the smallest window it allows).
        // 320x240 是游戏缩放所能得到的最小窗口（最小窗口下 GUI 缩放为 1）。
        int[][] windows = {{320, 240}, {427, 240}, {854, 480}, {1280, 720}, {1920, 1080}, {640, 360}, {480, 270},
                {379, 240}, {380, 240}, {539, 300}, {540, 299}, {540, 300}, {320, 1080}, {1920, 240}, {3840, 2160}};
        int[] offers = {1, 2, 5, 7, 8, 12};
        for (int[] window : windows) {
            for (int options : offers) {
                for (boolean picking : new boolean[]{false, true}) {
                    for (Seat seat : Seat.values()) {
                        if (picking && !seat.signals()) {
                            continue;
                        }
                        for (int noteLines : new int[]{0, 2, 5}) {
                            int members = seat.signals() ? (options == 12 ? 8 : 3) : 0;
                            Spec spec = new Spec(window[0], window[1], picking, seat, noteLines, members, options + 1);
                            checkFrame(spec);
                        }
                    }
                }
            }
        }
        // The block is capped on a huge window, so a line of the guide stays readable. / 大窗口下整体有上限，指南的一行保持可读。
        Frame huge = SelfSelectLayout.frame(new Spec(3840, 2160, false, Seat.VIEWER, 0, 0, 6));
        check(huge.measure() <= 520 && huge.bounds().height() <= 720, "capped on a huge window: " + huge.bounds());
        Rect bounds = huge.bounds();
        check(Math.abs(bounds.x() - (3840 - bounds.right())) <= 1 && Math.abs(bounds.y() - (2160 - bounds.bottom())) <= 1,
                "and centred");
        // The note never changes the columns, so picking (which swaps the note) moves nothing sideways.
        // 说明不影响各栏宽度，因此选择（会更换说明）不会让任何东西左右移动。
        Frame plain = SelfSelectLayout.frame(new Spec(854, 480, true, Seat.WITCH, 0, 3, 6));
        Frame noted = SelfSelectLayout.frame(new Spec(854, 480, true, Seat.WITCH, 3, 3, 6));
        check(plain.column().equals(noted.column()) && plain.reader().equals(noted.reader())
                && plain.listView().width() == noted.listView().width() && plain.pickButton().width()
                == noted.pickButton().width(), "the note changes no width");
        // The note gets the lines it really wraps to (a narrow English column needs many), down to the smallest window
        // the game scales to; only a hopeless window gives fewer, keeping two rows of the list.
        // 说明得到它实际换行所需的行数（英文窄栏需要很多行），直到游戏缩放所能得到的最小窗口；只有无可救药的窗口才少给，并保留列表两行。
        for (int[] window : new int[][]{{320, 240}, {427, 240}}) {
            Frame frame = SelfSelectLayout.frame(new Spec(window[0], window[1], true, Seat.KILLER, 8, 3, 13));
            check(frame.noteLines() == 8 && frame.note().height() == 8 * SelfSelectLayout.LINE + 2 * SelfSelectLayout.NOTE_PAD
                    && frame.listView().height() >= 4 * SelfSelectLayout.ROW,
                    "eight note lines fit " + window[0] + "x" + window[1] + " beside four rows");
        }
        Frame cramped = SelfSelectLayout.frame(new Spec(200, 120, true, Seat.KILLER, 8, 3, 13));
        check(cramped.noteLines() == 1 && cramped.listLabel().height() == SelfSelectLayout.LABEL
                && cramped.listView().height() >= SelfSelectLayout.ROW,
                "a hopeless window trims the note before the list: " + cramped.noteLines());
        // The two list minima differ at 320 px. The right edge still lines up.
        // 320 像素下两种列表的最小宽度不同，右缘仍对齐。
        record Size(int width, int height, int soloReader, int soloList, int faction, int teamReader, int teamList,
                    int chatLines, int talkingLines, int visibleOptions) {}
        for (Size size : List.of(new Size(320, 240, 228, 80, 88, 148, 68, 11, 9, 8),
                new Size(427, 240, 318, 91, 116, 196, 91, 11, 9, 7), new Size(640, 360, 471, 135, 172, 289, 135, 19, 17, 12))) {
            Frame solo = SelfSelectLayout.frame(new Spec(size.width(), size.height(), false, Seat.VIEWER, 0, 0, 13));
            Frame killer = SelfSelectLayout.frame(new Spec(size.width(), size.height(), true, Seat.KILLER, 2, 3, 13));
            Frame team = SelfSelectLayout.frame(new Spec(size.width(), size.height(), true, Seat.WITCH, 2, 3, 6));
            check(solo.reader().width() == size.soloReader() && solo.column().width() == size.soloList()
                    && team.faction().width() == size.faction() && team.reader().width() == size.teamReader()
                    && team.column().width() == size.teamList() && SelfSelectLayout.chatLines(team.log(false)) == size.chatLines()
                    && SelfSelectLayout.chatLines(team.log(true)) == size.talkingLines()
                    && SelfSelectLayout.chatLines(killer.log(true)) == size.chatLines() && killer.chatInput() == null
                    && killer.faction().equals(team.faction()) && killer.reader().equals(team.reader()),
                    "column widths and full chat lines at " + size);
            int labelWidth = switch (size.width()) {
                case 320 -> 19;
                case 427 -> 26;
                default -> 39;
            };
            check(team.picker(false).labelWidth() == labelWidth && team.picker(true).labelWidth() == labelWidth
                    && killer.picker(false).labelWidth() == labelWidth, "word under every face at " + size);
            check(solo.column().right() == team.column().right() && (size.soloList() != size.teamList()
                    || solo.column().equals(team.column()) && solo.reader().right() == team.reader().right()),
                    "changing seats keeps the list on the right");
            check((SelfSelectLayout.maxListScroll(killer) > 0) == (size.height() == 240), "scroll the compact offer only");
            check(killer.listView().height() / killer.rowHeight() == size.visibleOptions(),
                    "whole options below the pinned heading with a two-line hint");
            check(team.note().y() - team.listView().bottom() <= 20 && team.pickButton().y() - team.note().bottom() == 2,
                    "the controls stay beside the short offer");
            check(team.listLabel().y() == team.rosterLabel().y() && team.listLabel().height() == team.rosterLabel().height(),
                    "the captions share a baseline");
            check(team.chatLog().width() == team.faction().width()
                    && team.roster().height() >= 3 * SelfSelectLayout.MEMBER_ROW, "three members and the full conversation fit");
            if (size.width() == 427) {
                // Actual default font widths in ss_witch_shared_pick. / 实机同选截图中的默认字体宽度。
                var cells = SelfSelectLayout.cells(team, 3, SelfSelectLayout.member(team, 0, 0), 45);
                check(cells.name().width() >= 64 && cells.status().width() >= 45,
                        "你 Player937 and 想选隙行者 both stay whole");
            }
        }
        // A window too small to use still yields boxes with a size (nothing is drawn with a negative width).
        // 小到无法使用的窗口仍给出有大小的区域（不会以负宽度绘制）。
        for (int[] tiny : new int[][]{{200, 120}, {120, 60}, {40, 30}, {1, 1}}) {
            Frame frame = SelfSelectLayout.frame(new Spec(tiny[0], tiny[1], true, Seat.WITCH, 3, 4, 6));
            for (Rect rect : new Rect[]{frame.column(), frame.listView(), frame.reader(), frame.sheet(),
                    frame.faction(), frame.chatLog(), frame.chatInput()}) {
                check(rect.width() >= 1 && rect.height() >= 1, "a tiny window " + tiny[0] + "x" + tiny[1] + ": " + rect);
            }
            check(frame.measure() >= 24, "the measure keeps its floor");
        }
        context.complete();
    }

    private static void checkFrame(Spec spec) {
        int rows = spec.rows();
        int members = spec.members();
        String at = " at " + spec;
        Frame frame = SelfSelectLayout.frame(spec);
        Rect screen = new Rect(0, 0, spec.width(), spec.height());
        check(frame.bounds().inside(screen), "the block is on screen" + at);

        List<Rect> columns = new ArrayList<>(List.of(frame.header(), frame.column(), frame.reader()));
        int gap = frame.column().x() - frame.reader().right();
        check(gap > 0 && frame.column().right() == frame.bounds().right(),
                "the role list anchors the right edge beside the reader" + at);
        if (spec.faction()) {
            check(frame.faction() != null && frame.roster() != null && frame.rosterLabel() != null
                    && frame.chatLabel() != null && frame.chatLog() != null && frame.launcher() != null
                    && (frame.chatInput() != null) == spec.seat().talks(),
                    "all three factions have the column, only named teams can type" + at);
            check(frame.faction().x() == frame.bounds().x() && frame.faction().right() + gap == frame.reader().x()
                    && frame.faction().y() == frame.reader().y() && frame.faction().bottom() == frame.reader().bottom(),
                    "the team is on the left with equal gaps around the reader" + at);
            columns.add(frame.faction());
        } else {
            check(frame.faction() == null && frame.roster() == null && frame.chatLog() == null
                    && frame.chatInput() == null && frame.launcher() == null && frame.picker(false) == null
                    && frame.heads(true) == null && frame.reader().x() == frame.bounds().x(),
                    "the reader takes the left edge without a team" + at);
        }
        disjointInside(columns, frame.bounds(), "the header and the columns", at);
        check(frame.column().y() == frame.reader().y() && frame.column().height() == frame.reader().height(),
                "the columns share one height" + at);
        check(frame.header().height() == SelfSelectLayout.HEADER, "the header has its full height" + at);
        Rect clock = frame.clock();
        check(clock.inside(frame.header()) && clock.bottom() < frame.header().bottom() - 2
                && clock.x() - frame.header().x() >= 128 && frame.header().right() - clock.right() >= 128,
                "room for the phase, clock, time bar and seat" + at);

        // The list column. / 列表栏。
        List<Rect> listParts = new ArrayList<>(List.of(frame.listView()));
        check((frame.listLabel() != null) == spec.picking(), "only a picker has a fixed section caption" + at);
        if (frame.listLabel() != null) {
            listParts.add(frame.listLabel());
            check(frame.listLabel().bottom() == frame.listView().y(), "the list starts below its caption" + at);
        }
        check((frame.pickButton() != null) == spec.picking(), "the pick button exists exactly while picking" + at);
        if (frame.pickButton() != null) {
            listParts.add(frame.pickButton());
            check(frame.pickButton().height() == SelfSelectLayout.BUTTON, "the pick button keeps its height" + at);
        }
        check(frame.noteLines() == spec.noteLines(), "every asked note line fits these windows" + at);
        check((frame.note() != null) == (spec.noteLines() > 0), "the note exists exactly when asked for" + at);
        if (frame.note() != null) {
            listParts.add(frame.note());
            check(frame.note().height() == frame.noteLines() * SelfSelectLayout.LINE + 2 * SelfSelectLayout.NOTE_PAD,
                    "the note fits its lines" + at);
            check(spec.picking() ? frame.note().bottom() < frame.pickButton().y()
                    : frame.note().bottom() < frame.listView().y(), "the pick precedes the button, the result precedes the list" + at);
        }
        disjointInside(listParts, frame.column(), "the list, the button and the note", at);
        for (Rect part : listParts) {
            check(part.x() == frame.column().x() && part.right() == frame.column().right(),
                    "every list control spans the right column" + at);
        }
        int scrollingRows = rows - (spec.picking() ? 1 : 0);
        check(frame.listView().height() >= Math.min(4, scrollingRows) * frame.rowHeight()
                && frame.rowHeight() >= SelfSelectLayout.ROW && frame.listView().height() % frame.rowHeight() == 0,
                "at least four complete rows or the whole list" + at);
        check(frame.listView().width() >= 60, "a row has room for a name" + at);

        // Pixel offsets, including partial wheel steps, show only complete rows. / 即使滚轮只走了半行，画面也只显示整行。
        int maxScroll = SelfSelectLayout.maxListScroll(frame);
        check(maxScroll == Math.max(0, scrollingRows * frame.rowHeight() - frame.listView().height()), "the list scroll" + at);
        for (int scroll : new int[]{0, Math.min(5, maxScroll), maxScroll / 2, Math.max(0, maxScroll - 4), maxScroll}) {
            if (spec.picking()) {
                Rect label = SelfSelectLayout.row(frame, 0, scroll);
                check(label.equals(frame.listLabel()) && SelfSelectLayout.rowAt(frame, scroll, label.x(), label.y()) < 0,
                        "the caption stays fixed outside the scrolling hit targets" + at);
            }
            Rect previous = null;
            int visibleRows = 0;
            for (int i = frame.firstRow(); i < rows; i++) {
                Rect row = SelfSelectLayout.row(frame, i, scroll);
                check(previous == null || (row.y() == previous.bottom() && !row.intersects(previous)),
                        "rows are stacked" + at);
                previous = row;
                Rect visible = row.clip(frame.listView());
                if (visible == null) {
                    continue;
                }
                visibleRows++;
                check(visible.equals(row) && visible.inside(frame.listView()), "no partly visible stop" + at);
                int cx = visible.x() + visible.width() / 2;
                int cy = visible.y() + visible.height() / 2;
                check(SelfSelectLayout.rowAt(frame, scroll, cx, cy) == i, "a click on row " + i + " finds it" + at);
                int rowRight = SelfSelectLayout.rowRight(frame);
                check(SelfSelectLayout.rowAt(frame, scroll, visible.x(), visible.y()) == i
                        && SelfSelectLayout.rowAt(frame, scroll, rowRight - 1, visible.bottom() - 1) == i,
                        "also at its corners" + at);
                Rect gutter = SelfSelectLayout.listScrollbar(frame);
                check((gutter != null) == (maxScroll > 0) && rowRight == frame.listView().right()
                        - (maxScroll > 0 ? SelfSelectLayout.SCROLLBAR : 0), "a scrolling list keeps a gutter" + at);
                if (gutter != null) {
                    check(gutter.inside(frame.listView()) && gutter.x() == rowRight
                            && gutter.contains(gutter.x() + 1, cy), "the gutter is the list's right edge" + at);
                    check(SelfSelectLayout.rowAt(frame, scroll, gutter.x(), cy) == -1
                            && SelfSelectLayout.rowAt(frame, scroll, gutter.right() - 1, cy) == -1,
                            "a click on the scrollbar reads no row" + at);
                }
            }
            check(visibleRows * frame.rowHeight() == frame.listView().height(), "no gap at either edge" + at);
            if (frame.pickButton() != null) {
                Rect button = frame.pickButton();
                check(SelfSelectLayout.rowAt(frame, scroll, button.x() + 2, button.y() + 2) == -1,
                        "the pick button is no row" + at);
            }
            Rect list = frame.listView();
            check(SelfSelectLayout.rowAt(frame, scroll, list.x() - 1, list.y()) == -1
                    && SelfSelectLayout.rowAt(frame, scroll, list.right(), list.y()) == -1
                    && SelfSelectLayout.rowAt(frame, scroll, list.x(), list.bottom()) == -1
                    && SelfSelectLayout.rowAt(frame, scroll, frame.bounds().x() + 2, list.y()) == -1,
                    "the old left-hand target and the edges outside the list read no row" + at);
        }
        if (maxScroll > 0) {
            Rect view = frame.listView();
            check(SelfSelectLayout.listScrollAt(frame, 20, view.y()) == 0
                    && SelfSelectLayout.listScrollAt(frame, 20, view.bottom()) == maxScroll
                    && SelfSelectLayout.listScrollAt(frame, 20, view.y() - 50) == 0
                    && SelfSelectLayout.listScrollAt(frame, 20, view.bottom() + 50) == maxScroll,
                    "dragging the scrollbar reaches both ends and no further" + at);
            int middle = SelfSelectLayout.listScrollAt(frame, 20, view.y() + view.height() / 2.0);
            check(maxScroll < 4 || (middle > 0 && middle < maxScroll), "and the middle in between" + at);
        }
        for (int i = frame.firstRow(); i < rows; i++) {
            int revealed = SelfSelectLayout.reveal(frame, i, i % 2 == 0 ? 0 : maxScroll);
            Rect row = SelfSelectLayout.row(frame, i, revealed);
            check(revealed >= 0 && revealed <= maxScroll && row.inside(frame.listView()),
                    "the arrow keys bring row " + i + " wholly into view" + at);
        }
        check(SelfSelectLayout.reveal(frame, frame.firstRow(), 0) == 0, "a visible row does not move the list" + at);

        // The reader. / 阅读栏。
        disjointInside(List.of(frame.banner(), frame.sheet()), frame.reader(), "the fixed ticket head and sheet", at);
        int banner = spec.height() < 300 ? 24 : 32;
        check(frame.banner().height() == banner && frame.sheet().height() >= 172,
                "the sheet shows a good part of a page" + at);
        check(frame.reader().width() >= SelfSelectLayout.MIN_READER_WIDTH
                && frame.reader().width() > frame.column().width()
                && (frame.faction() == null || frame.reader().width() > frame.faction().width()),
                "the reader keeps a readable width: " + frame.reader().width() + at);
        check(frame.measure() == frame.sheet().width() - SelfSelectLayout.SHEET_MARGINS && frame.measure() >= 130,
                "the guide's measure: " + frame.measure() + at);
        for (int lines : new int[]{0, 1, 2, 4}) {
            SelfSelectLayout.Page page = frame.page(lines);
            List<Rect> parts = new ArrayList<>(List.of(page.text(), page.scrollHit()));
            check((page.notice() != null) == (lines > 0), "the preview takes space only when needed" + at);
            if (page.notice() != null) {
                parts.add(page.notice());
                check(page.notice().height() >= lines * SelfSelectLayout.LINE, "the promotion fits" + at);
            }
            // Hovering a shared pick must not hide the promotion after the click.
            // 鼠标点到队友也想选的行后，悬停提示不能挡住晋升说明。
            checkTips(frame, frame.listView(), lines, at);
            if (spec.faction()) {
                checkTips(frame, frame.roster(), lines, at);
            }
            disjointInside(parts, frame.sheet(), "the notice, body and scroll target", at);
            check(page.text().width() == frame.measure() && page.scrollHit().x() == frame.sheet().x() + 2
                    && page.scrollHit().right() + 3 == page.text().x() && page.scrollHit().y() == page.text().y()
                    && page.text().height() >= 105 && page.scrollHit().height() == page.text().height()
                    && page.scrollHit().width() == SelfSelectLayout.SCROLLBAR
                    && SelfSelectLayout.rowAt(frame, 0, page.scrollHit().x(), page.scrollHit().y()) == -1,
                    "the article drag track stays to the left of the text, away from the stops" + at);
            check(page.maxScroll(1) == 0 && page.maxScroll(page.text().height() + 44) == 44,
                    "scroll extent follows the remaining viewport" + at);
        }

        if (!spec.faction()) {
            return;
        }
        // The faction column. / 阵营栏。
        checkFaction(frame, false, at);
        checkFaction(frame, true, at);
        check(frame.memberHeight() >= SelfSelectLayout.MEMBER_ROW && frame.roster().height() % frame.memberHeight() == 0
                && frame.roster().height() >= Math.min(members, 2) * frame.memberHeight(),
                "the roster shows at least two members" + at);
        int rosterScroll = SelfSelectLayout.maxRosterScroll(frame, members);
        check(rosterScroll == Math.max(0, members * frame.memberHeight() - frame.roster().height()),
                "the roster scroll" + at);
        Rect gutter = SelfSelectLayout.rosterScrollbar(frame, members);
        check((gutter != null) == (rosterScroll > 0) && (gutter == null || gutter.inside(frame.roster())
                && gutter.x() == frame.bounds().x() && gutter.width() == SelfSelectLayout.SCROLLBAR
                && gutter.height() == frame.roster().height()), "roster scroll indicator on the outer left" + at);
        Rect last = SelfSelectLayout.member(frame, members - 1, rosterScroll);
        check(last.inside(frame.roster()), "the last member can be scrolled into view" + at);
        for (int requested : new int[]{6, 42, 300}) {
            SelfSelectLayout.Cells cells = SelfSelectLayout.cells(frame, members, last, requested);
            disjointInside(List.of(cells.name(), cells.status()), last, "the player and the role", at);
            check(cells.name().width() >= 24 && cells.name().right() < cells.status().x()
                    && cells.name().x() == (gutter == null ? last.x() : gutter.right()) + 2
                    && cells.status().right() == last.right() - 2, "the roster text clears the left gutter" + at);
        }
    }

    private static void checkFaction(Frame frame, boolean speaking, String at) {
        Rect log = frame.log(speaking);
        Rect head = frame.heads(speaking);
        Rect face = frame.launcher();
        Rect key = frame.launcherKey();
        var parts = new ArrayList<>(List.of(frame.rosterLabel(), frame.roster(), frame.chatLabel(), log, face, key));
        check(face.width() == 16 && face.height() == 16 && face.right() == frame.faction().right()
                && face.bottom() == frame.bounds().bottom() && frame.overLauncher(key.x(), key.y())
                && frame.overLauncher(face.right() - 1, face.bottom() - 1) && !frame.overLauncher(face.right(), face.y()),
                "both key cap and launcher are clickable" + at);
        if (frame.chatInput() != null) {
            Rect input = frame.chatInput();
            parts.add(input);
            check(input.height() == SelfSelectLayout.INPUT && input.width() >= 56 && input.x() == frame.bounds().x()
                    && input.bottom() == frame.bounds().bottom() && input.right() < key.x()
                    && !frame.overLauncher(input.right() - 1, input.y()), "the field clears both controls" + at);
        }
        check((head != null) == (speaking && frame.chatInput() != null), "only named microphones" + at);
        if (head != null) {
            parts.add(head);
            check(head.height() == 16 && head.width() == log.width() && head.bottom() + 3 == face.y()
                    && log.bottom() + 2 == head.y(), "speakers fit just above the input" + at);
        } else {
            check(log.equals(frame.chatLog()) && log.bottom() + 3 == face.y(), "silence loses no space" + at);
        }
        disjointInside(parts, frame.faction(), "the parts of the faction column", at);
        int capacity = SelfSelectLayout.chatLines(log);
        check(capacity >= (head == null ? 11 : 9) && capacity * SelfSelectLayout.LINE <= log.height()
                && SelfSelectLayout.maxChatScroll(log, 0) == 0 && SelfSelectLayout.maxChatScroll(log, capacity + 4) == 4,
                "whole chat lines and the scroll extent" + at);
        for (int count : new int[]{1, 3, capacity}) {
            for (int breaks : new int[]{0, count - 1}) {
                var chat = SelfSelectLayout.conversation(log, count, breaks);
                check(chat.heading().y() >= frame.chatLabel().y() && chat.heading().bottom() == chat.top()
                        && chat.top() >= log.y() && chat.lineHeight() >= SelfSelectLayout.LINE
                        && chat.messageGap() >= 0 && chat.top() + chat.lineHeight() * count + breaks * chat.messageGap()
                        == log.bottom(), "the conversation clears roster and footer" + at);
            }
        }
        Picker tray = frame.picker(speaking);
        check(tray.panel().inside(frame.faction()) && tray.panel().bottom() == log.bottom()
                && tray.panel().y() >= frame.roster().bottom() && tray.grid().equals(frame.picker(false).grid())
                && tray.caption().height() >= 2 * SelfSelectLayout.LINE && tray.at(tray.caption().x(), tray.caption().y()) < 0
                && tray.caption().y() >= tray.grid().bottom() + 2
                && tray.at(tray.grid().right(), tray.grid().y()) < 0, "fixed targets and a separate caption" + at);
        disjointInside(List.of(tray.grid(), tray.caption()), tray.panel(), "grid and caption", at);
        for (SelfSelectEmote emote : SelfSelectEmote.values()) {
            int id = emote.id();
            Rect cell = tray.cell(id);
            Rect label = tray.label(id);
            Rect sprite = new Rect(cell.x() + (cell.width() - 16) / 2, label.y() - 17, 16, 16);
            Rect inside = new Rect(cell.x() + 1, cell.y() + 1, cell.width() - 2, cell.height() - 2);
            check(label.width() >= 19 && label.height() >= 8 && label.inside(inside) && sprite.inside(inside)
                    && label.y() > sprite.bottom() && tray.at(label.x(), label.y()) == id,
                    "word and sprite fit inside the focus ring for " + emote + at);
            check(cell.inside(tray.grid()) && cell.width() >= 21 && cell.height() >= 27
                    && tray.at(cell.x(), cell.y()) == id && tray.at(cell.right() - 0.1, cell.bottom() - 0.1) == id,
                    "the whole cell sends " + emote + at);
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void popsAndSpeakingHeadsStayOnTheLeft(TestContext context) {
        check(Picker.move(0, -1, 0) == 3 && Picker.move(0, 0, -1) == 8 && Picker.move(11, 1, 0) == 8
                && Picker.move(11, 0, 1) == 3, "arrows wrap within a row or column");
        check(Pack.fit(88, 0, 0).shown() == 0 && Pack.fit(88, 2, 70).equals(new Pack(16, false, 2))
                && Pack.fit(116, 2, 70).equals(new Pack(8, true, 2))
                && Pack.fit(172, 2, 70).equals(new Pack(16, true, 2))
                && Pack.fit(88, 8, 400).shown() == 8 && Pack.fit(88, 9, 450).shown() == 6,
                "names, small heads and overflow follow the available strip");
        check(Pack.fit(116, 2, 70).iconWidth(116, 70) == 15 && Pack.fit(172, 2, 70).iconWidth(172, 70) == 23
                && Pack.fit(88, 8, 400).iconWidth(88, 400) == 8, "inline meters except on crowded strips");
        for (int width : new int[]{88, 116}) {
            Pack five = Pack.fit(width, 5, 250);
            check(five.equals(new Pack(8, false, 5)) && five.iconWidth(width, 250) == 15
                    && five.shown() * 15 + 4 * 3 <= width, "five equalised heads at " + width);
        }
        for (int width : new int[]{320, 427, 640, 1920}) {
            for (int members : new int[]{1, 3, 8}) {
                Frame frame = SelfSelectLayout.frame(new Spec(width, 240, false, Seat.WITCH, 0, members, 2));
                for (int above : new int[]{frame.chatLabel().y(), frame.picker(true).panel().y(),
                        SelfSelectLayout.conversation(frame.log(true), 1, 0).heading().y()}) {
                    Rect space = SelfSelectLayout.popSpace(frame, above);
                    check(space.inside(frame.faction()) && space.bottom() <= above && !space.intersects(frame.roster())
                            && (space.y() >= frame.roster().bottom() || space.inside(frame.rosterLabel())
                            && space.x() >= frame.rosterLabel().x() + SelfSelectLayout.ROSTER_TITLE),
                            "pops clear the roster and heading text");
                    for (int count : new int[]{1, 2, 6, 16, SelfSelectEmoteLog.MAX_LINES}) {
                        var slots = new ArrayList<Rect>();
                        for (int i = 0; i < count; i++) {
                            slots.add(SelfSelectLayout.pop(space, i, count));
                        }
                        disjointInside(slots, space, "simultaneous pops", " at " + width);
                    }
                }
            }
        }
        context.complete();
    }

    /** Probe both ends of the actual hover region, including a list with a high button.
     * 检查实际悬停区域的两端，也覆盖按钮靠上的短名单。 */
    private static void checkTips(Frame frame, Rect source, int lines, String at) {
        boolean team = source.equals(frame.roster());
        var page = frame.page(lines);
        for (int width : new int[]{65, 150, 500}) {
            for (int y : new int[]{source.y(), source.bottom() - 1}) {
                Rect tip = frame.tooltip(source.x() + 6, y, width, 40, lines);
                check(team ? tip.x() == frame.faction().x() && tip.right() <= frame.reader().right()
                                : tip.right() == frame.column().right() && tip.x() >= frame.reader().x(),
                        "tips grow inward from their own edge" + at);
                check(tip.width() == Math.min(width, team ? frame.reader().right() - source.x()
                                : source.right() - frame.reader().x()) && tip.inside(frame.bounds()) && tip.height() == 40
                        && !tip.intersects(frame.header()) && !tip.intersects(frame.banner())
                        && (page.notice() == null || !tip.intersects(page.notice()))
                        && (frame.pickButton() == null || !tip.intersects(frame.pickButton()))
                        && (frame.chatInput() == null || !tip.intersects(frame.chatInput())),
                        "the clock, title, promotion and controls stay clear of tips" + at);
            }
        }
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

        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void killersShareRequestsByNumberEvenWhenLocked(TestContext context) {
        List<Mate> mates = List.of(Mate.numbered(1, 0, null), Mate.numbered(2, 0, null),
                Mate.numbered(4, -1, BOMBER));
        View view = new View(Seat.KILLER, List.of(NINJA, KILLER), 0, null, null, List.of(), mates, List.of(), 2);
        // Even a matching synthetic UUID is irrelevant. / 即使本地 UUID 恰好与合成编号相同，也只看本人的编号。
        List<Member> team = SelfSelectChatLog.roster(view, Phase.CHOOSING, Mate.numberedId(1));
        check(team.stream().map(Member::self).toList().equals(List.of(false, true, false))
                && team.stream().map(Member::number).toList().equals(List.of(1, 2, 4))
                && team.stream().allMatch(member -> member.name().isEmpty()), "only our number marks us");
        check(SelfSelectChatLog.sender("ignored", 2, n -> n + " 号").equals("2 号")
                && SelfSelectChatLog.sender("ignored", 4, n -> "#" + n).equals("#4")
                && SelfSelectChatLog.sender("Lumi", 0, n -> "#" + n).equals("Lumi"), "sender labels");
        List<Row> rows = SelfSelectTabs.rows(view, Phase.CHOOSING);
        check(SelfSelectTabs.contested(view, rows, team) && SelfSelectTabs.wantedByOthers(rows.get(1), team) == 1
                && team.get(2).status() == Status.FINAL && BOMBER.equals(team.get(2).role()),
                "one competing number, a locked role from the start");
        View locked = new View(Seat.KILLER, List.of(), -1, BOMBER, null, List.of(TRAIT_A), mates, List.of(), 4);
        List<Member> seen = SelfSelectChatLog.roster(locked, Phase.CHOOSING, null);
        check(!locked.picks() && !locked.seat().talks() && locked.seat().signals()
                && SelfSelectTabs.phaseKey(locked, Phase.CHOOSING).equals("phase.choosing_locked")
                && SelfSelectTabs.phaseKey(locked, Phase.READING).equals("phase.reading")
                && SelfSelectTabs.result(locked, Phase.READING) == Result.NONE && seen.getLast().self()
                && seen.getFirst().status() == Status.UNNAMED_PICK, "a locked killer sees picks without guessing names");
        View dealt = new View(Seat.KILLER, view.options(), 0, KILLER, null, List.of(),
                List.of(Mate.numbered(1, 0, NINJA), Mate.numbered(2, 0, KILLER)), List.of(), 2);
        List<Member> finalTeam = SelfSelectChatLog.roster(dealt, Phase.READING, null);
        check(finalTeam.getLast().self() && KILLER.equals(finalTeam.getLast().role())
                && finalTeam.stream().allMatch(member -> member.status() == Status.FINAL), "the draw, by number");

        SelfSelectEmote ask = SelfSelectEmote.LET_ME_PICK;
        Row reading = rows.get(2);
        check(SelfSelectTabs.emoteOption(view, reading, ask) == 1 && SelfSelectTabs.emoteOption(view, rows.get(1), ask) == 0
                && SelfSelectTabs.emoteOption(view, reading, SelfSelectEmote.THANKS) == -1
                && SelfSelectTabs.emoteOption(view, null, ask) == -1
                && SelfSelectTabs.emoteOption(view, rows.getFirst(), ask) == -1
                && SelfSelectTabs.emoteOption(locked, reading, ask) == -1
                && SelfSelectTabs.emoteOption(dealt, SelfSelectTabs.rows(dealt, Phase.READING).get(1), ask) == -1,
                "only an offered row names a role, independently of the held pick");
        View shuffled = picker(Seat.KILLER, List.of(KILLER, NINJA), -1, mates);
        check(SelfSelectTabs.emoteOption(shuffled, reading, ask) == -1, "the same index now means another role");
        Frame frame = SelfSelectLayout.frame(new Spec(427, 240, true, Seat.KILLER, 2, 3, 3));
        View otherGroup = picker(Seat.KILLER, view.options(), 0, List.of(mates.getFirst(), mates.get(1), Mate.numbered(5, -1, null)));
        SelfSelectInputGuard guard = new SelfSelectInputGuard();
        guard.drawn(reading);
        check(guard.synced(deal(view, Phase.CHOOSING, 2, frame), deal(otherGroup, Phase.CHOOSING, 2, frame))
                && guard.stale(), "a numbered group change makes inputs stale even with identical boxes");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void emotesAndChatKeepOneReadingOrder(TestContext context) {
        SelfSelectChatLog chat = new SelfSelectChatLog();
        SelfSelectEmoteLog emotes = new SelfSelectEmoteLog();
        UUID self = UUID.randomUUID();
        UUID lumi = UUID.randomUUID();
        emotes.add(lumi, "Lumi", 0, 2, Optional.empty(), false, 100, -1);
        chat.add(self, "Me", "first message with several wrapped lines", self);
        emotes.add(self, "Me", 0, 0, Optional.of(GRAND_WITCH), true, 100, 0);
        emotes.add(lumi, "Lumi", 0, 3, Optional.empty(), false, 100, 0);
        chat.add(lumi, "Lumi", "last", self);
        List<Line> lines = SelfSelectChatLog.merge(chat.lines(84, FONT), emotes.lines().reversed(), 84, FONT,
                n -> "#" + n, line -> new Caption(line.role() == null ? line.emote().key() : "请让我选大魔女！"));
        List<Line> starts = lines.stream().filter(line -> line.part() == 0).toList();
        check(starts.stream().map(Line::sequence).toList().equals(List.of(0L, -1L, 1L, 2L, -1L))
                && starts.stream().map(Line::message).toList().equals(List.of(-1L, 0L, 0L, 0L, 1L)),
                "before the first message and twice after the same wrapped message: " + starts);
        check(starts.get(2).self() && starts.get(2).icon() == SelfSelectEmote.LET_ME_PICK
                && starts.get(2).text().startsWith("Me: 请") && lines.stream().filter(line -> line.icon() != null).count() == 3
                && lines.stream().allMatch(line -> line.bodyX() + FONT.applyAsInt(line.body().text()) <= 84)
                && lines.stream().filter(line -> line.part() == 0).allMatch(line -> line.bodyX()
                == FONT.applyAsInt(line.prefix()) + (line.icon() == null ? 0 : SelfSelectChatLog.ICON_WIDTH)),
                "icons fit once beside the sender");
        Line anchor = lines.stream().filter(line -> line.sequence() == 1 && line.part() == 1).findFirst().orElseThrow();
        chat.add(lumi, "Lumi", "newer", self);
        List<Line> wide = SelfSelectChatLog.merge(chat.lines(400, FONT), emotes.lines(), 400, FONT,
                n -> "#" + n, line -> new Caption("ok"));
        check(SelfSelectChatLog.scrollTo(lines, anchor) == lines.size() - 1 - lines.indexOf(anchor)
                && SelfSelectChatLog.scrollTo(wide, anchor) == 3, "the same emote stays anchored through a rewrap");
        emotes.clear();
        emotes.add(Mate.numberedId(3), "ignored", 3, 0, Optional.of(NINJA), false, 200, -1);
        List<Line> only = SelfSelectChatLog.merge(List.of(), emotes.lines(), 160, FONT, n -> n + " 号",
                line -> new Caption("请让我选忍者！"));
        check(only.size() == 1 && only.getFirst().text().equals("3 号: 请让我选忍者！")
                && only.getFirst().icon() == SelfSelectEmote.LET_ME_PICK, "no chat or local offer needed");
        context.complete();
    }

    /** Keep the identity span through the same breaks used for the picker and the echoed request.
     * 预览与回传的请求使用同一换行规则，每一行都应保留正确的身份颜色范围。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void emoteRoleColourFollowsTheArgumentAcrossLines(TestContext context) {
        int pink = 0xFFAACC;
        String role = "猫娘召唤师";
        Caption request = Caption.translated(Text.literal("请让我选").append(Text.literal(role).withColor(pink)).append("！"));
        SelfSelectEmoteLog emotes = new SelfSelectEmoteLog();
        emotes.add(Mate.numberedId(3), "", 3, 0, Optional.of(NINJA), false, 10, -1);
        // Same sentence as the locked killer capture. Leave the entire role with the final mark when it fits.
        // 已锁定杀手截图中的请求。装得下时，完整身份名和末尾标点一起换到下一行。
        List<Line> whole = SelfSelectChatLog.merge(List.of(), emotes.lines(), 112, FONT, n -> n + " 号", line -> request);
        check(whole.size() == 2 && whole.getFirst().body().role() == null && whole.getLast().text().equals(role + "！")
                && whole.getLast().body().role().equals(new RoleSpan(0, role.length(), pink))
                && whole.getFirst().bodyX() == whole.getLast().bodyX() && whole.getLast().prefix().isEmpty(),
                "continuation starts under the request and excludes punctuation: " + whole);
        for (int width : new int[]{84, 96, 112, 168}) {
            List<Line> lines = SelfSelectChatLog.merge(List.of(), emotes.lines(), width, FONT,
                    n -> n + " 号", line -> request);
            StringBuilder painted = new StringBuilder();
            StringBuilder yellow = new StringBuilder();
            int pieces = 0;
            for (Line line : lines) {
                Caption body = line.body();
                check(line.emote() && (line.icon() != null) == (line.part() == 0)
                        && line.bodyX() + FONT.applyAsInt(body.text()) <= width, "one icon, every part yellow: " + line);
                RoleSpan span = body.role();
                if (span == null) {
                    yellow.append(body.text());
                } else {
                    check(span.rgb() == pink && span.start() < span.end(), "nonempty identity ink on " + line);
                    painted.append(body.text(), span.start(), span.end());
                    yellow.append(body.text(), 0, span.start()).append(body.text(), span.end(), body.text().length());
                    pieces++;
                }
            }
            check(painted.toString().equals(role) && yellow.toString().equals("请让我选！")
                    && (width == 84 ? pieces >= 2 : pieces == 1), "role ink across wraps at " + width + ": " + lines);
            if (width == 96) {
                int shift = lines.getFirst().bodyX() - lines.getLast().bodyX();
                check(shift > 0 && shift <= SelfSelectChatLog.ICON_WIDTH, "one icon of slack saves the name");
            }
        }
        Caption repeat = Caption.translated(Text.literal("Let me pick ")
                .append(Text.literal("pick").withColor(pink)).append("!"));
        check(repeat.role().equals(new RoleSpan(12, 16, pink)) && repeat.wrap(66, FONT).equals(List.of(
                new Caption("Let me pick"), new Caption("pick!", new RoleSpan(0, 4, pink)))),
                "only the second pick is a role, including after dropping the space");
        Caption spaced = Caption.translated(Text.literal("Pick ").append(Text.literal("Red Fox").withColor(pink)).append("!"));
        check(spaced.wrap(48, FONT).equals(List.of(new Caption("Pick"), new Caption("Red Fox!", new RoleSpan(0, 7, pink)))),
                "keep multi-word roles together when they fit");
        Caption pair = Caption.translated(Text.literal("选").append(Text.literal("猫\uD83D\uDC37师").withColor(pink)).append("！"));
        check(pair.wrap(18, FONT).get(1).equals(new Caption("\uD83D\uDC37", new RoleSpan(0, 2, pink))),
                "a role span can cross a surrogate pair without splitting the glyph");
        SelfSelectChatLog chat = new SelfSelectChatLog();
        chat.add(null, "pick", repeat.text(), null);
        check(chat.lines(66, FONT).stream().noneMatch(line -> line.emote() || line.body().role() != null),
                "typing identical words never styles ordinary chat");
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
                check((line.part() == 0) == (line.nameChars() > 0) && line.nameChars() < line.text().length(),
                        "the sender shares the first line with the body and never repeats on continuations");
                if (line.nameChars() > 0) {
                    names++;
                }
            }
            check(names == log.messages().size(), "every message starts with its name at width " + width);
        }
        List<Line> wide = log.lines(10_000, FONT);
        check(wide.size() == 4 && wide.get(1).text().equals("Steve: hello") && wide.get(1).nameChars() == 7
                && wide.get(1).self(), "an unwrapped line is 'name: text' with the prefix marked: " + wide.get(1));

        // A long CJK body used to break at the space after the name even with room left beside it.
        // 长中文消息原来会在名字后的空格处换行，即使这一行仍有空位。
        SelfSelectChatLog inline = new SelfSelectChatLog();
        inline.add(self, "Steve", "你好世界你好", self);
        inline.add(self, "LongSender", "你好世界你好", self);
        check(inline.lines(60, FONT).stream().map(Line::text).toList()
                .equals(List.of("Steve: 你好", "世界你好", "Long…: 你好", "世界你好")),
                "the first line keeps the name and a full continuation still fits: " + inline.lines(60, FONT));
        Frame small = SelfSelectLayout.frame(new Spec(427, 240, true, Seat.WITCH, 2, 3, 6));
        SelfSelectChatLog conversation = new SelfSelectChatLog();
        conversation.add(null, "Lumi", "我选大魔女，你们别抢", self);
        conversation.add(self, "Player112", "行，我看看第二个怎么玩", self);
        conversation.add(null, "Mochi", "我还在看指南，等我一下", self);
        conversation.add(null, "Lumi", "快点选，只有二十秒，没选的话会随机分到一个身份", self);
        List<Line> conversationLines = conversation.lines(small.chatLog().width() - 4, FONT);
        check(SelfSelectLayout.maxChatScroll(small.chatLog(), conversationLines.size()) == 0,
                "the four-message conversation fits at scale 3: " + conversationLines);
        check(conversationLines.stream().noneMatch(line -> line.text().startsWith("，")),
                "the comma stays with the preceding word in the faction chat: " + conversationLines);

        // Match the screenshot's break after 秒 with the test font. Only the first line reserves the sender's width.
        // 用测试字体复现截图中“秒”后断行的情形，只有首行需要为发送者留宽度。
        SelfSelectChatLog punctuation = new SelfSelectChatLog();
        punctuation.add(null, "Lumi", "快点选，只有二十秒，没选的话", self);
        int beforeComma = FONT.applyAsInt("Lumi: 快点选，只有二十秒");
        check(punctuation.lines(beforeComma, FONT).stream().map(Line::text).toList()
                        .equals(List.of("Lumi: 快点选，只有二十", "秒，没选的话")),
                "a closing mark moves the previous glyph with it");
        punctuation.clear();
        punctuation.add(null, "LongSender", "「好！」再见", self);
        check(punctuation.lines(60, FONT).stream().map(Line::text).toList().equals(List.of("L…: 「好！」", "再见")),
                "the name leaves room for the first quoted group");
        punctuation.clear();
        punctuation.add(null, "Lumi", "好" + "！".repeat(8), self);
        List<Line> longRun = punctuation.lines(84, FONT);
        check(longRun.getFirst().nameChars() > 0 && longRun.stream().allMatch(line -> FONT.applyAsInt(line.text()) <= 84),
                "even a run too wide to keep together cannot hide the sender or overflow the chat");

        // The same paragraph wrapper serves the hints, promotion and draw result.
        // 提示、晋升说明和抽签结果也用同一个段落换行方法。
        for (char mark : "，。！？、；：」』）》…".toCharArray()) {
            check(SelfSelectChatLog.wrap("甲乙" + mark + "丙", 18, FONT).equals(List.of("甲", "乙" + mark, "丙")),
                    "a continuation never starts with " + mark);
        }
        for (char mark : "「『（《".toCharArray()) {
            check(SelfSelectChatLog.wrap("甲" + mark + "乙丙", 18, FONT).equals(List.of("甲", mark + "乙", "丙")),
                    "a line never ends with " + mark);
        }
        check(SelfSelectChatLog.wrap("甲乙 ！", 24, FONT).equals(List.of("甲", "乙 ！")),
                "a space cannot strand a closing mark");
        check(SelfSelectChatLog.wrap("甲乙\uD83D\uDE00！", 27, FONT).equals(List.of("甲乙", "\uD83D\uDE00！")),
                "a supplementary glyph moves whole with its closing mark");

        check(SelfSelectChatLog.wrap("aaa bbb ccc", 42, FONT).equals(List.of("aaa bbb", "ccc")),
                "Latin text breaks at a space, which is dropped: " + SelfSelectChatLog.wrap("aaa bbb ccc", 42, FONT));
        check(SelfSelectChatLog.wrap("aaaaaaaaaa", 24, FONT).equals(List.of("aaaa", "aaaa", "aa")),
                "a long word breaks where it must");
        check(SelfSelectChatLog.wrap("你好世界你好", 30, FONT)
                .equals(List.of("你好世", "界你好")), "CJK text breaks between ideographs");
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
     * The chat belongs to one communication group (the seat and its members): picks and the draw keep the log, a
     * re-deal into another faction or with other members empties it.
     * 聊天属于一个交流分组（分组及其成员）：选择与抽签不影响记录，重新发牌到另一阵营或成员变了则清空。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theChatIsForgottenWhenTheGroupChanges(TestContext context) {
        UUID self = UUID.randomUUID();
        UUID alex = UUID.randomUUID();
        UUID kim = UUID.randomUUID();
        List<Identifier> offer = List.of(GRAND_WITCH, ABYSS, ACCOMPLICE);
        List<Mate> mates = List.of(new Mate(alex, "Alex", -1, null), new Mate(self, "Steve", -1, null));
        Group witches = SelfSelectChatLog.group(picker(Seat.WITCH, offer, -1, mates));
        check(witches != null && witches.seat() == Seat.WITCH && witches.members().equals(Set.of(alex, self)),
                "a seat that talks has a group: the seat and its members");
        check(SelfSelectChatLog.group(View.NONE) == null && SelfSelectChatLog.group(viewer(CIVILIAN, List.of(),
                List.of())) == null && SelfSelectChatLog.group(picker(Seat.KILLER, List.of(NINJA, KILLER), 0,
                List.of())) == null, "no group for a player outside the opening, a viewer or a killer");
        List<Mate> later = List.of(new Mate(self, "Steve", 2, ACCOMPLICE), new Mate(alex, "Alex2", 0, GRAND_WITCH));
        check(witches.equals(SelfSelectChatLog.group(drawn(Seat.WITCH, offer, 2, ACCOMPLICE, BEWITCHED, List.of(),
                later))), "picks, names, order and the draw do not change the group");
        Group jiahao = SelfSelectChatLog.group(picker(Seat.JIAHAO, offer, -1, mates));
        Group joined = SelfSelectChatLog.group(picker(Seat.WITCH, offer, -1, List.of(mates.get(0), mates.get(1),
                new Mate(kim, "Kim", -1, null))));
        check(!witches.equals(jiahao) && !witches.equals(joined), "another faction or other members is another group");

        SelfSelectChatLog log = new SelfSelectChatLog();
        check(log.enter(witches) && !log.enter(witches), "entering the same group again changes nothing");
        log.add(alex, "Alex", "hello witches", self);
        log.add(self, "Steve", "hi", self);
        check(!log.enter(SelfSelectChatLog.group(picker(Seat.WITCH, offer, 1, later))) && log.messages().size() == 2,
                "a pick keeps the log");
        int revision = log.revision();
        check(log.enter(jiahao) && log.messages().isEmpty() && log.revision() != revision
                && log.lines(200, FONT).isEmpty(), "a re-deal into another faction empties the log");
        log.add(alex, "Alex", "hello jiahao", self);
        check(log.enter(joined) && log.messages().isEmpty(), "so do other members");
        log.add(alex, "Alex", "x", self);
        check(log.enter(null) && log.messages().isEmpty() && !log.enter(null), "and a seat that does not talk");
        log.enter(witches);
        log.add(alex, "Alex", "y", self);
        log.clear();
        check(log.messages().isEmpty() && log.enter(witches), "the end of the opening forgets the group too");
        context.complete();
    }

    /**
     * A reader who scrolled back stays on the line they were reading when lines arrive, when the cap drops the
     * oldest line, and when another width wraps the lines differently.
     * 往回翻看的玩家在新行到达、达到上限丢弃最早一行、宽度变化导致换行不同时，都停在原来阅读的那一行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aScrolledBackChatStaysOnItsLine(TestContext context) {
        UUID self = UUID.randomUUID();
        SelfSelectChatLog log = new SelfSelectChatLog();
        check(SelfSelectChatLog.scrollTo(log.lines(10_000, FONT), 0, 0) == 0, "an empty log has nothing to scroll to");
        for (int i = 0; i < SelfSelectChatLog.MAX_MESSAGES - 1; i++) {
            log.add(self, "Steve", "line " + i, self);
        }
        List<Line> lines = log.lines(10_000, FONT);
        check(lines.size() == SelfSelectChatLog.MAX_MESSAGES - 1 && lines.get(0).message() == 0
                && lines.get(0).part() == 0 && lines.get(98).message() == 98, "lines carry their message's number");
        Line reading = lines.get(lines.size() - 1 - 10);
        check(SelfSelectChatLog.scrollTo(lines, reading.message(), reading.part()) == 10,
                "the scroll of a line is how many lines lie below it");

        log.add(self, "Steve", "one more", self);
        lines = log.lines(10_000, FONT);
        int scroll = SelfSelectChatLog.scrollTo(lines, reading.message(), reading.part());
        check(lines.size() == SelfSelectChatLog.MAX_MESSAGES && scroll == 11
                && lines.get(lines.size() - 1 - scroll).equals(reading), "a new line pushes the reader one line back");

        // At the cap the line count no longer grows: the oldest line goes, and the reader still stays put.
        // 达到上限后行数不再增加：最早的一行被丢弃，读者仍停在原处。
        log.add(self, "Steve", "over the cap", self);
        lines = log.lines(10_000, FONT);
        scroll = SelfSelectChatLog.scrollTo(lines, reading.message(), reading.part());
        check(lines.size() == SelfSelectChatLog.MAX_MESSAGES && lines.get(0).message() == 1 && scroll == 12
                && lines.get(lines.size() - 1 - scroll).equals(reading),
                "at the cap the reader stays on the same line: scroll " + scroll);
        check(SelfSelectChatLog.scrollTo(lines, 0, 0) == lines.size() - 1,
                "a reader of the dropped line is left on the oldest line there is");

        // Another width: the message wraps into more lines; the reader stays on the same message.
        // 宽度变化：该消息换成更多行；读者仍停在同一条消息上。
        SelfSelectChatLog wrapped = new SelfSelectChatLog();
        wrapped.add(self, "Steve", "first", self);
        wrapped.add(self, "Steve", "aaaa bbbb cccc dddd eeee ffff", self);
        wrapped.add(self, "Steve", "last", self);
        List<Line> narrow = wrapped.lines(60, FONT);
        long parts = narrow.stream().filter(line -> line.message() == 1).count();
        check(parts >= 3 && narrow.stream().filter(line -> line.message() == 1).map(Line::part).toList()
                .equals(java.util.stream.IntStream.range(0, (int) parts).boxed().toList()),
                "the lines of one message are numbered from 0: " + parts);
        int second = SelfSelectChatLog.scrollTo(narrow, 1, 1);
        check(narrow.get(narrow.size() - 1 - second).message() == 1 && narrow.get(narrow.size() - 1 - second).part() == 1,
                "a continuation line is found by its part");
        List<Line> wide = wrapped.lines(10_000, FONT);
        check(wide.size() == 3 && SelfSelectChatLog.scrollTo(wide, 1, 2) == 1,
                "when the part no longer exists, the nearest earlier line of the same message");
        context.complete();
    }

    /**
     * A name too long for its place is cut with an ellipsis and fits; one that fits is left alone. Checked with long
     * role names of both languages at the narrowest rows there are: the smallest window the game scales to (320x240)
     * and the next common one (427x240), with the faction column, a scrolling list and the picked row's chip. No
     * width is promised to a name: it is cut to the room there is, and that room ends before the chip and inside the
     * row.
     * 放不下的名字以省略号截断后能放下；放得下的保持原样。用两种语言的长身份名在最窄的行上检查：游戏缩放所能得到的最小窗口
     * （320x240）与次小的常见窗口（427x240），带阵营栏、可滚动的列表以及已选行的徽记。不保证名字有多宽：名字按现有宽度截断，而这段
     * 宽度在徽记之前、行之内结束。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void longNamesAreCutWithAnEllipsis(TestContext context) {
        for (int width : new int[]{320, 427}) {
            String at = " at " + width + "x240";
            Frame narrow = SelfSelectLayout.frame(new Spec(width, 240, true, Seat.WITCH, 2, 3, 13));
            // Test both marks at once, in the same order and with the same gaps as the screen.
            // 两个标记同时出现，按与界面相同的顺序和间隔检查。
            Frame shortList = SelfSelectLayout.frame(new Spec(width, 240, true, Seat.WITCH, 2, 3, 3));
            int plainRoom = SelfSelectLayout.nameRoom(shortList, 0);
            int scrollingRoom = SelfSelectLayout.nameRoom(narrow, 0);
            int pickedRoom = SelfSelectLayout.nameRoom(narrow, SelfSelectLayout.PICK_MARK);
            int badges = SelfSelectLayout.PICK_MARK + SelfSelectLayout.MARK_GAP + SelfSelectLayout.MATE_MARK;
            int sharedRoom = SelfSelectLayout.nameRoom(narrow, badges);
            check(SelfSelectLayout.nameRoom(shortList, badges) >= FONT.applyAsInt("隙行者")
                    && shortList.pickButton().width() - SelfSelectLayout.BUTTON_MARGINS >= 5 * 9 + 4,
                    "three Chinese glyphs fit beside both marks and on the switch button" + at);
            check(SelfSelectLayout.maxListScroll(shortList) == 0 && SelfSelectLayout.maxListScroll(narrow) > 0,
                    "three rows fit, thirteen scroll" + at);
            check(plainRoom == narrow.listView().width() - SelfSelectLayout.NAME_INSET - SelfSelectLayout.NAME_MARGIN
                    && scrollingRoom == plainRoom - SelfSelectLayout.SCROLLBAR
                    && pickedRoom == scrollingRoom - SelfSelectLayout.PICK_MARK - SelfSelectLayout.MARK_GAP
                    && sharedRoom == scrollingRoom - badges - SelfSelectLayout.MARK_GAP && sharedRoom >= 18,
                    "name room: " + plainRoom + " / " + scrollingRoom + " / " + pickedRoom + " / " + sharedRoom + at);
            Rect row = SelfSelectLayout.row(narrow, 1, 0);
            int rowRight = SelfSelectLayout.rowRight(narrow);
            int nameX = row.x() + SelfSelectLayout.NAME_INSET;
            int chipRight = rowRight - SelfSelectLayout.NAME_MARGIN;
            Rect gutter = SelfSelectLayout.listScrollbar(narrow);
            check(nameX + sharedRoom < chipRight - badges && nameX + pickedRoom < chipRight - SelfSelectLayout.PICK_MARK
                    && chipRight <= rowRight && gutter != null && rowRight == gutter.x()
                    && nameX + scrollingRoom <= chipRight && nameX > row.x(),
                    "a name ends before either badge and both end before the scrollbar" + at);
            for (int room : new int[]{plainRoom, scrollingRoom, pickedRoom, sharedRoom}) {
                namesFit(room);
            }
            // The faction column's roster rows: a member's name and pick are cut to the row, less its scrollbar.
            // 阵营栏名单的各行：成员名字与所选身份按行宽截断，再减去滚动条。
            Rect member = SelfSelectLayout.member(narrow, 0, 0);
            SelfSelectLayout.Cells cells = SelfSelectLayout.cells(narrow, 12, member, 300);
            namesFit(cells.name().width());
            namesFit(cells.status().width());
        }
        check(SelfSelectLayout.nameRoom(SelfSelectLayout.frame(new Spec(40, 30, true, Seat.WITCH, 0, 0, 13)), 60) == 0,
                "never negative");
        check(SelfSelectChatLog.ellipsize("Team Jiahao", 0, FONT).equals("\u2026"), "no room leaves the ellipsis alone");
        context.complete();
    }

    private static void namesFit(int room) {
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
            expect(lang, language, KEY + "phase.choosing_viewer", 0);
            expect(lang, language, KEY + "phase.choosing_locked", 0);
            expect(lang, language, KEY + "phase.reading", 0);
            expect(lang, language, KEY + "seconds", 0);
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
            expect(lang, language, KEY + "change", 0);
            expect(lang, language, KEY + "pick_role", 1);
            expect(lang, language, KEY + "change_role", 1);
            expect(lang, language, KEY + "pending", 0);
            expect(lang, language, KEY + "result.won", 0);
            expect(lang, language, KEY + "result.lost", 1);
            expect(lang, language, KEY + "result.random", 0);
            expect(lang, language, KEY + "result.role", 1);
            expect(lang, language, KEY + "unlimited", 0);
            expect(lang, language, KEY + "unlimited_hint", 0);
            expect(lang, language, KEY + "wanted", 1);
            expect(lang, language, KEY + "picked", 0);
            expect(lang, language, KEY + "picked_chip", 0);
            expect(lang, language, KEY + "hint_unpicked", 0);
            expect(lang, language, KEY + "hint_picked", 0);
            expect(lang, language, KEY + "hint_shared", 0);
            expect(lang, language, KEY + "starts_as_note", 2);
            expect(lang, language, KEY + "roster", 0);
            check(FONT.applyAsInt(lang.get(KEY + "roster").getAsString()) + 6 <= SelfSelectLayout.ROSTER_TITLE,
                    language + " roster title stays clear of compact pops");
            expect(lang, language, KEY + "you", 0);
            expect(lang, language, KEY + "mate.number", 1);
            expect(lang, language, KEY + "team_emotes", 0);
            expect(lang, language, KEY + "team_emotes.empty", 0);
            expect(lang, language, KEY + "emotes", 0);
            expect(lang, language, KEY + "emotes.close", 0);
            expect(lang, language, KEY + "reference", 0);
            expect(lang, language, KEY + "chat.enter", 0);
            for (SelfSelectEmote emote : SelfSelectEmote.values()) {
                expect(lang, language, emote.translationKey(), 0);
                String shortKey = KEY + "short." + emote.key();
                expect(lang, language, shortKey, 0);
                String compactKey = KEY + "compact." + emote.key();
                expect(lang, language, compactKey, 0);
                for (int width : new int[]{320, 427, 640}) {
                    Picker tray = SelfSelectLayout.frame(new Spec(width, width == 640 ? 360 : 240,
                            true, Seat.WITCH, 2, 3, 6)).picker(true);
                    String word = lang.get(shortKey).getAsString();
                    if (FONT.applyAsInt(word) >= tray.labelWidth()) {
                        word = lang.get(compactKey).getAsString();
                    }
                    check(!word.contains("…") && FONT.applyAsInt(word) <= tray.label(emote.id()).width(),
                            language + " complete label for " + emote + " at " + width);
                }
            }
            expect(lang, language, SelfSelectEmote.LET_ME_PICK.roleTranslationKey(), 1);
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
        check(placeholders(text) == arguments, language + " " + key + " takes " + arguments + " argument(s): " + text);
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

    /**
     * How many arguments {@code text} takes: the count of its {@code %s}, or, when it numbers them ({@code %n$s}), the
     * highest number, provided every number from 1 up to it is used. -1 for a text that mixes the two styles or
     * skips a number (so {@code %1$s %1$s} takes one argument, not two).
     * {@code text} 接受的参数个数：{@code %s} 的个数；若带序号（{@code %n$s}）则为最大序号，且 1 到该序号都必须用到。两种写法混用或
     * 跳号时为 -1（因此 {@code %1$s %1$s} 接受一个参数，而不是两个）。
     */
    private static int placeholders(String text) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("%(?:(\\d+)\\$)?s").matcher(text);
        int plain = 0;
        Set<Integer> numbered = new TreeSet<>();
        while (matcher.find()) {
            if (matcher.group(1) == null) {
                plain++;
            } else {
                numbered.add(Integer.parseInt(matcher.group(1)));
            }
        }
        if (numbered.isEmpty()) {
            return plain;
        }
        for (int index = 1; index <= numbered.size(); index++) {
            if (!numbered.contains(index)) {
                return -1;
            }
        }
        return plain == 0 ? numbered.size() : -1;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
