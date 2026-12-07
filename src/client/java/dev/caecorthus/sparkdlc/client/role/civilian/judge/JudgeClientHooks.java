package dev.caecorthus.sparkdlc.client.role.civilian.judge;

import dev.caecorthus.sparkdlc.client.role.killer.blackraven.BlackRavenClientState;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.client.hooks.WitchInstinctSuppressionClientHooks;
import dev.caecorthus.sparkdlc.client.render.WraithClientState;
import dev.caecorthus.sparkdlc.client.render.WraithViewerRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeRules;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeWorldComponent;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.morphling.MorphlingPlayerComponent;

/** Sentence-only fallback (a timed reveal or a condemned player), never a global hide or private role reveal.
 * 仅判刑后备色（限时透视或死囚），不全局隐藏或暴露私有身份。 */
public final class JudgeClientHooks {
    private JudgeClientHooks() {
    }

    public static int resolveHighlight(int originalColor, Entity entity) {
        PlayerEntity viewer = MinecraftClient.getInstance().player;
        if (originalColor != -1 || !SparkDlcServerConnection.isConfirmedServer()
                || viewer == null || !(entity instanceof PlayerEntity target) || viewer == target
                || !GameFunctions.isPlayerPlayingAndAlive(viewer)
                || !GameFunctions.isPlayerPlayingAndAlive(target)
                || GameFunctions.isPlayerSpectatingOrCreative(viewer)
                || GameFunctions.isPlayerSpectatingOrCreative(target)) {
            return originalColor;
        }
        JudgeWorldComponent judge = JudgeWorldComponent.KEY.get(viewer.getWorld());
        if (GameWorldComponent.KEY.get(viewer.getWorld()).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !judge.isRevealed(target.getUuid())
                || isHardHidden(viewer, target)) {
            return originalColor;
        }
        // As with factor fallback, the trait HEAD may skip event dispatch; honor explicit skip results.
        // 与因子后备逻辑一致，特质 HEAD 可能跳过事件派发，补色前尊重显式跳过结果。
        GetInstinctHighlight.HighlightResult event = GetInstinctHighlight.EVENT.invoker().getHighlight(target);
        // A condemned player (死囚) is drawn in red, a timed reveal in orange.
        // 死囚以红色绘制，限时透视为橙色。
        return JudgeClientRules.resolveOutline(originalColor, true, false,
                event != null && event.isSkip(), true,
                judge.isCondemned(target.getUuid()) ? JudgeRules.CONDEMNED_COLOR : JudgeRules.OUTLINE_COLOR);
    }

    private static boolean isHardHidden(PlayerEntity viewer, PlayerEntity target) {
        return target.isInvisible() || target.isInvisibleTo(viewer)
                || SparkTraitsApi.isInstinctHidden(viewer, target)
                || MorphlingPlayerComponent.KEY.get(target).corpseMode
                || WraithClientState.isRestricted(viewer)
                || WraithViewerRules.shouldHideFromOrdinaryViewer(viewer, target)
                || WitchInstinctSuppressionClientHooks.shouldSuppressInstinctHighlight()
                || WitchInstinctSuppressionClientHooks.shouldSuppressSwallowedInstinctHighlight(target)
                // During Perception's window the Black Raven sees only its Feather marks. Its held-key x-ray is
                // per-target and only answers perceived players, so it needs no viewer-wide hide here.
                // 感知窗口期间黑羽鸦只看到羽刃标记。按键透视按目标作答且只回应已感知玩家，因此此处无需整体隐藏。
                || BlackRavenClientState.isPerceptionActive(viewer);
    }
}
