package dev.caecorthus.sparkdlc.client.role.civilian.bodyguard;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardRules;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.text.Text;

/**
 * The Democracy Shield's bottom-right status line in NoellesRoles' role-line style and the Bodyguard colour: ready,
 * raised seconds left, or cooldown. The line is the shield's own state, so it is drawn for any playing holder of the
 * shield (owner 2026-11-30: use never reads the role); a player without the shield gets no line. The vest has no line:
 * the owner dropped its worn / not-worn lines on 2026-12-03, because armour status here ran into the skill HUD lines.
 * 民主盾牌的右下角状态行，沿用 NoellesRoles 职业提示的样式与保镖颜色：就绪、举盾剩余秒数或冷却。该行是盾牌自身的状态，
 * 因此对任何在局中持有盾牌的玩家显示（所有者 2026-11-30：使用从不读取职业）；没有盾牌的玩家不显示。防弹衣没有状态行：
 * 所有者于 2026-12-03 去掉了“已穿戴 / 未穿戴”两行，因为防具状态在这里会与技能 HUD 的行重叠。
 */
public final class BodyguardHud {
    /** NoellesRoles' Bodyguard role colour. / NoellesRoles 保镖职业颜色。 */
    private static final int BODYGUARD_COLOR = 0x4682FA;
    private static final int EDGE_MARGIN = 2;

    private BodyguardHud() {
    }

    public static void render(TextRenderer renderer, ClientPlayerEntity player, DrawContext context) {
        if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        Item shield = SparkDlcItems.democracyShield();
        Text line;
        if (player.isUsingItem() && player.getActiveItem().isOf(shield)) {
            int left = BodyguardRules.MAX_RAISE_TICKS - player.getItemUseTime();
            line = Text.translatable("tip.sparkdlc.bodyguard.hud.shield_raised", Math.max(1, seconds(left)));
        } else if (player.getInventory().contains(stack -> stack.isOf(shield))) {
            int cooldown = ExactItemCooldowns.remainingTicks(player.getItemCooldownManager(), shield);
            line = cooldown > 0
                    ? Text.translatable("tip.sparkdlc.bodyguard.hud.shield_cooldown", seconds(cooldown))
                    : Text.translatable("tip.sparkdlc.bodyguard.hud.shield_ready");
        } else {
            return;
        }
        // A small margin keeps the last glyph and its shadow off the screen edge. / 留出少量边距，避免最后一个字及其阴影贴边被裁。
        context.drawTextWithShadow(renderer, line,
                context.getScaledWindowWidth() - renderer.getWidth(line) - EDGE_MARGIN,
                context.getScaledWindowHeight() - EDGE_MARGIN - renderer.fontHeight, BODYGUARD_COLOR);
    }

    private static int seconds(int ticks) {
        return Math.ceilDiv(Math.max(0, ticks), 20);
    }
}
