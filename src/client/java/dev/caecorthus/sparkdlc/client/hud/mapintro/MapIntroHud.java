package dev.caecorthus.sparkdlc.client.hud.mapintro;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryInfoCard;
import dev.caecorthus.sparkdlc.client.render.MobileGlProfile;
import dev.caecorthus.sparkdlc.client.text.HudFontOptions;
import dev.caecorthus.sparkdlc.mapintro.MapIntroPayload;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Language;
import net.minecraft.util.Identifier;

/**
 * A quiet lower-left opening slate: title, two description lines, current mode, starting count and map jump rule.
 * 左下角安静的开局字幕：标题、两行介绍、当前模式、开局人数与地图跳跃规则。
 */
public final class MapIntroHud {
    private static final int TITLE_COLOR = 0xF4F1E9;
    private static final int BODY_COLOR = 0xDDD9D0;
    private static final int DETAIL_COLOR = 0xC9C6BD;
    private static final int RULE_COLOR = 0xD8C58E;
    private static final int LINE_HEIGHT = 11;
    private static Layout layout;

    private MapIntroHud() {
    }

    private record Layout(MapIntroPayload content, Identifier modeId, int screenWidth, int screenHeight, Language language,
                          TextRenderer renderer, int fontOptions, int titleScale, int height,
                          int descriptionY, int modeY, int playersY, int jumpY,
                          Text title, List<OrderedText> description, Text mode, Text players, Text jump) {
    }

    static void register() {
        HudRenderCallback.EVENT.register(MapIntroHud::render);
    }

    static void invalidate() {
        layout = null;
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        MapIntroPayload content = MapIntroState.content();
        float age = MapIntroState.age(tickCounter.getTickDelta(false));
        if (content == null || !MapIntroRules.active(age) || client.player == null || client.world == null
                || client.options.hudHidden || client.currentScreen != null || client.getOverlay() != null
                || !SparkDlcServerConnection.isConfirmedServer()
                || !content.world().equals(client.world.getRegistryKey().getValue())) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE || game.getFade() > 0) return;

        Layout shown = layout(content, game.getGameMode().identifier,
                context.getScaledWindowWidth(), context.getScaledWindowHeight(), client.textRenderer);
        int left = 12;
        int top = context.getScaledWindowHeight() - 40 - shown.height();
        float mapAlpha = MapIntroRules.blockAlpha(age, 0);
        drawTitle(context, shown, left, top, mapAlpha);
        drawDescription(context, shown, left, top + shown.descriptionY(), mapAlpha);
        drawLine(context, shown.renderer(), shown.mode(), left, top + shown.modeY(), DETAIL_COLOR,
                MapIntroRules.blockAlpha(age, 1));
        drawLine(context, shown.renderer(), shown.players(), left, top + shown.playersY(), DETAIL_COLOR,
                MapIntroRules.blockAlpha(age, 2));
        drawLine(context, shown.renderer(), shown.jump(), left, top + shown.jumpY(), RULE_COLOR,
                MapIntroRules.blockAlpha(age, 3));
    }

    private static Layout layout(MapIntroPayload content, Identifier modeId, int screenWidth, int screenHeight, TextRenderer renderer) {
        Language language = Language.getInstance();
        int fontOptions = HudFontOptions.current();
        Layout cached = layout;
        if (cached != null && cached.content() == content && cached.modeId().equals(modeId) && cached.screenWidth() == screenWidth
                && cached.screenHeight() == screenHeight && cached.renderer() == renderer
                && cached.language() == language && cached.fontOptions() == fontOptions) return cached;

        int width = Math.max(70, Math.min(250, screenWidth / 2 - 24));
        Text name = content.title().isBlank() ? Text.translatable("hud.sparkdlc.map_intro.unknown_map")
                : configuredText(content.title());
        int titleScale = screenHeight >= 220 && !MobileGlProfile.mobileGl() && renderer.getWidth(name) * 2 <= width ? 2 : 1;
        Text title = Text.literal(InventoryCardPaint.ellipsize(renderer, name.getString(), width / titleScale));
        Text description = content.description().isBlank()
                ? Text.translatable("hud.sparkdlc.map_intro.description_unknown") : configuredText(content.description());
        List<OrderedText> wrapped = InventoryInfoCard.wrapParagraph(renderer, description, width);
        List<OrderedText> lines = new ArrayList<>(wrapped.subList(0, Math.min(2, wrapped.size())));
        if (wrapped.size() > 2) {
            lines.set(1, Text.literal(InventoryCardPaint.ellipsize(renderer, plain(wrapped.get(1)) + "…", width)).asOrderedText());
        }
        boolean compact = screenHeight < 220;
        int descriptionY = titleScale * renderer.fontHeight + (compact ? 3 : 8);
        int modeY = descriptionY + LINE_HEIGHT * 2 + (compact ? 3 : 9);
        int rowStep = compact ? 10 : 13;
        int playersY = modeY + rowStep;
        int jumpY = playersY + rowStep;
        int height = jumpY + renderer.fontHeight;
        Text mode = Text.literal(InventoryCardPaint.ellipsize(renderer, modeText(modeId).getString(), width));
        Layout result = new Layout(content, modeId, screenWidth, screenHeight, language, renderer, fontOptions, titleScale,
                height, descriptionY, modeY, playersY, jumpY, title, List.copyOf(lines), mode,
                Text.translatable("hud.sparkdlc.map_intro.players", content.players()),
                Text.translatable(content.jumpAllowed() ? "hud.sparkdlc.map_intro.jump_allowed" : "hud.sparkdlc.map_intro.jump_disabled"));
        layout = result;
        return result;
    }

    /**
     * Reuse each registered mode's native translation, including add-on modes such as Dual Select.
     * 复用每个已注册模式自身的翻译，包括双选等附加模式。
     */
    static Text modeText(Identifier modeId) {
        return Text.translatable("hud.sparkdlc.map_intro.mode",
                Text.translatableWithFallback(modeId.toTranslationKey("gamemode"), modeId.toString()));
    }

    private static Text configuredText(String text) {
        return Language.getInstance().hasTranslation(text) ? Text.translatable(text) : Text.literal(text);
    }

    private static void drawTitle(DrawContext context, Layout shown, int x, int y, float alpha) {
        int color = textColor(TITLE_COLOR, alpha);
        if (color == 0) return;
        context.getMatrices().push();
        context.getMatrices().translate(x - (1.0F - alpha) * 6.0F, y, 0);
        context.getMatrices().scale(shown.titleScale(), shown.titleScale(), 1);
        context.drawTextWithShadow(shown.renderer(), shown.title(), 0, 0, color);
        context.getMatrices().pop();
    }

    private static void drawDescription(DrawContext context, Layout shown, int x, int y, float alpha) {
        int color = textColor(BODY_COLOR, alpha);
        if (color == 0) return;
        context.getMatrices().push();
        context.getMatrices().translate(x - (1.0F - alpha) * 6.0F, y, 0);
        for (int i = 0; i < shown.description().size(); i++) {
            context.drawTextWithShadow(shown.renderer(), shown.description().get(i), 0, i * LINE_HEIGHT, color);
        }
        context.getMatrices().pop();
    }

    private static void drawLine(DrawContext context, TextRenderer renderer, Text text, int x, int y, int rgb, float alpha) {
        int color = textColor(rgb, alpha);
        if (color == 0) return;
        context.getMatrices().push();
        context.getMatrices().translate(x - (1.0F - alpha) * 6.0F, y, 0);
        context.drawTextWithShadow(renderer, text, 0, 0, color);
        context.getMatrices().pop();
    }

    /**
     * Vanilla turns near-zero text alpha opaque; skip those frames instead.
     * 原版会把接近零的文字透明度当作不透明；改为跳过这些帧。
     */
    static int textColor(int rgb, float alpha) {
        int opacity = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        return opacity < 4 ? 0 : (opacity << 24) | (rgb & 0xFFFFFF);
    }

    private static String plain(OrderedText text) {
        StringBuilder result = new StringBuilder();
        text.accept((index, style, codePoint) -> {
            result.appendCodePoint(codePoint);
            return true;
        });
        return result.toString();
    }
}
