package dev.caecorthus.sparkdlc.client.role.neutral.taotie;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadPlayerComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.agmas.noellesroles.taotie.TaotiePlayerComponent;
import org.jetbrains.annotations.Nullable;

/**
 * Draws the Taotie head line right-aligned, directly above NoellesRoles' Taotie HUD stack, and above it, while the
 * 本能透视 window bought in the shop is open (owner 2026-12-13), the seconds it has left.
 * 在 NoellesRoles 饕餮 HUD 栈正上方右对齐绘制头颅技能行；商店购买的「本能透视」时段开启期间（所有者 2026-12-13），
 * 再在其上方显示剩余秒数。
 *
 * <p>NoellesRoles' {@code TaotieHudMixin} has no public layout API, so its stack height is replicated here from the
 * same synced client state and in the same order: moment, swallowed count, swallow cooldown, swallow hint. Each
 * visible line takes {@code getWrappedLinesHeight(text, 999999)} plus a 2 px gap, measured from the screen bottom with
 * no padding. Keep this in sync if NoellesRoles changes that HUD.
 * NoellesRoles 的 TaotieHudMixin 没有公开布局接口，这里按相同顺序（时刻、吞噬数、吞噬冷却、吞噬提示）从同一份
 * 已同步客户端状态复刻其高度：每个可见行占 getWrappedLinesHeight(text, 999999) 加 2 像素间隔，从屏幕底部算起，
 * 无边距。若 NoellesRoles 修改该 HUD，这里需同步调整。</p>
 */
public final class TaotieHeadHudRenderer {
    private static final int WRAP_WIDTH = 999999;
    private static final int LINE_GAP = 2;
    private static final double SWALLOW_HINT_RANGE = 3.0;

    private TaotieHeadHudRenderer() {
    }

    public static void render(DrawContext context, ClientPlayerEntity player) {
        if (!GameFunctions.isPlayerPlayingAndAlive(player)
                || !GameWorldComponent.KEY.get(player.getWorld()).isRole(player, Noellesroles.TAOTIE)) {
            return;
        }

        TaotiePlayerComponent taotie = TaotiePlayerComponent.KEY.get(player);
        TaotieHeadPlayerComponent state = TaotieHeadPlayerComponent.KEY.get(player);
        Text line = stateText(state.getCooldownTicks(), taotie.getSwallowedCount());
        long now = player.getWorld().getTime();
        Text instinctLine = state.isInstinctOpen(now)
                ? Text.translatable("hud.sparkdlc.taotie_instinct.remaining", state.instinctRemainingSeconds(now))
                : null;
        if (line == null && instinctLine == null) {
            return;
        }

        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        int bottom = context.getScaledWindowHeight() - noellesTaotieStackHeight(renderer, taotie);
        if (line != null) {
            bottom = drawLine(context, renderer, line, bottom);
        }
        if (instinctLine != null) {
            bottom = drawLine(context, renderer, instinctLine, bottom - (line != null ? LINE_GAP : 0));
        }
        // Skill zone of the bottom-right HUD stack. / 右下角 HUD 堆叠的技能区。
        CornerHudStack.reportSkill(context, bottom);
    }

    /** Draws one right-aligned line ending at {@code bottom}; returns its top. / 绘制一行底边在 {@code bottom} 的右对齐文字，返回其顶部。 */
    private static int drawLine(DrawContext context, TextRenderer renderer, Text line, int bottom) {
        int y = bottom - renderer.getWrappedLinesHeight(line, WRAP_WIDTH);
        int x = context.getScaledWindowWidth() - renderer.getWidth(line);
        context.drawTextWithShadow(renderer, line, x, y, Noellesroles.TAOTIE.color());
        return y;
    }

    private static @Nullable Text stateText(int cooldownTicks, int swallowedCount) {
        if (cooldownTicks > 0) {
            return Text.translatable("hud.sparkdlc.taotie_head.cooldown", (cooldownTicks + 19) / 20);
        }
        if (swallowedCount > 0) {
            return Text.translatable("hud.sparkdlc.taotie_head.ready",
                    TaotieHeadClientHooks.secondarySkillKeyText());
        }
        return null;
    }

    /** Mirrors NoellesRoles' TaotieHudMixin line by line. / 逐行镜像 NoellesRoles 的 TaotieHudMixin。 */
    private static int noellesTaotieStackHeight(TextRenderer renderer, TaotiePlayerComponent taotie) {
        int height = 0;
        if (taotie.isTaotieMomentActive()) {
            height += lineHeight(renderer, Text.translatable("tip.taotie.moment_active",
                    taotie.getTaotieMomentTicks() / 20));
        }
        int swallowedCount = taotie.getSwallowedCount();
        if (swallowedCount > 0) {
            height += lineHeight(renderer, Text.translatable("tip.taotie.swallowed_count", swallowedCount));
        }
        int swallowCooldown = taotie.getSwallowCooldown();
        if (swallowCooldown > 0) {
            height += lineHeight(renderer, Text.translatable("tip.noellesroles.cooldown", swallowCooldown / 20));
        }
        PlayerEntity target = NoellesrolesClient.crosshairTarget;
        if (target != null
                && NoellesrolesClient.crosshairTargetDistance <= SWALLOW_HINT_RANGE
                && !SwallowedPlayerComponent.KEY.get(target).isSwallowed()
                && swallowCooldown <= 0) {
            KeyBinding abilityBind = NoellesrolesClient.abilityBind;
            String keyName = abilityBind != null ? abilityBind.getBoundKeyLocalizedText().getString() : "G";
            height += lineHeight(renderer, Text.translatable("tip.taotie.swallow",
                    keyName, target.getName().getString()));
        }
        return height;
    }

    private static int lineHeight(TextRenderer renderer, Text text) {
        return renderer.getWrappedLinesHeight(text, WRAP_WIDTH) + LINE_GAP;
    }
}
