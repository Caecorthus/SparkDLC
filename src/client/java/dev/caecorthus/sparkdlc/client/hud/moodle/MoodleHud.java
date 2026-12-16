package dev.caecorthus.sparkdlc.client.hud.moodle;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.instinct.InstinctMoodles;
import dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffedMoodle;
import dev.caecorthus.sparkdlc.client.role.killer.specter.SpecterFearMoodle;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.AbstractInventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.texture.Sprite;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffectUtil;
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
 * The player's status effects as a row of badges in the bottom-left corner (owner 2026-12-04: "MC 的药水效果改一下吧。
 * 都显示在屏幕左中（图层在聊天框之后）", in the style of the moodles of Casualties: Unknown; on 2026-12-07 moved to a
 * row along the bottom: "从左边中间改到左下角吧（UI 在聊天框后面）", "我说的左下角是横向的"). It replaces vanilla's two
 * rows of icons at the top-right and is drawn in vanilla's own status-effect layer, so chat, the player list and every
 * {@code render}-TAIL HUD line are drawn over it, and it over the main HUD's lines; F1 hides it.
 * <ul>
 * <li>Each badge is the effect's icon in a frame ({@link MoodleRules}): round for harmful effects, a rounded square
 * for the others, its colour deepening with the tier (the level, or the bleeding's own tier); the icon is cut to the
 * fill inside the rim (owner 2026-12-04).</li>
 * <li>The instinct moodle ({@link InstinctMoodles}: 本能 or 本能屏蔽) before everything (owner 2026-12-13: "这两个占据绝对
 * 优先（一定是第一个显示）"); then harmful, neutral, beneficial (owner 2026-12-07: "优先显示 debuff"), from the corner rightwards,
 * short of the hotbar and at most {@link MoodleRules#MAX_SHOWN} places; what does not fit is a "+N" circle in the last
 * place (owner 2026-12-07); every effect, by category, is in {@link MoodleEffectsScreen}, opened from a button in
 * Wathe's in-round inventory.</li>
 * <li>A badge that appears or changes level shakes and shows its name right beside it for a few seconds, pushing the
 * badges to its right further right (owner 2026-12-04); one whose effect ended fades out before the others close the
 * gap; an icon about to run out blinks like vanilla's.</li>
 * </ul>
 * Shows what vanilla's HUD showed: the effects whose icon is shown, and nothing while an inventory screen lists the
 * effects itself, nor in Wathe's in-round inventory (the button stands in) and the effects screen. Display only. Render thread only.
 * 玩家的状态效果，以一行徽章显示在屏幕左下角（所有者 2026-12-04：“MC 的药水效果改一下吧。都显示在屏幕左中（图层在聊天框之后）”，
 * 样式仿照 Casualties: Unknown 的 moodle；2026-12-07 改为沿底边的一行：“从左边中间改到左下角吧（UI 在聊天框后面）”“我说的左下角是
 * 横向的”）。它取代原版右上角的两行图标，并在原版自身的状态效果层中绘制，因此聊天、玩家列表与每个 {@code render} TAIL 的 HUD 行
 * 都画在它之上，它则画在主 HUD 各行之上；F1 时隐藏。
 * <ul>
 * <li>每个徽章是效果的图标加一个框（{@link MoodleRules}）：有害效果为圆形，其余为圆角方形，颜色随档位（等级，或出血自身的
 * 档位）加深；图标裁切在描边以内的底色区域（所有者 2026-12-04）。</li>
 * <li>本能 moodle（{@link InstinctMoodles}：“本能”或“本能屏蔽”）排在一切之前（所有者 2026-12-13：“这两个占据绝对优先（一定是
 * 第一个显示）”）；其后有害在前，其次中性，最后有益（所有者 2026-12-07：“优先显示 debuff”），从角落向右排，不碰到快捷栏，最多
 * {@link MoodleRules#MAX_SHOWN} 个位置；放不下的在最后一个位置显示为“+N”圆圈（所有者 2026-12-07）；全部效果按分类列在
 * {@link MoodleEffectsScreen} 中，从 Wathe 局内背包里的按钮打开。</li>
 * <li>新出现或等级变化的徽章会晃动，并在其右侧显示几秒名称，把右边的徽章顶到更右（所有者 2026-12-04）；效果结束的徽章先淡出，
 * 其余徽章再补位；即将结束的图标像原版一样闪烁。</li>
 * </ul>
 * 显示内容与原版 HUD 相同：显示图标的效果；背包界面自己列出效果时不显示，在 Wathe 局内背包（由按钮代替）与效果界面中也不显示。
 * 仅用于展示。仅限渲染线程。
 */
public final class MoodleHud {
    /** Plate behind a name label. / 名称标签的底板。 */
    private static final int LABEL_PLATE = 0xC0101010;
    private static final int LABEL_TEXT = 0xFFFFFF;
    /** Space between a badge and its label. / 徽章与其标签之间的距离。 */
    private static final int LABEL_GAP = 4;
    private static final int LABEL_PAD = 3;
    /**
     * Extra space between a label and the badge it pushed aside, on top of the badge spacing: 6 px in all, a little
     * more than between a badge and its own label, so the label reads as the left badge's (owner 2026-12-04: "左边的
     * 标签和右边的图标顶到一起了"). / 标签与被其顶开的徽章之间、在徽章间距之外的额外空隙：合计 6 像素，比徽章与自己标签之间略宽，
     * 使标签明显属于左边的徽章（所有者 2026-12-04：“左边的标签和右边的图标顶到一起了”）。
     */
    private static final int LABEL_TRAIL = 4;
    private static final int LABEL_BAR = 2;
    /** Strength of the icon's drop shadow on the fill. / 图标在底色上的投影强度。 */
    private static final float ICON_SHADOW = 0.35F;

    /** What the row remembers of each effect, keyed by effect type. / 效果行对每种效果的记忆，按效果类型索引。 */
    private static final Map<RegistryEntry<StatusEffect>, Track> TRACKS = new LinkedHashMap<>();
    private static long lastFrameMs = -1L;

    private MoodleHud() {
    }

    /**
     * Draws the row in place of vanilla's status-effect overlay (from {@code StatusEffectMoodleMixin}).
     * 代替原版状态效果层绘制效果行（由 {@code StatusEffectMoodleMixin} 调用）。
     */
    public static void render(DrawContext context, MinecraftClient client) {
        long frameMs = frame();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        // Vanilla draws nothing while an inventory screen lists the effects beside it.
        // 背包界面在旁边列出效果时，原版不在 HUD 上绘制。
        if (client.currentScreen instanceof AbstractInventoryScreen<?> screen && screen.hideStatusEffectHud()) {
            return;
        }
        // Wathe's in-round inventory has the effects button in its place, and its role panel would half cover the
        // row; the effects screen lists them all. / Wathe 局内背包中由效果按钮代替，且其职业面板会遮住半行；效果界面已列出全部。
        if (client.currentScreen instanceof LimitedInventoryScreen || client.currentScreen instanceof MoodleEffectsScreen) {
            return;
        }
        long now = lastFrameMs;
        List<Track> shown = update(player, now);
        if (shown.isEmpty()) {
            return;
        }
        int count = shown.size();
        TextRenderer textRenderer = client.textRenderer;
        int[] extras = new int[count];
        for (int i = 0; i < count; i++) {
            Track track = shown.get(i);
            extras[i] = labelShown(track, now) ? LABEL_GAP + labelWidth(textRenderer, track) + LABEL_TRAIL : 0;
        }
        MoodleRules.Row row = MoodleRules.hudRow(count, context.getScaledWindowWidth(), extras);
        // The pinned instinct moodle is always drawn: when its own label would fold it into the circle (a narrow
        // screen), it goes without the label. / 置顶的本能 moodle 总是画出：若其标签会把它并入圆圈（窄屏），则不显示标签。
        boolean pinnedLabelDropped = false;
        if (row.shown() == 0 && shown.getFirst().pinned && extras[0] > 0) {
            extras[0] = 0;
            pinnedLabelDropped = true;
            row = MoodleRules.hudRow(count, context.getScaledWindowWidth(), extras);
        }
        int y = MoodleRules.rowY(context.getScaledWindowHeight());
        int hidden = 0;
        for (int i = 0; i < count; i++) {
            Track track = shown.get(i);
            if (i < row.shown()) {
                track.moveTo(row.x()[i], y, frameMs);
            } else {
                // Folded into the circle: shown again where its place is then, not glided in from here.
                // 并入圆圈：再次显示时直接出现在当时的位置，而不是从这里滑过去。
                track.placed = false;
                if (track.endedMs < 0L) {
                    hidden++;
                }
            }
        }

        RenderSystem.enableBlend();
        for (int i = 0; i < row.shown(); i++) {
            drawBadge(context, client, shown.get(i), now);
        }
        if (row.circleX() >= 0 && hidden > 0) {
            drawOverflow(context, textRenderer, row.circleX(), y, hidden);
        }
        for (int i = pinnedLabelDropped ? 1 : 0; i < row.shown(); i++) {
            Track track = shown.get(i);
            if (labelShown(track, now)) {
                drawLabel(context, textRenderer, track, now);
            }
        }
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    /**
     * The effects the row shows, in its order (harm first), for the effects screen and its button.
     * 效果行显示的效果，按其顺序（伤害在前），供效果界面及其按钮使用。
     */
    public static List<StatusEffectInstance> effects(ClientPlayerEntity player) {
        List<StatusEffectInstance> effects = new ArrayList<>();
        for (StatusEffectInstance instance : shownEffects(player)) {
            if (instance.shouldShowIcon()) {
                effects.add(instance);
            }
        }
        effects.sort((a, b) -> MoodleRules.compare(pinned(a), family(a), tier(a), rawId(a), pinned(b), family(b),
                tier(b), rawId(b)));
        return effects;
    }

    /**
     * The player's own effects and the moodles the client decided: the instinct one ({@link InstinctMoodles}), the
     * Specter's fear ({@link SpecterFearMoodle}) and the Handcuffs ({@link HandcuffedMoodle}). Their effects are
     * display-only: a real instance (an {@code /effect give}, an effect generator block) is left out, so only the
     * client's decision shows.
     * 玩家自身的效果，加上客户端判定的 moodle：本能（{@link InstinctMoodles}）、幽魂的恐惧（{@link SpecterFearMoodle}）与手铐
     * （{@link HandcuffedMoodle}）。它们的效果仅用于显示：真实的实例（{@code /effect give}、效果发生器方块）被排除，只显示客户端的
     * 判定。
     */
    private static List<StatusEffectInstance> shownEffects(ClientPlayerEntity player) {
        List<StatusEffectInstance> all = new ArrayList<>(InstinctMoodles.shown());
        all.addAll(SpecterFearMoodle.shown(player));
        all.addAll(HandcuffedMoodle.shown(player));
        for (StatusEffectInstance instance : player.getStatusEffects()) {
            if (!pinned(instance) && !SpecterFearMoodle.is(instance.getEffectType())
                    && !HandcuffedMoodle.is(instance.getEffectType())) {
                all.add(instance);
            }
        }
        return all;
    }

    private static boolean pinned(StatusEffectInstance instance) {
        return InstinctMoodles.isPinned(instance.getEffectType());
    }

    /** The colour family of an effect. / 效果的色系。 */
    public static MoodleRules.Family family(StatusEffectInstance instance) {
        return MoodleRules.family(instance.getEffectType().value().getCategory());
    }

    private static int rawId(StatusEffectInstance instance) {
        return Registries.STATUS_EFFECT.getRawId(instance.getEffectType().value());
    }

    /**
     * One badge, steady (no shake, no fade), at ({@code x}, {@code y}): for the effects screen and its button.
     * 一个静止的徽章（不晃动、不淡入淡出），位于（{@code x}, {@code y}）：供效果界面及其按钮使用。
     */
    public static void drawBadge(DrawContext context, MinecraftClient client, StatusEffectInstance instance, int x,
            int y) {
        drawBadge(context, client, instance.getEffectType(), shape(instance), family(instance), tier(instance), x, y,
                1.0F, MoodleRules.expiringAlpha(instance.isInfinite(), instance.getDuration()));
    }

    /** Time left, as vanilla's inventory writes it ("∞" for an infinite effect). / 剩余时间，写法与原版背包相同（无限为“∞”）。 */
    public static MutableText duration(MinecraftClient client, StatusEffectInstance instance) {
        float tickRate = client.world == null ? 20.0F : client.world.getTickManager().getTickRate();
        return StatusEffectUtil.getDurationText(instance, 1.0F, tickRate).copy();
    }

    /** Milliseconds since the last frame drawn by either view; stamps {@link #lastFrameMs}. / 距任一视图上一帧的毫秒数。 */
    private static long frame() {
        long now = Util.getMeasuringTimeMs();
        long frameMs = lastFrameMs < 0L ? 0L : MathHelper.clamp(now - lastFrameMs, 0L, 250L);
        lastFrameMs = now;
        return frameMs;
    }

    /**
     * Brings the tracks up to the player's effects and returns the ones to draw, in row order: the effects shown
     * now and those still fading out. / 将记录与玩家当前效果同步，返回要绘制的记录（按效果行顺序）：当前显示的效果与仍在淡出的效果。
     */
    private static List<Track> update(ClientPlayerEntity player, long now) {
        for (Track track : TRACKS.values()) {
            track.present = false;
        }
        for (StatusEffectInstance instance : shownEffects(player)) {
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
        // 本能 and 本能屏蔽 never hold together: when one shows, the other goes at once instead of fading beside it.
        // “本能”与“本能屏蔽”不会同时成立：其中一个出现时，另一个立即移除，而不是在旁边淡出。
        boolean pinnedPresent = false;
        for (Track track : TRACKS.values()) {
            pinnedPresent |= track.pinned && track.present;
        }
        List<Track> shown = new ArrayList<>();
        Iterator<Track> tracks = TRACKS.values().iterator();
        while (tracks.hasNext()) {
            Track track = tracks.next();
            if (pinnedPresent && track.pinned && !track.present) {
                tracks.remove();
                continue;
            }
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
        shown.sort((a, b) -> MoodleRules.compare(a.pinned, a.family, a.tier, a.rawId, b.pinned, b.family, b.tier,
                b.rawId));
        return shown;
    }

    private static void drawBadge(DrawContext context, MinecraftClient client, Track track, long now) {
        float alpha = MoodleRules.badgeAlpha(now - track.appearedMs, track.endedMs < 0L ? -1L : now - track.endedMs);
        if (alpha <= 0.0F) {
            return;
        }
        drawBadge(context, client, track.type, track.shape, track.family, track.tier,
                Math.round(track.x + MoodleRules.wiggle(now - track.alertMs)), Math.round(track.y), alpha,
                alpha * MoodleRules.expiringAlpha(track.infinite, track.duration));
    }

    private static void drawBadge(DrawContext context, MinecraftClient client, RegistryEntry<StatusEffect> type,
            MoodleRules.Shape shape, MoodleRules.Family family, int tier, int x, int y, float alpha, float iconAlpha) {
        context.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        context.drawGuiTexture(sprite(MoodleRules.fillSprite(shape, family, tier)), x, y, MoodleRules.BADGE,
                MoodleRules.BADGE);
        context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        Sprite icon = client.getStatusEffectSpriteManager().getSprite(type);
        int iconX = x + MoodleRules.ICON_INSET;
        int iconY = y + MoodleRules.ICON_INSET;
        // Only inside the rim: a scissor per run of rows of the fill. / 只画在描边以内：底色每段等宽行一个裁剪区。
        for (int[] strip : MoodleRules.fillStrips(shape)) {
            context.enableScissor(x + strip[0], y + strip[1], x + strip[2], y + strip[3]);
            context.drawSprite(iconX + 1, iconY + 1, 0, MoodleRules.ICON, MoodleRules.ICON, icon, 0.0F, 0.0F, 0.0F,
                    iconAlpha * ICON_SHADOW);
            context.drawSprite(iconX, iconY, 0, MoodleRules.ICON, MoodleRules.ICON, icon, 1.0F, 1.0F, 1.0F,
                    iconAlpha);
            context.disableScissor();
        }
        context.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        context.drawGuiTexture(sprite(MoodleRules.rimSprite(shape)), x, y, MoodleRules.BADGE, MoodleRules.BADGE);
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

    /**
     * The "+N" circle standing for the badges the row has no room for (owner 2026-12-07: "如果超出了最大能显示的数量，
     * 则用圆圈，里面是 +N"): the plain round badge with the count in it.
     * 代表效果行放不下的徽章的“+N”圆圈（所有者 2026-12-07：“如果超出了最大能显示的数量，则用圆圈，里面是 +N”）：素色圆形徽章，内写数量。
     */
    private static void drawOverflow(DrawContext context, TextRenderer textRenderer, int x, int y, int hidden) {
        context.drawGuiTexture(sprite(MoodleRules.fillSprite(MoodleRules.Shape.ROUND, MoodleRules.Family.HARMFUL, 1)),
                x, y, MoodleRules.BADGE, MoodleRules.BADGE);
        context.drawGuiTexture(sprite(MoodleRules.rimSprite(MoodleRules.Shape.ROUND)), x, y, MoodleRules.BADGE,
                MoodleRules.BADGE);
        String text = "+" + hidden;
        context.drawTextWithShadow(textRenderer, text, x + (MoodleRules.BADGE - textRenderer.getWidth(text) + 1) / 2,
                y + (MoodleRules.BADGE - textRenderer.fontHeight) / 2 + 1, 0xFFFFFFFF);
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
    public static Text name(StatusEffectInstance instance) {
        MutableText name = instance.getEffectType().value().getName().copy();
        int amplifier = instance.getAmplifier();
        if (amplifier >= 1 && amplifier <= 9) {
            name.append(ScreenTexts.SPACE).append(Text.translatable("enchantment.level." + (amplifier + 1)));
        }
        return name;
    }

    /** The lang key of an effect's description: its name key plus {@code .description}. / 效果描述的语言键：名称键加 {@code .description}。 */
    public static String descriptionKey(StatusEffectInstance instance) {
        return instance.getEffectType().value().getTranslationKey() + ".description";
    }

        /** One effect in the row. / 效果行中的一种效果。 */
    private static final class Track {
        final RegistryEntry<StatusEffect> type;
        final int rawId;
        /** One of the instinct moodles, which always come first. / 总排在最前的本能 moodle 之一。 */
        final boolean pinned;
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
            this.pinned = InstinctMoodles.isPinned(type);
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
