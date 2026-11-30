package dev.caecorthus.sparkdlc.client.role.civilian.noisemaker;

import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerHeadTextureHelper;
import dev.caecorthus.sparkdlc.role.civilian.noisemaker.NoisemakerGlowUserComponent;
import dev.caecorthus.sparkdlc.role.civilian.noisemaker.NoisemakerGlowC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 大嗓门背包里的玩家头像按钮。
 *
 * <p>按钮本身不判断目标是否存活，点击后始终把目标 UUID 发给服务端。
 * 服务端会先扣冷却再判断目标状态，这样客户端无法用按钮反馈来试探存活信息。</p>
 */
public class NoisemakerGlowPlayerWidget extends ButtonWidget {
    private final UUID targetUuid;
    @Nullable
    private final PlayerListEntry targetPlayerEntry;

    public NoisemakerGlowPlayerWidget(
            int x,
            int y,
            UUID targetUuid,
            @Nullable PlayerListEntry targetPlayerEntry
    ) {
        super(x, y, 16, 16, Text.empty(), button ->
                ClientPlayNetworking.send(new NoisemakerGlowC2SPacket(targetUuid)), DEFAULT_NARRATION_SUPPLIER);
        this.targetUuid = targetUuid;
        this.targetPlayerEntry = targetPlayerEntry;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        ClientPlayerEntity localPlayer = MinecraftClient.getInstance().player;
        int cooldownTicks = localPlayer != null
                ? NoisemakerGlowUserComponent.KEY.get(localPlayer).getCooldownTicks()
                : 0;

        InventoryWidgetPaint.well(context, this.getX(), this.getY());
        PlayerSkinDrawer.draw(context,
                PlayerHeadTextureHelper.resolveOnlineOrDefaultSkinTextures(targetUuid, targetPlayerEntry).texture(),
                this.getX(), this.getY(), 16);
        InventoryWidgetPaint.states(context, this.getX(), this.getY(), this.isHovered(), false, false, cooldownTicks);

        if (this.isHovered()) {
            InventoryWidgetPaint.tooltip(targetPlayerEntry != null
                    ? Text.literal(targetPlayerEntry.getProfile().getName())
                    : Text.translatable("ui.sparkdlc.noisemaker.unknown_player"));
        }
    }

    @Override
    public void drawMessage(DrawContext context, TextRenderer textRenderer, int color) {
        // 头像本身就是按钮内容，不渲染文字，避免盖住玩家皮肤。
    }
}
