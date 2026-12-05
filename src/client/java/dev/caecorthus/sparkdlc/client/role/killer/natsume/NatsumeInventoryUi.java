package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionRow;
import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.FocusedFootstepsInventoryRules;
import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.FocusedFootstepsPageLayout;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 夏目安安's hypnosis target list (背包技能, owner 2026-12-04), attached by a thin mixin to Wathe's in-round inventory and
 * shown in its 技能 panel like the Witch Maiden's Focused Footsteps head row ({@code WitchMaidenInventoryUi}): the
 * panel places the heads, turns this list's pages through its header arrows and keeps clear of the other inventory
 * sections. Candidates: herself first, then every other online player who has a role in the round and is not dead
 * (the Witch Maiden's roster rule, {@link FocusedFootstepsInventoryRules#candidates}); clicking one casts on them with
 * no range or sight limit. The list is a hint: the server re-validates the caster and the target. Only her raw role
 * attaches it, and the Witch Maiden's row only hers, so the two never show together.
 * 夏目安安的催眠目标名单（背包技能，所有者 2026-12-04），由薄 mixin 挂到 Wathe 局内背包，像巫女的聚焦步伐头像栏
 * （{@code WitchMaidenInventoryUi}）一样显示在背包“技能”面板中：面板放置头像、以标题箭头翻动本名单的页码，并避开背包的其他区域。
 * 候选：先是她自己，然后是其他每名在局中有职业且未死亡的在线玩家（与巫女相同的名单规则，
 * {@link FocusedFootstepsInventoryRules#candidates}）；点击即对其施放，没有距离或视线限制。名单只是提示：施放者与目标都由服务端
 * 重新校验。只有她的真实职业会挂载本名单，巫女的头像栏也只挂给巫女，因此两者绝不会同时出现。
 */
public final class NatsumeInventoryUi {
    /**
     * Page shown when the inventory reopens (render thread only); clamped to the current list each frame.
     * 背包重新打开时显示的页码（仅渲染线程）；每帧按当前名单夹紧。
     */
    private static int rememberedPage;

    private final ClientPlayerEntity player;
    private final Consumer<ClickableWidget> addChild;
    private final Map<UUID, NatsumeTargetWidget> widgets = new LinkedHashMap<>();
    private List<NatsumeTargetWidget> live = List.of();
    private FocusedFootstepsPageLayout.PageWindow window = FocusedFootstepsPageLayout.window(0, 0);
    private int perPage = FocusedFootstepsPageLayout.PLAYERS_PER_PAGE;

    private NatsumeInventoryUi(ClientPlayerEntity player, Consumer<ClickableWidget> addChild) {
        this.player = player;
        this.addChild = addChild;
        refresh();
    }

    /**
     * Registers the list in {@code screen}'s 技能 panel, or returns null when the local player is not a living, playing
     * 夏目安安 in a running round on a confirmed SparkDLC server.
     * 在 {@code screen} 的“技能”面板中注册名单；本地玩家不是已确认 SparkDLC 服务器上进行中回合里存活且在局的夏目安安时返回 null。
     */
    public static @Nullable NatsumeInventoryUi attach(LimitedInventoryScreen screen, Consumer<ClickableWidget> addChild) {
        ClientPlayerEntity player = screen.player;
        if (player == null || !ownerAvailable(player)) {
            return null;
        }
        NatsumeInventoryUi ui = new NatsumeInventoryUi(player, addChild);
        Objects.requireNonNull(InventoryActionPanel.of(screen), "inventory action panel").row()
                .buttons(() -> ui.live)
                .pager(InventoryActionRow.Pager.of(() -> ui.window.page(), () -> ui.window.pageCount(),
                        ui::turn, ui::fit))
                .beforeLayout(ui::refresh);
        return ui;
    }

    private void turn(int delta) {
        rememberedPage = Math.max(0, window.page() + delta);
        refreshPage();
    }

    /** At most {@code capacity} heads a page (never more than ten). / 每页至多 {@code capacity} 个头像（不超过十个）。 */
    private void fit(int capacity) {
        int size = Math.clamp(capacity, 1, FocusedFootstepsPageLayout.PLAYERS_PER_PAGE);
        if (size != perPage) {
            // Keep the first head shown before on screen. / 保持原先第一个显示的头像仍在屏幕上。
            rememberedPage = window.startIndex() / size;
            perPage = size;
            refreshPage();
        }
    }

    /** Per-frame roster refresh (before the panel's layout). / 每帧刷新名单（在面板布局之前）。 */
    private void refresh() {
        if (!ownerAvailable(player)) {
            live = List.of();
            widgets.values().forEach(widget -> widget.setPageVisible(false));
            window = FocusedFootstepsPageLayout.window(0, 0);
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

    private void refreshPage() {
        window = FocusedFootstepsPageLayout.window(live.size(), rememberedPage, perPage);
        rememberedPage = window.page();
        for (int index = 0; index < live.size(); index++) {
            live.get(index).setPageVisible(index >= window.startIndex() && index < window.endIndex());
        }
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
