package dev.caecorthus.sparkdlc.guidebook.decor;

import static dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette.*;

/**
 * A chapter plate combines a title stub and a 56 px illustration. The scene is either hand painted in eight
 * indexed tones or generated from the faction and page seed. The frontispiece and drawer use the picture alone.
 * 扉画由标题票根与高 56 像素的插图拼成。插图取自八色手绘原画，缺图时按阵营与页种子生成。扉页与抽屉仅用插图。
 */
public final class Plates {
    public static final int HEIGHT = 56;
    /** Enamel frame and corner steps reach this far outside the picture. 搪瓷框与阶梯角伸出画面的距离。 */
    public static final int MARGIN = 3;
    /** Narrowest text column that still gets a plate. 仍画扉画的最窄版心。 */
    public static final int MIN_WIDTH = 160;
    /** Radius of the clean disc the emblem sits on. 徽记所在净色圆盘的半径。 */
    public static final int DISC = 12;
    /**
     * Source width of the procedural scene when a sidebar banner paints it as a stand-in for missing art: the
     * scenes are resolution-independent, so they are composed at the hand-made art's width and scaled the same way,
     * keeping every banner at one aspect ratio. 没有手绘扉画时程序化景的作画宽度：景与分辨率无关，按手绘宽度作画并
     * 同样缩放，所有长条保持同一宽高比。
     */
    public static final int BANNER_SOURCE_WIDTH = PlateArt.WIDTH;

    /** How a scene frames its focal disc. 景对焦点圆盘的装框方式。 */
    enum Focal { MOON, SUN, PLAIN }

    /**
     * The colours of a plate, all from the page's theme colour: paper, three inks, the accent and glow mixed into the
     * paper, {@code deep} (the theme darkened) for scene details, and the emblem's own ramp ({@code mark*}), so the
     * emblem is drawn in the theme colour itself.
     * 一幅扉画的颜色，全部取自页面主题色：纸色、三阶墨色、调进纸色的点睛色与辉光、压暗的 deep（景的细节），以及徽记
     * 自己的色阶（mark*），让徽记本身就是主题色。
     */
    public record Palette(int paper, int light, int mid, int dark, int accent, int glow, int deep, int markDark,
                          int markMid, int markLight, int markBright, int theme) {
        public static Palette of(int themeRgb) {
            int theme = DecorPalette.opaque(themeRgb);
            // A pale theme (a near-white witch, a pink pig) would vanish on the glowing disc: darken its bright tone.
            // 很浅的主题色（近白的魔女、粉色的猪）在发光圆盘上会看不见，压暗其亮色。
            double luma = (0.299 * ((theme >> 16) & 0xFF) + 0.587 * ((theme >> 8) & 0xFF) + 0.114 * (theme & 0xFF)) / 255;
            int bright = luma > 0.62 ? DecorPalette.mix(theme, INK, Math.min(0.55, (luma - 0.62) * 1.6 + 0.2)) : theme;
            // Cool shadows and warm highlights keep the silhouette legible even for nearly white roles.
            // 冷阴影配暖高光，近白色身份也能看清剪影。
            int light = DecorPalette.mix(0xFF89A4A6, theme, 0.19);
            int mid = DecorPalette.mix(0xFF375465, theme, 0.17);
            int deep = DecorPalette.mix(theme, EDGE, 0.5);
            return new Palette(PAPER, light, mid, EDGE, DecorPalette.mix(PAPER, theme, 0.62),
                    DecorPalette.mix(PAPER, theme, 0.26), deep, DecorPalette.mix(theme, EDGE, 0.80),
                    DecorPalette.mix(theme, EDGE, 0.52), DecorPalette.mix(theme, PAPER, 0.4), bright, theme);
        }
    }

    private Plates() {
    }

    /**
     * Height of a full, uncropped plate strip scaled to {@code width}: the strip is {@code sourceWidth + 2*MARGIN}
     * by {@code HEIGHT + 2*MARGIN} (picture plus frame margin), scaled uniformly so its full width lands on the
     * target width — {@code round((HEIGHT + 2*MARGIN) * width / (sourceWidth + 2*MARGIN))}. Widths at or below zero
     * scale to nothing. The same factor scales the strip in the sidebar banner, so a caller that lays out exactly
     * this height shows the whole strip.
     * 完整未裁切长条缩放到 width 后的高度：整条为 (sourceWidth + 2*MARGIN) × (HEIGHT + 2*MARGIN)（画面加画框边距），
     * 统一按宽缩放 — round((HEIGHT + 2*MARGIN) * width / (sourceWidth + 2*MARGIN))。宽度不大于 0 时高度为 0。
     * 侧栏长条按同一系数缩放整条，调用方恰好留出这个高度就能完整显示整条。
     */
    public static int bannerHeight(int width, int sourceWidth) {
        if (width <= 0) {
            return 0;
        }
        return Math.round((float) (HEIGHT + 2 * MARGIN) * width / (sourceWidth + 2 * MARGIN));
    }

    /**
     * Picture plus frame, with the picture's top-left at (x, y) and width {@code w}; the frame uses the 3 px
     * margin around it. The sink should extend {@link #MARGIN} beyond the picture on every side.
     * 画面左上角在 (x, y)、宽 w 的扉画连同画框；画框占用画面四周的 3 像素。落笔面应比画面四周各大 MARGIN。
     *
     * @param emblem the page emblem (see {@link Emblems}), or null for the scene's own centrepiece
     *               / 页面徽记（见 Emblems），null 时画景自带的主体
     */
    public static void plate(PixelSink sink, DecorSet.Plate kind, String[] emblem, int x, int y, int w,
                             int accentRgb, long seed) {
        scene(sink, kind, emblem, x, y, w, Palette.of(accentRgb), new DecorRandom(seed));
        frame(sink, x, y, w, accentRgb);
    }

    /**
     * A page's own hand-made plate with its frame: the picture cropped to {@code w} around its focus, the theme
     * tones inked with {@code themeRgb}, and the emblem printed on the carrier the picture leaves for it (when the
     * crop shows it). Painting at {@code w == art.width()} crops nothing: the whole picture is printed as-is, which
     * is how the sidebar banner composes the full strip before scaling it down.
     * 页面自己的手绘扉画连同画框：围绕 focus 裁成 w 宽，主题色阶用 themeRgb 着色，徽记印在画里留出的底上（裁切后可见时）。
     * 以 w 等于画宽作画时不裁切：整幅画原样印出，侧栏长条正是这样先画满整条再缩小。
     */
    public static void art(PixelSink sink, PlateArt art, String[] emblem, int x, int y, int w, int themeRgb) {
        Palette p = Palette.of(themeRgb);
        int[] colours = PlateArt.colours(p);
        int left = art.cropLeft(w);
        for (int row = 0; row < HEIGHT; row++) {
            for (int col = 0; col < w; col++) {
                int ax = Math.max(0, Math.min(art.width() - 1, left + col));
                sink.set(x + col, y + row, colours[art.tone(ax, row)]);
            }
        }
        if (emblem != null && art.showsEmblem(w)) {
            int ex = x + art.emblemX() - left;
            Emblems.draw(new ClipSink(sink, x, y, w, HEIGHT), emblem, ex, y + art.emblemY(), p.markDark(),
                    p.markMid(), p.markLight(), p.markBright(), p.paper());
        }
        frame(sink, x, y, w, themeRgb);
    }

    /** Preserve all 256 columns on wide sheets and a useful title width on small ones.
     * 宽页保留原画的 256 列，窄页为标题留出可读宽度。 */
    public static int stub(int measure) {
        return Math.max(measure - PlateArt.WIDTH, Math.clamp(measure / 3, 72, 108));
    }

    /**
     * One cached layer, including the stub, punched seam and print. Text is live so it uses the game's font.
     * 票根、齿孔与图画合为一张缓存贴图。文字用游戏字体实时绘制。
     */
    public static PixelBuffer ticket(DecorSet set, PlateArt art, long seed, int width, boolean withStub) {
        int stub = withStub ? stub(width) : 0;
        int w = width - stub;
        PixelBuffer buffer = new PixelBuffer(width + 2 * MARGIN, HEIGHT + 2 * MARGIN);
        String[] emblem = Emblems.forEntry(set.page()).orElse(null);
        if (art == null) {
            plate(buffer, set.plate(), emblem, stub + MARGIN, MARGIN, w, set.theme(), seed);
        } else {
            art(buffer, art, emblem, stub + MARGIN, MARGIN, w, set.theme());
        }
        if (withStub) {
            int theme = DecorPalette.opaque(set.theme());
            int tint = DecorPalette.mix(NIGHT, theme, 0.15);
            int trim = DecorPalette.mix(theme, TEXT, 0.48);
            int h = buffer.height();
            GuidePrint.cut(buffer, 0, 0, stub + 4, h, EDGE);
            buffer.fill(2, 2, stub + 1, h - 2, tint);
            buffer.fill(2, 2, 4, h - 2, DecorPalette.opaque(set.colour()));
            buffer.fill(5, 2, 6, h - 2, trim);
            for (int i = 0; i < 2; i++) {
                int y = i == 0 ? 3 : h - 4;
                buffer.fill(7, y, stub - 1, y + 1, DecorPalette.mix(tint, trim, 0.38));
                buffer.fill(stub - 1, y - 1, stub + 3, y + 2, PAPER);
                buffer.fill(stub - 2, i == 0 ? 0 : h - 3, stub + 4, i == 0 ? 3 : h, PAPER);
            }
            for (int y = 8; y < h - 6; y += 5) {
                buffer.fill(stub, y, stub + 1, y + 2, trim);
            }
            // Winged signal, above the title. 标题上方的双翼信号灯。
            int cx = MARGIN + stub / 2;
            // Move the mark instead of moving the scene away from its subject.
            // 露不出完整徽记时移动徽记，画面仍对准故事中心。
            boolean badge = art != null && emblem != null && !art.showsEmblem(w);
            int gap = badge ? 12 : 5;
            for (int i = 0; i < 3; i++) {
                int reach = gap + 15 - i * 5;
                buffer.fill(cx - reach, 10 + 2 * i, cx - gap, 11 + 2 * i, trim);
                buffer.fill(cx + gap + 1, 10 + 2 * i, cx + reach + 1, 11 + 2 * i, trim);
            }
            if (badge) {
                Palette p = Palette.of(theme);
                Dither.disc(buffer, cx, 12, 10, trim);
                Dither.disc(buffer, cx, 12, 9, PAPER);
                Emblems.draw(buffer, emblem, cx, 12, p.markDark(), p.markMid(), p.markLight(), p.markBright(), PAPER);
            } else {
                Dither.disc(buffer, cx, 12, 3, GOLD);
                Dither.disc(buffer, cx, 12, 1, tint);
            }
        }
        return buffer;
    }

    /** Enamel rail with bright stepped corner caps, wholly in the three-pixel margin.
     * 搪瓷边与阶梯亮角只占画外三像素。 */
    private static void frame(PixelSink s, int x, int y, int w, int theme) {
        int trim = DecorPalette.mix(DecorPalette.opaque(theme), TEXT, 0.38);
        s.fill(x - 2, y - 3, x + w + 2, y, EDGE);
        s.fill(x - 2, y + HEIGHT, x + w + 2, y + HEIGHT + 3, EDGE);
        s.fill(x - 3, y - 2, x, y + HEIGHT + 2, EDGE);
        s.fill(x + w, y - 2, x + w + 3, y + HEIGHT + 2, EDGE);
        for (int i = 0; i < 2; i++) {
            int cy = i == 0 ? y - 2 : y + HEIGHT + 1;
            s.fill(x, cy, x + w, cy + 1, RAIL);
            s.fill(x - 1, cy, x + 14, cy + 1, trim);
            s.fill(x + w - 14, cy, x + w + 1, cy + 1, trim);
            int top = i == 0 ? y - 1 : y + HEIGHT - 6;
            s.fill(x - 2, top, x - 1, top + 7, trim);
            s.fill(x + w + 1, top, x + w + 2, top + 7, trim);
        }
    }

    /** The picture alone, filling exactly (x, y)..(x + w, y + HEIGHT); strokes that wander out are clipped.
     * 只画画面本身，恰好填满 (x, y) 到 (x + w, y + HEIGHT)；越界的笔画被裁掉。 */
    public static void scene(PixelSink sink, DecorSet.Plate kind, String[] emblem, int x, int y, int w, Palette p,
                             DecorRandom rand) {
        PixelSink s = new ClipSink(sink, x, y, w, HEIGHT);
        switch (kind) {
            case MARSH -> PlateScenes.marsh(s, x, y, w, p, rand, emblem);
            case VIADUCT -> PlateScenes.viaduct(s, x, y, w, p, rand, emblem);
            case RAIN -> PlateScenes.rain(s, x, y, w, p, rand, emblem);
            case FAIR -> PlateScenes.fair(s, x, y, w, p, rand, emblem);
            case FIELD -> PlateScenes.field(s, x, y, w, p, rand, emblem);
            case ARCANE -> PlateScenes.arcane(s, x, y, w, p, rand, emblem);
        }
    }

    // ================================================================ focal disc / 焦点圆盘

    /**
     * The focal disc at (cx, cy): the scene's frame for it, the clean disc of radius {@link #DISC}, then the emblem.
     * Returns false when there is no emblem, so the scene can draw its own centrepiece on the disc instead.
     * 位于 (cx, cy) 的焦点圆盘：先画景给它的框，再画半径 DISC 的净色圆盘，最后画徽记。没有徽记时返回 false，
     * 由景自己在圆盘上画主体。
     */
    static boolean focal(PixelSink s, Focal style, int cx, int cy, Palette p, String[] emblem) {
        switch (style) {
            case MOON -> {
                Dither.discDithered(s, cx, cy, 17, p.glow(), 3);
                Dither.discDithered(s, cx, cy, 15, p.glow(), 7);
            }
            case SUN -> {
                for (int k = 0; k < 16; k++) {
                    double a = k * Math.PI / 8 + Math.PI / 16;
                    int outer = (k & 1) == 0 ? 19 : 16;
                    Dither.line(s, cx + Math.cos(a) * 14, cy + Math.sin(a) * 14, cx + Math.cos(a) * outer,
                            cy + Math.sin(a) * outer, p.accent());
                }
                Dither.discDithered(s, cx, cy, 15, p.glow(), 8);
            }
            case PLAIN -> {
            }
        }
        Dither.disc(s, cx, cy, DISC + 1, p.accent());
        Dither.disc(s, cx, cy, DISC, p.glow());
        if (emblem == null) {
            return false;
        }
        Emblems.draw(s, emblem, cx, cy, p.markDark(), p.markMid(), p.markLight(), p.markBright(), p.paper());
        return true;
    }

    // ================================================================ parts / 部件

    /** Mid ground with the top {@code horizon} rows dithered towards dark. 中灰底，上方 horizon 行向暗色抖动。 */
    static void nightSky(PixelSink s, int x0, int y0, int w, Palette p, int horizon, int topLevel) {
        s.fill(x0, y0, x0 + w, y0 + HEIGHT, p.mid());
        for (int y = 0; y < horizon; y++) {
            int level = (int) Math.round(topLevel * (1 - (double) y / horizon));
            Dither.rect(s, x0, y0 + y, x0 + w, y0 + y + 1, p.dark(), level);
        }
    }

    static void stars(PixelSink s, int x0, int y0, int w, Palette p, DecorRandom rand, int n, int maxY) {
        int count = n * w / 252;
        for (int i = 0; i < count; i++) {
            int sx = x0 + rand.nextInt(w);
            int sy = y0 + rand.nextInt(maxY);
            s.set(sx, sy, p.light());
            if (rand.chance(0.2)) {
                s.set(sx + 1, sy, p.mid());
                s.set(sx, sy + 1, p.mid());
            }
        }
    }

    /** A rolling silhouette from {@code baseY} down to the plate bottom. 从 baseY 向下填满的起伏剪影。 */
    static void ridge(PixelSink s, int x0, int y0, int w, int baseY, int amp, double phase, int col) {
        for (int x = 0; x < w; x++) {
            double v = 0.55 * Math.sin(x * 0.045 + phase) + 0.3 * Math.sin(x * 0.11 + phase * 1.7)
                    + 0.15 * Math.sin(x * 0.27 + phase * 2.3);
            int top = (int) Math.round(baseY - amp * (0.5 + 0.5 * v));
            s.fill(x0 + x, y0 + top, x0 + x + 1, y0 + HEIGHT, col);
        }
    }

    /** A bare, twisted tree: trunk then two branches, recursively. 枯树：主干与两根分枝，递归。 */
    static void tree(PixelSink s, double x, double y, double len, double angle, int depth, int col,
                     DecorRandom rand) {
        double x2 = x + Math.cos(angle) * len;
        double y2 = y + Math.sin(angle) * len;
        Dither.line(s, x, y, x2, y2, col);
        if (depth > 1 && len > 2) {
            Dither.line(s, x + 1, y, x2 + 1, y2, col);
        }
        if (depth == 0 || len < 2) {
            return;
        }
        double spread = 0.45 + rand.next() * 0.35;
        tree(s, x2, y2, len * 0.68, angle - spread, depth - 1, col, rand);
        tree(s, x2, y2, len * 0.68, angle + spread * (0.6 + rand.next() * 0.6), depth - 1, col, rand);
    }
}
