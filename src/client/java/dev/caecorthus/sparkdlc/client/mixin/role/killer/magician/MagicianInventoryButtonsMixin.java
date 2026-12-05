package dev.caecorthus.sparkdlc.client.mixin.role.killer.magician;

import dev.caecorthus.sparkdlc.client.gui.widget.PlayerPageWindow;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.caecorthus.sparkdlc.client.role.killer.magician.MagicianActionWidget;
import dev.caecorthus.sparkdlc.client.role.killer.magician.MagicianTargetSelectionApi;
import dev.caecorthus.sparkdlc.client.role.killer.magician.MagicianTargetWidget;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.magician.UseMagicianAbilityC2SPacket;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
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

/**
 * Adds the Magician's four recording / playback actions and the paged disguise-target roster to Wathe's limited
 * inventory, as one row of the inventory's 技能 panel: the actions form their own first row, the roster pages under it
 * (the page is not remembered across openings, as before).
 * 把魔术师的四个录制 / 回放动作与分页的皮套目标名单加入 Wathe 受限背包，作为背包“技能”面板的一行：动作自成第一行，名单在其下
 * 分页（与以前一样，页码不跨次打开记忆）。
 */
@Mixin(LimitedInventoryScreen.class)
public abstract class MagicianInventoryButtonsMixin extends LimitedHandledScreen<PlayerScreenHandler> {
    protected MagicianInventoryButtonsMixin(PlayerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }
    @Shadow @Final public ClientPlayerEntity player;

    // Named selector (remapped at build time): the intermediary name crashed the dev client. / 使用具名选择器（构建时重映射）：中间名会让开发客户端崩溃。
    // RETURN, not TAIL: Wathe's init returns early when the shop is empty, and a TAIL hook then never ran.
    // 使用 RETURN 而非 TAIL：商店为空时 Wathe 的 init 会提前返回，TAIL 钩子因此不会执行。
    @Inject(method = "init()V", at = @At("RETURN"))
    private void sparkdlc$addMagicianTargets(CallbackInfo ci) {
        if (player == null || player.networkHandler == null) return;
        var role = dev.doctor4t.wathe.cca.GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (role == null || !dev.caecorthus.sparkdlc.SparkDlcRoles.MAGICIAN_ID.equals(role.identifier())) return;
        List<MagicianTargetWidget> targets = new ArrayList<>();
        // The fixed round roster (owner decision 2026-10-07 D7), not the live online list. / 本局固定名单（所有者 2026-10-07 决定 D7），而非实时在线列表。
        for (MagicianPlayerComponent.RosterEntry entry : MagicianTargetSelectionApi.roster(player)) {
            targets.add(this.addDrawableChild(new MagicianTargetWidget(0, 0, entry)));
        }
        PlayerPageWindow window = new PlayerPageWindow(targets, () -> 0, page -> { });
        window.apply();

        List<ClickableWidget> buttons = new ArrayList<>(sparkdlc$addMagicianActions());
        int actions = buttons.size();
        buttons.addAll(targets);
        Objects.requireNonNull(InventoryActionPanel.of(this), "inventory action panel").row()
                .buttons(buttons)
                .lead(actions)
                .pager(window);
    }

    @Unique
    private List<MagicianActionWidget> sparkdlc$addMagicianActions() {
        ItemStack[] icons = {
                Items.GREEN_DYE.getDefaultStack(),
                Items.RED_DYE.getDefaultStack(),
                Items.BLUE_DYE.getDefaultStack(),
                Items.PURPLE_DYE.getDefaultStack()
        };
        int[] actions = {
                UseMagicianAbilityC2SPacket.START_RECORDING,
                UseMagicianAbilityC2SPacket.STOP_RECORDING,
                UseMagicianAbilityC2SPacket.START_PLAYBACK,
                UseMagicianAbilityC2SPacket.STOP_PLAYBACK
        };
        String[] labels = {
                "ui.sparkdlc.magician.action.start_recording",
                "ui.sparkdlc.magician.action.stop_recording",
                "ui.sparkdlc.magician.action.start_playback",
                "ui.sparkdlc.magician.action.stop_playback"
        };
        List<MagicianActionWidget> widgets = new ArrayList<>(icons.length);
        for (int i = 0; i < icons.length; i++) {
            widgets.add(this.addDrawableChild(new MagicianActionWidget(0, 0, icons[i], Text.translatable(labels[i]),
                    actions[i])));
        }
        return widgets;
    }
}
