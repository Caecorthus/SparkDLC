package dev.caecorthus.sparkdlc.client.mixin.role.civilian.coroner;

import dev.caecorthus.sparkdlc.client.gui.widget.PlayerPageWindow;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerSelectionPageState;
import dev.caecorthus.sparkdlc.client.role.civilian.coroner.CoronerPlayerWidget;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerInventory;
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
 * 给 Wathe 受限背包界面追加验尸官“尸体身份变形”头像栏。
 *
 * <p>和召集者保持同一交互模型：自己头像永远存在，刚开局只能点自己；
 * 每用采尸袋收走一具尸体，就会多一个尸体原主头像按钮。</p>
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class CoronerInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    @Shadow @Final public ClientPlayerEntity player;

    public CoronerInventoryScreenMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void sparkdlc$coronerAddMorphButtons(CallbackInfo ci) {
        if (player == null || player.getWorld() == null) {
            return;
        }

        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(player.getWorld());
        if (!CoronerRules.isCoroner(gameWorld.getRole(player))) {
            return;
        }

        sparkdlc$coronerAddPlayerSelectionUI();
    }

    @Unique
    private void sparkdlc$coronerAddPlayerSelectionUI() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.player.networkHandler == null) {
            return;
        }

        List<CoronerPlayerWidget> widgets = new ArrayList<>();
        for (UUID targetUuid : sparkdlc$coronerCollectTargets(player)) {
            PlayerListEntry playerListEntry = client.player.networkHandler.getPlayerListEntry(targetUuid);
            widgets.add(addDrawableChild(new CoronerPlayerWidget(
                    0,
                    0,
                    targetUuid,
                    targetUuid.equals(player.getUuid()),
                    playerListEntry
            )));
        }

        // 页码记忆与以前相同；位置与翻页箭头由背包“技能”面板负责。
        // Page memory as before; positions and the page arrows belong to the inventory's 技能 panel.
        PlayerPageWindow window = new PlayerPageWindow(widgets, PlayerSelectionPageState::getCoronerPage,
                PlayerSelectionPageState::setCoronerPage);
        window.apply();
        Objects.requireNonNull(InventoryActionPanel.of(this), "inventory action panel").row()
                .buttons(widgets)
                .pager(window);
    }

    @Unique
    private List<UUID> sparkdlc$coronerCollectTargets(ClientPlayerEntity player) {
        List<UUID> targetUuids = new ArrayList<>();
        targetUuids.add(player.getUuid());
        targetUuids.addAll(CoronerPlayerComponent.KEY.get(player).unlockedBodyUuids());
        return targetUuids;
    }
}
