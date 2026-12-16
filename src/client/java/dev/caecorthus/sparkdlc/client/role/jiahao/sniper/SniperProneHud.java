package dev.caecorthus.sparkdlc.client.role.jiahao.sniper;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.hud.CachedHudText;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.jiahao.sniper.SniperComponent;
import dev.caecorthus.sparkdlc.role.jiahao.sniper.SniperRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/**
 * Draws the Sniper's owner-only corner line: the key that lies them down, or stands them up while prone. Reads only
 * the local player's real synced role and its own {@link SniperComponent}; the server alone decides a press. The line
 * takes the Fiend Dash line's bottom-right layout and its "when shown" rule as they are (the Barbarian's precedent).
 * Called by {@link SniperClientModule} only on a confirmed SparkDLC server.
 * 绘制狙击手仅本人可见的角落行：趴下用的按键，趴着时则是站起用的按键。只读取本地玩家同步的真实职业及其自己的
 * {@link SniperComponent}；按键是否生效只由服务端决定。直接沿用魔人疾驰行的右下角布局与“何时显示”的规则（野人先例）。仅在已确认的
 * SparkDLC 服务器上由 {@link SniperClientModule} 调用。
 */
public final class SniperProneHud {
    public static final String LIE_DOWN_KEY = "hud.sparkdlc.sniper.prone.lie_down";
    public static final String STAND_UP_KEY = "hud.sparkdlc.sniper.prone.stand_up";
    /** The role's olive, opaque. / 不透明的职业橄榄绿。 */
    public static final int COLOR = 0xFF000000 | SniperRules.COLOR;

    // Render-thread cache keyed on the line's translation key (see CachedHudText); the line carries no number.
    // 渲染线程缓存，键为该行的翻译键（见 CachedHudText）；该行不带数字。
    private static final CachedHudText<String> CACHE = new CachedHudText<>(
            (key, number, keyText) -> Text.translatable(key, keyText), key -> 0, key -> 0);

    private SniperProneHud() {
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
        boolean sniper = SniperRules.isSniperRole(game.getRole(player));
        if (!sniper) {
            return;
        }
        // HudRenderCallback fires even with F1, unlike Wathe's own HUD layer; follow Wathe's train HUD.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；跟随 Wathe 列车 HUD 的显示状态。
        boolean trainHudActive = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        boolean gameActive = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        if (!FiendDashHudRules.showsHud(client.options.hudHidden, gameActive, game.getFade(), trainHudActive, sniper,
                GameFunctions.isPlayerPlayingAndAlive(player), NoellesTaotieSeekerBridge.isSwallowed(player))) {
            return;
        }
        // The corner row can be taken by the Saint's Karma line (any killer of a Hellfire Saint carries it).
        // 右下角这一行可能被圣徒业报行占用（任何在地狱火期间击杀圣徒的人都可能带有）。
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        boolean sharedLineOccupied = witch.getActiveSkillId() != null || witch.getSaintState().karmaCooldownTicks() > 0;
        TextRenderer renderer = client.textRenderer;
        CACHE.update(SniperComponent.KEY.get(player).isProne() ? STAND_UP_KEY : LIE_DOWN_KEY,
                SparkDLCClient.abilityKeyText(), renderer);
        int width = context.getScaledWindowWidth();
        int x = FiendDashHudRules.rowX(width, CACHE.width());
        int y = FiendDashHudRules.rowY(width, context.getScaledWindowHeight(), CACHE.measuredWidth(),
                renderer.fontHeight, sharedLineOccupied);
        context.drawTextWithShadow(renderer, CACHE.text(), x, y, COLOR);
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }
}
