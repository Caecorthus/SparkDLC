package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.caecorthus.sparkdlc.util.TickTime;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One head in 夏目安安's inventory target list, with the Witch Maiden's Focused Footsteps look
 * ({@link InventoryWidgetPaint}): a click asks the server to hypnotise this player. Veiled (with the cooldown seconds)
 * and inert while her synced copy refuses skill 1 ({@link NatsumeClientModule#hypnosisRefusal}); the tooltip names the
 * player and, while veiled, the reason. The server re-validates the caster and the target.
 * 夏目安安背包目标名单中的一个头像，外观同巫女的聚焦步伐（{@link InventoryWidgetPaint}）：点击即请求服务端催眠该玩家。她的同步
 * 副本拒绝技能一时（{@link NatsumeClientModule#hypnosisRefusal}）显示遮罩（冷却时带秒数）且不可点击；提示框写出玩家名，遮罩时
 * 另写原因。施放者与目标都由服务端重新校验。
 */
public final class NatsumeTargetWidget extends ButtonWidget {
    private final ClientPlayerEntity owner;
    private final UUID targetUuid;
    private @Nullable PlayerListEntry playerListEntry;
    private boolean pageVisible;

    public NatsumeTargetWidget(ClientPlayerEntity owner, UUID targetUuid, @Nullable PlayerListEntry playerListEntry) {
        super(0, 0, 16, 16, Text.empty(), button -> {
            if (button instanceof NatsumeTargetWidget widget) {
                NatsumeClientModule.requestHypnosis(widget.owner, widget.targetUuid);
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
        Text refusal = updateReadiness();
        int cooldownSeconds = NatsumeComponent.KEY.get(owner).getCooldownSeconds();
        InventoryWidgetPaint.well(context, getX(), getY());
        PlayerSkinDrawer.draw(context, skin().texture(), getX(), getY(), 16);
        InventoryWidgetPaint.states(context, getX(), getY(), isHovered(), false, !active,
                refusal == null ? 0 : cooldownSeconds * TickTime.TICKS_PER_SECOND);
        if (isHovered()) {
            tooltip(refusal);
        }
    }

    @Override
    public void drawMessage(DrawContext context, TextRenderer textRenderer, int color) {
        // The player's head is the whole label. / 玩家头像就是完整按钮内容。
    }

    /** Recomputes {@link #active}; returns the refusal reason, or null when castable. / 重算可用性并返回拒绝原因。 */
    private @Nullable Text updateReadiness() {
        Text refusal = NatsumeClientModule.hypnosisRefusal(owner);
        active = pageVisible && refusal == null && !NatsumeClientModule.requestPending(owner);
        return refusal;
    }

    private void tooltip(@Nullable Text refusal) {
        Text name = playerListEntry == null
                ? Text.literal(targetUuid.toString())
                : Text.literal(playerListEntry.getProfile().getName());
        if (refusal == null) {
            InventoryWidgetPaint.tooltip(name);
            return;
        }
        // Two lines: the name, then why the list is veiled. / 两行：玩家名，然后是名单被遮罩的原因。
        var screen = MinecraftClient.getInstance().currentScreen;
        if (screen != null) {
            List<OrderedText> lines = new ArrayList<>(2);
            lines.add(name.asOrderedText());
            lines.add(refusal.copy().formatted(Formatting.GRAY).asOrderedText());
            screen.setTooltip(lines);
        }
    }

    private SkinTextures skin() {
        return playerListEntry != null ? playerListEntry.getSkinTextures() : DefaultSkinHelper.getSkinTextures(targetUuid);
    }
}
