package dev.caecorthus.sparkdlc.client.role.killer.witchmaiden;

import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.net.UseWitchSkillC2SPacket;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/** One server-validated Focused Footsteps target. / 一个仍需服务端复核的聚焦步伐目标。 */
public final class WitchMaidenTargetWidget extends ButtonWidget {
    private final ClientPlayerEntity owner;
    private final UUID targetUuid;
    private @Nullable PlayerListEntry playerListEntry;
    private boolean pageVisible;

    public WitchMaidenTargetWidget(
            int x,
            int y,
            ClientPlayerEntity owner,
            UUID targetUuid,
            @Nullable PlayerListEntry playerListEntry
    ) {
        super(x, y, 16, 16, Text.empty(), button -> {
            if (button instanceof WitchMaidenTargetWidget widget) {
                widget.requestUse();
            }
        }, DEFAULT_NARRATION_SUPPLIER);
        this.owner = owner;
        this.targetUuid = targetUuid;
        this.playerListEntry = playerListEntry;
    }

    public void setPageVisible(boolean visible) {
        pageVisible = visible;
        this.visible = visible;
        updateReadiness();
    }

    public void refreshPlayerListEntry(@Nullable PlayerListEntry entry) {
        playerListEntry = entry;
    }

    @Override
    public void onPress() {
        updateReadiness();
        if (active) {
            super.onPress();
        }
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        updateReadiness();
        int cooldownTicks = displayCooldownTicks();
        InventoryWidgetPaint.well(context, getX(), getY());
        PlayerSkinDrawer.draw(context, resolveSkin().texture(), getX(), getY(), 16);
        // Not ready (pending request or cooldown): the veil, with the seconds while cooling down.
        // 未就绪（请求待定或冷却中）：遮罩，冷却时显示秒数。
        InventoryWidgetPaint.states(context, getX(), getY(), isHovered(), false, !active, cooldownTicks);

        if (isHovered()) {
            InventoryWidgetPaint.tooltip(playerListEntry == null
                    ? Text.literal(targetUuid.toString())
                    : Text.literal(playerListEntry.getProfile().getName()));
        }
    }

    @Override
    public void drawMessage(DrawContext context, TextRenderer textRenderer, int color) {
        // Player skin is the complete button label. / 玩家皮肤就是完整按钮内容。
    }

    private void requestUse() {
        int cooldownTicks = WitchPlayerComponent.KEY.get(owner).getCooldownTicks();
        if (cooldownTicks > 0) {
            return;
        }
        if (WitchMaidenClientModule.beginRequest(targetUuid, cooldownTicks)) {
            ClientPlayNetworking.send(new UseWitchSkillC2SPacket(Optional.of(targetUuid)));
        }
    }

    private void updateReadiness() {
        active = pageVisible
                && !WitchMaidenClientModule.state().isRequestPending()
                && displayCooldownTicks() <= 0;
    }

    private int displayCooldownTicks() {
        int authoritativeTicks = WitchPlayerComponent.KEY.get(owner).getCooldownTicks();
        return WitchMaidenClientModule.state().displayCooldownTicks(authoritativeTicks);
    }

    private SkinTextures resolveSkin() {
        if (playerListEntry != null) {
            return playerListEntry.getSkinTextures();
        }
        return DefaultSkinHelper.getSkinTextures(targetUuid);
    }
}
