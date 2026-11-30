package dev.caecorthus.sparkdlc.client.mixin.role.civilian.noisemaker;

import dev.caecorthus.sparkdlc.client.role.civilian.noisemaker.NoisemakerGlowPlayerWidget;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerSelectionPageState;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerPageWindow;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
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
import java.util.List;
import java.util.UUID;
import java.util.Objects;

/**
 * 给 Wathe 的受限背包界面追加大嗓门“点亮玩家”头像栏。
 *
 * <p>这里不修改 NoellesRolesspark 本体，而是在本模组里单独混入
 * {@link LimitedInventoryScreen}。所有字段和方法都使用 {@code sparkdlc$noisemaker}
 * 前缀，避免和其它扩展 mod 也混同一个背包界面时发生名字碰撞。</p>
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class NoisemakerInventoryScreenMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    @Shadow @Final public ClientPlayerEntity player;

    public NoisemakerInventoryScreenMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void sparkdlc$noisemakerAddGlowButtons(CallbackInfo ci) {
        if (player == null || player.getWorld() == null) {
            return;
        }

        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(player.getWorld());
        if (!gameWorld.isRole(player, Noellesroles.NOISEMAKER)) {
            return;
        }

        sparkdlc$noisemakerAddPlayerSelectionUI();
    }

    @Unique
    private void sparkdlc$noisemakerAddPlayerSelectionUI() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.player.networkHandler == null) {
            return;
        }

        // 使用 Tab/网络列表里的 UUID，而不是只读取世界实体。
        // 这样玩家死亡变旁观后头像仍然存在，点击死亡玩家也会被服务端扣冷却。
        List<UUID> playerUuids = new ArrayList<>(client.player.networkHandler.getPlayerUuids());
        List<NoisemakerGlowPlayerWidget> widgets = new ArrayList<>();
        for (UUID targetUuid : playerUuids) {
            PlayerListEntry playerListEntry = client.player.networkHandler.getPlayerListEntry(targetUuid);
            widgets.add(addDrawableChild(new NoisemakerGlowPlayerWidget(0, 0, targetUuid, playerListEntry)));
        }

        // 页码记忆与以前相同；位置与翻页箭头由背包“技能”面板负责。
        // Page memory as before; positions and the page arrows belong to the inventory's 技能 panel.
        PlayerPageWindow window = new PlayerPageWindow(widgets, PlayerSelectionPageState::getNoisemakerPage,
                PlayerSelectionPageState::setNoisemakerPage);
        window.apply();
        Objects.requireNonNull(InventoryActionPanel.of(this), "inventory action panel").row()
                .buttons(widgets)
                .pager(window);
    }
}
