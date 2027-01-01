package dev.caecorthus.sparkdlc.client.hud.moodle;

import dev.caecorthus.sparkdlc.client.voice.VoiceGroupHudArea;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The pure rules of the status-effect row ({@link MoodleHud}): which badge an effect gets, the order and place of
 * the badges, and the timing of their animations. Nothing here reads the client, so all of it can be tested alone.
 * 状态效果行（{@link MoodleHud}）的纯规则：效果使用哪种徽章、徽章的顺序与位置，以及动画的时间曲线。这里不读取客户端，因此可以单独测试。
 */
public final class MoodleRules {
    /** Side of a badge, in GUI pixels (the sprites are drawn 1:1). / 徽章边长，单位为 GUI 像素（贴图按 1:1 绘制）。 */
    public static final int BADGE = 24;
    /** Side of the vanilla effect sprite inside a badge. / 徽章内原版效果图标的边长。 */
    public static final int ICON = 18;
    /** Inset of the icon inside the badge. / 图标在徽章内的缩进。 */
    public static final int ICON_INSET = (BADGE - ICON) / 2;
    /** Distance from one badge to the next, in both directions. / 相邻徽章的间距（两个方向相同）。 */
    public static final int PITCH = BADGE + 2;
    /** Gap between the left screen edge and the row. / 屏幕左边缘与效果行之间的空隙。 */
    public static final int LEFT = 4;
    /**
     * Gap between the bottom screen edge and the row, the same as {@link #LEFT}. Chat needs no room: it is drawn over
     * the row (owner 2026-12-04: "图层在聊天框之后"; 2026-12-07: "从左边中间改到左下角吧（UI 在聊天框后面）").
     * 屏幕下边缘与效果行之间的空隙，与 {@link #LEFT} 相同。聊天无需留位：它画在效果行之上（所有者 2026-12-04：“图层在聊天框之后”；
     * 2026-12-07：“从左边中间改到左下角吧（UI 在聊天框后面）”）。
     */
    public static final int BOTTOM = 4;
    /**
     * Most places the HUD row has, the overflow circle included (owner 2026-12-07: "左下角显示的数量限制一下"). A
     * narrower screen has fewer: the row never reaches the hotbar.
     * HUD 效果行最多的位置数，包括溢出圆圈（所有者 2026-12-07：“左下角显示的数量限制一下”）。更窄的屏幕更少：效果行永远不碰到快捷栏。
     */
    public static final int MAX_SHOWN = 6;
    /** Half the width of the hotbar, which is centred. / 居中的快捷栏宽度的一半。 */
    static final int HOTBAR_HALF = 91;
    /** Gap kept between the row and the hotbar. / 效果行与快捷栏之间保留的空隙。 */
    static final int HOTBAR_GAP = 6;
    /** Highest tier; a tier is 1..{@value}. / 最高档位；档位为 1..{@value}。 */
    public static final int MAX_TIER = 4;

    /** How long a badge shakes after it appears or changes level. / 徽章出现或等级变化后晃动的时长。 */
    public static final long WIGGLE_MS = 900L;
    /** How far a shaking badge moves sideways at the start. / 晃动开始时徽章的横向摆幅。 */
    static final float WIGGLE_AMPLITUDE = 3.0F;
    /** Fade-in of a new badge. / 新徽章的淡入时长。 */
    public static final long FADE_IN_MS = 150L;
    /** Fade-out of a badge whose effect ended. / 效果结束后徽章的淡出时长。 */
    public static final long FADE_OUT_MS = 250L;
    /** How long the name label beside a new or changed badge stays. / 新出现或等级变化的徽章旁名称标签的停留时长。 */
    public static final long LABEL_MS = 3000L;
    /** Fade-out at the end of the label's time. / 标签停留结束前的淡出时长。 */
    static final long LABEL_FADE_MS = 600L;
    /** Time constant of the glide to a new place. / 滑向新位置的时间常数。 */
    static final float GLIDE_MS = 70.0F;

    private MoodleRules() {
    }

    /**
     * The badge shape. Casualties: Unknown frames its negative moodles round and every other one square, except two
     * positive states that come from harm (Adrenaline and Last Stand), which stay round.
     * 徽章形状。Casualties: Unknown 把负面 moodle 画成圆形，其余画成方形；只有两个由伤害引起的正面状态（肾上腺素与背水一战）仍为圆形。
     */
    public enum Shape {
        ROUND("round"),
        SQUARE("square");

        private final String id;

        Shape(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    /**
     * The fill colour family, one per Minecraft effect category. / 填充色系，每个原版效果类别一种。
     */
    public enum Family {
        HARMFUL("harmful"),
        BENEFICIAL("beneficial"),
        NEUTRAL("neutral");

        private final String id;

        Family(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        /** Sort rank: harmful first, then neutral, then beneficial. / 排序名次：有害在前，其次中性，最后有益。 */
        int rank() {
            return switch (this) {
                case HARMFUL -> 0;
                case NEUTRAL -> 1;
                case BENEFICIAL -> 2;
            };
        }

        /**
         * Accent colour of the family at a tier, for the label bar: the badge fill of
         * {@code tools/hud/moodle_frames.py}, lifted where it would vanish on the dark label plate (the black tier, the
         * dark greens and blues). / 该色系在某档位的强调色，用于标签色条：即 {@code tools/hud/moodle_frames.py} 的徽章底色，
         * 在深色标签底板上会看不见的（黑色档、深绿与深蓝）调亮。
         */
        public int accent(int tier) {
            int index = clampTier(tier) - 1;
            return 0xFF000000 | switch (this) {
                case HARMFUL -> new int[] {0x8A8A8A, 0x8E3E3E, 0xC03030, 0xE02020}[index];
                case BENEFICIAL -> new int[] {0x3E6E3E, 0x3E7F3E, 0x45B745, 0x15D39D}[index];
                case NEUTRAL -> new int[] {0x3A5070, 0x2C4C73, 0x3570B0, 0x3D9BE0}[index];
            };
        }
    }

    /** The colour family of a category. / 某类别的色系。 */
    public static Family family(StatusEffectCategory category) {
        return switch (category) {
            case HARMFUL -> Family.HARMFUL;
            case BENEFICIAL -> Family.BENEFICIAL;
            case NEUTRAL -> Family.NEUTRAL;
        };
    }

    /** The default shape of a category: round only for harm. / 类别的默认形状：只有有害为圆形。 */
    public static Shape shape(StatusEffectCategory category) {
        return category == StatusEffectCategory.HARMFUL ? Shape.ROUND : Shape.SQUARE;
    }

    /**
     * The default tier of an effect: its level, capped at {@link #MAX_TIER} (level I is tier 1).
     * 效果的默认档位：其等级，上限为 {@link #MAX_TIER}（I 级为第 1 档）。
     */
    public static int tier(int amplifier) {
        return clampTier(amplifier + 1);
    }

    static int clampTier(int tier) {
        return MathHelper.clamp(tier, 1, MAX_TIER);
    }

    /** Width of the rim, which no icon may cover. / 描边宽度，图标不得覆盖。 */
    static final int RIM = 2;
    private static final Map<Shape, List<int[]>> FILL_STRIPS = new EnumMap<>(Shape.class);

    /**
     * Whether pixel ({@code x}, {@code y}) of a badge lies {@code inset} pixels or more inside its outline: the same
     * shapes as {@code tools/hud/moodle_frames.py} (a disc, or a square with a corner radius of 4 at the outside).
     * 徽章的像素（{@code x}, {@code y}）是否位于其轮廓内 {@code inset} 像素以上：与 {@code tools/hud/moodle_frames.py} 相同的
     * 形状（圆，或外缘圆角半径 4 的方形）。
     */
    static boolean inside(Shape shape, int x, int y, int inset) {
        double centre = (BADGE - 1) / 2.0;
        double dx = x - centre;
        double dy = y - centre;
        double half = BADGE / 2.0 - inset;
        if (shape == Shape.ROUND) {
            return dx * dx + dy * dy <= half * half;
        }
        double radius = Math.max(4 - inset, 0.5);
        double qx = Math.abs(dx) - (half - radius);
        double qy = Math.abs(dy) - (half - radius);
        double outside = Math.sqrt(Math.max(qx, 0) * Math.max(qx, 0) + Math.max(qy, 0) * Math.max(qy, 0));
        return outside + Math.min(Math.max(qx, qy), 0) <= radius;
    }

    /**
     * The badge's fill inside the rim as rectangles {@code {x0, y0, x1, y1}} (ends exclusive, badge-local), one per run
     * of rows of the same width: the icon and its shadow are drawn through each in turn as a scissor, so whatever of
     * a large icon reaches the rim or beyond is not drawn (owner 2026-12-04: "限制在这个框里面，太长的都不要").
     * 描边以内的徽章底色区域，表示为矩形 {@code {x0, y0, x1, y1}}（终点不含，徽章内坐标），宽度相同的连续行合为一个：图标及其投影依次
     * 以每个矩形为裁剪区绘制，因此大图标伸到描边或更外的部分不会画出（所有者 2026-12-04：“限制在这个框里面，太长的都不要”）。
     */
    public static List<int[]> fillStrips(Shape shape) {
        return FILL_STRIPS.computeIfAbsent(shape, MoodleRules::computeFillStrips);
    }

    private static List<int[]> computeFillStrips(Shape shape) {
        List<int[]> strips = new ArrayList<>();
        for (int y = 0; y < BADGE; y++) {
            int from = -1;
            int to = -1;
            for (int x = 0; x < BADGE; x++) {
                if (inside(shape, x, y, RIM)) {
                    if (from < 0) {
                        from = x;
                    }
                    to = x + 1;
                }
            }
            if (from < 0) {
                continue;
            }
            int[] last = strips.isEmpty() ? null : strips.get(strips.size() - 1);
            if (last != null && last[0] == from && last[2] == to && last[3] == y) {
                last[3] = y + 1;
            } else {
                strips.add(new int[] {from, y, to, y + 1});
            }
        }
        return List.copyOf(strips);
    }

    /** Sprite path of a badge fill, under the {@code sparkdlc} GUI atlas. / 徽章底色贴图在 {@code sparkdlc} GUI 图集中的路径。 */
    public static String fillSprite(Shape shape, Family family, int tier) {
        return "hud/moodle/" + shape.id() + "_" + family.id() + "_" + clampTier(tier);
    }

    /** Sprite path of a badge rim. / 徽章描边贴图路径。 */
    public static String rimSprite(Shape shape) {
        return "hud/moodle/" + shape.id() + "_rim";
    }

    /**
     * Badge order: a pinned badge (the instinct moodles) before everything (owner 2026-12-13: "这两个占据绝对优先（一定是
     * 第一个显示）"); then harmful, neutral, beneficial; inside a family the worse tier first; ties by the registry order
     * of the effect, so the row does not reshuffle when a duration is refreshed.
     * 徽章顺序：置顶的徽章（本能 moodle）排在一切之前（所有者 2026-12-13：“这两个占据绝对优先（一定是第一个显示）”）；其后有害在前，
     * 其次中性，最后有益；同一色系内档位高的在前；同档按效果的注册顺序，因此持续时间刷新时效果行不会重排。
     */
    public static int compare(boolean leftPinned, Family leftFamily, int leftTier, int leftRawId, boolean rightPinned,
            Family rightFamily, int rightTier, int rightRawId) {
        if (leftPinned != rightPinned) {
            return leftPinned ? -1 : 1;
        }
        int byFamily = Integer.compare(leftFamily.rank(), rightFamily.rank());
        if (byFamily != 0) {
            return byFamily;
        }
        int byTier = Integer.compare(rightTier, leftTier);
        return byTier != 0 ? byTier : Integer.compare(leftRawId, rightRawId);
    }

    /** Top of the HUD row's badges. / HUD 效果行徽章的顶边。 */
    public static int rowY(int screenHeight) {
        return screenHeight - BOTTOM - BADGE;
    }

    /** Only slide sideways, keeping room for at least one badge. / 只横向避让，至少留出一个徽章的位置。 */
    public static int rowLeft(int screenWidth, int screenHeight, @Nullable VoiceGroupHudArea.Area mic) {
        int y = rowY(screenHeight);
        int right = rowRight(screenWidth);
        if (mic == null || mic.x() >= right + WIGGLE_AMPLITUDE || mic.x() + mic.width() <= LEFT - WIGGLE_AMPLITUDE
                || mic.y() >= y + BADGE || mic.y() + mic.height() <= y) {
            return LEFT;
        }
        return Math.min(mic.x() + mic.width() + LEFT, right - BADGE);
    }

    /** Right edge nothing of the row may pass: short of the hotbar. / 效果行任何部分都不得越过的右边界：快捷栏之前。 */
    public static int rowRight(int screenWidth) {
        return screenWidth / 2 - HOTBAR_HALF - HOTBAR_GAP;
    }

    /** How many badges fit side by side left of the hotbar, at least one. / 快捷栏左侧并排放得下的徽章数，至少为一。 */
    private static int fit(int screenWidth, int left) {
        return Math.max(1, (rowRight(screenWidth) - left + PITCH - BADGE) / PITCH);
    }

    /**
     * The HUD row: how many of the first badges are drawn, the x of each, and the x of the "+N" circle that stands for
     * the rest (-1 without one). The order puts harm first, so what the circle hides is the good news (owner
     * 2026-12-07: "优先显示 debuff").
     * HUD 效果行：画出前多少个徽章、各自的 x，以及代表其余效果的“+N”圆圈的 x（没有时为 -1）。排序把伤害放在最前，因此圆圈藏起的是好消息
     * （所有者 2026-12-07：“优先显示 debuff”）。
     *
     * @param shown   badges drawn, the first ones / 画出的徽章数，取最前面的
     * @param x       left edge of each drawn badge / 每个画出的徽章的左边缘
     * @param circleX left edge of the circle, -1 when every badge is drawn / 圆圈的左边缘，全部画出时为 -1
     */
    public record Row(int shown, int[] x, int circleX) {
        /** Badges the circle stands for. / 圆圈代表的徽章数。 */
        public int hidden(int count) {
            return count - shown;
        }
    }

    /**
     * Lays out {@code count} badges left to right from {@code left}. A badge with a name label pushes the ones right of
     * it further right by {@code extras[i]} (owner 2026-12-04: the label shows right of its own badge). At most
     * {@link #MAX_SHOWN} places and nothing past {@link #rowRight}: when the badges do not all fit, the last place is a
     * "+N" circle, and a label that pushes the row too far folds the badges at its end into the circle while it shows.
     * 从 {@code left} 起自左向右排列 {@code count} 个徽章。带名称标签的徽章把其右侧的徽章再右移 {@code extras[i]}（所有者 2026-12-04：
     * 标签显示在自己徽章的右边）。最多 {@link #MAX_SHOWN} 个位置，且不越过 {@link #rowRight}：徽章放不下时，最后一个位置是“+N”圆圈；
     * 标签把效果行推得过远时，其显示期间末尾的徽章并入圆圈。
     */
    public static Row hudRow(int count, int screenWidth, int left, int[] extras, boolean pinned) {
        int places = Math.min(MAX_SHOWN, fit(screenWidth, left));
        // With only one place, instinct takes priority over the overflow circle. / 只剩一格时，本能优先于溢出圆圈。
        if (places == 1 && pinned) {
            count = 1;
        }
        int right = rowRight(screenWidth);
        int shown = count <= places ? count : places - 1;
        while (true) {
            boolean circle = shown < count;
            int[] x = new int[shown];
            int next = left;
            int end = left;
            for (int i = 0; i < shown; i++) {
                x[i] = next;
                end = next + BADGE + extras[i];
                next += PITCH + extras[i];
            }
            if (circle) {
                end = next + BADGE;
            }
            if (end <= right || shown == 0) {
                return new Row(shown, x, circle ? next : -1);
            }
            shown--;
        }
    }

    /**
     * Sideways offset of a badge {@code sinceMs} after it appeared or changed level: a decaying shake, three swings,
     * like a moodle that wants attention. 0 once {@link #WIGGLE_MS} has passed.
     * 徽章出现或等级变化 {@code sinceMs} 毫秒后的横向偏移：逐渐衰减的晃动，摆动三次，像一个想引起注意的 moodle。超过 {@link #WIGGLE_MS}
     * 后为 0。
     */
    public static float wiggle(long sinceMs) {
        if (sinceMs < 0L || sinceMs >= WIGGLE_MS) {
            return 0.0F;
        }
        float progress = sinceMs / (float) WIGGLE_MS;
        return MathHelper.sin(progress * 6.0F * MathHelper.PI) * WIGGLE_AMPLITUDE * (1.0F - progress);
    }

    /**
     * Opacity of a badge: fading in after it appeared, fading out after its effect ended ({@code endedMs} &lt; 0 while
     * it is still on). 徽章的不透明度：出现后淡入，效果结束后淡出（效果仍在时 {@code endedMs} &lt; 0）。
     */
    public static float badgeAlpha(long sinceAppearMs, long endedMs) {
        float in = MathHelper.clamp(sinceAppearMs / (float) FADE_IN_MS, 0.0F, 1.0F);
        if (endedMs < 0L) {
            return in;
        }
        return in * MathHelper.clamp(1.0F - endedMs / (float) FADE_OUT_MS, 0.0F, 1.0F);
    }

    /**
     * Opacity of the icon of an effect about to run out, the same blink as vanilla's HUD (ten seconds before the end,
     * faster near it). 1 for an infinite effect or one with more than ten seconds left.
     * 即将结束的效果图标的不透明度，与原版 HUD 相同的闪烁（结束前十秒开始，越接近越快）。无限时长或剩余超过十秒时为 1。
     */
    public static float expiringAlpha(boolean infinite, int durationTicks) {
        if (infinite || durationTicks > 200) {
            return 1.0F;
        }
        int secondsGone = 10 - durationTicks / 20;
        return MathHelper.clamp(durationTicks / 10.0F / 5.0F * 0.5F, 0.0F, 0.5F)
                + MathHelper.cos(durationTicks * MathHelper.PI / 5.0F)
                * MathHelper.clamp(secondsGone / 10.0F * 0.25F, 0.0F, 0.25F);
    }

    /**
     * Opacity of the name label {@code sinceMs} after its badge appeared or changed level: slides in, stays, then fades.
     * 0 once {@link #LABEL_MS} has passed. 徽章出现或等级变化 {@code sinceMs} 毫秒后名称标签的不透明度：滑入、停留、淡出；超过
     * {@link #LABEL_MS} 后为 0。
     */
    public static float labelAlpha(long sinceMs) {
        if (sinceMs < 0L || sinceMs >= LABEL_MS) {
            return 0.0F;
        }
        float in = MathHelper.clamp(sinceMs / (float) FADE_IN_MS, 0.0F, 1.0F);
        float out = MathHelper.clamp((LABEL_MS - sinceMs) / (float) LABEL_FADE_MS, 0.0F, 1.0F);
        return Math.min(in, out);
    }

    /** Sideways offset of a label sliding in. / 标签滑入时的横向偏移。 */
    public static float labelSlide(long sinceMs) {
        float in = MathHelper.clamp(sinceMs / (float) FADE_IN_MS, 0.0F, 1.0F);
        return (1.0F - in) * -6.0F;
    }

    /**
     * One step of the glide of a badge towards its place, {@code frameMs} after the last frame.
     * 徽章滑向目标位置的一步，距上一帧 {@code frameMs} 毫秒。
     */
    public static float glide(float current, float target, long frameMs) {
        if (frameMs <= 0L) {
            return current;
        }
        float keep = (float) Math.exp(-frameMs / GLIDE_MS);
        float next = target + (current - target) * keep;
        return Math.abs(next - target) < 0.05F ? target : next;
    }
}
