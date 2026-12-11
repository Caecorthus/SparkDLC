package dev.caecorthus.sparkdlc.client.role.jiahao.corruptcop;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopAbilityComponent;
import dev.caecorthus.sparkdlc.role.jiahao.corruptcop.CorruptCopRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import org.agmas.noellesroles.client.NoellesrolesClient;

/**
 * Renders the Corrupt Cop's owner-only ability state in the NoellesRoles HUD style.
 * 以 NoellesRoles 的 HUD 风格渲染黑警仅本人可见的主动技能状态。
 */
public final class CorruptCopAbilityHud {
    private CorruptCopAbilityHud() {
    }

    public static void render(TextRenderer renderer, ClientPlayerEntity player, DrawContext context) {
        if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (!CorruptCopRules.isCorruptCop(role)) {
            return;
        }

        CorruptCopAbilityComponent ability = CorruptCopAbilityComponent.KEY.get(player);
        int y = context.getScaledWindowHeight() - renderer.fontHeight;
        if (!ability.isUnlocked()) {
            // Locked: task progress replaces the toggle line until both the toggle and the x-ray unlock.
            // 未解锁：在开关与透视解锁前，以任务进度代替开关提示。
            drawRightAligned(renderer, context, Text.translatable(
                    "tip.sparkdlc.corrupt_cop.locked",
                    ability.completedTasks(),
                    ability.requiredTasks()
            ), y);
            // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
            CornerHudStack.reportSkill(context, y);
            return;
        }

        String key = ability.isActive()
                ? "tip.sparkdlc.corrupt_cop.active"
                : "tip.sparkdlc.corrupt_cop.inactive";
        Text text = Text.translatable(key, NoellesrolesClient.abilityBind.getBoundKeyLocalizedText());
        drawRightAligned(renderer, context, text, y);
        CornerHudStack.reportSkill(context, y);

        int remainingSeconds = CorruptCopMusicController.remainingResumeSeconds();
        if (!ability.isActive() && remainingSeconds > 0) {
            Text resumeText = Text.translatable(
                    "tip.sparkdlc.corrupt_cop.music_resume_remaining",
                    remainingSeconds
            );
            drawRightAligned(renderer, context, resumeText, y - renderer.fontHeight);
            CornerHudStack.reportSkill(context, y - renderer.fontHeight);
        }
    }

    private static void drawRightAligned(TextRenderer renderer, DrawContext context, Text text, int y) {
        int x = context.getScaledWindowWidth() - renderer.getWidth(text);
        context.drawTextWithShadow(renderer, text, x, y, CorruptCopRules.ABILITY_COLOR);
    }
}
