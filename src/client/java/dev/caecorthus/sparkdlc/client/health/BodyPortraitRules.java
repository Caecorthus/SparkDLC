package dev.caecorthus.sparkdlc.client.health;

import dev.caecorthus.sparkdlc.health.BodyPart;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure rules of the player front portrait on the spectator health card (the inventory's 装备 panel drew it too until
 * 2026-12-05): the player's own skin drawn flat from the
 * front (head 8x8, body 8x12, arms 4x12 or 3x12 for slim skins, legs 4x12, each with its overlay layer), 16x32 skin
 * pixels in all, one piece per {@link BodyPart}, and each piece's health wash. Seen from the FRONT like the HUD figure
 * ({@link BodyHealthHudRules}): the player's RIGHT arm and leg are on the LEFT of the portrait. The body's front is split
 * into the chest (skin rows 0..5) and the abdomen (rows 6..11), the HUD cells' 11:13 ratio rounded to skin rows. Each
 * leg's front is split into the leg (skin rows 0..9) and its foot (the bottom rows 10..11, {@link #FOOT_ROWS}), the
 * HUD cells' 20:4 ratio: one row would be a 2..5 GUI px strip, too thin to point at or to read its wash. Pure: no
 * Minecraft type, no state. Display only.
 * 旁观者血量卡上玩家正面像的纯规则（背包“装备”面板在 2026-12-05 之前也绘制它）：把玩家自己的皮肤从正面平铺绘制（头 8x8、躯干 8x12、手臂 4x12（纤细皮肤为 3x12）、腿 4x12，
 * 各带外层），共 16x32 皮肤像素，每个 {@link BodyPart} 一块，以及每块的血量叠加色。与 HUD 示意图（{@link BodyHealthHudRules}）一样为
 * 正视：玩家的右臂与右腿位于正面像左侧。躯干正面分为胸部（皮肤第 0..5 行）与腹部（第 6..11 行），即 HUD 格子 11:13 的比例取整到
 * 皮肤行。每条腿的正面分为腿（皮肤第 0..9 行）与脚（最下方第 10..11 行，{@link #FOOT_ROWS}），即 HUD 格子 20:4 的比例：只取一行
 * 的话是 2..5 GUI 像素的细条，既难以指向，也看不清其叠加色。纯函数：不含 Minecraft 类型、无状态。仅用于展示。
 */
public final class BodyPortraitRules {
    /** Portrait size in skin pixels. / 正面像尺寸（皮肤像素）。 */
    public static final int WIDTH = 16, HEIGHT = 32;
    /** Skin texture size (vanilla converts legacy 64x32 skins on load). / 皮肤贴图尺寸（原版加载时会转换旧式 64x32 皮肤）。 */
    public static final int SKIN_SIZE = 64;
    /** A part at almost no health is washed towards this red. / 血量将尽的部位向此红色过渡。 */
    public static final int DAMAGED_RGB = 0xE0303A;
    /**
     * Alpha of the red wash at (almost) no health; the skin still shows through it.
     * 血量将尽时红色叠加层的不透明度；皮肤仍可透出。
     */
    public static final int DAMAGE_WASH_MAX_ALPHA = 0xB0;
    /** Multiplier of a destroyed part (0 health): grey and dark; the painter also washes it grey. / 归零部位的乘色。 */
    public static final int DESTROYED_TINT = 0xFF6A6A6A;
    /** Translucent grey wash over a destroyed part, which takes its colour out. / 覆盖归零部位的半透明灰色，使其去色。 */
    public static final int DESTROYED_WASH = 0x99484848;
    /** Untinted. / 不染色。 */
    public static final int NO_TINT = 0xFFFFFFFF;
    /** Side of a status icon on the portrait, in skin pixels (a limb's width). / 正面像上状态图标的边长（皮肤像素，即肢体宽度）。 */
    public static final int MARK_SIZE = 4;
    /** Skin rows of a leg's front that are its foot (the bottom ones). / 腿部正面中属于脚的皮肤行数（最下方几行）。 */
    public static final int FOOT_ROWS = 2;

    private BodyPortraitRules() {
    }

    /** A rectangle in skin pixels: on the portrait, or a face on the 64x64 skin. / 皮肤像素中的矩形。 */
    public record Area(int x, int y, int width, int height) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    /**
     * One piece of the portrait: where it sits on the portrait ({@code area}), the base face and the overlay face on
     * the skin (same size as {@code area}), and where its condition icons go ({@code marks}, see {@link #markSlots}).
     * {@code marks} is {@code area} for every part but the legs and feet: a foot is too short for an icon, so its
     * icons sit on a {@link #MARK_SIZE}-square bottom-aligned on the foot, over the leg's bottom rows, and the leg's
     * icons keep to the rows above that square, so the two never overlap.
     * 正面像的一块：在正面像上的位置（{@code area}）、皮肤上的底层正面与外层正面（与 {@code area} 同尺寸），以及其伤病图标的位置
     * （{@code marks}，见 {@link #markSlots}）。除腿与脚外，{@code marks} 即 {@code area}：脚太矮放不下图标，因此其图标位于与脚底
     * 对齐、边长 {@link #MARK_SIZE} 的方块上，覆盖腿部最下方几行；腿的图标只用该方块以上的行，两者因此从不重叠。
     */
    public record Piece(BodyPart part, Area area, Area base, Area overlay, Area marks) {
        Piece(BodyPart part, Area area, Area base, Area overlay) {
            this(part, area, base, overlay, area);
        }
    }

    private static final List<Piece> WIDE = pieces(4);
    private static final List<Piece> SLIM = pieces(3);

    /** The nine pieces, head first. / 九块，头部在前。 */
    public static List<Piece> pieces(boolean slim) {
        return slim ? SLIM : WIDE;
    }

    private static List<Piece> pieces(int arm) {
        List<Piece> pieces = new ArrayList<>(List.of(
                new Piece(BodyPart.HEAD, new Area(4, 0, 8, 8), new Area(8, 8, 8, 8), new Area(40, 8, 8, 8)),
                new Piece(BodyPart.CHEST, new Area(4, 8, 8, 6), new Area(20, 20, 8, 6), new Area(20, 36, 8, 6)),
                new Piece(BodyPart.ABDOMEN, new Area(4, 14, 8, 6), new Area(20, 26, 8, 6), new Area(20, 42, 8, 6)),
                // The player's right arm and leg are on the left of the portrait. / 玩家右臂与右腿在正面像左侧。
                new Piece(BodyPart.RIGHT_ARM, new Area(4 - arm, 8, arm, 12), new Area(44, 20, arm, 12),
                        new Area(44, 36, arm, 12)),
                new Piece(BodyPart.LEFT_ARM, new Area(12, 8, arm, 12), new Area(36, 52, arm, 12),
                        new Area(52, 52, arm, 12))));
        // Each leg's front (portrait x, skin base and overlay faces, 4x12) split into the leg and its foot.
        // 每条腿的正面（正面像 x、皮肤底层与外层正面，4x12）分为腿与脚。
        pieces.addAll(leg(BodyPart.RIGHT_LEG, BodyPart.RIGHT_FOOT, 4, new Area(4, 20, 4, 12), new Area(4, 36, 4, 12)));
        pieces.addAll(leg(BodyPart.LEFT_LEG, BodyPart.LEFT_FOOT, 8, new Area(20, 52, 4, 12), new Area(4, 52, 4, 12)));
        return List.copyOf(pieces);
    }

    /** A leg piece and its foot piece from the leg's whole 4x12 front. / 由腿部完整的 4x12 正面得到腿块与脚块。 */
    private static List<Piece> leg(BodyPart leg, BodyPart foot, int x, Area base, Area overlay) {
        int legRows = base.height() - FOOT_ROWS;
        int top = HEIGHT - base.height();
        Area footArea = new Area(x, top + legRows, base.width(), FOOT_ROWS);
        Area footMarks = new Area(x, HEIGHT - MARK_SIZE, base.width(), MARK_SIZE);
        return List.of(
                new Piece(leg, new Area(x, top, base.width(), legRows), top(base, legRows), top(overlay, legRows),
                        new Area(x, top, base.width(), footMarks.y() - top)),
                new Piece(foot, footArea, bottom(base, FOOT_ROWS), bottom(overlay, FOOT_ROWS), footMarks));
    }

    private static Area top(Area face, int rows) {
        return new Area(face.x(), face.y(), face.width(), rows);
    }

    private static Area bottom(Area face, int rows) {
        return new Area(face.x(), face.y() + face.height() - rows, face.width(), rows);
    }

    /**
     * The part under ({@code px}, {@code py}), given in skin pixels from the portrait's top-left, or null.
     * 正面像左上角起、以皮肤像素计的 ({@code px}, {@code py}) 处的部位；没有则为 null。
     */
    public static @Nullable BodyPart partAt(boolean slim, double px, double py) {
        for (Piece piece : pieces(slim)) {
            if (piece.area().contains(px, py)) {
                return piece.part();
            }
        }
        return null;
    }

    /**
     * ARGB wash drawn over a living part: {@link #DAMAGED_RGB} with an alpha that grows linearly from 0 at full health
     * to {@link #DAMAGE_WASH_MAX_ALPHA} as {@code current / max} drops to 0, so the part's colours lerp towards red
     * whatever the skin. Fully transparent at full health, above it, without a positive maximum and for a destroyed
     * part (drawn grey instead: {@link #DESTROYED_TINT}, {@link #DESTROYED_WASH}).
     * 绘制在存活部位上的 ARGB 叠加色：颜色为 {@link #DAMAGED_RGB}，不透明度随 {@code current / max} 降到 0 由 0 线性增至
     * {@link #DAMAGE_WASH_MAX_ALPHA}，使部位颜色无论皮肤如何都向红色过渡。满血、超出上限、上限不为正以及归零部位（改为灰色：
     * {@link #DESTROYED_TINT}、{@link #DESTROYED_WASH}）时完全透明。
     */
    public static int damageWash(int current, int max) {
        if (current <= 0 || max <= 0) {
            return 0;
        }
        int alpha = Math.round((1.0F - Math.min(1.0F, current / (float) max)) * DAMAGE_WASH_MAX_ALPHA);
        return alpha == 0 ? 0 : (alpha << 24) | DAMAGED_RGB;
    }

    /**
     * Where the status icons of one part go, in GUI pixels from the portrait's top-left, at portrait scale
     * {@code scale}, given the part's mark area ({@link Piece#marks}): square icons of {@link #MARK_SIZE} skin pixels
     * (narrower on a narrower part, so a slim arm keeps its 3), shrunk one GUI pixel at a time until {@code count} fit
     * inside the area; a grid as wide as it can be, centred on the area, its last row centred too. Fewer slots than
     * {@code count} only when not even 1 px icons fit.
     * 某部位状态图标的位置（GUI 像素，相对正面像左上角，正面像缩放为 {@code scale}），参数为该部位的图标区域（{@link Piece#marks}）：
     * 边长 {@link #MARK_SIZE} 个皮肤像素的方形图标（部位更窄时取部位宽度，纤细手臂保持 3），逐个 GUI 像素缩小直到 {@code count} 个
     * 都能放进该区域；网格尽量宽，居中于区域，末行同样居中。只有连 1 像素图标都放不下时才少于 {@code count} 个。
     */
    public static List<Area> markSlots(Area part, int scale, int count) {
        int width = part.width() * scale;
        int height = part.height() * scale;
        if (count <= 0 || width <= 0 || height <= 0) {
            return List.of();
        }
        int side = Math.min(MARK_SIZE * scale, Math.min(width, height));
        while (side > 1 && (width / side) * (height / side) < count) {
            side--;
        }
        int columns = Math.min(count, width / side);
        int shown = Math.min(count, columns * (height / side));
        int rows = (shown + columns - 1) / columns;
        int top = part.y() * scale + (height - rows * side) / 2;
        List<Area> slots = new ArrayList<>(shown);
        for (int i = 0; i < shown; i++) {
            int row = i / columns;
            int inRow = Math.min(columns, shown - row * columns);
            int left = part.x() * scale + (width - inRow * side) / 2;
            slots.add(new Area(left + (i % columns) * side, top + row * side, side, side));
        }
        return slots;
    }

    /** Whether the part is drawn destroyed (grey). / 该部位是否以归零（灰色）样式绘制。 */
    public static boolean destroyed(int current) {
        return current <= 0;
    }
}
