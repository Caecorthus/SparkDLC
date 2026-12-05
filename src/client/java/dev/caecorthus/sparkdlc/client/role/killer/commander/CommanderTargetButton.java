package dev.caecorthus.sparkdlc.client.role.killer.commander;

import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * One avatar tile in the Commander's threat menu, modelled on the Knight duel's {@code KnightDuelPlayerButton}: Wathe's
 * shop slot frame, the player-list head plus hat layer and a hover wash; the name is only the tooltip. It was 夏目安安's
 * old target-menu tile, which the Commander borrowed; her menu is gone (owner 2026-12-04), so it lives here now.
 * 指挥官威胁菜单中的一个头像格，仿骑士决斗的 {@code KnightDuelPlayerButton}：Wathe 商店格子边框、玩家列表头像加帽子层与悬停
 * 高亮；名字只作为 tooltip。它原是夏目安安旧目标菜单的头像格，被指挥官沿用；她的菜单已移除（所有者 2026-12-04），因此移到这里。
 */
final class CommanderTargetButton extends ButtonWidget {
    static final int SIZE = 30;
    private static final Identifier FRAME = ShopEntry.Type.TOOL.getTexture();
    private static final int HEAD = 16;
    private static final int HEAD_OFFSET = 7;
    private static final int HOVER_WASH = 0x30FFFFFF;
    private final UUID uuid;

    CommanderTargetButton(int x, int y, UUID uuid, String name, PressAction onPress) {
        super(x, y, SIZE, SIZE, Text.literal(name), onPress, DEFAULT_NARRATION_SUPPLIER);
        this.uuid = uuid;
        setTooltip(Tooltip.of(Text.literal(name)));
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        context.drawGuiTexture(FRAME, getX(), getY(), SIZE, SIZE);
        ClientPlayNetworkHandler network = MinecraftClient.getInstance().getNetworkHandler();
        PlayerListEntry entry = network == null ? null : network.getPlayerListEntry(uuid);
        if (entry != null) {
            var matrices = context.getMatrices();
            matrices.push();
            matrices.translate(getX() + HEAD_OFFSET, getY() + HEAD_OFFSET, 0);
            matrices.scale(HEAD / 8.0F, HEAD / 8.0F, 1.0F);
            context.drawTexture(entry.getSkinTextures().texture(), 0, 0, 8, 8, 8, 8, 64, 64);
            context.drawTexture(entry.getSkinTextures().texture(), 0, 0, 40, 8, 8, 8, 64, 64);
            matrices.pop();
        }
        if (isHovered()) {
            context.fill(getX(), getY(), getX() + SIZE, getY() + SIZE, HOVER_WASH);
        }
    }
}
