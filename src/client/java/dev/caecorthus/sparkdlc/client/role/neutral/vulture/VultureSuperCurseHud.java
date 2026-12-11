package dev.caecorthus.sparkdlc.client.role.neutral.vulture;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSuperCursePlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSuperCurseC2SPacket;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSkateboardRules;
import dev.caecorthus.sparkdlc.role.neutral.vulture.VultureSuperCurseRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;


/**
 * 秃鹫“超级骂”状态行，右对齐画在右下角第二行，紧贴第一行的 NoellesRoles 秃鹫提示。滑板不再占用右下角的行
 * （所有者 2026-12-09：物品冷却不再出现在右下角，右下角只显示主动技能的冷却；滑板冷却留在其快捷栏格上），
 * 因此本行从第三行下移到第二行。
 * The Vulture's Super Curse line, right-aligned on the second bottom-right row, directly above NoellesRoles' Vulture
 * tip on row one. The skateboard no longer has a corner line (owner 2026-12-09: item cooldowns left the bottom-right
 * corner, which shows active-skill cooldowns only; the board's cooldown stays on its hotbar slot), so this line moved
 * down from the third row.
 *
 * <p>只渲染服务端同步的冷却；服务端不收此包时整行隐藏。
 * Renders only the server-synced cooldown; hidden entirely when the server does not take the request.</p>
 */
public final class VultureSuperCurseHud {
    /** Rows counted from the bottom: NoellesRoles tip, this. / 自底向上：NoellesRoles 提示、本行。 */
    private static final int ROW_FROM_BOTTOM = 2;

    private VultureSuperCurseHud() {
    }

    public static void render(TextRenderer renderer, ClientPlayerEntity player, DrawContext context) {
        if (!ClientPlayNetworking.canSend(VultureSuperCurseC2SPacket.ID)
                || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (!VultureSuperCurseRules.isVulture(role)) {
            return;
        }

        // Same clock and rounding as the skateboard's lock, so the two 60 s openings count down together.
        // 与滑板锁使用同一时钟和取整方式，两个 60 秒的开局冷却同步倒数。
        int cooldownTicks = VultureSuperCurseRules.cooldownRemaining(
                VultureSuperCursePlayerComponent.KEY.get(player).readyAtTick(), VultureClock.now(player.getWorld()));
        Text text = cooldownTicks > 0
                ? Text.translatable("hud.sparkdlc.vulture_super_curse.cooldown",
                        VultureSkateboardRules.displaySeconds(cooldownTicks))
                : Text.translatable("hud.sparkdlc.vulture_super_curse.ready", keyText());
        int x = context.getScaledWindowWidth() - renderer.getWidth(text);
        int y = context.getScaledWindowHeight() - renderer.fontHeight * ROW_FROM_BOTTOM;
        context.drawTextWithShadow(renderer, text, x, y, role.color());
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, y);
    }

    private static Text keyText() {
        return SecondaryAbilityController.secondaryKeyText();
    }
}
