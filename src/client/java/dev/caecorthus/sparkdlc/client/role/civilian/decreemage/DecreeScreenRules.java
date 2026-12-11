/*
 * Derived from StarRailExpress DecreeScreen (layout and status line) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import org.jetbrains.annotations.Nullable;

/**
 * Pure rules of the Decree Mage's word list screen: whether the key opens it, what its status line says, when the
 * confirm button is on, and the grid of sixteen word buttons with its scrolling. Display only: the server decides
 * every cast again ({@code DecreeMageCastService}).
 * 律令法师词库界面的纯规则：按键是否打开它、状态行显示什么、确认按钮何时可用，以及十六个词语按钮的网格与滚动。仅用于展示：每次施放
 * 都由服务端重新判定（{@code DecreeMageCastService}）。
 */
public final class DecreeScreenRules {
    public static final String KEY = "screen.sparkdlc.decree_mage.";
    public static final String TITLE_KEY = KEY + "title";
    public static final String HINT_KEY = KEY + "hint";
    public static final String CONFIRM_KEY = KEY + "confirm";
    public static final String WORD_PRICE_KEY = KEY + "word_price";
    public static final String WORD_USED_KEY = KEY + "word_used";
    public static final String BALANCE_KEY = KEY + "balance";
    public static final String COOLDOWN_KEY = "message.sparkdlc.decree_mage.cooldown";

    public static final int MAX_PANEL_WIDTH = 620;
    public static final int MAX_PANEL_HEIGHT = 350;
    public static final int SCREEN_MARGIN = 8;
    public static final int PANEL_PADDING = 12;
    public static final int WORD_HEIGHT = 23;
    public static final int WORD_GAP = 4;
    public static final int ROW_PITCH = WORD_HEIGHT + WORD_GAP;
    /** Y of the first word row inside the panel. / 面板内第一行词语的 y。 */
    public static final int GRID_TOP = 65;
    /** Height taken by everything that is not the grid. / 网格以外的内容占用的高度。 */
    public static final int CHROME_HEIGHT = 128;
    public static final int WIDE_PANEL = 500;
    /** The longest text the field takes. / 输入框接受的最长文字。 */
    public static final int MAX_INPUT_LENGTH = 64;

    private DecreeScreenRules() {
    }

    /** The status line under the grid. / 网格下方的状态行。 */
    public enum Status {
        /** Not a living Decree Mage of a running round, cooling down, or skills are forbidden. / 不是进行中对局里存活的律令法师、冷却中或技能被禁止。 */
        UNAVAILABLE("message.sparkdlc.decree_mage.unavailable"),
        /** Nothing typed yet. / 尚未输入。 */
        EMPTY(KEY + "exact"),
        /** The text is no word of the list. / 输入不是词库中的词语。 */
        INVALID("message.sparkdlc.decree_mage.invalid"),
        USED("message.sparkdlc.decree_mage.used"),
        FUNDS("message.sparkdlc.decree_mage.funds"),
        /** Confirm issues the decree. / 确认即颁布。 */
        READY(KEY + "ready");

        private final String key;

        Status(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        /** Only a matching, unused, affordable word of an available mage can be confirmed. / 只有可用法师的匹配、未用且买得起的词语可以确认。 */
        public boolean confirmable() {
            return this == READY;
        }
    }

    /**
     * Whether the ability key opens the list: a living, playing Decree Mage in an ACTIVE round with no screen open
     * and a server that takes the cast. The cooldown is asked separately so the key can say how long is left.
     * 技能键是否打开词库：ACTIVE 对局中存活且参与的律令法师、没有打开任何界面、且服务端接收施放请求。冷却单独判断，以便按键时提示
     * 剩余时间。
     */
    public static boolean mayOpen(boolean decreeMage, boolean roundActive, boolean playingAndAlive, boolean screenOpen,
                                  boolean serverTakesCast) {
        return decreeMage && roundActive && playingAndAlive && !screenOpen && serverTakesCast;
    }

    /**
     * The status line. {@code available} is false when the player may not cast at all right now (not the role, dead,
     * no round, cooling down, role skills blocked: a 禁止释放技能 domain around the mage included).
     * 状态行。玩家此刻根本不能施放时（不是该职业、已死亡、没有对局、冷却中、职业技能被封锁——包括法师身处“禁止释放技能”领域）
     * {@code available} 为 false。
     */
    public static Status status(boolean available, boolean inputEmpty, @Nullable Decree selected, boolean used,
                                int balance) {
        if (!available) {
            return Status.UNAVAILABLE;
        }
        if (selected == null) {
            return inputEmpty ? Status.EMPTY : Status.INVALID;
        }
        if (used) {
            return Status.USED;
        }
        return balance >= selected.cost() ? Status.READY : Status.FUNDS;
    }

    /** A word button is on while its decree is unused and affordable. / 律令未用且买得起时词语按钮可用。 */
    public static boolean wordActive(boolean used, int balance, Decree decree) {
        return !used && balance >= decree.cost();
    }

    public static int panelWidth(int screenWidth) {
        return Math.max(1, Math.min(MAX_PANEL_WIDTH, screenWidth - SCREEN_MARGIN * 2));
    }

    public static int panelHeight(int screenHeight) {
        return Math.max(1, Math.min(MAX_PANEL_HEIGHT, screenHeight - SCREEN_MARGIN * 2));
    }

    /** Four columns in a wide panel, two in a narrow one. / 宽面板四列，窄面板两列。 */
    public static int columns(int panelWidth) {
        return panelWidth >= WIDE_PANEL ? 4 : 2;
    }

    public static int totalRows(int columns) {
        return (Decree.values().length + columns - 1) / columns;
    }

    /** Rows of words that fit; at least one, so a tiny window scrolls. / 放得下的词语行数；至少一行，窗口很小时滚动。 */
    public static int visibleRows(int panelHeight, int columns) {
        return Math.min(totalRows(columns), Math.max(1, (panelHeight - CHROME_HEIGHT) / ROW_PITCH));
    }

    public static int maxScroll(int columns, int visibleRows) {
        return Math.max(0, totalRows(columns) - visibleRows);
    }

    public static int clampScroll(int firstRow, int columns, int visibleRows) {
        return Math.max(0, Math.min(firstRow, maxScroll(columns, visibleRows)));
    }

    public static int cellWidth(int panelWidth, int columns) {
        return Math.max(1, (panelWidth - PANEL_PADDING * 2 - (columns - 1) * WORD_GAP) / columns);
    }
}
