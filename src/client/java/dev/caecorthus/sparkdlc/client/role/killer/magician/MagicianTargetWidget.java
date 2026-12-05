package dev.caecorthus.sparkdlc.client.role.killer.magician;

import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlayerComponent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.text.Text;

/**
 * 名单玩家头像槽位的简化实现；点击后通过服务端 UUID 选择皮套目标。
 * The head comes from the tab-list entry while that player is online, else the default skin for the UUID.
 * 头像在该玩家在线时取自玩家列表条目，否则使用该 UUID 的默认皮肤。
 * Drawn like every 技能 panel button; the selected disguise target is the active pick.
 * 外观与“技能”面板的其他按钮相同；已选的皮套目标显示为当前选择。
 */
public final class MagicianTargetWidget extends ButtonWidget {
    private final MagicianPlayerComponent.RosterEntry entry;

    public MagicianTargetWidget(int x, int y, MagicianPlayerComponent.RosterEntry entry) {
        super(x, y, 16, 16, Text.empty(), b -> MagicianTargetSelectionApi.select(entry.uuid()),
                DEFAULT_NARRATION_SUPPLIER);
        this.entry = entry;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        var client = MinecraftClient.getInstance();
        InventoryWidgetPaint.well(context, getX(), getY());
        PlayerSkinDrawer.draw(context, skin(client), getX(), getY(), 16);
        var component = client.player == null ? null : MagicianPlayerComponent.KEY.get(client.player);
        boolean selected = component != null && component.selectedTarget().equals(entry.uuid());
        InventoryWidgetPaint.states(context, getX(), getY(), isHovered(), selected, false, 0);
        if (isHovered()) {
            InventoryWidgetPaint.tooltip(Text.literal(entry.name()));
        }
    }

    private SkinTextures skin(MinecraftClient client) {
        PlayerListEntry online = client.getNetworkHandler() == null ? null
                : client.getNetworkHandler().getPlayerListEntry(entry.uuid());
        return online == null ? DefaultSkinHelper.getSkinTextures(entry.uuid()) : online.getSkinTextures();
    }
}
