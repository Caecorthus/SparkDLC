package dev.caecorthus.sparkdlc.client.item.apprenticewand;

import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandRules;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandState;
import dev.caecorthus.sparkdlc.item.apprenticewand.WandSpell;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import org.jetbrains.annotations.Nullable;

/**
 * Pure rules of the Apprentice Wand's bottom-right block, the HUD of the wand's own state: from top to bottom the
 * selected spell, the mana line with a 2-px bar under it, and, when more than one spell is unlocked, the switch-key
 * hint. Every row is right-aligned. The block reads only the wand stack and the local player's own state, never the
 * role (iron rule "items are never bound to a role"). Placement follows the USEC ammo line: a block of the equipment
 * zone of the bottom-right HUD portal (above every skill line), and above the hotbar and Wathe's stamina row too when
 * the block would reach the hotbar column.
 * 见习法杖右下角信息块的纯规则，即法杖自身状态的 HUD：自上而下为选中的法术、魔力行及其下方 2 像素的魔力条，以及解锁多于
 * 一个法术时的切换按键提示。各行右对齐。只读取法杖物品与本地玩家自身状态，从不读取职业（铁令“物品永远不绑定角色”）。
 * 位置规则同 USEC 弹药行：位于右下角 HUD 接口的装备区（所有技能行之上）；信息块会伸入快捷栏列时同时抬升到快捷栏与 Wathe
 * 体力行之上。
 *
 * <p>The wand's item cooldown is not shown here (owner 2026-12-09: item cooldowns left the bottom-right corner, which
 * shows active-skill cooldowns only); it stays on the wand's hotbar slot.
 * 法杖的物品冷却不在此显示（所有者 2026-12-09：物品冷却不再出现在右下角，右下角只显示主动技能的冷却）；它仍显示在法杖所在
 * 的快捷栏格上。</p>
 */
public final class ApprenticeWandHudRules {
    public static final String MANA_KEY = "hud.sparkdlc.apprentice_wand.mana";
    public static final String SWITCH_KEY = "hud.sparkdlc.apprentice_wand.switch";
    /** Spell names are written by the wand item feature. / 法术名由法杖物品功能写入。 */
    public static final String SPELL_KEY_PREFIX = "spell.sparkdlc.apprentice_wand.";

    /** A light shade of the role blue {@code 0x3E8FD2}, readable on dark scenes. / 职业蓝的浅色，在暗处也看得清。 */
    public static final int SPELL_COLOR = 0xFF8DB4EE;
    public static final int TEXT_COLOR = 0xFFE0E0E0;
    public static final int MUTED_COLOR = 0xFFAAAAAA;
    public static final int BAR_TRACK_COLOR = 0x96000000;
    /**
     * StarRailExpress's mana bar purple ({@code 0xFF8A4DFF}, the potion icon's colour) and a darker row under it.
     * StarRailExpress 法力条的紫色（{@code 0xFF8A4DFF}，即药水图标的颜色），以及其下方较暗的一行。
     */
    public static final int BAR_FILL_COLOR = 0xFF8A4DFF;
    public static final int BAR_FILL_SHADE_COLOR = 0xFF532E99;
    /**
     * StarRailExpress's mana potion icon, drawn 9 px square 4 px left of the bar (its numbers); here its bottom sits on
     * the bar's bottom so that it stays clear of the switch hint under the bar.
     * StarRailExpress 的法力药水图标，按其数值以 9 像素见方绘制在法力条左侧 4 像素处；这里图标底边与法力条底边对齐，避开
     * 法力条下方的切换提示。
     */
    public static final int ICON_SIZE = 9;
    public static final int ICON_GAP = 4;
    public static final int BAR_HEIGHT = 2;
    /** The mana bar is at least this wide, so short numbers still show a readable bar. / 魔力条的最小宽度。 */
    public static final int MIN_BAR_WIDTH = 50;
    public static final int RIGHT_PADDING = 6;
    public static final int ROW_GAP = 2;
    /** Half the vanilla hotbar width (182 / 2). / 原版快捷栏宽度的一半（182 / 2）。 */
    public static final int HOTBAR_HALF_WIDTH = 91;
    public static final int HOTBAR_GAP = 4;
    /** Bottom offset above Wathe's stamina row, as the USEC line's. / 位于 Wathe 体力行之上的底部偏移，同 USEC 行。 */
    public static final int LIFTED_BOTTOM_OFFSET = 41;

    private ApprenticeWandHudRules() {
    }

    /**
     * HUD gates: a confirmed SparkDLC server, HUD not hidden (F1), not spectating, a wand in the main or off hand, and a
     * live participant of an ACTIVE round ({@link OffMatchUse.Mode#MATCH}) while Wathe's own HUD shows. The wand's
     * mana, spells and switch all belong to a running round, so the block is not drawn off-match.
     * HUD 门槛：已确认的 SparkDLC 服务端、HUD 未隐藏（F1）、非旁观、主手或副手持法杖，且是 ACTIVE 对局中的存活参与者
     * （{@link OffMatchUse.Mode#MATCH}）并且 Wathe 自身 HUD 正在显示。法杖的魔力、法术与切换都属于进行中的对局，因此对局外
     * 不绘制。
     */
    public static boolean visible(boolean confirmedServer, boolean hudHidden, boolean watheHud,
                                  @Nullable OffMatchUse.Mode mode, boolean spectator, boolean holdingWand) {
        return confirmedServer && !hudHidden && !spectator && holdingWand && mode == OffMatchUse.Mode.MATCH && watheHud;
    }

    public static String spellKey(WandSpell spell) {
        return SPELL_KEY_PREFIX + spell.key();
    }

    /** The switch hint shows only when there is something to switch to. / 只有可切换时才显示切换提示。 */
    public static boolean showsSwitchHint(ApprenticeWandState state) {
        return Integer.bitCount(state.unlockedMask()) > 1;
    }

    /** Filled pixels of the mana bar; at least 1 px while any mana is left. / 魔力条的填充像素；尚有魔力时至少 1 像素。 */
    public static int manaFill(int mana, int width) {
        if (width <= 0 || mana <= 0) {
            return 0;
        }
        int clamped = Math.min(mana, ApprenticeWandRules.MAX_MANA);
        return Math.max(1, Math.round(clamped * (float) width / ApprenticeWandRules.MAX_MANA));
    }

    public static int barWidth(int manaTextWidth) {
        return Math.max(MIN_BAR_WIDTH, manaTextWidth);
    }

    /** The bar row with its icon. / 法力条一行连同图标的宽度。 */
    public static int barRowWidth(int barWidth) {
        return barWidth + ICON_GAP + ICON_SIZE;
    }

    /** Left x of a right-aligned row; never negative. / 右对齐行的左侧 x；不为负。 */
    public static int rowX(int scaledWidth, int rowWidth) {
        return Math.max(0, scaledWidth - RIGHT_PADDING - Math.max(0, rowWidth));
    }

    /** Whether a block starting at {@code blockX} reaches the centred hotbar column. / 信息块是否伸入居中的快捷栏列。 */
    public static boolean overlapsHotbar(int scaledWidth, int blockX) {
        return blockX < scaledWidth / 2 + HOTBAR_HALF_WIDTH + HOTBAR_GAP;
    }

    /**
     * Height the block takes in the bottom-right HUD portal: the spell row, the mana row and its bar, and the switch
     * hint row when shown.
     * 信息块在右下角 HUD 接口中占用的高度：法术行、魔力行及其魔力条，以及显示时的切换提示行。
     */
    public static int blockHeight(int fontHeight, boolean hint) {
        return fontHeight + ROW_GAP + fontHeight + BAR_HEIGHT + (hint ? ROW_GAP + fontHeight : 0);
    }

    /**
     * Lowest bottom (px above the screen's bottom edge) the block may take in the bottom-right HUD stack: above the
     * hotbar and Wathe's stamina row when the block reaches the hotbar column, else no limit (0). The stack itself
     * keeps the block above every skill line (owner, 2026-12-10: equipment on top, skills below).
     * 信息块在右下角 HUD 堆叠中可取的最低底部（距屏幕底边的像素）：伸入快捷栏列时位于快捷栏与 Wathe 体力行之上，否则不限
     * （0）。堆叠本身保证信息块位于所有技能行之上（所有者 2026-12-10：装备在上，技能在下）。
     */
    public static int ceilingBottom(int scaledWidth, int blockWidth) {
        return overlapsHotbar(scaledWidth, rowX(scaledWidth, blockWidth)) ? LIFTED_BOTTOM_OFFSET : 0;
    }
}
