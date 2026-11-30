package dev.caecorthus.sparkdlc.client.inventory.action;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.SwapperPlayerWidget;
import org.agmas.noellesroles.client.widget.PlayerSelectWidget;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * NoellesRoles' player grids (Morphling, Swapper, Voodoo) in the 技能 panel. NoellesRoles adds its
 * {@code PlayerSelectWidget}s to Wathe's inventory screen in its own {@code init} handlers (HEAD for Swapper and Voodoo,
 * TAIL for Morphling) and never registers a row, so the panel finds them among the screen's children and treats them
 * as an unpaged row: it places them on its wells (paging them for display when they do not fit) and redraws the
 * prompt NoellesRoles drew at the head of {@code render} (under the screen's dim veil) as the panel's MUTED line, with
 * the same text. NoellesRoles' candidate lists, click handlers, cooldown checks and packets are untouched.
 * NoellesRoles 的玩家网格（变形者、交换者、巫毒师）进入“技能”面板。NoellesRoles 在自己的 {@code init} 处理中（交换者与巫毒师在
 * HEAD，变形者在 TAIL）把 {@code PlayerSelectWidget} 加到 Wathe 背包界面上，从不注册行，因此面板在界面子元素中找到它们，作为不分页的
 * 一行：放到面板凹槽上（放不下时按显示分页），并把 NoellesRoles 在 {@code render} 开头（界面暗幕之下）画的提示以相同文字改为面板的
 * MUTED 行。NoellesRoles 的候选列表、点击处理、冷却判断与数据包均不改动。
 */
public final class NoellesActionRow {
    private static final String SWAPPER_FIRST = "hud.swapper.first_player_selection";
    private static final String SWAPPER_SECOND = "hud.swapper.second_player_selection";
    private static final String VOODOO_NATURAL = "hud.voodoo.natural_death_disabled";
    /** The prompts NoellesRoles draws itself at render HEAD; the panel draws them instead. / 改由面板绘制的 NR 提示键。 */
    private static final Set<String> RELOCATED = Set.of(SWAPPER_FIRST, SWAPPER_SECOND, VOODOO_NATURAL);

    private NoellesActionRow() {
    }

    /**
     * NoellesRoles' player widgets on {@code screen} as a row, or null when there are none. A Swapper or Voodoo gets a
     * row even with no widgets (no live candidate, or no listed player): NoellesRoles draws its prompt whatever the
     * grid holds, and {@code NoellesInventoryPromptMixin} drops that draw, so the panel must draw it alone.
     * {@code screen} 上 NoellesRoles 的玩家控件组成的行；没有时为 null。交换者或巫毒师即使没有控件（没有存活候选人或没有列出的玩家）
     * 也会得到一行：NoellesRoles 不论网格内容都会画提示，而 {@code NoellesInventoryPromptMixin} 丢弃了那次绘制，因此面板必须单独画出它。
     */
    static @Nullable InventoryActionRow discover(LimitedInventoryScreen screen) {
        List<ClickableWidget> widgets = new ArrayList<>();
        for (Element child : screen.children()) {
            if (child instanceof PlayerSelectWidget widget) {
                widgets.add(widget);
            }
        }
        ClientPlayerEntity player = screen.player;
        if (widgets.isEmpty() && !promptRole(player)) {
            return null;
        }
        return new InventoryActionRow().buttons(widgets).prompt(() -> prompt(player));
    }

    /**
     * NoellesRoles' own gates for drawing a prompt: the Swapper's and the Voodoo's render HEAD handlers check only the
     * role. / NoellesRoles 绘制提示的门槛：交换者与巫毒师的 render HEAD 处理只检查职业。
     */
    private static boolean promptRole(@Nullable ClientPlayerEntity player) {
        if (player == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return game.isRole(player, Noellesroles.SWAPPER) || game.isRole(player, Noellesroles.VOODOO);
    }

    /** The Swapper's pick prompt, or the Voodoo's natural-death notice. / 交换者的选择提示，或巫毒师的自然死亡提示。 */
    private static @Nullable Text prompt(@Nullable ClientPlayerEntity player) {
        if (player == null) {
            return null;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (game.isRole(player, Noellesroles.SWAPPER)) {
            return Text.translatable(SwapperPlayerWidget.playerChoiceOne == null ? SWAPPER_FIRST : SWAPPER_SECOND);
        }
        if (game.isRole(player, Noellesroles.VOODOO)
                && !ConfigWorldComponent.KEY.get(player.getWorld()).naturalVoodoosAllowed) {
            return Text.translatable(VOODOO_NATURAL);
        }
        return null;
    }

    /**
     * Whether {@code text} is one of NoellesRoles' inventory prompts drawn by NoellesRoles itself while the in-round
     * inventory is open; {@code NoellesInventoryPromptMixin} drops that draw, the panel draws the same text.
     * {@code text} 是否为局内背包打开时由 NoellesRoles 自己绘制的提示之一；{@code NoellesInventoryPromptMixin} 丢弃这次绘制，
     * 由面板绘制相同文字。
     */
    public static boolean relocatedPrompt(Text text) {
        return text.getContent() instanceof TranslatableTextContent translatable
                && RELOCATED.contains(translatable.getKey())
                && MinecraftClient.getInstance().currentScreen instanceof LimitedInventoryScreen;
    }
}
