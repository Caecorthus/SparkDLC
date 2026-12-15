package dev.caecorthus.sparkdlc.client.role.killer.timestealer;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStampInventory;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;

/**
 * Registers only Time-Stealer-owned client presentation (the owner's stamp HUD and the curse's highlight for its
 * caster, {@link TimeTheftClientHighlight}). Never touches the Witch skill
 * inventory panel, which belongs only to the three witch roles (AGENTS.md).
 * 只注册窃时者自有的客户端展示（拥有者的邮票 HUD 与给施咒者的诅咒高亮 {@link TimeTheftClientHighlight}）；从不触及仅属于三个魔女职业的魔女技能背包面板（AGENTS.md）。
 */
public final class TimeStealerClient {
    private static boolean initialized;

    private TimeStealerClient() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        TimeTheftClientHighlight.register();
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                renderHud(context, tickCounter);
            }
        });
    }

    /**
     * Owner-only bottom-right {@code "⌛ N"} row, shown to any living participant who holds stamps, whatever the role
     * (the row is the item's own state). N is computed on this client from the owner's own synced inventory
     * (hotbar, hidden main slots, offhand, cursor), so no stamp counter is synced and no other viewer can see it.
     * 仅拥有者可见的右下角 {@code "⌛ N"} 行，显示给任何持有邮票的存活参与者，不论职业（该行是物品自身的状态）。N 由本客户端根据拥有者自身已同步的背包（快捷栏、隐藏主背包、副手、
     * 光标）计算，因此不同步任何邮票计数，其他观察者也无法看到。
     */
    private static void renderHud(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        // HudRenderCallback fires even with F1, unlike Wathe's main HUD layer; the row follows Wathe's train HUD.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 主 HUD 层不同；该行跟随 Wathe 列车 HUD 的显示状态。
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        // HudRenderCallback runs at InGameHud.render TAIL, above Wathe's game fade; isPlayerPlayingAndAlive is still
        // true during STOPPING, so gate on ACTIVE to avoid drawing over the round-end fade to black.
        // HudRenderCallback 在 InGameHud.render TAIL 执行，位于 Wathe 黑幕之上；STOPPING 期间 isPlayerPlayingAndAlive
        // 仍为 true，因此仅在 ACTIVE 时显示，避免浮在回合结束黑幕之上。
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        boolean gameActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        boolean playingAndAlive = GameFunctions.isPlayerPlayingAndAlive(player);
        boolean livingHolder = gameActive && playingAndAlive;
        int balance = livingHolder ? TimeStampInventory.balance(player) : 0;
        if (!TimeStealerHudRules.showsStampRow(client.options.hudHidden, gameActive, playingAndAlive, trainHudActive,
                livingHolder, balance)) {
            return;
        }

        TextRenderer renderer = client.textRenderer;
        Text line = Text.translatable(TimeStealerHudRules.STAMPS_KEY, balance);
        // The shared bottom-right line draws for an active skill id: a Time Stealer has none, but a holder of another
        // role may, and the row then moves up one line.
        // 共享右下角技能行在存在主动技能 id 时绘制：窃时者没有，但其他职业的持有者可能有，此时该行上移一行。
        boolean sharedLineOccupied = WitchPlayerComponent.KEY.get(player).getActiveSkillId() != null;
        int x = TimeStealerHudRules.rowX(context.getScaledWindowWidth(), renderer.getWidth(line));
        int y = TimeStealerHudRules.rowY(context.getScaledWindowHeight(), renderer.fontHeight, sharedLineOccupied);
        context.drawTextWithShadow(renderer, line, x, y, TimeStealerHudRules.TEXT_COLOR);
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }
}
