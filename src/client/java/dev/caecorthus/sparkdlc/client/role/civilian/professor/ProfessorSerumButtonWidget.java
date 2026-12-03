package dev.caecorthus.sparkdlc.client.role.civilian.professor;

import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumUserComponent;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorRemoteFeedC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

import java.util.UUID;

/**
 * 教授背包第二页的试剂按钮。
 *
 * <p>点击按钮后只发网络请求，不在客户端预判成功/失败；背包里是否有试剂、
 * 目标是否存活和冷却怎么结算都由服务端处理。</p>
 */
public class ProfessorSerumButtonWidget extends ButtonWidget {
    private UUID targetUuid;
    private final ProfessorSerumType serumType;
    private final ItemStack iconStack;

    public ProfessorSerumButtonWidget(int x, int y, UUID targetUuid, ProfessorSerumType serumType) {
        super(x, y, 16, 16, Text.translatable("item.sparkdlc." + serumType.id()), button -> {
                    if (button instanceof ProfessorSerumButtonWidget widget) {
                        ClientPlayNetworking.send(new ProfessorRemoteFeedC2SPacket(widget.targetUuid, widget.serumType));
                    }
                },
                DEFAULT_NARRATION_SUPPLIER);
        this.targetUuid = targetUuid;
        this.serumType = serumType;
        this.iconStack = serumType.defaultStack();
    }

    public void setTargetUuid(UUID targetUuid) {
        this.targetUuid = targetUuid;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        ClientPlayerEntity localPlayer = MinecraftClient.getInstance().player;
        int cooldownTicks = localPlayer != null
                ? ProfessorSerumUserComponent.KEY.get(localPlayer).getCooldownTicks()
                : 0;

        InventoryWidgetPaint.well(context, getX(), getY());
        context.drawItem(iconStack, getX(), getY());
        InventoryWidgetPaint.states(context, getX(), getY(), isHovered(), false, false, cooldownTicks);

        if (isHovered()) {
            InventoryWidgetPaint.tooltip(Text.translatable("ui.sparkdlc.professor.feed_serum", getMessage()));
        }
    }

    @Override
    public void drawMessage(DrawContext context, TextRenderer textRenderer, int color) {
        // 图标就是按钮主体，文字只放在 tooltip。
    }
}
