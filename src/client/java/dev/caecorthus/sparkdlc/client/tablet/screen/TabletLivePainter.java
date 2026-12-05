package dev.caecorthus.sparkdlc.client.tablet.screen;

import dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.ButtonIcon;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.ButtonStyle;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.Grid;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveGame;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveGameKind;
import dev.caecorthus.sparkdlc.tablet.TabletLayout.Rect;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.BUTTON_ICON;
import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.BUTTON_ICON_GAP;
import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.CARD_R;
import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.GRID_GAP;
import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.KEY;
import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.LINE_STEP;

/**
 * Stateless painter of 泽渡可可's live section: a status card (mana against the stream's price, the stream's state,
 * the cheered mark, split-screen viewers) with the start button on its right (a widget placed by TabletLivePage at
 * {@link #startButtonRect}), the three minigames with their normal and hard goals, and the payout rule. Pure
 * presentation of her owner-synced state ({@link Status}); nothing here decides whether a stream may start.
 * 泽渡可可直播分区的无状态绘制器：状态卡片（魔力与开播价格、直播状态、应援标记、分屏观众），其右侧为开播按钮（由
 * TabletLivePage 按 startButtonRect 放置的控件）；三个小游戏及其普通与困难目标；以及流量结算规则。只呈现她同步给本人的状态
 * （Status），这里不决定能否开播。
 */
final class TabletLivePainter {
    static final int HERO_H = 58;
    private static final int HERO_INSET = 10;
    private static final int TILE = 34;
    private static final int TILE_GLYPH = 20;
    private static final int TILE_GAP = 10;
    private static final int STAT_GAP = 8;
    private static final int START_BUTTON_H = 28;
    private static final int START_BUTTON_MIN_W = 112;
    private static final int START_BUTTON_TEXT_PAD = 24;
    private static final int SECTION_GAP = 10;
    private static final int HEADING_H = 14;
    private static final int GAME_CARD_H = 58;
    private static final int GAME_PAD = 8;
    private static final int PAYOUT_PAD = 8;
    private static final int PAYOUT_ROW = 11;
    /** The cheered mark: the warm rose of her HUD row. / 应援标记：与她的 HUD 行相同的暖玫瑰色。 */
    static final int CHEERED = 0xFFFF7A9C;

    // Normal and hard goals, asked once from the game simulation itself so the page never disagrees with it.
    // 普通与困难目标，直接向游戏模拟本身查询一次，使本页永远与其一致。
    private static final Map<KokoLiveGameKind, int[]> GOALS = new EnumMap<>(KokoLiveGameKind.class);

    private TabletLivePainter() {
    }

    /** What the start button offers, in the server's gate order. / 开播按钮提供的操作，顺序与服务端的校验顺序一致。 */
    enum StartState { LIVE, COOLING, NO_MANA, READY }

    /**
     * Her stream state as this client sees it (owner-synced component, world clock, shared mana).
     * 本客户端看到的她的直播状态（只同步给本人的组件、世界时钟、共享魔力）。
     */
    record Status(boolean live, int cooldownTicks, boolean hasManaSystem, int mana, boolean cheered, int viewers) {
        static final Status NONE = new Status(false, 0, false, 0, false, 0);

        StartState start() {
            if (live) {
                return StartState.LIVE;
            }
            if (cooldownTicks > 0) {
                return StartState.COOLING;
            }
            if (!hasManaSystem || mana < KokoRules.STREAM_MANA) {
                return StartState.NO_MANA;
            }
            return StartState.READY;
        }

        int cooldownSeconds() {
            return (cooldownTicks + 19) / 20;
        }
    }

    // ============================================================================================ start button

    /** The start button's label for a state. / 某一状态下开播按钮的文字。 */
    static Text startLabel(Status status, boolean pending) {
        if (pending) {
            return Text.translatable(KEY + "live.start.pending");
        }
        return switch (status.start()) {
            case LIVE -> Text.translatable(KEY + "live.start.live");
            case COOLING -> Text.translatable(KEY + "live.start.cooling", status.cooldownSeconds());
            case NO_MANA -> Text.translatable(KEY + "live.start.no_mana", KokoRules.STREAM_MANA);
            case READY -> Text.translatable(KEY + "live.start", KokoRules.STREAM_MANA);
        };
    }

    static ButtonStyle startStyle(Status status, boolean pending) {
        return !pending && status.start() == StartState.READY ? ButtonStyle.PRIMARY : ButtonStyle.SECONDARY;
    }

    static ButtonIcon startIcon(Status status, boolean pending) {
        if (pending) {
            return ButtonIcon.SPINNER;
        }
        return switch (status.start()) {
            case READY -> ButtonIcon.MEGAPHONE;
            case COOLING -> ButtonIcon.CLOCK;
            case NO_MANA -> ButtonIcon.LOCK;
            case LIVE -> ButtonIcon.NONE;
        };
    }

    /**
     * Where the page places the start button: right of the status card, vertically centred, wide enough for the
     * widest of its labels so a state change never moves it.
     * 页面放置开播按钮的位置：状态卡片右侧、垂直居中，宽度能容纳所有文字中最宽者，状态变化时按钮不会移动。
     */
    static Rect startButtonRect(TextRenderer tr, Rect area) {
        Rect hero = heroRect(area);
        int labelW = 0;
        for (Text label : List.of(Text.translatable(KEY + "live.start", KokoRules.STREAM_MANA),
                Text.translatable(KEY + "live.start.live"),
                Text.translatable(KEY + "live.start.cooling", 60),
                Text.translatable(KEY + "live.start.no_mana", KokoRules.STREAM_MANA),
                Text.translatable(KEY + "live.start.pending"))) {
            labelW = Math.max(labelW, tr.getWidth(label));
        }
        int width = Math.max(START_BUTTON_MIN_W, labelW + BUTTON_ICON + BUTTON_ICON_GAP + START_BUTTON_TEXT_PAD);
        width = Math.min(width, Math.max(START_BUTTON_MIN_W, hero.width() / 3));
        width = Math.min(width, Math.max(0, hero.width() - 2 * HERO_INSET));
        int height = Math.min(START_BUTTON_H, Math.max(0, hero.height() - 4));
        return new Rect(hero.right() - HERO_INSET - width, hero.y() + (hero.height() - height) / 2, width, height);
    }

    static Rect heroRect(Rect area) {
        return new Rect(area.x(), area.y(), area.width(), Math.min(HERO_H, area.height()));
    }

    // ============================================================================================ body

    static void paint(TabletCanvas c, TextRenderer tr, Rect area, Status status) {
        if (area.width() <= 0 || area.height() <= 0) {
            return;
        }
        c.pushClip(area.x(), area.y(), area.width(), area.height());
        Rect hero = heroRect(area);
        heroCard(c, tr, hero, startButtonRect(tr, area).x() - STAT_GAP, status);
        int y = hero.bottom() + SECTION_GAP;
        c.text(tr, TabletCanvas.trim(tr, Text.translatable(KEY + "live.games").getString(), area.width()),
                area.x(), y + 2, TabletTheme.TEXT_2);
        y += HEADING_H;
        Grid grid = Grid.of(new Rect(area.x(), y, area.width(), GAME_CARD_H), 3, GAME_CARD_H, GAME_CARD_H);
        KokoLiveGameKind[] kinds = KokoLiveGameKind.values();
        for (int index = 0; index < kinds.length; index++) {
            gameCard(c, tr, grid.cellX(index % 3), y + (index / 3) * (GAME_CARD_H + GRID_GAP), grid.cellWidth(),
                    kinds[index]);
        }
        y += grid.totalRows(kinds.length) * (GAME_CARD_H + GRID_GAP) - GRID_GAP + SECTION_GAP;
        payoutCard(c, tr, area.x(), y, area.width());
        c.popClip();
    }

    /**
     * Broadcast tile, then four stat cells (label over value) up to {@code statsRight}; the start button is a widget.
     * 直播图块，然后是四个数据格（标签在上、数值在下），延伸到 statsRight；开播按钮是控件。
     */
    private static void heroCard(TabletCanvas c, TextRenderer tr, Rect hero, int statsRight, Status status) {
        if (hero.width() <= 0 || hero.height() <= 0) {
            return;
        }
        c.roundRect(hero.x(), hero.y(), hero.width(), hero.height(), CARD_R, TabletTheme.SURFACE);
        int centerY = hero.centerY();
        int tileX = hero.x() + HERO_INSET;
        int tileY = centerY - TILE / 2;
        boolean live = status.start() == StartState.LIVE;
        c.roundRect(tileX, tileY, TILE, TILE, 9f, TabletTheme.withAlpha(TabletTheme.LIVE.base(), live ? 0x55 : 0x2E));
        TabletIcons.broadcast(c, tileX + (TILE - TILE_GLYPH) / 2f, tileY + (TILE - TILE_GLYPH) / 2f, TILE_GLYPH,
                live ? TabletTheme.DANGER : TabletTheme.LIVE.pale());

        int left = tileX + TILE + TILE_GAP;
        int room = statsRight - left;
        if (room <= 0) {
            return;
        }
        int cellW = (room - 3 * STAT_GAP) / 4;
        if (cellW <= 0) {
            return;
        }
        Stat[] stats = {manaStat(status), streamStat(status), cheerStat(status), viewersStat(status)};
        for (int index = 0; index < stats.length; index++) {
            int x = left + index * (cellW + STAT_GAP);
            c.text(tr, TabletCanvas.trim(tr, Text.translatable(KEY + stats[index].labelKey()).getString(), cellW),
                    x, centerY - 11, TabletTheme.TEXT_3);
            c.text(tr, TabletCanvas.trim(tr, stats[index].value().getString(), cellW), x, centerY + 3,
                    stats[index].color());
        }
    }

    private static Stat manaStat(Status status) {
        if (!status.hasManaSystem()) {
            return new Stat("live.stat.mana", Text.literal("–"), TabletTheme.TEXT_3);
        }
        int color = status.mana() >= KokoRules.STREAM_MANA ? TabletTheme.SUCCESS : TabletTheme.WARNING;
        return new Stat("live.stat.mana", Text.translatable(KEY + "live.stat.mana_value", status.mana(),
                KokoRules.STREAM_MANA), color);
    }

    private static Stat streamStat(Status status) {
        return switch (status.start()) {
            case LIVE -> new Stat("live.stat.stream", Text.translatable(KEY + "live.state.live"), TabletTheme.DANGER);
            case COOLING -> new Stat("live.stat.stream",
                    Text.translatable(KEY + "live.state.cooling", status.cooldownSeconds()), TabletTheme.TEXT_2);
            case NO_MANA -> new Stat("live.stat.stream", Text.translatable(KEY + "live.state.no_mana"),
                    TabletTheme.WARNING);
            case READY -> new Stat("live.stat.stream", Text.translatable(KEY + "live.state.ready"),
                    TabletTheme.SUCCESS);
        };
    }

    private static Stat cheerStat(Status status) {
        return status.cheered()
                ? new Stat("live.stat.cheer", Text.translatable(KEY + "live.cheered"), CHEERED)
                : new Stat("live.stat.cheer", Text.translatable(KEY + "live.not_cheered"), TabletTheme.TEXT_3);
    }

    private static Stat viewersStat(Status status) {
        return new Stat("live.stat.viewers", Text.translatable(KEY + "live.viewers_value", status.viewers()),
                status.viewers() > 0 ? TabletTheme.LIVE.pale() : TabletTheme.TEXT_2);
    }

    /** Name, a two-line description and "goal N · hard M". / 名称、两行说明与“目标 N · 困难 M”。 */
    private static void gameCard(TabletCanvas c, TextRenderer tr, int x, int y, int w, KokoLiveGameKind kind) {
        if (w <= 2 * GAME_PAD) {
            return;
        }
        c.roundRect(x, y, w, GAME_CARD_H, CARD_R, TabletTheme.SURFACE);
        int textX = x + GAME_PAD;
        int room = w - 2 * GAME_PAD;
        c.text(tr, TabletCanvas.trim(tr, Text.translatable(kind.translationKey()).getString(), room), textX,
                y + GAME_PAD, TabletTheme.TEXT);
        // The same one-line rules her live screen shows under the game. 与她的直播界面在游戏下方显示的规则相同。
        String desc = Text.translatable("screen.sparkdlc.koko.live.desc." + kind.name().toLowerCase(Locale.ROOT))
                .getString();
        List<String> lines = TabletSectionPainter.wrap(tr, desc, room, 2);
        for (int line = 0; line < lines.size(); line++) {
            c.text(tr, lines.get(line), textX, y + GAME_PAD + 12 + line * LINE_STEP, TabletTheme.TEXT_3);
        }
        String goal = Text.translatable(KEY + "live.goal", goal(kind, false), goal(kind, true)).getString();
        c.text(tr, TabletCanvas.trim(tr, goal, room), textX, y + GAME_CARD_H - GAME_PAD - 8,
                TabletTheme.LIVE.pale());
    }

    /** Success, failure and the close / cooldown rule, one dotted line each. / 成功、失败与关闭/冷却规则，各占一行带圆点。 */
    private static void payoutCard(TabletCanvas c, TextRenderer tr, int x, int y, int w) {
        int h = 2 * PAYOUT_PAD + 3 * PAYOUT_ROW - 3;
        c.roundRect(x, y, w, h, CARD_R, TabletTheme.SURFACE_SUNKEN);
        String[] lines = {
                Text.translatable(KEY + "live.payout.success", KokoRules.SUCCESS_TRAFFIC_PER_HOLDER,
                        KokoRules.SUCCESS_TRAFFIC_PER_HOLDER * KokoRules.HARD_SUCCESS_MULTIPLIER,
                        KokoRules.INSTINCT_ALL_TICKS / 20).getString(),
                Text.translatable(KEY + "live.payout.failure", KokoRules.FAILURE_TRAFFIC_PER_HOLDER).getString(),
                Text.translatable(KEY + "live.payout.closed", KokoRules.COOLDOWN_TICKS / 20).getString()
        };
        int[] dots = {TabletTheme.SUCCESS, TabletTheme.WARNING, TabletTheme.TEXT_3};
        int room = w - 2 * PAYOUT_PAD - 9;
        for (int index = 0; index < lines.length; index++) {
            int rowY = y + PAYOUT_PAD + index * PAYOUT_ROW;
            c.circle(x + PAYOUT_PAD + 2.5f, rowY + 4f, 2.5f, dots[index]);
            c.text(tr, TabletCanvas.trim(tr, lines[index], room), x + PAYOUT_PAD + 9, rowY, TabletTheme.TEXT_2);
        }
    }

    private static int goal(KokoLiveGameKind kind, boolean hard) {
        int[] goals = GOALS.computeIfAbsent(kind, key -> new int[]{
                KokoLiveGame.create(key, false, 0L).goal(),
                KokoLiveGame.create(key, true, 0L).goal()
        });
        return goals[hard ? 1 : 0];
    }

    private record Stat(String labelKey, Text value, int color) {
    }
}
