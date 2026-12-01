package dev.caecorthus.sparkdlc.client.role.killer.phantom;

import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerHeadTextureHelper;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerNameResolver;
import dev.caecorthus.sparkdlc.role.killer.phantom.PhantomBackpackUserComponent;
import dev.caecorthus.sparkdlc.role.killer.phantom.PhantomBackpackInvisibilityC2SPacket;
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
 * 幽灵背包里的玩家隐身头像按钮。
 *
 * <p>按钮本身不信任客户端判断；点击后只提交目标 UUID，
 * 服务端会重新检查幽灵身份、冷却、目标存活与饕餮吞噬状态。</p>
 */
public class PhantomBackpackPlayerWidget extends ButtonWidget {
    private final UUID targetUuid;
    private final @Nullable PlayerListEntry targetPlayerEntry;

    public PhantomBackpackPlayerWidget(
            int x,
            int y,
            UUID targetUuid,
            @Nullable PlayerListEntry targetPlayerEntry
    ) {
        super(x, y, 16, 16, Text.empty(), button ->
                ClientPlayNetworking.send(new PhantomBackpackInvisibilityC2SPacket(targetUuid)),
                DEFAULT_NARRATION_SUPPLIER);
        this.targetUuid = targetUuid;
        this.targetPlayerEntry = targetPlayerEntry;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        ClientPlayerEntity localPlayer = MinecraftClient.getInstance().player;
        int cooldownTicks = localPlayer == null
                ? 0
                : PhantomBackpackUserComponent.KEY.get(localPlayer).getCooldownTicks();

        InventoryWidgetPaint.well(context, getX(), getY());
        PlayerSkinDrawer.draw(
                context,
                PlayerHeadTextureHelper.resolveStableSkinTextures(targetUuid, targetPlayerEntry).texture(),
                getX(),
                getY(),
                16
        );
        InventoryWidgetPaint.states(context, getX(), getY(), isHovered(), false, false, cooldownTicks);

        if (isHovered()) {
            InventoryWidgetPaint.tooltip(targetPlayerEntry != null
                    ? Text.literal(targetPlayerEntry.getProfile().getName())
                    : Text.literal(PlayerNameResolver.playerName(targetUuid)));
        }
    }

    @Override
    public void drawMessage(DrawContext context, TextRenderer textRenderer, int color) {
        // 头像本身就是按钮内容，不绘制文字，避免遮挡玩家皮肤。
    }
}
