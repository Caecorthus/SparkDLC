package dev.caecorthus.sparkdlc.client.hud.moodle;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.voice.VoiceGroupHudArea;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.AbstractInventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.texture.Sprite;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The player's status effects as a column of badges at the left edge, vertically centred (owner 2026-12-04: "MC 的药水
 * 效果改一下吧。都显示在屏幕左中（图层在聊天框之后）", in the style of the moodles of Casualties: Unknown). It replaces
 * vanilla's two rows of icons at the top-right and is drawn in vanilla's own status-effect layer, so chat, the player
 * list and every {@code render}-TAIL HUD line are drawn over it, and it over the main HUD's lines; F1 hides it.
 * <ul>
 * <li>Each badge is the effect's icon in a frame ({@link MoodleRules}): round for harmful effects, a rounded square
 * for the others, its colour deepening with the tier (the level, or the bleeding's own tier); the icon is cut to the
 * fill inside the rim (owner 2026-12-04).</li>
 * <li>Harmful first, then neutral, then beneficial; a column that would run into the top-left block or the
 * bottom-left role lines wraps into a second one, and the column steps right of Simple Voice Chat's group heads.</li>
 * <li>A badge that appears or changes level shakes and shows its name right beside it for a few seconds, pushing the
 * badges to its right further right (owner 2026-12-04); one whose effect ended fades out before the others close the
 * gap; an icon about to run out blinks like vanilla's.</li>
 * </ul>
 * Shows what vanilla's HUD showed: the effects whose icon is shown, and nothing while an inventory screen lists the
 * effects itself. Display only. Render thread only.
 * 玩家的状态效果，以一列徽章显示在屏幕左边缘、竖直居中（所有者 2026-12-04：“MC 的药水效果改一下吧。都显示在屏幕左中（图层在聊天框
 * 之后）”，样式仿照 Casualties: Unknown 的 moodle）。它取代原版右上角的两行图标，并在原版自身的状态效果层中绘制，因此聊天、玩家列表
 * 与每个 {@code render} TAIL 的 HUD 行都画在它之上，它则画在主 HUD 各行之上；F1 时隐藏。
 * <ul>
 * <li>每个徽章是效果的图标加一个框（{@link MoodleRules}）：有害效果为圆形，其余为圆角方形，颜色随档位（等级，或出血自身的
 * 档位）加深；图标裁切在描边以内的底色区域（所有者 2026-12-04）。</li>
 * <li>有害在前，其次中性，最后有益；效果列若会碰到左上角区块或左下角的职业行则换到第二列，并让到 Simple Voice Chat 群组头像的右侧。</li>
 * <li>新出现或等级变化的徽章会晃动，并在其右侧显示几秒名称，把右边的徽章顶到更右（所有者 2026-12-04）；效果结束的徽章先淡出，
 * 其余徽章再补位；即将结束的图标像原版一样闪烁。</li>
 * </ul>
 * 显示内容与原版 HUD 相同：显示图标的效果；背包界面自己列出效果时不显示。仅用于展示。仅限渲染线程。
 */
public final class MoodleHud {
    /** Plate behind a name label. / 名称标签的底板。 */
    private static final int LABEL_PLATE = 0xC0101010;
    private static final int LABEL_TEXT = 0xFFFFFF;
    /** Space between a badge and its label. / 徽章与其标签之间的距离。 */
    private static final int LABEL_GAP = 4;
    private static final int LABEL_PAD = 3;
    /**
     * Extra space between a label and the badge it pushed aside, on top of the column spacing: 6 px in all, a little
     * more than between a badge and its own label, so the label reads as the left badge's (owner 2026-12-04: "左边的
     * 标签和右边的图标顶到一起了"). / 标签与被其顶开的徽章之间、在列间距之外的额外空隙：合计 6 像素，比徽章与自己标签之间略宽，
     * 使标签明显属于左边的徽章（所有者 2026-12-04：“左边的标签和右边的图标顶到一起了”）。
     */
    private static final int LABEL_TRAIL = 4;
    private static final int LABEL_BAR = 2;
    /** Strength of the icon's drop shadow on the fill. / 图标在底色上的投影强度。 */
    private static final float ICON_SHADOW = 0.35F;

    /** What the column remembers of each effect, keyed by effect type. / 效果列对每种效果的记忆，按效果类型索引。 */
    private static final Map<RegistryEntry<StatusEffect>, Track> TRACKS = new LinkedHashMap<>();
    private static long lastFrameMs = -1L;

    private MoodleHud() {
    }

    /**
     * Draws the column in place of vanilla's status-effect overlay (from {@code StatusEffectMoodleMixin}).
     * 代替原版状态效果层绘制效果列（由 {@code StatusEffectMoodleMixin} 调用）。
     */
    public static void render(DrawContext context, MinecraftClient client) {
        long now = Util.getMeasuringTimeMs();
        long frameMs = lastFrameMs < 0L ? 0L : MathHelper.clamp(now - lastFrameMs, 0L, 250L);
        lastFrameMs = now;
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        // Vanilla draws nothing while an inventory screen lists the effects beside it.
        // 背包界面在旁边列出效果时，原版不在 HUD 上绘制。
        if (client.currentScreen instanceof AbstractInventoryScreen<?> screen && screen.hideStatusEffectHud()) {
            return;
        }
        List<Track> shown = update(player, now);
        if (shown.isEmpty()) {
            return;
        }
        int screenHeight = context.getScaledWindowHeight();
        int count = shown.size();
        int left = MoodleRules.left(count, screenHeight, voiceGroupHud(context));
        TextRenderer textRenderer = client.textRenderer;
        int[] extras = new int[count];
        for (int i = 0; i < count; i++) {
            Track track = shown.get(i);
            extras[i] = labelShown(track, now) ? LABEL_GAP + labelWidth(textRenderer, track) + LABEL_TRAIL : 0;
        }
        int[] shifts = MoodleRules.rowShifts(extras, Math.min(count, MoodleRules.rowsPerColumn(screenHeight)));
        for (int i = 0; i < count; i++) {
            int[] slot = MoodleRules.slot(i, count, screenHeight, left);
            shown.get(i).moveTo(slot[0] + shifts[i], slot[1], frameMs);
        }

        RenderSystem.enableBlend();
        for (Track track : shown) {
            drawBadge(context, client, track, now);
        }
        for (Track track : shown) {
            if (labelShown(track, now)) {
                drawLabel(context, textRenderer, track, now);
            }
        }
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    /**
     * Brings the tracks up to the player's effects and returns the ones to draw, in column order: the effects shown
     * now and those still fading out. / 将记录与玩家当前效果同步，返回要绘制的记录（按效果列顺序）：当前显示的效果与仍在淡出的效果。
     */
    private static List<Track> update(ClientPlayerEntity player, long now) {
        for (Track track : TRACKS.values()) {
            track.present = false;
        }
        for (StatusEffectInstance instance : player.getStatusEffects()) {
            if (!instance.shouldShowIcon()) {
                continue;
            }
            RegistryEntry<StatusEffect> type = instance.getEffectType();
            Track track = TRACKS.get(type);
            if (track == null) {
                track = new Track(type, now);
                TRACKS.put(type, track);
            }
            track.see(instance, now);
        }
        List<Track> shown = new ArrayList<>();
        Iterator<Track> tracks = TRACKS.values().iterator();
        while (tracks.hasNext()) {
            Track track = tracks.next();
            if (!track.present) {
                if (track.endedMs < 0L) {
                    track.endedMs = now;
                } else if (now - track.endedMs >= MoodleRules.FADE_OUT_MS) {
                    tracks.remove();
                    continue;
                }
            }
            shown.add(track);
        }
        shown.sort((a, b) -> MoodleRules.compare(a.family, a.tier, a.rawId, b.family, b.tier, b.rawId));
        return shown;
    }

    private static void drawBadge(DrawContext context, MinecraftClient client, Track track, long now) {
        float alpha = MoodleRules.badgeAlpha(now - track.appearedMs, track.endedMs < 0L ? -1L : now - track.endedMs);
        if (alpha <= 0.0F) {
            return;
        }
        int x = Math.round(track.x + MoodleRules.wiggle(now - track.alertMs));
        int y = Math.round(track.y);
        context.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        context.drawGuiTexture(sprite(MoodleRules.fillSprite(track.shape, track.family, track.tier)), x, y,
                MoodleRules.BADGE, MoodleRules.BADGE);
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        Sprite icon = client.getStatusEffectSpriteManager().getSprite(track.type);
        float iconAlpha = alpha * MoodleRules.expiringAlpha(track.infinite, track.duration);
        int iconX = x + MoodleRules.ICON_INSET;
        int iconY = y + MoodleRules.ICON_INSET;
        // Only inside the rim: a scissor per run of rows of the fill. / 只画在描边以内：底色每段等宽行一个裁剪区。
        for (int[] strip : MoodleRules.fillStrips(track.shape)) {
            context.enableScissor(x + strip[0], y + strip[1], x + strip[2], y + strip[3]);
            context.drawSprite(iconX + 1, iconY + 1, 0, MoodleRules.ICON, MoodleRules.ICON, icon, 0.0F, 0.0F, 0.0F,
                    iconAlpha * ICON_SHADOW);
            context.drawSprite(iconX, iconY, 0, MoodleRules.ICON, MoodleRules.ICON, icon, 1.0F, 1.0F, 1.0F,
                    iconAlpha);
            context.disableScissor();
        }
        context.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        context.drawGuiTexture(sprite(MoodleRules.rimSprite(track.shape)), x, y, MoodleRules.BADGE,
                MoodleRules.BADGE);
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Whether the badge shows its name label now (and takes room in its row). Text with almost no alpha is drawn
     * opaque by the text renderer, so the label goes a little before its fade would end.
     * 徽章此刻是否显示名称标签（并在其所在行占位）。几乎透明的文字会被文字渲染器画成不透明，因此标签在淡出结束前稍早消失。
     */
    private static boolean labelShown(Track track, long now) {
        return track.endedMs < 0L && MoodleRules.labelAlpha(now - track.alertMs) >= 0.05F;
    }

    private static int labelWidth(TextRenderer textRenderer, Track track) {
        return LABEL_BAR + LABEL_PAD + textRenderer.getWidth(track.name) + LABEL_PAD;
    }

    /** The name label right beside its badge, centred on it. / 紧贴徽章右侧、与其竖直居中的名称标签。 */
    private static void drawLabel(DrawContext context, TextRenderer textRenderer, Track track, long now) {
        long since = now - track.alertMs;
        float alpha = MoodleRules.labelAlpha(since);
        int height = textRenderer.fontHeight + 2 * LABEL_PAD - 1;
        int width = labelWidth(textRenderer, track);
        int x = Math.round(track.x) + MoodleRules.BADGE + LABEL_GAP + Math.round(MoodleRules.labelSlide(since));
        int y = Math.round(track.y) + (MoodleRules.BADGE - height) / 2;
        context.fill(x, y, x + width, y + height, withAlpha(LABEL_PLATE, alpha));
        context.fill(x, y, x + LABEL_BAR, y + height, withAlpha(track.family.accent(track.tier), alpha));
        context.drawTextWithShadow(textRenderer, track.name, x + LABEL_BAR + LABEL_PAD, y + LABEL_PAD,
                withAlpha(0xFF000000 | LABEL_TEXT, alpha));
    }

    /** Simple Voice Chat's group heads as {@code {x, y, width, height}}, or null. / Simple Voice Chat 群组头像的矩形，或 null。 */
    private static int[] voiceGroupHud(DrawContext context) {
        VoiceGroupHudArea.Area area = VoiceGroupHudArea.area(context.getScaledWindowWidth(),
                context.getScaledWindowHeight());
        return area == null ? null : new int[] {area.x(), area.y(), area.width(), area.height()};
    }

    private static Identifier sprite(String path) {
        return SparkDLC.id(path);
    }

    private static int withAlpha(int argb, float alpha) {
        int a = Math.round(((argb >>> 24) & 0xFF) * MathHelper.clamp(alpha, 0.0F, 1.0F));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    /**
     * The tier and shape a badge takes. Bleeding has its own four tiers (minor .. catastrophic) and its level counts
     * the parts that bleed, so its tier is the bleeding's; Last Stand is good news born of harm and keeps the round
     * frame, as in Casualties: Unknown. Every other effect: its category and level.
     * 徽章的档位与形状。出血有自己的四档（小流血 .. 灾难性出血），其等级表示出血部位数，因此档位取出血自身的档位；背水一战是由伤害带来的
     * 好消息，与 Casualties: Unknown 一样保持圆形框。其余效果：按类别与等级。
     */
    static int tier(StatusEffectInstance instance) {
        StatusEffect effect = instance.getEffectType().value();
        for (int tier = 1; tier <= MoodleRules.MAX_TIER; tier++) {
            if (effect == BodyConditionEffects.bleeding(tier).value()) {
                return tier;
            }
        }
        return MoodleRules.tier(instance.getAmplifier());
    }

    static MoodleRules.Shape shape(StatusEffectInstance instance) {
        StatusEffect effect = instance.getEffectType().value();
        return effect == BodyConditionEffects.lastStand().value() ? MoodleRules.Shape.ROUND
                : MoodleRules.shape(effect.getCategory());
    }

    /** The effect's name with its level, as vanilla's inventory writes it. / 效果名称加等级，写法与原版背包相同。 */
    private static Text name(StatusEffectInstance instance) {
        MutableText name = instance.getEffectType().value().getName().copy();
        int amplifier = instance.getAmplifier();
        if (amplifier >= 1 && amplifier <= 9) {
            name.append(ScreenTexts.SPACE).append(Text.translatable("enchantment.level." + (amplifier + 1)));
        }
        return name;
    }

    /** One effect in the column. / 效果列中的一种效果。 */
    private static final class Track {
        final RegistryEntry<StatusEffect> type;
        final int rawId;
        final long appearedMs;
        /** Last time the badge appeared or changed level: starts its shake and its label. / 徽章上次出现或等级变化的时间：开始晃动与标签。 */
        long alertMs;
        /** When the effect ended, -1 while it is on. / 效果结束的时间，仍在时为 -1。 */
        long endedMs = -1L;
        boolean present;
        boolean placed;
        float x;
        float y;
        MoodleRules.Shape shape = MoodleRules.Shape.SQUARE;
        MoodleRules.Family family = MoodleRules.Family.NEUTRAL;
        int tier;
        int amplifier = -1;
        int duration;
        boolean infinite;
        Text name = Text.empty();

        Track(RegistryEntry<StatusEffect> type, long now) {
            this.type = type;
            this.rawId = Registries.STATUS_EFFECT.getRawId(type.value());
            this.appearedMs = now;
            this.alertMs = now;
        }

        void see(StatusEffectInstance instance, long now) {
            int newTier = MoodleHud.tier(instance);
            int newAmplifier = instance.getAmplifier();
            if (endedMs >= 0L || newTier != tier || newAmplifier != amplifier) {
                // Back after it ended, or up or down a level: shake and name it again (owner 2026-12-04: "第一次获得、
                // 升级或降级"). / 结束后又出现，或升级、降级：再次晃动并显示名称（所有者 2026-12-04：“第一次获得、升级或降级”）。
                if (amplifier >= 0) {
                    alertMs = now;
                }
                endedMs = -1L;
            }
            present = true;
            tier = newTier;
            amplifier = newAmplifier;
            shape = MoodleHud.shape(instance);
            family = MoodleRules.family(instance.getEffectType().value().getCategory());
            duration = instance.getDuration();
            infinite = instance.isInfinite();
            name = MoodleHud.name(instance);
        }

        /** Glides to the slot; a new badge starts there. / 滑向目标位置；新徽章直接从那里开始。 */
        void moveTo(int slotX, int slotY, long frameMs) {
            if (!placed) {
                x = slotX;
                y = slotY;
                placed = true;
                return;
            }
            x = MoodleRules.glide(x, slotX, frameMs);
            y = MoodleRules.glide(y, slotY, frameMs);
        }
    }
}
