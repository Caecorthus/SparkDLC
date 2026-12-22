/*
 * Derived from StarRailExpress CommonClientHudRenderer (Jotaro line) at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.jotaro;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.hud.CachedHudText;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.timestop.TimeStopClient;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroComponent;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.JotaroRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/**
 * Draws Jotaro's owner-only time-stop line ({@link JotaroTimeStopHudRules}). A running stop hides the key hint,
 * not the cooldown counted against the client world clock; the server alone decides a request.
 * Called by {@link JotaroClientModule} only on a confirmed SparkDLC server. Role-owned presentation: never the
 * {@code gui.sparkdlc.skills} panel.
 * 绘制承太郎仅本人可见的时停行（{@link JotaroTimeStopHudRules}）。时停期间隐藏按键提示，保留按客户端世界时钟
 * 倒数的冷却；请求是否生效只由服务端决定。仅在已确认的 SparkDLC
 * 服务器上由 {@link JotaroClientModule} 调用。属于职业自有展示：绝不进入 {@code gui.sparkdlc.skills} 面板。
 */
public final class JotaroTimeStopHud {
    // Render-thread cache keyed on the line, the ability key text, the Language, the font renderer and the glyph
    // options (see CachedHudText). / 渲染线程缓存，键为该行、技能按键文本、Language、字体渲染器与字形选项（见 CachedHudText）。
    private static final CachedHudText<JotaroTimeStopHudRules.Line> CACHE = new CachedHudText<>(
            JotaroTimeStopHud::text, JotaroTimeStopHudRules.Line::seconds,
            line -> JotaroTimeStopHudRules.measuredSeconds(line.seconds()));

    private JotaroTimeStopHud() {
    }

    static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        // Cheapest exit first: every other client leaves at the real-role check (getRole stays raw).
        // 先做开销最小的判断：其他所有客户端都在真实职业检查处返回（getRole 始终是真实身份）。
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        boolean jotaro = JotaroRules.isJotaro(game.getRole(player));
        if (!jotaro) {
            return;
        }
        // HudRenderCallback fires even with F1, unlike Wathe's own HUD layer; follow Wathe's train HUD.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；跟随 Wathe 列车 HUD 的显示状态。
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        boolean gameActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        if (!JotaroTimeStopHudRules.showsHud(client.options.hudHidden, gameActive, game.getFade(),
                trainHudActive, jotaro, GameFunctions.isPlayerPlayingAndAlive(player),
                NoellesTaotieSeekerBridge.isSwallowed(player))) {
            return;
        }
        JotaroTimeStopHudRules.Line line = JotaroTimeStopHudRules.line(
                JotaroComponent.KEY.get(player).timeStopCooldownRemaining(client.world.getTime()));
        if (line.keyHint() && TimeStopClient.isActive()) {
            return;
        }
        // The corner row is taken by the shared witch skill line (defensive: a Jotaro has no witch skill id) or by
        // the Saint's Karma line, which any killer of a Hellfire Saint can carry, drawn flush in the corner.
        // 右下角这一行可能被共享魔女技能行占用（防御性处理：承太郎没有魔女技能 id），或被圣徒业报行占用（任何在地狱火
        // 期间击杀圣徒的人都可能带有，紧贴角落绘制）。
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        boolean sharedLineOccupied = witch.getActiveSkillId() != null || witch.getSaintState().karmaCooldownTicks() > 0;
        TextRenderer renderer = client.textRenderer;
        CACHE.update(line, line.keyHint() ? SparkDLCClient.abilityKeyText() : null, renderer);
        Text text = CACHE.text();
        int measured = CACHE.measuredWidth();
        int width = context.getScaledWindowWidth();
        int x = JotaroTimeStopHudRules.rowX(width, CACHE.width());
        int y = JotaroTimeStopHudRules.rowY(width, context.getScaledWindowHeight(), measured,
                renderer.fontHeight, sharedLineOccupied);
        context.drawTextWithShadow(renderer, text, x, y, line.color());
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    private static Text text(JotaroTimeStopHudRules.Line line, int seconds, Text keyText) {
        if (line.keyHint()) {
            return Text.translatable(line.key(), keyText);
        }
        return line.hasSeconds() ? Text.translatable(line.key(), seconds) : Text.translatable(line.key());
    }
}
