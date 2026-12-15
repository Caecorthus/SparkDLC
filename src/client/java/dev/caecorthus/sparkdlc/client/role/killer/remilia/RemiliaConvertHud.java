/*
 * Derived from StarRailExpress CommonClientHudRenderer (the Remilia line) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.remilia;

import dev.caecorthus.sparkdlc.client.hud.CachedHudText;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaComponent;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/**
 * Draws Remilia's owner-only conversion line ({@link RemiliaConvertHudRules}). Reads only the local player's real
 * synced role and its owner-only {@link RemiliaComponent} ready tick, counted down against the client world clock for
 * display; the server alone decides a conversion. Called by {@link RemiliaClientModule} only on a confirmed SparkDLC
 * server.
 * 绘制蕾米莉亚仅本人可见的转换行（{@link RemiliaConvertHudRules}）。只读取本地玩家同步的真实职业与其仅本人同步的
 * {@link RemiliaComponent} 就绪刻（依据客户端世界时钟倒数用于展示）；转换是否发生只由服务端决定。仅在已确认的 SparkDLC 服务器上由
 * {@link RemiliaClientModule} 调用。
 */
public final class RemiliaConvertHud {
    // Render-thread cache keyed on the line, the Language, the font renderer and the glyph options (see CachedHudText).
    // 渲染线程缓存，键为该行、Language、字体渲染器与字形选项（见 CachedHudText）。
    private static final CachedHudText<RemiliaConvertHudRules.Line> CACHE = new CachedHudText<>(
            RemiliaConvertHud::text, RemiliaConvertHudRules.Line::seconds,
            line -> RemiliaConvertHudRules.measuredSeconds(line.seconds()));

    private RemiliaConvertHud() {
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
        boolean remilia = RemiliaRules.isRemilia(game.getRole(player));
        if (!remilia) {
            return;
        }
        // HudRenderCallback fires even with F1, unlike Wathe's own HUD layer; follow Wathe's train HUD.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；跟随 Wathe 列车 HUD 的显示状态。
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        boolean gameActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        if (!RemiliaConvertHudRules.showsHud(client.options.hudHidden, gameActive, game.getFade(), trainHudActive,
                remilia, GameFunctions.isPlayerPlayingAndAlive(player), NoellesTaotieSeekerBridge.isSwallowed(player))) {
            return;
        }
        RemiliaConvertHudRules.Line line = RemiliaConvertHudRules.line(
                RemiliaComponent.KEY.get(player).convertCooldownRemaining(client.world.getTime()),
                SparkTraitsApi.hasActiveTrait(player, TraitIds.CONSCIENCE));
        // The corner row is taken by the shared witch skill line (defensive: Remilia has no witch skill id) or by the
        // Saint's Karma line, which any killer of a Hellfire Saint can carry, drawn flush in the corner.
        // 右下角这一行可能被共享魔女技能行占用（防御性处理：蕾米莉亚没有魔女技能 id），或被圣徒业报行占用（任何在地狱火期间击杀
        // 圣徒的人都可能带有，紧贴角落绘制）。
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        boolean sharedLineOccupied = witch.getActiveSkillId() != null || witch.getSaintState().karmaCooldownTicks() > 0;
        TextRenderer renderer = client.textRenderer;
        CACHE.update(line, null, renderer);
        Text text = CACHE.text();
        int measured = CACHE.measuredWidth();
        int width = context.getScaledWindowWidth();
        int x = RemiliaConvertHudRules.rowX(width, CACHE.width());
        int y = RemiliaConvertHudRules.rowY(width, context.getScaledWindowHeight(), measured, renderer.fontHeight,
                sharedLineOccupied);
        context.drawTextWithShadow(renderer, text, x, y, line.color());
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    private static Text text(RemiliaConvertHudRules.Line line, int seconds, Text keyText) {
        return line.hasSeconds() ? Text.translatable(line.key(), seconds) : Text.translatable(line.key());
    }
}
