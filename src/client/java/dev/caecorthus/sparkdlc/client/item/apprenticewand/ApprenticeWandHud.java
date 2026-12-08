package dev.caecorthus.sparkdlc.client.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.hooks.AbilityKeyBridge;
import dev.caecorthus.sparkdlc.client.text.HudFontOptions;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandRules;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandState;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWands;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Language;

import java.util.Objects;

/**
 * The Apprentice Wand's bottom-right block (rules in {@link ApprenticeWandHudRules}), a {@code HudRenderCallback} of
 * its own like the USEC ammo line. It reads the wand in the main hand, else the off hand, its synced
 * {@code sparkdlc:apprentice_wand} component, the wand's synced vanilla item cooldown and the name of Role Skill 1
 * (the shared ability key); never the holder's role. The server stays authoritative; a predicted spell switch shows at once.
 * 见习法杖的右下角信息块（规则见 {@link ApprenticeWandHudRules}），与 USEC 弹药行一样注册为独立的
 * {@code HudRenderCallback}。读取主手（否则副手）的法杖、其已同步的 {@code sparkdlc:apprentice_wand} 组件、法杖已同步的
 * 原版物品冷却以及“职业技能 1”（共享技能键）的按键名；从不读取持有者的职业。服务端保持权威；预测的法术切换会立即显示。
 */
public final class ApprenticeWandHud {
    // Render-thread caches. The component value is an immutable record, so one instance always yields the same lines;
    // the Texts and widths are rebuilt only when it, the cooldown second, the key name, the Language (replaced on every
    // resource reload), the font renderer or the glyph options change.
    // 渲染线程缓存。组件值是不可变 record，同一个实例总是得到相同的各行；只有它、冷却秒数、按键名、Language（每次资源重载都会
    // 换新）、字体渲染器或字形选项变化时才重建文本与宽度。
    private static ApprenticeWandState cachedState;
    private static int cachedSeconds = -1;
    private static String cachedKeyName;
    private static Language cachedLanguage;
    private static TextRenderer cachedRenderer;
    private static int cachedFontOptions = -1;
    private static Text spellText;
    private static int spellWidth;
    private static Text cooldownText;
    private static int cooldownWidth;
    private static Text manaText;
    private static int manaWidth;
    private static Text hintText;
    private static int hintWidth;

    private ApprenticeWandHud() {
    }

    static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        // Cheapest exit first: anyone without a wand in hand leaves here. / 先做开销最小的判断：手上没有法杖的人在此返回。
        ItemStack wand = player.getMainHandStack();
        if (!ApprenticeWands.isWand(wand)) {
            wand = player.getOffHandStack();
            if (!ApprenticeWands.isWand(wand)) {
                return;
            }
        }
        // HudRenderCallback still fires under F1, unlike Wathe's own HUD layer; follow both.
        // HudRenderCallback 在 F1 下仍会触发，与 Wathe 自身 HUD 层不同；两者都要遵循。
        boolean watheHud = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        if (!ApprenticeWandHudRules.visible(SparkDlcServerConnection.isConfirmedServer(), client.options.hudHidden,
                watheHud, OffMatchUse.mode(player), player.isSpectator(), true)) {
            return;
        }
        ApprenticeWandState state = ApprenticeWands.state(wand);
        int seconds = ApprenticeWandHudRules.cooldownSeconds(
                ExactItemCooldowns.remainingTicks(player, SparkDlcItems.apprenticeWand()));
        boolean hint = ApprenticeWandHudRules.showsSwitchHint(state);
        String keyName = hint ? AbilityKeyBridge.keyText().getString() : null;

        TextRenderer renderer = client.textRenderer;
        Language language = Language.getInstance();
        int fontOptions = HudFontOptions.current();
        if (state != cachedState || seconds != cachedSeconds || !Objects.equals(keyName, cachedKeyName)
                || language != cachedLanguage || renderer != cachedRenderer || fontOptions != cachedFontOptions) {
            cachedState = state;
            cachedSeconds = seconds;
            cachedKeyName = keyName;
            cachedLanguage = language;
            cachedRenderer = renderer;
            cachedFontOptions = fontOptions;
            spellText = Text.translatable(ApprenticeWandHudRules.spellKey(state.selectedSpell()));
            spellWidth = renderer.getWidth(spellText);
            cooldownText = seconds > 0 ? Text.translatable(ApprenticeWandHudRules.COOLDOWN_KEY, seconds) : null;
            cooldownWidth = cooldownText == null ? 0 : renderer.getWidth(cooldownText);
            manaText = Text.translatable(ApprenticeWandHudRules.MANA_KEY, state.mana(), ApprenticeWandRules.MAX_MANA);
            manaWidth = renderer.getWidth(manaText);
            hintText = keyName == null ? null : Text.translatable(ApprenticeWandHudRules.SWITCH_KEY, keyName);
            hintWidth = hintText == null ? 0 : renderer.getWidth(hintText);
        }

        int fontHeight = renderer.fontHeight;
        int spellRowWidth = spellWidth + (cooldownText == null ? 0 : ApprenticeWandHudRules.COOLDOWN_GAP + cooldownWidth);
        int barWidth = ApprenticeWandHudRules.barWidth(manaWidth);
        int blockWidth = Math.max(Math.max(spellRowWidth, barWidth), hintWidth);
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        boolean sharedLineOccupied = witch.getActiveSkillId() != null
                || witch.getSaintState().karmaCooldownTicks() > 0;
        int screenWidth = context.getScaledWindowWidth();
        int right = screenWidth - ApprenticeWandHudRules.RIGHT_PADDING;
        int y = ApprenticeWandHudRules.blockBottom(screenWidth, context.getScaledWindowHeight(), blockWidth,
                fontHeight, sharedLineOccupied);

        // Drawn bottom-up. / 自下而上绘制。
        if (hintText != null) {
            y -= fontHeight;
            context.drawTextWithShadow(renderer, hintText, ApprenticeWandHudRules.rowX(screenWidth, hintWidth), y,
                    ApprenticeWandHudRules.MUTED_COLOR);
            y -= ApprenticeWandHudRules.ROW_GAP;
        }
        y -= ApprenticeWandHudRules.BAR_HEIGHT;
        int barX = right - barWidth;
        context.fill(barX, y, right, y + ApprenticeWandHudRules.BAR_HEIGHT, ApprenticeWandHudRules.BAR_TRACK_COLOR);
        int fill = ApprenticeWandHudRules.manaFill(state.mana(), barWidth);
        context.fill(barX, y, barX + fill, y + 1, ApprenticeWandHudRules.BAR_FILL_COLOR);
        context.fill(barX, y + 1, barX + fill, y + 2, ApprenticeWandHudRules.BAR_FILL_SHADE_COLOR);
        y -= fontHeight;
        context.drawTextWithShadow(renderer, manaText, ApprenticeWandHudRules.rowX(screenWidth, manaWidth), y,
                ApprenticeWandHudRules.TEXT_COLOR);
        y -= ApprenticeWandHudRules.ROW_GAP + fontHeight;
        int x = ApprenticeWandHudRules.rowX(screenWidth, spellRowWidth);
        context.drawTextWithShadow(renderer, spellText, x, y, ApprenticeWandHudRules.SPELL_COLOR);
        if (cooldownText != null) {
            context.drawTextWithShadow(renderer, cooldownText, right - cooldownWidth, y,
                    ApprenticeWandHudRules.COOLDOWN_COLOR);
        }
    }
}
