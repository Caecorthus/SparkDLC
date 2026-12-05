package dev.caecorthus.sparkdlc.client.role.civilian.coroner;

import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerHeadTextureHelper;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerNameResolver;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerMorphC2SPacket;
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
 * 验尸官背包里的尸体身份变形头像按钮。
 *
 * <p>点击自己头像时仍然发包给服务端，由服务端把它解释为“解除变形”。
 * 这样客户端不需要保存第二套命令语义，也防止改包绕过服务端校验。</p>
 */
public final class CoronerPlayerWidget extends ButtonWidget {
    private final UUID targetUuid;
    private final boolean self;
    private final @Nullable PlayerListEntry targetPlayerEntry;

    public CoronerPlayerWidget(
            int x,
            int y,
            UUID targetUuid,
            boolean self,
            @Nullable PlayerListEntry targetPlayerEntry
    ) {
        super(x, y, 16, 16, Text.empty(),
                button -> ClientPlayNetworking.send(new CoronerMorphC2SPacket(targetUuid)),
                DEFAULT_NARRATION_SUPPLIER);
        this.targetUuid = targetUuid;
        this.self = self;
        this.targetPlayerEntry = targetPlayerEntry;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        ClientPlayerEntity localPlayer = MinecraftClient.getInstance().player;
        UUID activeDisguise = localPlayer == null
                ? null
                : CoronerPlayerComponent.KEY.get(localPlayer).activeDisguiseUuid();
        // The current identity is the active pick: the disguise, or the own head while undisguised.
        // 当前身份即当前选择：变形对象；未变形时为自己的头像。
        boolean selected = activeDisguise == null ? self : targetUuid.equals(activeDisguise);

        InventoryWidgetPaint.well(context, getX(), getY());
        PlayerSkinDrawer.draw(
                context,
                PlayerHeadTextureHelper.resolveStableSkinTextures(targetUuid, targetPlayerEntry).texture(),
                getX(),
                getY(),
                16
        );
        InventoryWidgetPaint.states(context, getX(), getY(), isHovered(), selected, false, 0);
        if (isHovered()) {
            InventoryWidgetPaint.tooltip(Text.literal(PlayerNameResolver.playerName(targetUuid)));
        }
    }

    @Override
    public void drawMessage(DrawContext context, TextRenderer textRenderer, int color) {
        // 头像就是按钮主体，不绘制文字，避免盖住玩家皮肤。
    }
}
