package dev.caecorthus.sparkdlc.client.hud;

import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintHudLayoutRules;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintPlayerState;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintRules;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Builds the owner-only Hellfire lines: for the Saint, the seconds her killer would burn right now (her passive, from
 * her own synced coins); for a player burning with it, the countdown (the Karma mirror).
 * 构造仅本人可见的业火文本：对圣徒显示凶手此刻将承受的秒数（她的被动，取自她自己同步的金币）；对正在承受业火的玩家显示
 * 倒计时（业障镜像）。
 */
public final class SaintHudRenderer {
    private SaintHudRenderer() {
    }

    /**
     * Was SaintHudMixin: Saint and Karma lines stacked above, not in place of, the current role ability HUD. Text is
     * measured and drawn with {@code hud.getTextRenderer()}, the instance the mixin's {@code @Shadow} returned.
     * 原 SaintHudMixin：将圣徒与业障状态叠放在当前职业技能 HUD 上方而非覆盖。文字使用 {@code hud.getTextRenderer()}
     * 测量与绘制，即原 mixin 通过 {@code @Shadow} 取得的同一实例。
     */
    static void render(InGameHud hud, DrawContext context, ClientPlayerEntity player, @Nullable Role role) {
        WitchPlayerComponent component = WitchPlayerComponent.KEY.get(player);
        List<Text> lines = getHudLines(player, role, component.getSaintState());
        if (lines.isEmpty()) {
            return;
        }

        Identifier roleId = role == null ? null : role.identifier();
        boolean hasRoleSkill = component.getActiveSkillId() != null;
        TextRenderer textRenderer = hud.getTextRenderer();
        int reservedHeight = SaintHudLayoutRules.reservedBottomHeight(
                roleId,
                textRenderer.fontHeight,
                hasRoleSkill
        );
        for (Text line : lines) {
            int lineHeight = textRenderer.getWrappedLinesHeight(line, Integer.MAX_VALUE);
            int drawX = context.getScaledWindowWidth()
                    - textRenderer.getWidth(line)
                    - SaintHudLayoutRules.rightPadding(roleId, hasRoleSkill);
            int drawY = SaintHudLayoutRules.drawY(
                    context.getScaledWindowHeight(),
                    lineHeight,
                    reservedHeight
            );
            context.drawTextWithShadow(textRenderer, line, drawX, drawY, SaintRules.COLOR);
            // Skill zone of the bottom-right HUD stack; each line sits above the last. / 右下角 HUD 堆叠的技能区；逐行上叠。
            CornerHudStack.reportSkill(context, drawY);
            reservedHeight = context.getScaledWindowHeight() - drawY;
        }
    }

    public static List<Text> getHudLines(ClientPlayerEntity player) {
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        return getHudLines(player, role, WitchPlayerComponent.KEY.get(player).getSaintState());
    }

    private static List<Text> getHudLines(ClientPlayerEntity player, @Nullable Role role, SaintPlayerState state) {
        boolean saint = SaintRules.isSaint(role);
        // Almost every player is neither a Saint nor burning; the HUD mixin asks each frame, so answer
        // without allocating. / 几乎所有玩家既不是圣徒也没有承受业火；HUD mixin 每帧都会询问，因此不分配对象直接返回。
        if (!saint && state.karmaCooldownTicks() <= 0) {
            return List.of();
        }
        List<Text> lines = new ArrayList<>(2);
        if (saint) {
            lines.add(Text.translatable(
                    "hud.sparkdlc.saint.hellfire.passive",
                    SaintRules.hellfireSeconds(PlayerShopComponent.KEY.get(player).getBalance())
            ));
        }

        if (state.karmaCooldownTicks() > 0) {
            lines.add(Text.translatable(
                    "hud.sparkdlc.saint.hellfire.burning",
                    TickTime.ceilSecondsAtLeastOne(state.karmaCooldownTicks())
            ));
        }
        return List.copyOf(lines);
    }
}
