package dev.caecorthus.sparkdlc.client.role.civilian.prophet;

import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetLayout.Prophecy;
import dev.caecorthus.sparkdlc.net.OpenProphecyS2CPacket;
import dev.caecorthus.sparkdlc.net.OpenProphecyS2CPacket.Candidate;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetDeathCauseGroup;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent.ProphecyRecord;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.UUID;

/**
 * Selecting is free. Only confirmation sends, once, and then closes. The packet gives names, only the owner's
 * component reveals exclusions and solved outcomes. / 选择免费，只有确认才发送一次并随即关闭。数据包仅提供名字，
 * 已排除项与猜中结果只读取自拥有者的组件。
 */
public final class ProphetProphecyScreen extends Screen {
    private static final ProphetDeathCauseGroup[] GROUPS = ProphetDeathCauseGroup.values();

    private final UUID sessionId;
    private final List<Candidate> candidates;

    // Survives init() (resize, GUI scale). 在 init() 之间保留（窗口尺寸、界面缩放变化）。
    private @Nullable Candidate selectedVictim;
    private @Nullable ProphetDeathCauseGroup selectedCause;
    private int listScroll;
    private int gridScroll;
    private boolean submitted;
    private Prophecy layout;
    private ProphetProphecyPaint paint;

    public ProphetProphecyScreen(OpenProphecyS2CPacket payload) {
        super(Text.translatable("gui.sparkdlc.prophecy.title"));
        sessionId = payload.sessionId();
        candidates = payload.candidates();
    }

    @Override
    protected void init() {
        layout = new Prophecy(width, height, candidates.size(), GROUPS.length);
        paint = new ProphetProphecyPaint(layout, textRenderer, title, candidates, this::skinOf);
        if (selectedVictim == null) {
            selectedVictim = firstOpenVictim();
        }
        listScroll = Math.min(listScroll, layout.maxListScroll);
        gridScroll = Math.min(gridScroll, layout.maxGridScroll);
        refresh();
    }

    /** Closes once the session is gone (consumed, expired, cancelled, or no longer eligible). / 会话消失后关闭。 */
    @Override
    public void tick() {
        if (!submitted && !ProphetClientModule.isPending(sessionId)) {
            close();
            return;
        }
        // A victim solved while the screen was open is no longer guessable. / 界面打开期间被猜中的死者不再可选。
        ProphecyRecord record = record(selectedVictim);
        if (ProphetProphecyClientRules.status(record).solved()) {
            selectedVictim = null;
            selectedCause = null;
        }
        if (selectedCause != null && ProphetProphecyClientRules.isExcluded(record, selectedCause)) {
            selectedCause = null;
        }
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < candidates.size(); i++) {
            paint.victim(i, record(candidates.get(i)));
        }
        paint.selection(selectedVictim, selectedCause, record(selectedVictim),
                selectedVictim == null && firstOpenVictim() == null, balance());
    }

    /** Only the scrim: vanilla's blur would smear the folio. / 只绘制遮罩，避免原版模糊效果涂抹册页。 */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        ProphetPaint.scrim(context, width, height);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        double x = layout.frame.localX(mouseX);
        double y = layout.frame.localY(mouseY);
        paint.draw(context, x, y, listScroll, gridScroll,
                TickTime.ceilSecondsRaw(ProphetClientModule.remainingTicks()), canConfirm());
        int hovered = layout.rowAt(x, y, listScroll);
        if (hovered >= 0 && hovered < candidates.size()) {
            ProphecyRecord record = record(candidates.get(hovered));
            if (record != null && record.killerName() != null) {
                Text suspects = Text.translatable("gui.sparkdlc.prophecy.status.killer", record.killerName());
                context.drawOrderedTooltip(textRenderer, textRenderer.wrapLines(suspects, width / 2), mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || submitted) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        double x = layout.frame.localX(mouseX);
        double y = layout.frame.localY(mouseY);
        if (layout.confirm.contains(x, y)) {
            if (canConfirm()) {
                click();
                submit();
            }
            return true;
        }
        if (layout.cancel.contains(x, y)) {
            click();
            close();
            return true;
        }
        int index = layout.rowAt(x, y, listScroll);
        if (index >= 0) {
            if (index < candidates.size()) {
                Candidate victim = candidates.get(index);
                if (!victim.equals(selectedVictim) && !ProphetProphecyClientRules.status(record(victim)).solved()) {
                    selectedVictim = victim;
                    selectedCause = null;
                    refresh();
                    click();
                }
            }
            return true;
        }
        if (layout.grid.contains(x, y)) {
            int cause = layout.cellAt(x, y, gridScroll);
            if (cause >= 0 && cause < GROUPS.length && ProphetProphecyClientRules.isCauseSelectable(
                    selectedVictim != null, record(selectedVictim), GROUPS[cause])) {
                selectedCause = GROUPS[cause];
                refresh();
                click();
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        double x = layout.frame.localX(mouseX);
        double y = layout.frame.localY(mouseY);
        if (layout.list.contains(x, y)) {
            listScroll = Math.clamp(listScroll - Math.round(verticalAmount * Prophecy.ROW_HEIGHT),
                    0, layout.maxListScroll);
            return true;
        }
        if (layout.grid.contains(x, y)) {
            gridScroll = Math.clamp(gridScroll - Math.round(verticalAmount * layout.cellHeight),
                    0, layout.maxGridScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Esc and cancel are free: the session is dropped and nothing is charged. / Esc 与取消免费：丢弃会话，不扣费。 */
    @Override
    public void close() {
        ProphetClientModule.cancel(sessionId);
        if (client != null && client.currentScreen == this) {
            client.setScreen(null);
        }
    }

    @Override
    public void removed() {
        ProphetClientModule.cancel(sessionId);
        super.removed();
    }

    private void submit() {
        if (submitted || client == null || selectedVictim == null || selectedCause == null) {
            return;
        }
        submitted = true;
        ProphetClientModule.confirm(client, sessionId, selectedVictim.player(), selectedCause);
        close();
    }

    private boolean canConfirm() {
        return ProphetProphecyClientRules.canConfirm(submitted, ProphetClientModule.isPending(sessionId),
                selectedVictim != null, record(selectedVictim), selectedCause, balance());
    }

    private @Nullable Candidate firstOpenVictim() {
        for (Candidate candidate : candidates) {
            if (!ProphetProphecyClientRules.status(record(candidate)).solved()) {
                return candidate;
            }
        }
        return null;
    }

    private @Nullable ProphecyRecord record(@Nullable Candidate victim) {
        if (victim == null || client == null || client.player == null) {
            return null;
        }
        return ProphetPlayerComponent.KEY.get(client.player).prophecy(victim.player()).orElse(null);
    }

    private int balance() {
        return client == null || client.player == null ? 0 : PlayerShopComponent.KEY.get(client.player).getBalance();
    }

    private Identifier skinOf(UUID player) {
        ClientPlayNetworkHandler handler = client == null ? null : client.getNetworkHandler();
        PlayerListEntry entry = handler == null ? null : handler.getPlayerListEntry(player);
        return entry != null ? entry.getSkinTextures().texture() : DefaultSkinHelper.getSkinTextures(player).texture();
    }

    private void click() {
        if (client != null) {
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }
}
