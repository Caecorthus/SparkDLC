package dev.caecorthus.sparkdlc.client.mixin.role.civilian.reporter;

import dev.caecorthus.sparkdlc.client.gui.widget.PlayerPageWindow;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerSelectionPageState;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.caecorthus.sparkdlc.client.role.civilian.reporter.ReporterCommunicationPlayerWidget;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import org.agmas.noellesroles.Noellesroles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 给 Wathe 受限背包界面追加记者“接线 / 广播采访”头像栏。
 *
 * <p>这里不改 NoellesRolesspark 的记者本体，所有按钮和页码状态都放在本模组内；
 * 服务端收到两次点击后再判断接线或广播，这样旧的 G 键标记透视逻辑和冷却完全独立。</p>
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class ReporterInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    @Shadow @Final public ClientPlayerEntity player;

    public ReporterInventoryScreenMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void sparkdlc$reporterAddCommunicationButtons(CallbackInfo ci) {
        ReporterCommunicationPlayerWidget.firstChoice = null;
        if (player == null || player.getWorld() == null) {
            return;
        }

        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(player.getWorld());
        if (!gameWorld.isRole(player, Noellesroles.REPORTER)) {
            return;
        }

        sparkdlc$reporterAddPlayerSelectionUI();
    }

    @Unique
    private void sparkdlc$reporterAddPlayerSelectionUI() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.player.networkHandler == null) {
            return;
        }

        /*
         * 复刻接线员的选择范围：使用在线网络列表并额外确保自己在列表中。
         * 目标是否死亡、是否被饕餮吞噬不在客户端过滤，避免 UI 泄露隐藏状态；
         * 服务端会在发包后统一决定成功、失败冷却和回放。
         */
        Set<UUID> targetUuids = new LinkedHashSet<>(client.player.networkHandler.getPlayerUuids());
        targetUuids.add(client.player.getUuid());

        List<ReporterCommunicationPlayerWidget> widgets = new ArrayList<>();
        for (UUID targetUuid : targetUuids) {
            PlayerListEntry playerListEntry = client.player.networkHandler.getPlayerListEntry(targetUuid);
            widgets.add(addDrawableChild(new ReporterCommunicationPlayerWidget(0, 0, targetUuid, playerListEntry)));
        }

        // 页码记忆与以前相同；位置、翻页箭头与提示行由背包“技能”面板负责（提示文字不变）。
        // Page memory as before; positions, the page arrows and the prompt line (same text) belong to the inventory's
        // 技能 panel.
        PlayerPageWindow window = new PlayerPageWindow(widgets, PlayerSelectionPageState::getReporterPage,
                PlayerSelectionPageState::setReporterPage);
        window.apply();
        Objects.requireNonNull(InventoryActionPanel.of(this), "inventory action panel").row()
                .buttons(widgets)
                .pager(window)
                .prompt(() -> Text.translatable(ReporterCommunicationPlayerWidget.firstChoice == null
                        ? "ui.sparkdlc.reporter.first_player_selection"
                        : "ui.sparkdlc.reporter.second_player_selection"));
    }
}
