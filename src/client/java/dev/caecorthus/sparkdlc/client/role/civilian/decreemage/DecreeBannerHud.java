/*
 * Derived from StarRailExpress DecreeClient (tick, renderHud) at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.client.navigation.TaskNavigationHud;
import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmFx;
import dev.caecorthus.sparkdlc.client.text.HudFontOptions;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomain;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Language;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * The top-centre banners of the domains the local player stands in: one per entry of {@link Decrees#domainsAround}
 * (a spared caster's own 禁止光明 included), "此地已被禁止%s行为" typed out two characters a tick over a soft gold glow,
 * with "剩余%s秒" under it. A banner fades in while its domain is around the player and fades out once the player
 * walks out or the domain ends, so banners that left are kept here until they are gone. The state is the synced
 * {@code DecreeBoundComponent} and nothing else: no packet drives this. Hidden with F1; drawn under the task compass
 * and the Sack Ghost's realm timer when either is up.
 * 本地玩家身处领域的顶部正中横幅：{@link Decrees#domainsAround} 的每个条目一条（包括被豁免的施法者自己的“禁止光明”），“此地已被禁止%s
 * 行为”以每刻两个字打出，背后是柔和的金色光晕，下方是“剩余%s秒”。领域仍在玩家周围时横幅淡入，玩家走出或领域结束后淡出，因此已离开的
 * 横幅会保留在这里直到消失。状态只来自同步的 {@code DecreeBoundComponent}：没有任何数据包驱动它。按 F1 隐藏；任务罗盘或布袋鬼里世界
 * 倒计时显示时排在其下方。
 */
final class DecreeBannerHud {
    // Client thread only (END_CLIENT_TICK writes, the HUD callback reads). / 仅客户端线程（END_CLIENT_TICK 写入，HUD 回调读取）。
    private static final List<Banner> BANNERS = new ArrayList<>();

    private DecreeBannerHud() {
    }

    static void clear() {
        BANNERS.clear();
    }

    /** End of every client tick: ages and fades the banners against the domains now around the player. / 每个客户端刻末：按玩家此刻周围的领域推进横幅的年龄与淡入淡出。 */
    static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            if (!BANNERS.isEmpty()) {
                BANNERS.clear();
            }
            return;
        }
        List<DecreeDomain> around = Decrees.domainsAround(player);
        if (around.isEmpty() && BANNERS.isEmpty() || client.isPaused()) {
            return;
        }
        long now = client.world.getTime();
        for (Banner banner : BANNERS) {
            banner.present = false;
        }
        for (DecreeDomain domain : around) {
            if (!domain.runsAt(now)) {
                continue;
            }
            Banner banner = find(domain.caster(), domain.decree());
            if (banner == null) {
                banner = new Banner(domain.caster(), domain.decree());
                BANNERS.add(banner);
            }
            banner.present = true;
            banner.ticksLeft = domain.ticksLeft(now);
        }
        for (Iterator<Banner> iterator = BANNERS.iterator(); iterator.hasNext(); ) {
            Banner banner = iterator.next();
            banner.age++;
            if (!banner.present) {
                banner.left = true;
                banner.ticksLeft = Math.max(0, banner.ticksLeft - 1);
            }
            banner.opacity = DecreeBannerRules.fade(banner.opacity, banner.present);
            if (!banner.present && banner.opacity <= 0.0F) {
                iterator.remove();
            }
        }
    }

    /** The banner in place for that caster and decree; one that is leaving is never taken back. / 该施法者与律令仍在场的横幅；正在离开的横幅不会被重新启用。 */
    private static Banner find(UUID caster, Decree decree) {
        for (Banner banner : BANNERS) {
            if (banner.decree == decree && banner.caster.equals(caster) && !banner.left) {
                return banner;
            }
        }
        return null;
    }

    static void render(DrawContext context, float tickDelta) {
        if (BANNERS.isEmpty()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) {
            return;
        }
        TextRenderer font = client.textRenderer;
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        // Both are top-centre HUD callbacks registered earlier: this frame's reach.
        // 两者都是更早注册的顶部正中 HUD 回调：取本帧到达的位置。
        int top = DecreeBannerRules.top(Math.max(SackGhostRealmFx.panelBottom(), TaskNavigationHud.reachBottom()));
        int rows = DecreeBannerRules.rows(height, top);
        int columns = DecreeBannerRules.columns(BANNERS.size(), rows);
        int cell = DecreeBannerRules.cellWidth(width, columns);
        for (int i = 0; i < BANNERS.size(); i++) {
            Banner banner = BANNERS.get(i);
            int x = DecreeBannerRules.cellX(i, rows, columns, cell, width);
            int y = DecreeBannerRules.cellY(i, rows, top);
            int alpha = DecreeBannerRules.textAlpha(banner.opacity);
            int glow = DecreeBannerRules.glowAlpha(banner.age + tickDelta, banner.opacity);
            context.fillGradient(x + 2, y - DecreeBannerRules.GLOW_ABOVE, x + cell - 2,
                    y + DecreeBannerRules.GLOW_BELOW, DecreeBannerRules.argb(glow, DecreeBannerRules.GLOW_RGB),
                    DecreeBannerRules.argb(0, DecreeBannerRules.GLOW_RGB));
            context.fill(x + DecreeBannerRules.TEXT_PADDING, y + DecreeBannerRules.RULE_OFFSET,
                    x + cell - DecreeBannerRules.TEXT_PADDING, y + DecreeBannerRules.RULE_OFFSET + 1,
                    DecreeBannerRules.argb(alpha / 3, DecreeBannerRules.RULE_RGB));
            if (alpha < DecreeBannerRules.MIN_TEXT_ALPHA) {
                continue;
            }
            banner.update(font, cell - DecreeBannerRules.TEXT_PADDING * 2);
            context.drawText(font, banner.shown, x + (cell - banner.shownWidth) / 2, y,
                    DecreeBannerRules.argb(alpha, DecreeBannerRules.TEXT_RGB), false);
            context.drawText(font, banner.time, x + (cell - banner.timeWidth) / 2,
                    y + DecreeBannerRules.TIME_OFFSET, DecreeBannerRules.argb(alpha, DecreeBannerRules.TIME_RGB),
                    false);
        }
    }

    /** One banner with its render-thread text cache. / 一条横幅及其渲染线程文字缓存。 */
    private static final class Banner {
        private final UUID caster;
        private final Decree decree;
        private boolean present;
        /** Set once the domain was seen gone: this banner only fades out from then on. / 一旦发现领域已不在即置位：此后该横幅只会淡出。 */
        private boolean left;
        private int age;
        private int ticksLeft;
        private float opacity;

        // Cache keys: the Language (replaced on every resource reload), the font renderer, the glyph options, the
        // cell's text width, the revealed count and the seconds. / 缓存键：Language（每次资源重载都会换新）、字体渲染器、字形
        // 选项、格内文字宽度、已打出的字数与秒数。
        private Language language;
        private TextRenderer renderer;
        private int fontOptions = -1;
        private int maxWidth = -1;
        private String full = "";
        private int fullCodePoints;
        private int reveal = -1;
        private int seconds = -1;
        private String shown = "";
        private int shownWidth;
        private String time = "";
        private int timeWidth;

        private Banner(UUID caster, Decree decree) {
            this.caster = caster;
            this.decree = decree;
        }

        private void update(TextRenderer font, int textWidth) {
            Language current = Language.getInstance();
            int options = HudFontOptions.current();
            boolean stale = current != language || font != renderer || options != fontOptions || textWidth != maxWidth;
            if (stale) {
                language = current;
                renderer = font;
                fontOptions = options;
                maxWidth = textWidth;
                full = Text.translatable(DecreeBannerRules.PROHIBITED_KEY,
                        Text.translatable(decree.translationKey())).getString();
                fullCodePoints = full.codePointCount(0, full.length());
            }
            int count = DecreeBannerRules.revealCount(age, fullCodePoints);
            if (stale || count != reveal) {
                reveal = count;
                shown = font.trimToWidth(full.substring(0, full.offsetByCodePoints(0, count)), textWidth);
                shownWidth = font.getWidth(shown);
            }
            int left = DecreeBannerRules.seconds(ticksLeft);
            if (stale || left != seconds) {
                seconds = left;
                time = Text.translatable(DecreeBannerRules.REMAINING_KEY, left).getString();
                timeWidth = font.getWidth(time);
            }
        }
    }
}
