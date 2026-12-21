package dev.caecorthus.sparkdlc.client.hud;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotDivinationClientState;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotReadingLog;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotReadingSlipLayout;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotTablePaint;
import dev.caecorthus.sparkdlc.client.text.HudFontOptions;
import dev.caecorthus.sparkdlc.client.text.RoleDisplayTexts;
import dev.caecorthus.sparkdlc.net.OpenTarotDivinationSelectorS2CPacket;
import dev.caecorthus.sparkdlc.util.RoleDisplayTextRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Shows the Tarot Reader's newest reading as a turning card above the actionbar, where actionbar countdowns cannot
 * overwrite it. The verdict comes only from the server's purchaser-only reading payload; the client derives nothing.
 * Role-owned presentation, never part of the witch skill inventory panel.
 * 以翻牌效果在动作栏上方显示塔罗牌师最新的占卜结果，动作栏倒计时无法覆盖它。结论只来自服务端仅发给购买者的
 * 结果数据包，客户端不做任何推断。属于职业自有展示，从不属于魔女技能背包面板。
 */
public final class TarotReadingSlipRenderer {
    private static final String IDENTITY_PRESENT_KEY = "message.sparkdlc.tarot.identity.present";
    private static final String IDENTITY_ABSENT_KEY = "message.sparkdlc.tarot.identity.absent";
    private static final String SURVIVAL_ALIVE_KEY = "message.sparkdlc.tarot.survival.alive";
    private static final String SURVIVAL_DEAD_KEY = "message.sparkdlc.tarot.survival.dead";
    private static final int ARGUMENT_RGB = TarotTablePaint.GOLD & 0xFFFFFF;
    private static @Nullable Slip cached;

    private TarotReadingSlipRenderer() {
    }

    public static void render(DrawContext context) {
        TarotReadingLog.Reading reading = TarotDivinationClientState.readingLog().newest().orElse(null);
        long elapsed = reading == null ? 0L : Util.getMeasuringTimeMs() - reading.receivedAtMs();
        int alpha = TarotReadingSlipLayout.alpha(elapsed);
        if (reading == null || alpha == 0) {
            cached = null;
            return;
        }

        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        Language language = Language.getInstance();
        int fontOptions = HudFontOptions.current();
        Slip slip = cached;
        if (slip == null || slip.reading() != reading || slip.width() != width || slip.height() != height
                || slip.language() != language || slip.renderer() != renderer || slip.fontOptions() != fontOptions) {
            List<OrderedText> lines = fitted(renderer, reading, width);
            int widest = 0;
            for (OrderedText line : lines) {
                widest = Math.max(widest, renderer.getWidth(line));
            }
            slip = new Slip(reading, width, height, language, renderer, fontOptions, lines,
                    TarotReadingSlipLayout.geometry(width, height, widest, lines.size()));
            cached = slip;
        }

        TarotReadingSlipLayout.Geometry g = slip.geometry();
        int frame = TarotReadingSlipLayout.cardFrame(elapsed, reading.positive());
        InventoryCardPaint.batch(context, () -> TarotTablePaint.ribbon(context, g, frame, reading.positive(), alpha));
        TarotTablePaint.turn(context, g.x(), g.y(), frame, alpha);
        int color = TarotReadingSlipLayout.withAlpha(TarotTablePaint.TEXT, alpha);
        for (int i = 0; i < slip.lines().size(); i++) {
            context.drawText(renderer, slip.lines().get(i), g.textX(), g.textY(i), color, false);
        }
    }

    private record Slip(TarotReadingLog.Reading reading, int width, int height, Language language,
                        TextRenderer renderer, int fontOptions, List<OrderedText> lines,
                        TarotReadingSlipLayout.Geometry geometry) {
    }

    /**
     * The verdict sentence from the four {@code message.sparkdlc.tarot.*} keys, with the argument (role name or
     * player name) in {@code argumentRgb}; the rest takes the caller's draw colour.
     * 由四个 {@code message.sparkdlc.tarot.*} 键生成的结论句，参数（职业名或玩家名）使用 {@code argumentRgb}，
     * 其余文字使用调用方的绘制颜色。
     */
    public static MutableText sentence(TarotReadingLog.Reading reading, int argumentRgb) {
        return Text.translatable(verdictKey(reading), argument(reading).withColor(argumentRgb & 0xFFFFFF));
    }

    /**
     * The sentence clamped to the screen: only the argument is ellipsized, never the verdict around it.
     * 按屏幕宽度收窄的句子：只截断参数，从不截断其两侧的结论文字。
     */
    private static List<OrderedText> fitted(TextRenderer renderer, TarotReadingLog.Reading reading,
                                            int screenWidth) {
        MutableText text = sentence(reading, ARGUMENT_RGB);
        int width = renderer.getWidth(text);
        int limit = TarotReadingSlipLayout.textBudget(screenWidth);
        if (width <= limit) {
            return List.of(text.asOrderedText());
        }
        String argument = argument(reading).getString();
        if (identity(reading)) {
            // Keep a long role name together after the verdict on narrow screens.
            // 窄屏下将长职业名整体放到结论的下一行。
            String name = TarotDivinationHudRenderer.fit(renderer, argument, limit - 9);
            Text split = Text.translatable(verdictKey(reading), Text.literal("\n" + name).withColor(ARGUMENT_RGB));
            List<OrderedText> lines = renderer.wrapLines(split, limit);
            if (lines.size() == 2) {
                return lines;
            }
        }
        int verdictWidth = width - renderer.getWidth(argument);
        String shown = TarotDivinationHudRenderer.fit(renderer, argument,
                TarotReadingSlipLayout.argumentBudget(screenWidth, verdictWidth));
        return List.of(Text.translatable(verdictKey(reading), Text.literal(shown).withColor(ARGUMENT_RGB))
                .asOrderedText());
    }

    private static String verdictKey(TarotReadingLog.Reading reading) {
        if (identity(reading)) {
            return reading.positive() ? IDENTITY_PRESENT_KEY : IDENTITY_ABSENT_KEY;
        }
        return reading.positive() ? SURVIVAL_ALIVE_KEY : SURVIVAL_DEAD_KEY;
    }

    /**
     * Identity: the role name localized from the target id, as the server words it; survival: the server-resolved
     * player name. Either falls back to the raw target.
     * 身份占卜：按目标 id 本地化职业名，与服务端措辞一致；存活占卜：服务端解析的玩家名。两者均以原始目标兜底。
     */
    private static MutableText argument(TarotReadingLog.Reading reading) {
        if (identity(reading)) {
            Identifier roleId = Identifier.tryParse(reading.target());
            Role role = roleId == null ? null : WatheRoles.getRole(roleId);
            return role == null
                    ? Text.literal(reading.target())
                    : RoleDisplayTexts.roleName(RoleDisplayTextRules.roleTranslationKey(role));
        }
        return Text.literal(reading.displayName().isEmpty() ? reading.target() : reading.displayName());
    }

    private static boolean identity(TarotReadingLog.Reading reading) {
        return reading.mode() == OpenTarotDivinationSelectorS2CPacket.MODE_IDENTITY;
    }
}
