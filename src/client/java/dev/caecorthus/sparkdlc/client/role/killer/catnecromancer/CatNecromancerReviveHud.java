/*
 * Derived from StarRailExpress NecromancerHud at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.client.hud.CachedHudText;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerComponent;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatReviveWorldComponent;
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
 * Draws the Cat Necromancer's owner-only revival line ({@link CatNecromancerReviveHudRules}). Reads only the local
 * player's real synced role, its owner-only {@link CatNecromancerComponent} ready tick (counted down against the client
 * world clock for display) and the world's {@link CatReviveWorldComponent} pool; the server alone decides a revival.
 * Called by {@link CatNecromancerClientModule} only on a confirmed SparkDLC server.
 * 绘制猫娘召唤师仅本人可见的复活行（{@link CatNecromancerReviveHudRules}）。只读取本地玩家同步的真实职业、其仅本人同步的
 * {@link CatNecromancerComponent} 就绪刻（依据客户端世界时钟倒数用于展示）与世界的 {@link CatReviveWorldComponent} 次数池；
 * 复活是否生效只由服务端决定。仅在已确认的 SparkDLC 服务器上由 {@link CatNecromancerClientModule} 调用。
 */
public final class CatNecromancerReviveHud {
    // Render-thread cache keyed on the line, the Language, the font renderer and the glyph options (see CachedHudText).
    // 渲染线程缓存，键为该行、Language、字体渲染器与字形选项（见 CachedHudText）。
    private static final CachedHudText<CatNecromancerReviveHudRules.Line> CACHE = new CachedHudText<>(
            CatNecromancerReviveHud::text, CatNecromancerReviveHudRules.Line::number,
            line -> CatNecromancerReviveHudRules.measuredNumber(line.number()));

    private CatNecromancerReviveHud() {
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
        boolean catNecromancer = CatNecromancerRules.isCatNecromancer(game.getRole(player));
        if (!catNecromancer) {
            return;
        }
        // HudRenderCallback fires even with F1, unlike Wathe's own HUD layer; follow Wathe's train HUD.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；跟随 Wathe 列车 HUD 的显示状态。
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        boolean gameActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        if (!CatNecromancerReviveHudRules.showsHud(client.options.hudHidden, gameActive, game.getFade(),
                trainHudActive, catNecromancer, GameFunctions.isPlayerPlayingAndAlive(player),
                NoellesTaotieSeekerBridge.isSwallowed(player))) {
            return;
        }
        // A Conscience Necromancer counts the revivals she bought, not the shared pool (owner 2026-12-11); Conscience
        // is synced to its owner. / 善良猫娘召唤师显示自己买下的复活次数而不是共用池（所有者 2026-12-11）；善良会同步给本人。
        CatNecromancerComponent state = CatNecromancerComponent.KEY.get(player);
        CatNecromancerReviveHudRules.Line line = CatNecromancerReviveHudRules.line(
                state.reviveCooldownRemaining(client.world.getTime()),
                CatNecromancerRules.availableRevives(SparkTraitsApi.hasActiveTrait(player, TraitIds.CONSCIENCE),
                        CatReviveWorldComponent.KEY.get(client.world).available(), state.boughtRevives()));
        // The corner row is taken by the shared witch skill line (defensive: a Cat Necromancer has no witch skill id)
        // or by the Saint's Karma line, which any killer of a Hellfire Saint can carry, drawn flush in the corner.
        // 右下角这一行可能被共享魔女技能行占用（防御性处理：猫娘召唤师没有魔女技能 id），或被圣徒业报行占用（任何在地狱火
        // 期间击杀圣徒的人都可能带有，紧贴角落绘制）。
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        boolean sharedLineOccupied = witch.getActiveSkillId() != null || witch.getSaintState().karmaCooldownTicks() > 0;
        TextRenderer renderer = client.textRenderer;
        CACHE.update(line, null, renderer);
        Text text = CACHE.text();
        int measured = CACHE.measuredWidth();
        int width = context.getScaledWindowWidth();
        int x = CatNecromancerReviveHudRules.rowX(width, CACHE.width());
        int y = CatNecromancerReviveHudRules.rowY(width, context.getScaledWindowHeight(), measured,
                renderer.fontHeight, sharedLineOccupied);
        context.drawTextWithShadow(renderer, text, x, y, line.color());
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    private static Text text(CatNecromancerReviveHudRules.Line line, int number, Text keyText) {
        return line.hasNumber() ? Text.translatable(line.key(), number) : Text.translatable(line.key());
    }
}
