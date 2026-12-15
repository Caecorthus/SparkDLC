package dev.caecorthus.sparkdlc.client.gamemode.selfselect;

import dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectLayout.Rect;
import dev.caecorthus.sparkdlc.client.gui.widget.PlayerHeadTextureHelper;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;

/** Open microphones immediately above faction chat. / 阵营输入框正上方显示正在开麦的成员。 */
public final class SelfSelectHeads {
    private static final int LARGE = 16;
    private static final int SMALL = 8;
    private static final int METER = 7;
    private static final int GAP = 3;
    private static final int NAME_PAD = 2;
    private static final int OVERFLOW = 20;
    private static final int NIGHT = 0xFF101C28;
    private static final int MINT = 0xFF75EAC1;
    private static final int TEXT = 0xFFEDF4F7;

    private SelfSelectHeads() {
    }

    /**
     * Keep the skin's eight pixels at integer scale. In a tight strip the meter fits below the face.
     * Only drop names as a group, so it is always clear which name goes with which face.
     * 头像的八个像素只按整数倍放大。空间紧时音量标移到头像下方。名字要么全显示，要么都省略，免得认错人。
     */
    public record Pack(int size, boolean names, int shown) {
        public static Pack fit(int width, int count, int totalNameWidth) {
            if (count <= 0 || width < SMALL) {
                return new Pack(0, false, 0);
            }
            int room = width - (count - 1) * GAP;
            int named = room - totalNameWidth - count * 2 * NAME_PAD;
            if (named >= count * SMALL) {
                return new Pack(named >= count * (LARGE + METER) ? LARGE : SMALL, true, count);
            }
            if (room >= count * SMALL) {
                return new Pack(room >= count * (LARGE + METER) ? LARGE : SMALL, false, count);
            }
            return new Pack(SMALL, false, Math.max(0, (width - OVERFLOW) / (SMALL + GAP)));
        }
    }

    private record Speaker(UUID id, OrderedText name, int width) {
    }

    static void draw(DrawContext context, TextRenderer font, Rect strip, View view, Set<UUID> talking) {
        if (!view.seat().talks() || talking.isEmpty()) {
            return;
        }
        List<Speaker> speakers = new ArrayList<>();
        int nameWidth = 0;
        var player = MinecraftClient.getInstance().player;
        for (var mate : view.mates()) {
            if (mate.numbered() || !talking.contains(mate.id())) {
                continue;
            }
            String raw = SelfSelectChatLog.clean(mate.name(), SelfSelectChatLog.MAX_NAME).strip();
            OrderedText name = OrderedText.styledForwardsVisitedString(raw.isEmpty() ? "?" : raw, Style.EMPTY);
            Speaker speaker = new Speaker(mate.id(), name, font.getWidth(name));
            nameWidth += speaker.width();
            // Even in a very large group your own open microphone stays visible.
            // 即便同时开麦的人很多，也要看得到自己的开麦状态。
            if (player != null && mate.id().equals(player.getUuid())) {
                speakers.addFirst(speaker);
            } else {
                speakers.add(speaker);
            }
        }
        Pack pack = Pack.fit(strip.width(), speakers.size(), nameWidth);
        int x = strip.x();
        int y = strip.y();
        for (int i = 0; i < pack.shown(); i++) {
            Speaker speaker = speakers.get(i);
            int end = x + (pack.size() == LARGE ? LARGE + METER : SMALL);
            int right = end + (pack.names() ? 2 * NAME_PAD + speaker.width() : 0);
            context.fill(x, y, right, strip.bottom(), NIGHT);
            SkinTextures skin = PlayerHeadTextureHelper.resolveOnlineOrDefaultSkinTextures(speaker.id(), null);
            if (skin == null || skin.texture() == null) {
                skin = DefaultSkinHelper.getSkinTextures(speaker.id());
            }
            if (pack.size() == LARGE) {
                PlayerSkinDrawer.draw(context, skin, x, y, LARGE);
                meter(context, x + LARGE + 1, y + 11);
            } else {
                PlayerSkinDrawer.draw(context, skin, x, y + 1, SMALL);
                meter(context, x + 1, y + 15);
            }
            if (pack.names()) {
                context.drawText(font, speaker.name(), end + NAME_PAD, y + 4, TEXT, false);
            }
            x = right + GAP;
        }
        if (speakers.size() > pack.shown()) {
            String extra = "+" + (speakers.size() - pack.shown());
            context.drawText(font, font.getWidth(extra) <= OVERFLOW ? extra : "+", x, y + 4, MINT, false);
        }
    }

    private static void meter(DrawContext context, int x, int bottom) {
        context.fill(x, bottom - 3, x + 1, bottom, MINT);
        context.fill(x + 2, bottom - 5, x + 3, bottom, MINT);
        context.fill(x + 4, bottom - 2, x + 5, bottom, MINT);
    }
}
