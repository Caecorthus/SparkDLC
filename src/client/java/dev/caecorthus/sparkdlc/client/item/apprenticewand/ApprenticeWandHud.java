package dev.caecorthus.sparkdlc.client.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.hooks.AbilityKeyBridge;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.client.text.HudFontOptions;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandRules;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandState;
import dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWands;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;

import java.util.Objects;

/**
 * The Apprentice Wand's bottom-right block (rules in {@link ApprenticeWandHudRules}), an equipment element of the
 * bottom-right HUD portal ({@code CornerHudStack}) like the USEC ammo line, so it sits above every skill line. It
 * reads the wand in the main hand, else the off hand, its synced {@code sparkdlc:apprentice_wand} component and the
 * name of Role Skill 1 (the shared ability key); never the holder's role, and not the wand's item cooldown, which
 * stays on the hotbar slot. The server stays authoritative; a predicted spell switch shows at once.
 * 见习法杖的右下角信息块（规则见 {@link ApprenticeWandHudRules}），与 USEC 弹药行一样作为右下角 HUD 接口
 * （{@code CornerHudStack}）的装备区元素，位于所有技能行之上。读取主手（否则副手）的法杖、其已同步的
 * {@code sparkdlc:apprentice_wand} 组件以及“职业技能 1”（共享技能键）的按键名；从不读取持有者的职业，也不读取法杖的物品冷却（冷却留在快捷栏格上）。服务端保持权威；预测的法术
 * 切换会立即显示。
 */
public final class ApprenticeWandHud {
    /**
     * StarRailExpress's mana potion icon ({@code noellesroles:stamina/mana_potion_icon}, copied unchanged), a GUI atlas
     * sprite at {@code textures/gui/sprites/hud/mana_potion_icon.png}.
     * StarRailExpress 的法力药水图标（{@code noellesroles:stamina/mana_potion_icon}，原样复制），GUI 图集 sprite，位于
     * {@code textures/gui/sprites/hud/mana_potion_icon.png}。
     */
    private static final Identifier MANA_ICON = SparkDLC.id("hud/mana_potion_icon");

    // Render-thread caches. The component value is an immutable record, so one instance always yields the same lines;
    // the Texts and widths are rebuilt only when it, the key name, the Language (replaced on every resource reload), the
    // font renderer or the glyph options change.
    // 渲染线程缓存。组件值是不可变 record，同一个实例总是得到相同的各行；只有它、按键名、Language（每次资源重载都会换新）、
    // 字体渲染器或字形选项变化时才重建文本与宽度。
    private static ApprenticeWandState cachedState;
    private static String cachedKeyName;
    private static Language cachedLanguage;
    private static TextRenderer cachedRenderer;
    private static int cachedFontOptions = -1;
    private static Text spellText;
    private static int spellWidth;
    private static Text manaText;
    private static int manaWidth;
    private static Text hintText;
    private static int hintWidth;

    private ApprenticeWandHud() {
    }

    /** An equipment element of the bottom-right HUD portal. / 右下角 HUD 接口的装备区元素。 */
    static void render(CornerHudStack.Slot slot) {
        DrawContext context = slot.context();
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
        // The portal hides under F1 itself; F1 stays in the rules, and Wathe's own HUD is followed here.
        // 接口自身在 F1 下隐藏；F1 仍保留在规则中，Wathe 自身 HUD 的显示状态在此遵循。
        boolean watheHud = WatheClient.trainComponent != null && WatheClient.trainComponent.hasHud();
        if (!ApprenticeWandHudRules.visible(SparkDlcServerConnection.isConfirmedServer(), client.options.hudHidden,
                watheHud, OffMatchUse.mode(player), player.isSpectator(), true)) {
            return;
        }
        ApprenticeWandState state = ApprenticeWands.state(wand);
        boolean hint = ApprenticeWandHudRules.showsSwitchHint(state);
        String keyName = hint ? AbilityKeyBridge.keyText().getString() : null;

        TextRenderer renderer = client.textRenderer;
        Language language = Language.getInstance();
        int fontOptions = HudFontOptions.current();
        if (state != cachedState || !Objects.equals(keyName, cachedKeyName)
                || language != cachedLanguage || renderer != cachedRenderer || fontOptions != cachedFontOptions) {
            cachedState = state;
            cachedKeyName = keyName;
            cachedLanguage = language;
            cachedRenderer = renderer;
            cachedFontOptions = fontOptions;
            spellText = Text.translatable(ApprenticeWandHudRules.spellKey(state.selectedSpell()));
            spellWidth = renderer.getWidth(spellText);
            manaText = Text.translatable(ApprenticeWandHudRules.MANA_KEY, state.mana(), ApprenticeWandRules.MAX_MANA);
            manaWidth = renderer.getWidth(manaText);
            hintText = keyName == null ? null : Text.translatable(ApprenticeWandHudRules.SWITCH_KEY, keyName);
            hintWidth = hintText == null ? 0 : renderer.getWidth(hintText);
        }

        int fontHeight = renderer.fontHeight;
        int barWidth = ApprenticeWandHudRules.barWidth(manaWidth);
        int blockWidth = Math.max(Math.max(spellWidth, ApprenticeWandHudRules.barRowWidth(barWidth)), hintWidth);
        int screenWidth = context.getScaledWindowWidth();
        int right = screenWidth - ApprenticeWandHudRules.RIGHT_PADDING;
        // A block of the portal's equipment zone: above every skill line, whatever role draws them.
        // 接口装备区中的一块：位于所有技能行之上，无论由哪个职业绘制。
        int blockHeight = ApprenticeWandHudRules.blockHeight(fontHeight, hintText != null);
        int y = slot.row(blockHeight, ApprenticeWandHudRules.ceilingBottom(screenWidth, blockWidth)) + blockHeight;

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
        context.drawGuiTexture(MANA_ICON, barX - ApprenticeWandHudRules.ICON_GAP - ApprenticeWandHudRules.ICON_SIZE,
                y + ApprenticeWandHudRules.BAR_HEIGHT - ApprenticeWandHudRules.ICON_SIZE,
                ApprenticeWandHudRules.ICON_SIZE, ApprenticeWandHudRules.ICON_SIZE);
        y -= fontHeight;
        context.drawTextWithShadow(renderer, manaText, ApprenticeWandHudRules.rowX(screenWidth, manaWidth), y,
                ApprenticeWandHudRules.TEXT_COLOR);
        y -= ApprenticeWandHudRules.ROW_GAP + fontHeight;
        context.drawTextWithShadow(renderer, spellText, ApprenticeWandHudRules.rowX(screenWidth, spellWidth), y,
                ApprenticeWandHudRules.SPELL_COLOR);
    }
}
