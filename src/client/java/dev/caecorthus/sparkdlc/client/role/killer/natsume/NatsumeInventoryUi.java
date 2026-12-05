package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.client.gui.widget.PlayerPageLayout;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerPageSwitchWidget;
import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.FocusedFootstepsInventoryRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 夏目安安's hypnosis target list (背包技能, owner 2026-12-04), attached by a thin mixin to Wathe's in-round inventory and
 * drawn the NoellesRoles way, like the other roles' head rows ({@link PlayerPageLayout}): one centred row of player
 * heads under the hotbar, 36 px apart, with its own previous / next page buttons at the row's ends. Candidates: herself
 * first, then every other online player who has a role in the round and is not dead (the Witch Maiden's roster rule,
 * {@link FocusedFootstepsInventoryRules#candidates}); clicking one casts on them with no range or sight limit. The list
 * is a hint: the server re-validates the caster and the target. Only her raw role attaches it, and the Witch Maiden's
 * row only hers, so the two never show together on the shared row.
 * 夏目安安的催眠目标名单（背包技能，所有者 2026-12-04），由薄 mixin 挂到 Wathe 局内背包，并按 NoellesRoles 的方式绘制，与其他
 * 职业的头像行相同（{@link PlayerPageLayout}）：热栏下方居中的一行玩家头像，间距 36 像素，两端为自有的上一页 / 下一页按钮。
 * 候选：先是她自己，然后是其他每名在局中有职业且未死亡的在线玩家（与巫女相同的名单规则，
 * {@link FocusedFootstepsInventoryRules#candidates}）；点击即对其施放，没有距离或视线限制。名单只是提示：施放者与目标都由服务端
 * 重新校验。只有她的真实职业会挂载本名单，巫女的头像行也只挂给巫女，因此两者绝不会同时出现在这一共用行上。
 */
public final class NatsumeInventoryUi {
    /**
     * Page shown when the inventory reopens (render thread only); clamped to the current list each frame.
     * 背包重新打开时显示的页码（仅渲染线程）；每帧按当前名单夹紧。
     */
    private static int rememberedPage;

    private final LimitedInventoryScreen screen;
    private final ClientPlayerEntity player;
    private final Consumer<ClickableWidget> addChild;
    private final Map<UUID, NatsumeTargetWidget> widgets = new LinkedHashMap<>();
    private final PlayerPageSwitchWidget previous;
    private final PlayerPageSwitchWidget next;
    private List<NatsumeTargetWidget> live = List.of();

    private NatsumeInventoryUi(LimitedInventoryScreen screen, ClientPlayerEntity player,
                               Consumer<ClickableWidget> addChild) {
        this.screen = screen;
        this.player = player;
        this.addChild = addChild;
        int y = PlayerPageLayout.getPlayerRowY(screen.height);
        previous = new PlayerPageSwitchWidget(0, y, Items.PURPLE_DYE.getDefaultStack(),
                Text.translatable("ui.sparkdlc.pagination.previous"), button -> turn(-1));
        next = new PlayerPageSwitchWidget(0, y, Items.LIME_DYE.getDefaultStack(),
                Text.translatable("ui.sparkdlc.pagination.next"), button -> turn(1));
        addChild.accept(previous);
        addChild.accept(next);
        refresh();
    }

    /**
     * Adds the list to {@code screen}, or returns null when the local player is not a living, playing 夏目安安 in a
     * running round on a confirmed SparkDLC server.
     * 把名单加入 {@code screen}；本地玩家不是已确认 SparkDLC 服务器上进行中回合里存活且在局的夏目安安时返回 null。
     */
    public static @Nullable NatsumeInventoryUi attach(LimitedInventoryScreen screen, Consumer<ClickableWidget> addChild) {
        ClientPlayerEntity player = screen.player;
        if (player == null || !ownerAvailable(player)) {
            return null;
        }
        return new NatsumeInventoryUi(screen, player, addChild);
    }

    private void turn(int delta) {
        rememberedPage = Math.max(0, rememberedPage + delta);
        refreshPage();
    }

    /**
     * Per-frame roster refresh, called at the head of the screen's render: a hidden widget's own render is skipped,
     * so the row cannot refresh itself. / 每帧刷新名单，在界面 render 开头调用：隐藏控件自身的 render 不会执行，行无法自行刷新。
     */
    public void refresh() {
        if (!ownerAvailable(player)) {
            live = List.of();
            hideAll();
            return;
        }
        List<NatsumeTargetWidget> refreshed = new ArrayList<>();
        for (UUID uuid : candidates(player)) {
            NatsumeTargetWidget widget = widgets.get(uuid);
            if (widget == null) {
                widget = new NatsumeTargetWidget(player, uuid, player.networkHandler.getPlayerListEntry(uuid));
                widgets.put(uuid, widget);
                addChild.accept(widget);
            } else {
                widget.refreshPlayerListEntry(player.networkHandler.getPlayerListEntry(uuid));
            }
            refreshed.add(widget);
        }
        for (NatsumeTargetWidget widget : widgets.values()) {
            if (!refreshed.contains(widget)) {
                widget.setPageVisible(false);
            }
        }
        live = List.copyOf(refreshed);
        refreshPage();
    }

    /**
     * Shows the remembered page as one centred group: previous button, heads, next button, each 36 px apart.
     * 把记忆的页码显示为一组居中的控件：上一页按钮、头像、下一页按钮，间距均为 36 像素。
     */
    private void refreshPage() {
        int totalPages = PlayerPageLayout.getTotalPageCount(live.size());
        int page = Math.clamp(rememberedPage, 0, totalPages - 1);
        rememberedPage = page;

        int startIndex = page * PlayerPageLayout.PLAYERS_PER_PAGE;
        int endIndex = Math.min(startIndex + PlayerPageLayout.PLAYERS_PER_PAGE, live.size());
        int visibleCount = Math.max(0, endIndex - startIndex);
        int y = PlayerPageLayout.getPlayerRowY(screen.height);
        boolean showPrevious = page > 0;
        boolean showNext = page < totalPages - 1;
        int groupStartX = PlayerPageLayout.getCenteredGroupStartX(screen.width, visibleCount, showPrevious, showNext);
        int playerStartX = groupStartX + (showPrevious ? PlayerPageLayout.SLOT_APART : 0);

        for (int index = 0; index < live.size(); index++) {
            NatsumeTargetWidget widget = live.get(index);
            boolean visible = index >= startIndex && index < endIndex;
            widget.setPageVisible(visible);
            if (visible) {
                widget.setX(playerStartX + (index - startIndex) * PlayerPageLayout.SLOT_APART);
                widget.setY(y);
            }
        }

        previous.visible = showPrevious;
        previous.active = showPrevious;
        previous.setX(groupStartX);
        previous.setY(y);
        next.visible = showNext;
        next.active = showNext;
        next.setX(playerStartX + visibleCount * PlayerPageLayout.SLOT_APART);
        next.setY(y);
    }

    private void hideAll() {
        for (NatsumeTargetWidget widget : widgets.values()) {
            widget.setPageVisible(false);
        }
        previous.visible = false;
        previous.active = false;
        next.visible = false;
        next.active = false;
    }

    /** Herself first, then the Witch Maiden's live roster. / 先是她自己，然后是与巫女相同的实时名单。 */
    private static List<UUID> candidates(ClientPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        List<UUID> list = new ArrayList<>();
        list.add(player.getUuid());
        list.addAll(FocusedFootstepsInventoryRules.candidates(player.getUuid(), player.networkHandler.getPlayerUuids(),
                game::hasAnyRole, game::isPlayerDead));
        return list;
    }

    private static boolean ownerAvailable(ClientPlayerEntity player) {
        if (player.networkHandler == null || !SparkDlcServerConnection.isConfirmedServer()) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return game.isRunning()
                && NatsumeClientState.isNatsume(game.getRole(player))
                && GameFunctions.isPlayerPlayingAndAlive(player);
    }
}
