package dev.caecorthus.sparkdlc.client.role.killer.magician;

import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import dev.caecorthus.sparkdlc.role.killer.magician.UseMagicianAbilityC2SPacket;

/** Compact dye-button command for the four explicit magician state transitions. */
public final class MagicianActionWidget extends ButtonWidget {
    private final ItemStack icon;
    private final Text tooltip;
    private final int action;

    public MagicianActionWidget(int x, int y, ItemStack icon, Text tooltip, int action) {
        super(x, y, 16, 16, tooltip, button -> {
            if (ClientPlayNetworking.canSend(UseMagicianAbilityC2SPacket.ID)) {
                ClientPlayNetworking.send(new UseMagicianAbilityC2SPacket(action));
            }
        }, DEFAULT_NARRATION_SUPPLIER);
        this.icon = icon;
        this.tooltip = tooltip;
        this.action = action;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        InventoryWidgetPaint.well(context, getX(), getY());
        context.drawItem(icon, getX(), getY());
        InventoryWidgetPaint.states(context, getX(), getY(), isHovered(), false, false, 0);
        if (isHovered()) {
            InventoryWidgetPaint.tooltip(tooltip);
        }
    }
}
