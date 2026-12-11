package dev.caecorthus.sparkdlc.client.role.killer.blackraven;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.killer.blackraven.crow.BlackRavenCrowHud;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseSyncCodec;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/** Black-Raven-owned row immediately above the shared primary-skill line. / 黑羽鸦自有的第二行提示，位于共享主技能行正上方。 */
public final class BlackRavenHudRenderer {
    private static final int RIGHT_PADDING = 5;
    private static final int BOTTOM_PADDING = 5;
    private static final int ROW_GAP = 2;

    private BlackRavenHudRenderer() {
    }

    public static void render(DrawContext context, ClientPlayerEntity player) {
        if (!GameFunctions.isPlayerPlayingAndAlive(player)
                || !GameWorldComponent.KEY.get(player.getWorld()).isRunning()
                || !BlackRavenRules.isBlackRaven(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        BlackRavenDisguiseSyncCodec.View view = BlackRavenDisguiseClientState.view(player);
        boolean disguised = view.bound() && view.disguised() && BlackRavenDisguiseClientState.isDisguised(player);
        if (disguised) {
            renderDisguise(context, view);
        }
        renderCrow(context, player, disguised);
    }

    /**
     * The Raven Form (化鸦) line (plan §2.11): the free mode row above the shared primary-skill line, or one row above
     * the disguise line while disguised (tasks done in disguise still count).
     * 化鸦状态行（计划 §2.11）：位于共享主技能行上方的空闲行；伪装期间位于伪装行上方一行（伪装时完成的任务同样计数）。
     */
    private static void renderCrow(DrawContext context, ClientPlayerEntity player, boolean disguised) {
        Text line = BlackRavenCrowHud.statusLine(player);
        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        int height = context.getScaledWindowHeight();
        int y = disguised
                ? BlackRavenDisguiseClientRules.disguiseLineY(height, renderer.fontHeight, BOTTOM_PADDING, ROW_GAP)
                        - renderer.fontHeight - ROW_GAP
                : height - BOTTOM_PADDING - renderer.fontHeight * 2 - ROW_GAP;
        int x = context.getScaledWindowWidth() - RIGHT_PADDING - renderer.getWidth(line);
        context.drawTextWithShadow(renderer, line, x, y, BlackRavenRules.COLOR);
        // Skill zone of the bottom-right HUD stack; the crow row is the highest of the two.
        // 右下角 HUD 堆叠的技能区；化鸦行是两行中最高的一行。
        CornerHudStack.reportSkill(context, y);
    }

    /**
     * While disguised the row becomes one compact disguise line, right-aligned and lifted to clear the disguise role's
     * own bottom-right HUD lines.
     * 伪装期间该行改为一行紧凑的伪装提示，保持右对齐，并上移以避开伪装职业自己的右下角 HUD。
     */
    private static void renderDisguise(DrawContext context, BlackRavenDisguiseSyncCodec.View view) {
        Text role = BlackRavenDisguiseClientState.roleName(view.acting());
        int seconds = BlackRavenDisguiseClientRules.statusSeconds(view);
        Text line = switch (BlackRavenDisguiseClientRules.status(view)) {
            case LOCKED -> Text.translatable("hud.sparkdlc.black_raven.disguise.locked", role, seconds);
            case COOLDOWN -> Text.translatable("hud.sparkdlc.black_raven.disguise.cooldown", role, seconds);
            case READY -> Text.translatable("hud.sparkdlc.black_raven.disguise.ready", role);
        };
        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        int x = context.getScaledWindowWidth() - RIGHT_PADDING - renderer.getWidth(line);
        int y = BlackRavenDisguiseClientRules.disguiseLineY(
                context.getScaledWindowHeight(),
                renderer.fontHeight,
                BOTTOM_PADDING,
                ROW_GAP
        );
        context.drawTextWithShadow(renderer, line, x, y, BlackRavenRules.COLOR);
        CornerHudStack.reportSkill(context, y);
    }
}
