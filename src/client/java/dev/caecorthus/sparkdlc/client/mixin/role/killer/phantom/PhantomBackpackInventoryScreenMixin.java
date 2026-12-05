package dev.caecorthus.sparkdlc.client.mixin.role.killer.phantom;

import dev.caecorthus.sparkdlc.client.gui.widget.PlayerPageWindow;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerSelectionPageState;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.caecorthus.sparkdlc.client.role.killer.phantom.PhantomBackpackPlayerWidget;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.text.Text;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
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
 * 给 Wathe 受限背包界面追加幽灵“让其他玩家隐身”头像栏。
 *
 * <p>客户端列表先过滤自己、死亡/旁观、被饕餮吞噬的玩家，保证界面符合需求；
 * 服务端仍会在收包后完整重判一遍，避免客户端状态延迟或改包绕过规则。</p>
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class PhantomBackpackInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    @Shadow @Final public ClientPlayerEntity player;

    public PhantomBackpackInventoryScreenMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void sparkdlc$phantomAddInvisibilityButtons(CallbackInfo ci) {
        if (player == null || player.getWorld() == null) {
            return;
        }

        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(player.getWorld());
        if (!gameWorld.isRole(player, Noellesroles.PHANTOM)) {
            return;
        }

        sparkdlc$phantomAddPlayerSelectionUI();
    }

    @Unique
    private void sparkdlc$phantomAddPlayerSelectionUI() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.player.networkHandler == null) {
            return;
        }

        List<PhantomBackpackPlayerWidget> widgets = new ArrayList<>();
        for (UUID targetUuid : sparkdlc$phantomCollectTargets(client.player)) {
            PlayerListEntry playerListEntry = client.player.networkHandler.getPlayerListEntry(targetUuid);
            widgets.add(addDrawableChild(new PhantomBackpackPlayerWidget(0, 0, targetUuid, playerListEntry)));
        }

        // 页码记忆与以前相同；位置与翻页箭头由背包“技能”面板负责。
        // Page memory as before; positions and the page arrows belong to the inventory's 技能 panel.
        PlayerPageWindow window = new PlayerPageWindow(widgets, PlayerSelectionPageState::getPhantomPage,
                PlayerSelectionPageState::setPhantomPage);
        window.apply();
        Objects.requireNonNull(InventoryActionPanel.of(this), "inventory action panel").row()
                .buttons(widgets)
                .pager(window);
    }

    @Unique
    private List<UUID> sparkdlc$phantomCollectTargets(ClientPlayerEntity localPlayer) {
        MinecraftClient client = MinecraftClient.getInstance();
        List<UUID> targetUuids = new ArrayList<>();
        for (UUID targetUuid : localPlayer.networkHandler.getPlayerUuids()) {
            if (targetUuid.equals(localPlayer.getUuid())) {
                continue;
            }

            PlayerEntity targetPlayer = client.world == null ? null : client.world.getPlayerByUuid(targetUuid);
            if (targetPlayer == null
                    || !GameFunctions.isPlayerPlayingAndAlive(targetPlayer)
                    || !GameFunctions.isPlayerAliveAndSurvival(targetPlayer)
                    || SwallowedPlayerComponent.isPlayerSwallowed(targetPlayer)) {
                continue;
            }

            targetUuids.add(targetUuid);
        }
        return targetUuids;
    }
}
