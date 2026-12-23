package dev.caecorthus.sparkdlc.client.hud;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHud;
import dev.caecorthus.sparkdlc.client.health.spectator.SpectatorHealthHud;
import dev.caecorthus.sparkdlc.client.role.killer.blackraven.BlackRavenHudRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.commander.CommanderClient;
import dev.caecorthus.sparkdlc.client.role.witch.curser.CurserHudRenderer;
import dev.caecorthus.sparkdlc.client.role.witch.curser.CurserHudRules;
import dev.caecorthus.sparkdlc.client.role.civilian.guardianangel.GuardianAngelHudRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.kidnapper.KidnapperControlledHudRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.magician.MagicianStatusHudRenderer;
import dev.caecorthus.sparkdlc.client.role.civilian.planner.PlannerHud;
import dev.caecorthus.sparkdlc.client.render.WraithClientState;
import dev.caecorthus.sparkdlc.client.role.killer.saboteur.SaboteurHudRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHud;
import dev.caecorthus.sparkdlc.client.role.killer.saboteur.SaboteurHudRules;
import dev.caecorthus.sparkdlc.client.role.civilian.vendetta.VendettaClientPresentation;
import dev.caecorthus.sparkdlc.client.role.civilian.vendetta.VendettaHudRenderer;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelRules;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.killer.saboteur.SaboteurRole;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.network.ClientPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Both InGameHud TAIL hooks keep the old priority-1000 mixin order. Read the viewer once per hook, never across
 * frames. A layer that throws still aborts the rest of the frame.
 * 两处 InGameHud 尾注入沿用原优先级 1000 的 mixin 顺序。各入口独立读取本地玩家，不跨帧缓存。某层抛错仍中止本帧绘制。
 */
public final class RoleHudDispatcher {
    private RoleHudDispatcher() {
    }

    /**
     * InGameHud.render still runs under F1. The Kidnapper's black fill and the Sack Ghost's Veil are blindness,
     * not text. Keep both at their own positions even when the HUD is hidden.
     * F1 下 InGameHud.render 仍执行。绑匪迷药的黑屏和布袋鬼的鬼遮眼是失明效果，不是文字，隐藏 HUD 也要在原位置绘制。
     */
    public static void renderTail(InGameHud hud, DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            renderPlayerLayers(hud, context, client.player, !client.options.hudHidden);
        }
        CommanderClient.renderHud(context);
        // 布袋鬼 the Sack Ghost (2026-12-09), appended last: its own corner rows, status panel and gun warning (hidden on
        // F1 by its rules) and the Veil art's black hands over a victim's screen (kept under F1, like the Kidnapper
        // control screen: it is the art's blindness, not HUD text).
        // 布袋鬼（2026-12-09），追加在最后：它自己的角落两行、状态面板与枪械警示（由其规则在 F1 时隐藏），以及鬼遮眼诡物盖在
        // 受害者画面上的黑手（F1 下保留，与迷药控制画面一样：它是诡物造成的失明，不是 HUD 文字）。
        SackGhostHud.render(context);
    }

    private static void renderPlayerLayers(InGameHud hud, DrawContext context, ClientPlayerEntity player, boolean visible) {
        boolean confirmed = SparkDlcServerConnection.isConfirmedServer();
        boolean playing = confirmed && GameFunctions.isPlayerPlayingAndAlive(player);
        boolean promoted = visible && WraithClientState.isPromoted(player);
        Role role = null;
        if (visible) {
            GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
            role = game.getRole(player);
            boolean active = WraithClientState.isActive(player);
            if (CurserHudRules.shouldRender(confirmed, role == SparkDlcRoles.curser(), active, promoted)) {
                CurserHudRenderer.render(context, player);
            }
            if (active && GuardianAngelRules.isGuardianAngel(role)) {
                GuardianAngelHudRenderer.render(context, player);
            }
            if (playing) {
                renderLivingSkills(context, player, game, role);
            }
            // Planner checks its own round, fade, train, liveness and swallow gates. Karma can affect any role.
            // 规划大师自行检查回合、淡入、列车 HUD、存活和被吞下状态。业障可以出现在任何职业身上。
            if (confirmed) {
                PlannerHud.render(context, player);
            }
            if (playing) {
                SaintHudRenderer.render(hud, context, player, role);
            }
            if (VendettaClientPresentation.hasActiveOwnerState(player)) {
                VendettaHudRenderer.render(context, player);
            }
        }

        KidnapperControlledHudRenderer.render(context, player);
        if (playing) {
            NatsumeHudRenderer.render(context, player);
        }
        if (visible && SaboteurHudRules.shouldRender(confirmed, role != null && SaboteurRole.ID.equals(role.identifier()),
                promoted)) {
            SaboteurHudRenderer.render(context, player);
        }
    }

    private static void renderLivingSkills(DrawContext context, ClientPlayerEntity player, GameWorldComponent game,
                                           @Nullable Role role) {
        // Widened by the Black Raven acting overlay; getRole stays raw. / 黑羽鸦扮演覆盖层会放宽此判定；getRole 仍为真实身份。
        if (game.isRole(player, SparkDlcRoles.orthopedist())) {
            OrthopedistHudRenderer.render(context, player);
        }
        if (WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud() && SaviorRules.isSavior(role)) {
            SaviorHudRenderer.render(context, player);
        }
    }

    /**
     * Layers at {@code InGameHud.renderMainHud} TAIL (hidden with F1), in the former JSON order; the body health
     * figure and then the spectator health HUD are newer layers appended after them.
     * {@code InGameHud.renderMainHud} TAIL 处的各层（F1 时隐藏），按原 JSON 顺序；身体健康示意图与其后的旁观者血量 HUD 是之后
     * 追加在末尾的新层。
     */
    public static void renderMainHudTail(DrawContext context) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            boolean confirmed = SparkDlcServerConnection.isConfirmedServer();
            if (confirmed) {
                WitchManaHudRenderer.render(context, player);
                TarotDivinationHudRenderer.render(context);
                TarotReadingSlipRenderer.render(context);
                WitchSkillHudRenderer.render(context, player);
            }
            // The Magician has no server-confirmation gate. / 魔术师不依赖服务端确认。
            MagicianStatusHudRenderer.render(context, player);
            if (confirmed) {
                BlackRavenHudRenderer.render(context, player);
            }
        }
        // Both own their visibility rules, including opposite liveness gates. / 两层各自判断可见性，存活门槛恰好相反。
        BodyHealthHud.render(context);
        SpectatorHealthHud.render(context);
    }
}
