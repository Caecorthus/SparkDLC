/*
 * Derived from StarRailExpress CommonClientHudRenderer (the servant line) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.client.hud.CachedHudText;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantComponent;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/**
 * Draws the two owner-only lines of Remilia's Servant ({@link RemiliaServantHudRules}): the living servant's remaining
 * life and the killed player's wait before the offer. Reads only the local player's real synced role and its
 * owner-only {@link RemiliaServantComponent} ticks, counted down against the client world clock for display; the
 * server alone ends a servant's life and asks the dead. Called by {@link RemiliaServantClientModule} only on a
 * confirmed SparkDLC server.
 * 绘制大小姐的仆从两条仅本人可见的行（{@link RemiliaServantHudRules}）：存活仆从剩余的寿命，以及被杀玩家在被询问前的等待。只读取
 * 本地玩家同步的真实职业与其仅本人同步的 {@link RemiliaServantComponent} 刻（依据客户端世界时钟倒数用于展示）；仆从何时死去、
 * 何时询问死者只由服务端决定。仅在已确认的 SparkDLC 服务器上由 {@link RemiliaServantClientModule} 调用。
 */
public final class RemiliaServantHud {
    // Render-thread caches keyed on the seconds, the Language, the font renderer and the glyph options (see
    // CachedHudText). / 渲染线程缓存，键为秒数、Language、字体渲染器与字形选项（见 CachedHudText）。
    private static final CachedHudText<Integer> LIFETIME = new CachedHudText<>(
            (seconds, number, keyText) -> Text.translatable(RemiliaServantHudRules.LIFETIME_KEY, number),
            Integer::intValue, RemiliaServantHudRules::measuredSeconds);
    private static final CachedHudText<Integer> RISE = new CachedHudText<>(
            (seconds, number, keyText) -> Text.translatable(RemiliaServantHudRules.RISE_KEY, number),
            Integer::intValue, Integer::intValue);

    private RemiliaServantHud() {
    }

    static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        // Cheapest exit first: both ticks are 0 on every client but a waiting dead player's or a servant's.
        // 先做开销最小的判断：除了等待中的死者与仆从，所有客户端上这两个刻都是 0。
        RemiliaServantComponent state = RemiliaServantComponent.KEY.get(player);
        if (!state.awaitingRise() && state.expireTick() <= 0L) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        boolean gameActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        boolean playingAndAlive = GameFunctions.isPlayerPlayingAndAlive(player);
        long now = client.world.getTime();
        TextRenderer renderer = client.textRenderer;

        long untilRise = state.riseTick() - now;
        if (RemiliaServantHudRules.showsRise(client.options.hudHidden, gameActive, state.awaitingRise(),
                playingAndAlive, untilRise)) {
            RISE.update(RemiliaServantHudRules.seconds(untilRise), null, renderer);
            context.drawTextWithShadow(renderer, RISE.text(),
                    RemiliaServantHudRules.riseX(context.getScaledWindowWidth(), RISE.width()),
                    RemiliaServantHudRules.riseY(context.getScaledWindowHeight()), RemiliaServantHudRules.COLOR);
            return;
        }

        // HudRenderCallback fires even with F1, unlike Wathe's own HUD layer; follow Wathe's train HUD.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；跟随 Wathe 列车 HUD 的显示状态。
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        int lifetime = state.lifetimeRemaining(now);
        if (!RemiliaServantHudRules.showsLifetime(client.options.hudHidden, gameActive, game.getFade(), trainHudActive,
                RemiliaServantRules.isServant(game.getRole(player)), playingAndAlive,
                NoellesTaotieSeekerBridge.isSwallowed(player), lifetime)) {
            return;
        }
        // The corner row is taken by the shared witch skill line (defensive: a servant has no witch skill id) or by
        // the Saint's Karma line, which any killer of a Hellfire Saint can carry, drawn flush in the corner.
        // 右下角这一行可能被共享魔女技能行占用（防御性处理：仆从没有魔女技能 id），或被圣徒业报行占用（任何在地狱火期间击杀圣徒
        // 的人都可能带有，紧贴角落绘制）。
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        boolean sharedLineOccupied = witch.getActiveSkillId() != null || witch.getSaintState().karmaCooldownTicks() > 0;
        LIFETIME.update(RemiliaServantHudRules.seconds(lifetime), null, renderer);
        int width = context.getScaledWindowWidth();
        int y = RemiliaServantHudRules.lifetimeY(width, context.getScaledWindowHeight(), LIFETIME.measuredWidth(),
                renderer.fontHeight, sharedLineOccupied);
        context.drawTextWithShadow(renderer, LIFETIME.text(),
                RemiliaServantHudRules.lifetimeX(width, LIFETIME.width()), y, RemiliaServantHudRules.COLOR);
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }
}
