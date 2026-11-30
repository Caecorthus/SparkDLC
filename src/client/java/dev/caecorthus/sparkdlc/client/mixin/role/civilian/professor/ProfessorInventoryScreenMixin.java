package dev.caecorthus.sparkdlc.client.mixin.role.civilian.professor;

import dev.caecorthus.sparkdlc.client.gui.widget.PlayerPageSwitchWidget;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerPageWindow;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerSelectionPageState;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionRow;
import dev.caecorthus.sparkdlc.client.role.civilian.professor.ProfessorRemoteFeedPlayerWidget;
import dev.caecorthus.sparkdlc.client.role.civilian.professor.ProfessorSerumButtonWidget;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumRules;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumType;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 给教授背包添加“远程投喂”两级按钮。
 *
 * <p>第一页显示所有在线玩家头像；点击头像后切到第二页，显示四种试剂按钮。
 * 这套 UI 只负责采集选择，最终是否成功由服务器再次检查，避免客户端靠改包绕过限制。</p>
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class ProfessorInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    @Shadow @Final public ClientPlayerEntity player;

    @Unique private final List<ProfessorSerumButtonWidget> sparkdlc$professorSerumWidgets = new ArrayList<>();
    @Unique private PlayerPageWindow sparkdlc$professorPlayerWindow;
    @Unique private PlayerPageSwitchWidget sparkdlc$professorBackWidget;
    @Unique private UUID sparkdlc$professorSelectedTarget;
    @Unique private boolean sparkdlc$professorSelectingSerum;

    public ProfessorInventoryScreenMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void sparkdlc$professorAddRemoteFeedButtons(CallbackInfo ci) {
        if (player == null || player.getWorld() == null) {
            return;
        }

        // The remote feed is the Professor's backpack skill, not the serum's own use, so this row stays with the role
        // (ProfessorSerumService#canRemoteFeed); a serum in any other holder's hand is fed by right-click.
        // 远程投喂是教授的背包技能，不是试剂自身的使用，因此这一栏仍只属于该身份（ProfessorSerumService#canRemoteFeed）；
        // 其他持有者手中的试剂通过右键投喂。
        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(player.getWorld());
        if (!ProfessorSerumRules.isProfessor(gameWorld.getRole(player))) {
            return;
        }

        sparkdlc$professorAddPlayerSelectionUI();
    }

    @Unique
    private void sparkdlc$professorAddPlayerSelectionUI() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.player.networkHandler == null) {
            return;
        }

        List<UUID> playerUuids = new ArrayList<>(client.player.networkHandler.getPlayerUuids());
        sparkdlc$professorSerumWidgets.clear();
        sparkdlc$professorSelectingSerum = false;
        sparkdlc$professorSelectedTarget = null;

        List<ProfessorRemoteFeedPlayerWidget> playerWidgets = new ArrayList<>();
        for (UUID targetUuid : playerUuids) {
            PlayerListEntry playerListEntry = client.player.networkHandler.getPlayerListEntry(targetUuid);
            playerWidgets.add(addDrawableChild(new ProfessorRemoteFeedPlayerWidget(
                    0,
                    0,
                    targetUuid,
                    playerListEntry,
                    button -> sparkdlc$professorOpenSerumSelection(targetUuid)
            )));
        }
        sparkdlc$professorPlayerWindow = new PlayerPageWindow(playerWidgets,
                PlayerSelectionPageState::getProfessorPage, PlayerSelectionPageState::setProfessorPage);

        sparkdlc$professorBackWidget = addDrawableChild(new PlayerPageSwitchWidget(
                0,
                0,
                Items.ARROW.getDefaultStack(),
                Text.translatable("ui.sparkdlc.professor.back_to_players"),
                button -> sparkdlc$professorOpenPlayerSelection()
        ));

        for (ProfessorSerumType serumType : ProfessorSerumType.BACKPACK_ORDER) {
            sparkdlc$professorSerumWidgets.add(addDrawableChild(new ProfessorSerumButtonWidget(
                    0,
                    0,
                    player.getUuid(),
                    serumType
            )));
        }

        // 第一步选玩家（分页、页码记忆不变），第二步为“返回 + 四种试剂”一行；位置与翻页箭头由背包“技能”面板负责。
        // Step one picks a player (paged, page memory unchanged), step two is one row of back + the four serums;
        // positions and the page arrows belong to the inventory's 技能 panel.
        List<ClickableWidget> buttons = new ArrayList<>();
        buttons.add(sparkdlc$professorBackWidget);
        buttons.addAll(sparkdlc$professorSerumWidgets);
        buttons.addAll(playerWidgets);
        PlayerPageWindow window = sparkdlc$professorPlayerWindow;
        Objects.requireNonNull(InventoryActionPanel.of(this), "inventory action panel").row()
                .buttons(buttons)
                .pager(InventoryActionRow.Pager.of(
                        () -> sparkdlc$professorSelectingSerum ? 0 : window.page(),
                        () -> sparkdlc$professorSelectingSerum ? 1 : window.pages(),
                        delta -> {
                            if (!sparkdlc$professorSelectingSerum) {
                                window.turn(delta);
                            }
                        },
                        // The serum step is one row of five; the player pages follow the panel's room (the window
                        // stays hidden while the serums show). 试剂步骤为一行五个；玩家分页随面板空间调整（显示试剂时页窗口保持隐藏）。
                        window::fit));

        sparkdlc$professorRefreshPage();
    }

    @Unique
    private void sparkdlc$professorOpenSerumSelection(UUID targetUuid) {
        sparkdlc$professorSelectedTarget = targetUuid;
        sparkdlc$professorSelectingSerum = true;
        sparkdlc$professorRefreshPage();
    }

    @Unique
    private void sparkdlc$professorOpenPlayerSelection() {
        sparkdlc$professorSelectedTarget = null;
        sparkdlc$professorSelectingSerum = false;
        sparkdlc$professorRefreshPage();
    }

    @Unique
    private void sparkdlc$professorRefreshPage() {
        if (sparkdlc$professorSelectingSerum) {
            sparkdlc$professorRefreshSerumSelection();
            return;
        }

        sparkdlc$professorPlayerWindow.apply();
        for (ProfessorSerumButtonWidget widget : sparkdlc$professorSerumWidgets) {
            widget.visible = false;
            widget.active = false;
        }
        if (sparkdlc$professorBackWidget != null) {
            sparkdlc$professorBackWidget.visible = false;
            sparkdlc$professorBackWidget.active = false;
        }
    }

    @Unique
    private void sparkdlc$professorRefreshSerumSelection() {
        UUID targetUuid = sparkdlc$professorSelectedTarget;

        sparkdlc$professorPlayerWindow.hide();
        if (sparkdlc$professorBackWidget != null) {
            sparkdlc$professorBackWidget.visible = true;
            sparkdlc$professorBackWidget.active = true;
        }

        for (ProfessorSerumButtonWidget widget : sparkdlc$professorSerumWidgets) {
            if (targetUuid == null) {
                widget.visible = false;
                widget.active = false;
                continue;
            }

            widget.setTargetUuid(targetUuid);
            widget.visible = true;
            widget.active = true;
        }
    }
}
