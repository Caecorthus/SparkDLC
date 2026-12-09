package dev.caecorthus.sparkdlc.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.GhostArtHandVisibility;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostFormRules;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx.SackGhostFxRules;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHudRules;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHudRules.KeyHint;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHudRules.Line;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHudRules.Panel;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHudRules.State;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHudRules.Target;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHudRules.Veil;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostInstinctRules;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostInstinctRules.Verdict;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintHudLayoutRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.doctor4t.wathe.api.WatheRoles;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 布袋鬼 the Sack Ghost, the client (UI) part as pure rules (no client class is loaded: this runs on the test server):
 * the two corner rows and the two reserved corner rows, the status panel's lines and its place between the top-left
 * corner block and the bottom-left effect row, the crosshair target line, the gun warning, the Veil's cover, how each
 * form is drawn, the instinct verdicts, the arts hidden in hand by item alone, and that every text the HUD can show
 * exists in both languages with the arguments the HUD passes.
 * 布袋鬼的客户端（界面）部分，以纯规则测试（不加载任何客户端类：运行在测试服务端上）：角落两行及其预留的两行、状态面板的各行及其
 * 在左上角区块与左下角效果行之间的位置、准星目标行、枪械警示、鬼遮眼的遮挡、各形态如何绘制、本能的判定、仅按物品隐藏的手持诡物，
 * 以及 HUD 可能显示的每条文字在两种语言中都存在且参数个数与 HUD 传入的一致。
 */
public final class SackGhostClientGameTest implements FabricGameTest {
    private static final int FONT = 9;
    private static final float EPSILON = 1.0E-4F;

    private static State state(int stage, float fear, int drawCooldown, int realmCooldown, boolean realmOpen,
                               int realmRemaining, int marks) {
        return new State(stage, fear, 20, drawCooldown, realmCooldown, realmOpen, realmRemaining, marks,
                0, 0, 0, 0, 0, SackGhostRules.THREAT_NONE, false);
    }

    // ---- Corner rows / 角落两行 ----

    /**
     * The draw row is always there; the realm row appears at stage 3 and takes the corner slot, the draw above it.
     * 抽取行始终存在；里世界行在 3 阶段出现并占据角落位，抽取行在其上方。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCornerShowsTheDrawAndFromStageThreeTheRealm(TestContext context) {
        Line ready = SackGhostHudRules.drawRow(0);
        check(ready.key().equals(SackGhostHudRules.DRAW_READY_KEY) && ready.keyHint() == KeyHint.ABILITY
                && ready.numbers().isEmpty() && ready.color() == SackGhostHudRules.STAGE_COLOR,
                "a ready draw names the ability key");
        check(SackGhostHudRules.drawRow(-5).equals(ready), "a negative cooldown is ready");
        Line cooling = SackGhostHudRules.drawRow(401);
        check(cooling.key().equals(SackGhostHudRules.DRAW_COOLDOWN_KEY) && cooling.keyHint() == KeyHint.NONE
                && cooling.numbers().equals(List.of(21)) && cooling.color() == SackGhostHudRules.COOLDOWN_COLOR
                && SackGhostHudRules.COOLDOWN_COLOR == FiendDashHudRules.COOLDOWN_COLOR,
                "a cooling draw shows whole seconds rounded up, in the shared cooldown grey");
        check(SackGhostHudRules.drawRow(1).numbers().equals(List.of(1))
                && SackGhostHudRules.drawRow(400).numbers().equals(List.of(20)), "1 tick = 1 s, 400 ticks = 20 s");

        check(SackGhostHudRules.realmRow(1, false, 0, 0, 0) == null && SackGhostHudRules.realmRow(2, true, 90, 1, 0) == null
                && SackGhostHudRules.realmRow(0, false, 0, 0, 0) == null, "no realm row below stage 3");
        Line realmReady = SackGhostHudRules.realmRow(SackGhostRules.REALM_STAGE, false, 0, 0, 0);
        check(realmReady != null && realmReady.key().equals(SackGhostHudRules.REALM_READY_KEY)
                && realmReady.keyHint() == KeyHint.SECONDARY && realmReady.numbers().isEmpty(),
                "a ready realm names Role Skill 2");
        Line realmCooling = SackGhostHudRules.realmRow(4, false, 0, 0, 1199);
        check(realmCooling != null && realmCooling.key().equals(SackGhostHudRules.REALM_COOLDOWN_KEY)
                && realmCooling.numbers().equals(List.of(60)) && realmCooling.color() == SackGhostHudRules.COOLDOWN_COLOR,
                "a cooling realm shows its seconds");
        Line open = SackGhostHudRules.realmRow(3, true, 95, 3, 1199);
        check(open != null && open.key().equals(SackGhostHudRules.REALM_ACTIVE_KEY)
                && open.numbers().equals(List.of(5, 3)) && open.color() == SackGhostHudRules.ACTIVE_COLOR,
                "an open realm shows the seconds left and the marks, whatever the cooldown says");
        check(SackGhostHudRules.realmRow(3, true, 0, -2, 0).numbers().equals(List.of(0, 0)),
                "the mark count never shows below 0");

        List<Line> early = SackGhostHudRules.cornerRows(state(2, 0.0F, 0, 0, false, 0, 0));
        check(early.size() == 1 && early.get(0).key().equals(SackGhostHudRules.DRAW_READY_KEY),
                "before stage 3 the draw row alone sits in the corner slot");
        List<Line> late = SackGhostHudRules.cornerRows(state(3, 0.0F, 100, 0, false, 0, 0));
        check(late.size() == 2 && late.get(0).key().equals(SackGhostHudRules.REALM_READY_KEY)
                && late.get(1).key().equals(SackGhostHudRules.DRAW_COOLDOWN_KEY),
                "from stage 3: the realm row in the corner slot, the draw row above it");
        context.complete();
    }

    /**
     * The rows use the shared corner layout, lift above the hotbar together, and the two rows are reserved for the
     * Sack Ghost alone among the roles this test names.
     * 两行使用共享的角落布局、一同抬升到快捷栏之上；在本测试提到的职业中，只为布袋鬼预留这两行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCornerRowsShareTheLayoutAndAreReserved(TestContext context) {
        check(SackGhostHudRules.rowX(480, 100) == FiendDashHudRules.rowX(480, 100) && SackGhostHudRules.rowX(480, 100) == 375,
                "right-aligned with the shared 5 px padding");
        int lower = SackGhostHudRules.rowY(0, 480, 270, 100, FONT);
        check(lower == FiendDashHudRules.rowY(480, 270, 100, FONT, false) && lower == 270 - 5 - FONT,
                "the corner slot is the shared corner line");
        check(SackGhostHudRules.rowY(1, 480, 270, 100, FONT) == lower - FONT - FiendDashHudRules.ROW_GAP,
                "the upper row is one row above");
        // A row wide enough to reach the hotbar column lifts both rows. / 宽到会伸入快捷栏列的一行会把两行都抬起来。
        int lifted = SackGhostHudRules.rowY(0, 480, 270, 200, FONT);
        check(lifted == 270 - FiendDashHudRules.LIFTED_BOTTOM_OFFSET - FONT
                && SackGhostHudRules.rowY(1, 480, 270, 200, FONT) == lifted - FONT - FiendDashHudRules.ROW_GAP,
                "both rows lift above the hotbar together");

        // The Karma line any player can carry stays above the two rows. / 任何玩家都可能带有的业障行保持在这两行之上。
        check(SaintHudLayoutRules.reservedBottomHeight(SackGhostRules.ROLE_ID, FONT, false) == FONT * 2 + 2 + 5
                && SaintHudLayoutRules.reservedBottomHeight(SackGhostRules.ROLE_ID, FONT, true) == FONT * 2 + 2 + 5
                && SaintHudLayoutRules.rightPadding(SackGhostRules.ROLE_ID, false) == 5,
                "two corner rows and the 5 px padding are reserved for the Sack Ghost");
        check(SaintHudLayoutRules.reservedBottomHeight(WatheRoles.CIVILIAN.identifier(), FONT, false) == 0
                && SaintHudLayoutRules.reservedBottomHeight(WatheRoles.KILLER.identifier(), FONT, false) == 0
                && SaintHudLayoutRules.rightPadding(WatheRoles.KILLER.identifier(), false) == 0,
                "an ordinary civilian or killer reserves nothing");

        check(SackGhostHudRules.showsHud(false, true, 0, true, true, true, false, 1), "shown in the ghost's round");
        check(!SackGhostHudRules.showsHud(true, true, 0, true, true, true, false, 1), "hidden on F1");
        check(!SackGhostHudRules.showsHud(false, false, 0, true, true, true, false, 1), "hidden outside an active round");
        check(!SackGhostHudRules.showsHud(false, true, 3, true, true, true, false, 1), "hidden during the round fade");
        check(!SackGhostHudRules.showsHud(false, true, 0, false, true, true, false, 1), "hidden without the train HUD");
        check(!SackGhostHudRules.showsHud(false, true, 0, true, false, true, false, 4), "hidden for every other role");
        check(!SackGhostHudRules.showsHud(false, true, 0, true, true, false, false, 1), "hidden when dead or watching");
        check(!SackGhostHudRules.showsHud(false, true, 0, true, true, true, true, 1), "hidden while swallowed");
        check(!SackGhostHudRules.showsHud(false, true, 0, true, true, true, false, 0),
                "hidden until the server started the ghost's round");
        context.complete();
    }

    // ---- Status panel / 状态面板 ----

    /**
     * Stage and progress, arts carried, substitute death, and the Shroud / Echo lines only while they run.
     * 阶段与进度、携带的诡物、替死；隐身与回响两行只在进行时出现。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePanelListsStageArtsEscapeShroudAndEcho(TestContext context) {
        State plain = new State(1, 90.9F, 20, 0, 0, false, 0, 0, 0, 0, 0, 0, 2, 0, false);
        List<Line> lines = SackGhostHudRules.panelLines(plain, Target.NONE);
        check(lines.size() == 3, "stage, arts and substitute death when nothing else runs, was " + lines.size());
        check(lines.get(0).key().equals(SackGhostHudRules.STAGE_KEY)
                && lines.get(0).numbers().equals(List.of(1, 90, SackGhostRules.stageThreshold(2, 20)))
                && lines.get(0).color() == SackGhostHudRules.STAGE_COLOR, "stage 1: fear 90 of the stage 2 threshold");
        check(lines.get(1).key().equals(SackGhostHudRules.ARTS_KEY)
                && lines.get(1).numbers().equals(List.of(2, SackGhostRules.MAX_ART_ITEMS))
                && lines.get(1).color() == SackGhostHudRules.STOCK_COLOR, "arts carried of 4");
        check(lines.get(2).key().equals(SackGhostHudRules.ESCAPE_READY_KEY) && lines.get(2).numbers().isEmpty()
                && lines.get(2).color() == SackGhostHudRules.IDLE_COLOR, "substitute death ready");
        check(Math.abs(SackGhostHudRules.stageProgress(plain) - SackGhostRules.stageProgress(1, 90.9F, 20)) < EPSILON
                && SackGhostHudRules.stageProgress(plain) > 0.0F && SackGhostHudRules.stageProgress(plain) < 1.0F,
                "the bar is the rule's stage progress");

        State top = new State(SackGhostRules.MAX_STAGE, 2000.0F, 20, 0, 0, false, 0, 0, 2999, 0, 0, 0, 4, 0, false);
        List<Line> topLines = SackGhostHudRules.panelLines(top, Target.NONE);
        check(topLines.get(0).key().equals(SackGhostHudRules.STAGE_MAX_KEY)
                && topLines.get(0).numbers().equals(List.of(4, 2000)), "stage 4 names no next threshold");
        check(topLines.get(2).key().equals(SackGhostHudRules.ESCAPE_COOLDOWN_KEY)
                && topLines.get(2).numbers().equals(List.of(150)) && topLines.get(2).color() == SackGhostHudRules.IDLE_COLOR,
                "substitute death recharging: seconds");

        State busy = new State(3, 500.0F, 20, 0, 0, false, 0, 0, 3000, 239, 41, 160, 9, 0, false);
        List<Line> busyLines = SackGhostHudRules.panelLines(busy, new Target(true, 15, 20));
        List<String> keys = new ArrayList<>();
        for (Line line : busyLines) {
            keys.add(line.key());
        }
        check(keys.equals(List.of(SackGhostHudRules.STAGE_KEY, SackGhostHudRules.ARTS_KEY,
                        SackGhostHudRules.ESCAPE_ACTIVE_KEY, SackGhostHudRules.SHROUD_KEY, SackGhostHudRules.ECHO_KEY,
                        SackGhostHudRules.TARGET_KEY)), "the order of the six lines, was " + keys);
        check(busyLines.get(2).numbers().equals(List.of(12)) && busyLines.get(2).color() == SackGhostHudRules.ACTIVE_COLOR,
                "the running shade wins over its cooldown, in the active colour");
        check(busyLines.get(3).numbers().equals(List.of(3)) && busyLines.get(4).numbers().equals(List.of(8))
                && busyLines.get(4).color() == SackGhostHudRules.TARGET_COLOR, "Shroud 3 s, Echo return 8 s");
        check(SackGhostHudRules.panelLines(new State(1, Float.NaN, 20, 0, 0, false, 0, 0, 0, 0, 0, 0, -3, 0, false),
                Target.NONE).get(0).numbers().get(1) == 0, "a broken fear value shows 0");
        context.complete();
    }

    /**
     * The crosshair target line: SAN or virtual health and what a hit would do.
     * 准星目标行：心情值或虚拟血量，以及出手会发生什么。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTargetLineSaysWhatAHitWouldDo(TestContext context) {
        check(SackGhostHudRules.targetLine(Target.NONE, false) == null && SackGhostHudRules.targetLine(Target.NONE, true) == null
                && SackGhostHudRules.targetLine(null, true) == null, "nobody on the target line: no line");
        Line devour = SackGhostHudRules.targetLine(new Target(true, 15, 20), false);
        check(devour.key().equals(SackGhostHudRules.TARGET_KEY) && devour.numbers().equals(List.of(15))
                && SackGhostHudRules.STATE_DEVOUR_KEY.equals(devour.stateKey())
                && devour.color() == SackGhostHudRules.TARGET_COLOR, "15 SAN outside the realm: can be devoured");
        check(SackGhostHudRules.STATE_DEVOUR_KEY.equals(SackGhostHudRules.targetLine(new Target(true, 0, 20), false).stateKey()),
                "0 SAN: can be devoured");
        check(SackGhostHudRules.STATE_NEED_SAN_KEY.equals(SackGhostHudRules.targetLine(new Target(true, 16, 20), false).stateKey())
                && SackGhostHudRules.STATE_NEED_SAN_KEY.equals(
                        SackGhostHudRules.targetLine(new Target(true, 100, 20), false).stateKey()),
                "above 15 SAN: the devour's condition");
        Line noMood = SackGhostHudRules.targetLine(new Target(true, -1, 20), false);
        check(noMood.key().equals(SackGhostHudRules.TARGET_NO_MOOD_KEY) && noMood.numbers().isEmpty()
                && noMood.stateKey() == null, "no real mood outside the realm: cannot be devoured");

        Line strike = SackGhostHudRules.targetLine(new Target(true, 8, 20), true);
        check(strike.key().equals(SackGhostHudRules.TARGET_KEY) && strike.numbers().equals(List.of(8))
                && SackGhostHudRules.STATE_STRIKE_KEY.equals(strike.stateKey()),
                "in the realm even a low SAN reads: melee drains (no devour there)");
        Line virtual = SackGhostHudRules.targetLine(new Target(true, -1, 12), true);
        check(virtual.key().equals(SackGhostHudRules.TARGET_VIRTUAL_KEY) && virtual.numbers().equals(List.of(12))
                && SackGhostHudRules.STATE_STRIKE_VIRTUAL_KEY.equals(virtual.stateKey()),
                "no real mood in the realm: the virtual health");
        check(SackGhostHudRules.STATE_MARKED_KEY.equals(SackGhostHudRules.targetLine(new Target(true, -1, 0), true).stateKey()),
                "virtual health 0 in the realm: marked");
        check(SackGhostHudRules.STATE_MARKED_KEY.equals(
                        SackGhostHudRules.targetLine(new Target(true, 0, 0, true), true).stateKey())
                        && SackGhostHudRules.STATE_MARKED_KEY.equals(
                        SackGhostHudRules.targetLine(new Target(true, -1, 6, true), true).stateKey())
                        && SackGhostHudRules.STATE_DEVOUR_KEY.equals(
                        SackGhostHudRules.targetLine(new Target(true, 0, 0, true), false).stateKey()),
                "a synced mark reads marked for a real-mood target too, in the realm only");
        context.complete();
    }

    /**
     * The panel sits on the left edge, centred, clear of the top-left corner block and of the effect row.
     * 面板贴左侧边缘并居中，避开左上角区块与效果行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePanelStaysBetweenTheCornerBlockAndTheEffectRow(TestContext context) {
        int lineHeight = FONT + SackGhostHudRules.PANEL_LINE_GAP;
        int innerHeight = SackGhostHudRules.PANEL_PADDING * 2 + 3 * lineHeight + SackGhostHudRules.BAR_BLOCK;
        Panel free = SackGhostHudRules.panel(480, 270, 100, 3, FONT, 40, 242, 1.0F);
        check(free.x() == SackGhostHudRules.PANEL_LEFT && free.width() == 108 && free.height() == innerHeight
                && free.y() == (270 - innerHeight) / 2 && free.innerWidth() == 108 && free.innerHeight() == innerHeight,
                "room enough: centred on the left edge, as wide as its widest line plus the padding");
        check(SackGhostHudRules.panel(480, 270, 10, 3, FONT, 40, 242, 1.0F).width() == SackGhostHudRules.PANEL_MIN_WIDTH,
                "never narrower than 80");
        check(SackGhostHudRules.panel(480, 270, 400, 3, FONT, 40, 242, 1.0F).width() == (int) (480 * 0.36F),
                "never wider than 36 % of the screen");
        check(SackGhostHudRules.panel(1920, 1080, 400, 3, FONT, 40, 1052, 1.0F).width() == SackGhostHudRules.PANEL_MAX_WIDTH,
                "never wider than 210");
        check(SackGhostHudRules.panel(200, 270, 400, 3, FONT, 40, 242, 1.0F).width() == SackGhostHudRules.PANEL_MIN_WIDTH,
                "a tiny screen still gets the 80 minimum");

        // A deep corner block (long task list) pushes the panel down. / 很深的左上角区块（任务列表很长）把面板往下推。
        Panel pushedDown = SackGhostHudRules.panel(480, 270, 100, 3, FONT, 150, 242, 1.0F);
        check(pushedDown.y() == 150 + SackGhostHudRules.PANEL_CLEARANCE, "kept 6 px below the corner block");
        // Six lines on a short screen: kept above the effect row. / 矮屏幕上的六行：保持在效果行之上。
        Panel pushedUp = SackGhostHudRules.panel(480, 200, 100, 6, FONT, 10, 110, 1.0F);
        check(pushedUp.bottom() == 110 - SackGhostHudRules.PANEL_CLEARANCE && pushedUp.y() >= 10 + SackGhostHudRules.PANEL_CLEARANCE,
                "kept 6 px above the effect row");
        // Both cannot hold: the corner block wins. / 两者无法同时满足：以左上角区块为准。
        Panel squeezed = SackGhostHudRules.panel(480, 200, 100, 6, FONT, 120, 172, 1.0F);
        check(squeezed.y() == 120 + SackGhostHudRules.PANEL_CLEARANCE, "never over the corner block");

        check(SackGhostHudRules.panelScale(1.0D) == 1.0F && SackGhostHudRules.panelScale(2.0D) == 1.0F
                && SackGhostHudRules.panelScale(3.0D) == SackGhostHudRules.PANEL_SMALL_SCALE
                && SackGhostHudRules.panelScale(4.0D) == SackGhostHudRules.PANEL_SMALL_SCALE, "0.75 at GUI scale 3 and above");
        Panel small = SackGhostHudRules.panel(480, 270, 100, 3, FONT, 40, 242, SackGhostHudRules.PANEL_SMALL_SCALE);
        check(small.innerWidth() == 108 && small.width() == 81 && small.height() == (int) Math.ceil(innerHeight * 0.75F)
                && small.scale() == 0.75F, "the scaled panel takes 0.75 of the room");
        check(SackGhostHudRules.lineFit(108, 100) == 1.0F && Math.abs(SackGhostHudRules.lineFit(108, 200) - 0.5F) < EPSILON
                && SackGhostHudRules.lineFit(108, 0) == 1.0F, "a line wider than the text column is squeezed into it");
        context.complete();
    }

    // ---- Gun warning / 枪械警示 ----

    /**
     * One text near the ghost, "carrying" or "holding" near its body, and the big sign only for a gun in hand.
     * 布袋鬼附近只有一句；本体附近区分“带着”与“拿着”；只有手持枪时才有大号警示。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theGunWarningFollowsTheThreatLevel(TestContext context) {
        check(SackGhostHudRules.threatKey(SackGhostRules.THREAT_NONE, false) == null
                && SackGhostHudRules.threatKey(SackGhostRules.THREAT_NONE, true) == null, "no threat: no warning");
        check(SackGhostHudRules.THREAT_KEY.equals(SackGhostHudRules.threatKey(SackGhostRules.THREAT_CARRIED, false))
                && SackGhostHudRules.THREAT_KEY.equals(SackGhostHudRules.threatKey(SackGhostRules.THREAT_HELD, false)),
                "near the ghost: one text for both levels");
        check(SackGhostHudRules.THREAT_BODY_KEY.equals(SackGhostHudRules.threatKey(SackGhostRules.THREAT_CARRIED, true))
                && SackGhostHudRules.THREAT_BODY_HELD_KEY.equals(SackGhostHudRules.threatKey(SackGhostRules.THREAT_HELD, true)),
                "near the body: carrying or holding");
        check(!SackGhostHudRules.showsDanger(SackGhostRules.THREAT_NONE) && !SackGhostHudRules.showsDanger(SackGhostRules.THREAT_CARRIED)
                && SackGhostHudRules.showsDanger(SackGhostRules.THREAT_HELD), "the big sign only for a gun in hand");
        check(SackGhostHudRules.threatY(270) == 54 && SackGhostHudRules.threatY(40) == SackGhostHudRules.THREAT_MIN_Y,
                "a fifth of the screen height, never above 12");
        // The realm timer panel (y 38..53, 38..66 when condemned) and the task compass stand above the warning.
        // 里世界倒计时面板（y 38..53，被判死时 38..66）与任务罗盘位于警示上方。
        check(SackGhostHudRules.threatY(270, 0) == 54 && SackGhostHudRules.threatY(270, 53) == 56
                && SackGhostHudRules.threatY(480, 53) == 96 && SackGhostHudRules.threatY(40, 66) == 69,
                "the warning stands under the realm panel and the compass, 3 px clear");
        check(SackGhostHudRules.under(38, 0) == 38 && SackGhostHudRules.under(38, 20) == 38
                && SackGhostHudRules.under(38, 52) == 55 && SackGhostHudRules.TOP_CENTRE_GAP == 3,
                "the realm panel rests at y 38 and gives way to the compass");
        check(SackGhostHudRules.threatFit(480, 200) == 1.0F && Math.abs(SackGhostHudRules.threatFit(216, 400) - 0.5F) < EPSILON,
                "squeezed to stay 8 px inside the screen");
        check(SackGhostHudRules.DANGER_SCALE == 2.0F && SackGhostHudRules.DANGER_OFFSET_Y == 14
                && SackGhostHudRules.THREAT_COLOR == 0xFFFF7777 && SackGhostHudRules.DANGER_COLOR == 0xFFFF2020,
                "the sign is double size, 14 px below the text");
        context.complete();
    }

    // ---- Veil cover / 鬼遮眼遮挡 ----

    /**
     * The hands close over 12 ticks and let go over the last 5; a renewed Veil closes again, a sync correction does not.
     * 黑手用 12 刻合拢、在最后 5 刻松开；被刷新的鬼遮眼重新合拢，同步修正则不会。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theVeilClosesTwoHandsAndLetsGo(TestContext context) {
        int total = SackGhostRules.VEIL_DURATION_TICKS;
        check(SackGhostHudRules.veil(0, total, 0.0F) == null && SackGhostHudRules.veil(-1, total, 0.5F) == null,
                "nothing left: no cover");
        Veil start = SackGhostHudRules.veil(total, total, 0.0F);
        check(start != null && start.close() == 0.0F && start.release() == 1.0F
                && start.color() == (SackGhostHudRules.VEIL_ALPHA << 24 | SackGhostHudRules.VEIL_RGB)
                && Math.abs(start.reach(480) - 480 * 0.08F) < 0.01F, "the first frame: hands at the edges, alpha 245");
        Veil half = SackGhostHudRules.veil(total - 6, total, 0.0F);
        check(half != null && Math.abs(half.close() - 0.5F) < EPSILON, "half closed after 6 ticks");
        Veil smooth = SackGhostHudRules.veil(total - 6, total, 0.5F);
        check(smooth != null && Math.abs(smooth.close() - 6.5F / 12.0F) < EPSILON, "the partial tick moves the hands");
        Veil closed = SackGhostHudRules.veil(total - SackGhostHudRules.VEIL_CLOSE_TICKS, total, 0.0F);
        check(closed != null && closed.close() == 1.0F && closed.release() == 1.0F
                && Math.abs(closed.reach(480) - 480 * 0.54F) < 0.01F,
                "closed after 12 ticks: each hand covers 54 % of the width, so the two overlap");
        Veil letting = SackGhostHudRules.veil(2, total, 0.0F);
        check(letting != null && letting.close() == 1.0F && Math.abs(letting.release() - 0.4F) < EPSILON
                && letting.color() == ((int) (245 * 0.4F) << 24 | SackGhostHudRules.VEIL_RGB),
                "the last 5 ticks fade the hands out");
        check(SackGhostHudRules.veil(SackGhostHudRules.VEIL_RELEASE_TICKS, total, 0.0F).release() == 1.0F,
                "still opaque with 5 ticks left");

        check(SackGhostHudRules.veilTotal(0, 0, 60) == 60, "a new Veil starts at the count it arrives with");
        check(SackGhostHudRules.veilTotal(60, 60, 59) == 60 && SackGhostHudRules.veilTotal(60, 2, 1) == 60,
                "counting down keeps the length");
        check(SackGhostHudRules.veilTotal(60, 30, 33) == 60, "a small rise is a sync correction");
        check(SackGhostHudRules.veilTotal(60, 20, 60) == 60 && SackGhostHudRules.veilTotal(60, 20, 45) == 45,
                "a jump is a renewed Veil, which closes again from there");
        check(SackGhostHudRules.veilTotal(60, 1, 0) == 0 && SackGhostHudRules.veilTotal(60, 1, -1) == 0,
                "the end forgets the length");
        context.complete();
    }

    // ---- Forms / 形态 ----

    /**
     * The Shroud is not drawn at all; the realm ghost and the shade are black mist within 64 blocks; no hands, no name.
     * 隐身完全不绘制；里世界鬼形态与鬼影在 64 格内是黑雾；没有手，也没有名字。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theFormsDecideHowAPlayerIsDrawn(TestContext context) {
        int realm = SackGhostFormComponent.REALM;
        int shade = SackGhostFormComponent.SHADE;
        int shroud = SackGhostFormComponent.SHROUD;
        check(SackGhostFormRules.look(0, true, 4.0D) == SackGhostFormRules.Look.VANILLA
                && !SackGhostFormRules.hidesHands(0, true) && !SackGhostFormRules.showsEdgeMist(0, true)
                && !SackGhostFormRules.hidesNameTag(0, true) && !SackGhostFormRules.replacesBody(0, true),
                "no form: every other player is drawn as always");
        // No skateboard under a replaced body, at any distance; a stale flag on someone not playing hides nothing.
        // 被替换的身体下在任何距离都没有滑板；未在对局中的人身上残留的标记不隐藏任何东西。
        check(SackGhostFormRules.replacesBody(shroud, true) && SackGhostFormRules.replacesBody(realm, true)
                && SackGhostFormRules.replacesBody(shade, true) && !SackGhostFormRules.replacesBody(realm, false),
                "a body in any form is replaced, so nothing is drawn under it");
        check(SackGhostFormRules.look(shroud, true, 4.0D) == SackGhostFormRules.Look.HIDDEN
                && SackGhostFormRules.look(shroud | realm, true, 4.0D) == SackGhostFormRules.Look.HIDDEN
                && SackGhostFormRules.look(shroud | shade, true, 4.0D) == SackGhostFormRules.Look.HIDDEN,
                "the Shroud is drawn as nothing, over any other form");
        check(SackGhostFormRules.look(realm, true, 4.0D) == SackGhostFormRules.Look.MIST
                && SackGhostFormRules.look(shade, true, 64.0D * 64.0D) == SackGhostFormRules.Look.MIST
                && SackGhostFormRules.look(realm, true, 64.1D * 64.1D) == SackGhostFormRules.Look.HIDDEN,
                "realm ghost and shade: mist up to 64 blocks, nothing beyond");
        check(SackGhostFormRules.look(realm, false, 4.0D) == SackGhostFormRules.Look.VANILLA
                && !SackGhostFormRules.hidesHands(realm, false) && !SackGhostFormRules.showsEdgeMist(shade, false)
                && !SackGhostFormRules.hidesNameTag(shroud, false), "a dead or watching player's flags count for nothing");
        check(SackGhostFormRules.hidesHands(realm, true) && SackGhostFormRules.hidesHands(shade, true)
                && SackGhostFormRules.hidesHands(shroud, true), "every form hides the own hands");
        check(SackGhostFormRules.showsEdgeMist(realm, true) && SackGhostFormRules.showsEdgeMist(shade, true)
                && !SackGhostFormRules.showsEdgeMist(shroud, true) && !SackGhostFormRules.showsEdgeMist(shroud | realm, true),
                "the edge mist belongs to the two mist forms");
        check(SackGhostFormRules.hidesNameTag(realm, true) && SackGhostFormRules.hidesNameTag(shade, true)
                && SackGhostFormRules.hidesNameTag(shroud, true), "every form hides the name");
        check(SackGhostFormRules.mistDetail(4.0D, 2) == 2 && SackGhostFormRules.mistDetail(4.0D, 9) == 2
                && SackGhostFormRules.mistDetail(4.0D, -1) == 0 && SackGhostFormRules.mistDetail(32.0D * 32.0D, 1) == 1
                && SackGhostFormRules.mistDetail(33.0D * 33.0D, 2) == 0, "mist particles only within 32 blocks");
        // The one range of the effigy's plain skin and of its lunge (the split itself: SackGhostFxRulesGameTest).
        // 草人完整皮肤与其扑击共用的唯一距离（裂开本身见 SackGhostFxRulesGameTest）。
        check(SackGhostFxRules.effigyInRange(48.0D * 48.0D) && !SackGhostFxRules.effigyInRange(48.1D * 48.1D)
                && SackGhostFxRules.EFFIGY_RENDER_RANGE == 48.0D, "the effigy is drawn within 48 blocks");
        context.complete();
    }

    // ---- Instinct / 本能 ----

    /**
     * Only the Sack Ghost's own view changes: cyan for a devourable enemy, and the killer team alone in its realm.
     * 只有布袋鬼自己的视野会变化：可魂噬的敌人显示青色；自己的里世界中只显示杀手阵营。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theInstinctVerdictsTouchOnlyTheGhostsOwnView(TestContext context) {
        check(SackGhostInstinctRules.LOW_SAN_LIMIT == 15 && SackGhostInstinctRules.LOW_SAN_COLOR == 0x7FE7E0,
                "cyan at 15 SAN or less");
        for (boolean realm : new boolean[]{false, true}) {
            for (boolean killerTeam : new boolean[]{false, true}) {
                check(SackGhostInstinctRules.decide(false, realm, true, 0, killerTeam, killerTeam) == Verdict.DEFAULT,
                        "any other viewer keeps its instinct untouched");
            }
        }
        check(SackGhostInstinctRules.decide(true, false, true, 15, false, false) == Verdict.CYAN
                && SackGhostInstinctRules.decide(true, false, true, 0, false, false) == Verdict.CYAN,
                "outside the realm a devourable enemy is cyan");
        check(SackGhostInstinctRules.decide(true, false, true, 16, false, false) == Verdict.DEFAULT
                && SackGhostInstinctRules.decide(true, false, false, 5, false, false) == Verdict.DEFAULT
                && SackGhostInstinctRules.decide(true, false, true, 5, true, true) == Verdict.DEFAULT,
                "above 15 SAN, without real mood, or a teammate: untouched");
        check(SackGhostInstinctRules.decide(true, true, true, 5, false, false) == Verdict.HIDDEN,
                "in the own realm everyone outside the killer team is hidden, even at low SAN");
        check(SackGhostInstinctRules.decide(true, true, false, 0, true, true) == Verdict.KILLER
                && SackGhostInstinctRules.decide(true, true, false, 0, true, false) == Verdict.KILLER_SIDE,
                "in the own realm the killer team stays, killers apart from killer-side roles");
        check(SackGhostInstinctRules.lowSan(true, 15) && !SackGhostInstinctRules.lowSan(true, 16)
                && !SackGhostInstinctRules.lowSan(false, 0) && !SackGhostInstinctRules.lowSan(true, -1),
                "a devourable mood is a real one at 0..15");
        context.complete();
    }

    // ---- Hidden arts in hand / 手持诡物的隐藏 ----

    /**
     * An art is hidden in hand by the item alone (iron rule: no holder, role or faction is even passed in).
     * 手持诡物的隐藏只看物品本身（铁令：根本不传入持有者、职业或阵营）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anArtIsHiddenInHandByTheItemAlone(TestContext context) {
        for (GhostArt art : GhostArt.values()) {
            ItemStack stack = new ItemStack(SparkDlcItems.ghostArt(art));
            check(GhostArtHandVisibility.hidesInHand(stack) && GhostArtHandVisibility.shownInHand(stack).isEmpty(),
                    art + " is hidden in hand");
        }
        ItemStack stick = new ItemStack(Items.STICK);
        check(!GhostArtHandVisibility.hidesInHand(stick) && GhostArtHandVisibility.shownInHand(stick) == stick,
                "any other item is shown as it is");
        check(!GhostArtHandVisibility.hidesInHand(ItemStack.EMPTY)
                && GhostArtHandVisibility.shownInHand(ItemStack.EMPTY).isEmpty(), "an empty hand stays empty");
        context.complete();
    }

    // ---- Texts / 文字 ----

    /**
     * Every line the HUD can build exists in both languages and takes exactly the arguments the HUD passes.
     * HUD 能构造的每一行在两种语言中都存在，且占位符个数与 HUD 传入的参数个数一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyHudTextExistsInBothLanguagesWithItsArguments(TestContext context) {
        List<Line> lines = new ArrayList<>();
        lines.add(SackGhostHudRules.drawRow(0));
        lines.add(SackGhostHudRules.drawRow(20));
        lines.add(SackGhostHudRules.realmRow(3, false, 0, 0, 0));
        lines.add(SackGhostHudRules.realmRow(3, false, 0, 0, 20));
        lines.add(SackGhostHudRules.realmRow(3, true, 20, 1, 0));
        lines.addAll(SackGhostHudRules.panelLines(new State(1, 0.0F, 20, 0, 0, false, 0, 0, 0, 0, 5, 5, 0, 0, false),
                new Target(true, 10, 20)));
        lines.addAll(SackGhostHudRules.panelLines(new State(4, 0.0F, 20, 0, 0, true, 5, 0, 5, 0, 0, 0, 0, 0, false),
                new Target(true, -1, 0)));
        lines.addAll(SackGhostHudRules.panelLines(new State(4, 0.0F, 20, 0, 0, true, 5, 0, 5, 5, 0, 0, 0, 0, false),
                new Target(true, -1, 20)));
        lines.add(SackGhostHudRules.targetLine(new Target(true, 50, 20), false));
        lines.add(SackGhostHudRules.targetLine(new Target(true, 50, 20), true));
        lines.add(SackGhostHudRules.targetLine(new Target(true, -1, 20), false));
        for (String language : new String[]{"zh_cn", "en_us"}) {
            JsonObject lang = lang(language);
            for (Line line : lines) {
                int arguments = (line.keyHint() == KeyHint.NONE ? 0 : 1) + line.numbers().size()
                        + (line.stateKey() == null ? 0 : 1);
                check(lang.has(line.key()), language + " lacks " + line.key());
                check(placeholders(lang.get(line.key()).getAsString()) == arguments,
                        language + " " + line.key() + " takes " + arguments + " arguments");
                if (line.stateKey() != null) {
                    check(lang.has(line.stateKey()) && placeholders(lang.get(line.stateKey()).getAsString()) == 0,
                            language + " lacks the state word " + line.stateKey());
                }
            }
            for (String key : new String[]{SackGhostHudRules.THREAT_KEY, SackGhostHudRules.THREAT_BODY_KEY,
                    SackGhostHudRules.THREAT_BODY_HELD_KEY, SackGhostHudRules.DANGER_KEY}) {
                check(lang.has(key) && placeholders(lang.get(key).getAsString()) == 0, language + " lacks " + key);
            }
        }
        context.complete();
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

    private static int placeholders(String text) {
        int count = 0;
        for (int at = text.indexOf("%s"); at >= 0; at = text.indexOf("%s", at + 2)) {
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
