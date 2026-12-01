package dev.caecorthus.sparkdlc.client.role.killer.witchmaiden;

import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionRow;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.FocusedFootstepsRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Role-owned avatar row attached by a thin mixin to Wathe's existing inventory screen, shown in its 技能 panel: the
 * panel places the heads, turns the role's own pages through its header arrows and shows the empty state as its prompt.
 * 由薄 mixin 挂到 Wathe 现有背包界面的巫女自有头像栏，显示在背包“技能”面板中：面板放置头像、以标题箭头翻动职业自有的页码，并把
 * 空状态显示为提示行。
 */
public final class WitchMaidenInventoryUi {
    private final ClientPlayerEntity player;
    private final Consumer<ClickableWidget> addChild;
    private final Map<UUID, WitchMaidenTargetWidget> targetWidgets = new LinkedHashMap<>();
    private List<WitchMaidenTargetWidget> liveWidgets = List.of();
    private FocusedFootstepsPageLayout.PageWindow window = FocusedFootstepsPageLayout.window(0, 0);
    /** Heads a page: ten, fewer when the 技能 panel has less room ({@link #fit}). / 每页头像数：十个，面板空间不足时更少。 */
    private int perPage = FocusedFootstepsPageLayout.PLAYERS_PER_PAGE;
    private boolean fitted;

    private WitchMaidenInventoryUi(ClientPlayerEntity player, Consumer<ClickableWidget> addChild) {
        this.player = player;
        this.addChild = addChild;
        refreshAvailability();
    }

    /**
     * Registers the row in the inventory's 技能 panel: the live candidates' heads, the role's own page state behind
     * the header arrows, the empty state as the panel's prompt line, and the per-frame availability refresh.
     * 在背包“技能”面板中注册本行：实时候选人的头像、标题箭头背后的职业自有页码状态、作为面板提示行的空状态，以及逐帧的可用性刷新。
     */
    private void register(InventoryActionPanel panel) {
        panel.row()
                .buttons(() -> liveWidgets)
                .pager(InventoryActionRow.Pager.of(() -> window.page(), () -> window.pageCount(), this::changePage,
                        this::fit))
                .prompt(this::emptyState)
                .beforeLayout(this::refreshAvailability);
    }

    /** Returns null unless the exact live Witch Maiden owner gate is satisfied. */
    public static @Nullable WitchMaidenInventoryUi attach(
            LimitedInventoryScreen screen,
            Consumer<ClickableWidget> addChild
    ) {
        ClientPlayerEntity player = screen.player;
        if (player == null || !ownerAvailable(player)) {
            return null;
        }
        WitchMaidenInventoryUi ui = new WitchMaidenInventoryUi(player, addChild);
        ui.register(Objects.requireNonNull(InventoryActionPanel.of(screen), "inventory action panel"));
        return ui;
    }

    /** The empty state while the owner may act but has no live target. / 拥有者可用但没有存活目标时的空状态。 */
    private @Nullable Text emptyState() {
        if (!ownerAvailable(player) || !liveWidgets.isEmpty()) {
            return null;
        }
        return Text.translatable("ui.sparkdlc.witch_maiden.no_targets");
    }

    private void changePage(int delta) {
        FocusedFootstepsClientState state = WitchMaidenClientModule.state();
        state.setPage(state.page() + delta);
        refreshAvailability();
    }

    /**
     * At most {@code capacity} heads a page (never more than ten). The first fit (the first frame after the screen
     * opened) sets the page size and only then clamps the remembered page number (stored at the same screen size;
     * {@link #refreshPage} leaves it alone until then); a later change moves to the page holding the first head shown
     * before.
     * 每页至多 {@code capacity} 个头像（不超过十个）。第一次调整（界面打开后的第一帧）先设定页大小，然后才夹紧记忆的页码（在同一界面
     * 尺寸下保存；此前 {@link #refreshPage} 不改动它）；之后再变化时改到包含原先第一个显示头像的那一页。
     */
    private void fit(int capacity) {
        int size = Math.clamp(capacity, 1, FocusedFootstepsPageLayout.PLAYERS_PER_PAGE);
        if (fitted) {
            if (size == perPage) {
                return;
            }
            WitchMaidenClientModule.state().setPage(window.startIndex() / size);
        }
        fitted = true;
        perPage = size;
        refreshPage();
    }

    private void refreshAvailability() {
        if (!ownerAvailable(player)) {
            liveWidgets = List.of();
            hideAll();
            return;
        }

        List<UUID> liveCandidates = candidates(player);
        for (WitchMaidenTargetWidget widget : targetWidgets.values()) {
            widget.setPageVisible(false);
        }
        List<WitchMaidenTargetWidget> refreshed = new ArrayList<>(liveCandidates.size());
        for (UUID targetUuid : liveCandidates) {
            PlayerListEntry entry = player.networkHandler.getPlayerListEntry(targetUuid);
            WitchMaidenTargetWidget widget = targetWidgets.get(targetUuid);
            if (widget == null) {
                widget = new WitchMaidenTargetWidget(0, 0, player, targetUuid, entry);
                targetWidgets.put(targetUuid, widget);
                addChild.accept(widget);
            } else {
                widget.refreshPlayerListEntry(entry);
            }
            refreshed.add(widget);
        }
        liveWidgets = List.copyOf(refreshed);
        refreshPage();
    }

    private void refreshPage() {
        FocusedFootstepsClientState state = WitchMaidenClientModule.state();
        // Before the first fit the page size is not known yet: clamp only what is shown, keep the remembered page.
        // 第一次调整之前尚不知道页大小：只夹紧显示的页，保留记忆的页码。
        int page = fitted ? state.clampPage(liveWidgets.size(), perPage) : state.page();
        window = FocusedFootstepsPageLayout.window(liveWidgets.size(), page, perPage);

        for (int index = 0; index < liveWidgets.size(); index++) {
            WitchMaidenTargetWidget widget = liveWidgets.get(index);
            boolean visible = index >= window.startIndex() && index < window.endIndex();
            widget.setPageVisible(visible);
        }
    }

    private void hideAll() {
        for (WitchMaidenTargetWidget widget : targetWidgets.values()) {
            widget.setPageVisible(false);
        }
        window = FocusedFootstepsPageLayout.window(0, 0);
    }

    private static List<UUID> candidates(ClientPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return FocusedFootstepsInventoryRules.candidates(
                player.getUuid(),
                player.networkHandler.getPlayerUuids(),
                game::hasAnyRole,
                game::isPlayerDead
        );
    }

    private static boolean ownerAvailable(ClientPlayerEntity player) {
        if (player.networkHandler == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return FocusedFootstepsInventoryRules.ownerEligible(
                SparkDlcServerConnection.isConfirmedServer(),
                game.isRunning(),
                WitchMaidenRules.isWitchMaiden(game.getRole(player)),
                GameFunctions.isPlayerPlayingAndAlive(player),
                FocusedFootstepsRules.SKILL_ID.equals(
                        WitchPlayerComponent.KEY.get(player).getActiveSkillId())
        );
    }
}
