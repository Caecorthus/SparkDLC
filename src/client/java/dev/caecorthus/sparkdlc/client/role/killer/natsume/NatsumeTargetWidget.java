package dev.caecorthus.sparkdlc.client.role.killer.natsume;

import dev.caecorthus.sparkdlc.client.gui.widget.InventoryWidgetPaint;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeComponent;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.util.ShopEntry;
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
 * One head in 夏目安安's inventory target list, with the Witch Maiden's Focused Footsteps look (Wathe's shop slot under
 * the head, the purple hover highlight, {@link InventoryWidgetPaint}): a click asks the server to hypnotise this player.
 * Greyed (with the cooldown seconds) and inert while her synced copy refuses skill 1
 * ({@link NatsumeClientModule#hypnosisRefusal}) or a request is pending; the tooltip names the player and, while she is
 * refused, the reason. The server re-validates the caster and the target.
 * 夏目安安背包目标名单中的一个头像，外观同巫女的聚焦步伐（头像下为 Wathe 商店槽位，悬停为紫色高亮，{@link InventoryWidgetPaint}）：
 * 点击即请求服务端催眠该玩家。她的同步副本拒绝技能一时（{@link NatsumeClientModule#hypnosisRefusal}）或请求待定时变灰（冷却时
 * 带秒数）且不可点击；提示框写出玩家名，被拒绝时另写原因。施放者与目标都由服务端重新校验。
 */
public final class NatsumeTargetWidget extends ButtonWidget {
    /** The Witch Maiden's hover colour. / 巫女的悬停颜色。 */
    private static final int HIGHLIGHT = 0x90B04A8B;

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
        context.drawGuiTexture(ShopEntry.Type.TOOL.getTexture(), getX() - 7, getY() - 7, 30, 30);
        if (!active) {
            context.setShaderColor(0.35F, 0.35F, 0.35F, 0.75F);
        }
        PlayerSkinDrawer.draw(context, skin().texture(), getX(), getY(), 16);
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (refusal != null && cooldownSeconds > 0) {
            InventoryWidgetPaint.cooldownSeconds(context, getX(), getY(),
                    cooldownSeconds * TickTime.TICKS_PER_SECOND);
        }
        if (isHovered()) {
            InventoryWidgetPaint.highlight(context, getX(), getY(), HIGHLIGHT);
            tooltip(context, mouseX, mouseY, refusal);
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

    private void tooltip(DrawContext context, int mouseX, int mouseY, @Nullable Text refusal) {
        TextRenderer textRenderer = MinecraftClient.getInstance().textRenderer;
        Text name = playerListEntry == null
                ? Text.literal(targetUuid.toString())
                : Text.literal(playerListEntry.getProfile().getName());
        if (refusal == null) {
            context.drawTooltip(textRenderer, name, mouseX, mouseY);
            return;
        }
        // Two lines: the name, then why the list is greyed. / 两行：玩家名，然后是名单变灰的原因。
        List<OrderedText> lines = new ArrayList<>(2);
        lines.add(name.asOrderedText());
        lines.add(refusal.copy().formatted(Formatting.GRAY).asOrderedText());
        context.drawOrderedTooltip(textRenderer, lines, mouseX, mouseY);
    }

    private SkinTextures skin() {
        return playerListEntry != null ? playerListEntry.getSkinTextures() : DefaultSkinHelper.getSkinTextures(targetUuid);
    }
}
