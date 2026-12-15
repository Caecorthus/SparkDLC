package dev.caecorthus.sparkdlc.guidebook.decor;

import static dev.caecorthus.sparkdlc.guidebook.decor.Plates.DISC;
import static dev.caecorthus.sparkdlc.guidebook.decor.Plates.HEIGHT;
import static dev.caecorthus.sparkdlc.guidebook.decor.Plates.focal;
import static dev.caecorthus.sparkdlc.guidebook.decor.Plates.nightSky;
import static dev.caecorthus.sparkdlc.guidebook.decor.Plates.ridge;
import static dev.caecorthus.sparkdlc.guidebook.decor.Plates.stars;
import static dev.caecorthus.sparkdlc.guidebook.decor.Plates.tree;

import dev.caecorthus.sparkdlc.guidebook.decor.Plates.Focal;
import dev.caecorthus.sparkdlc.guidebook.decor.Plates.Palette;

/**
 * The six procedural faction scenes, the fallback for pages without their own picture. Each paints its whole 56 px
 * picture in the plate's palette around a focal disc (moon, sun, clock tower, wheel hub, rune circle). The horizon
 * stays level as landmarks move with the width. The disc prints last to keep even a narrow plate's emblem clean.
 * 六幅程序化阵营景，供没有自己画作的页面使用。每幅用扉画调色板围绕一个焦点圆盘（月亮、太阳、钟楼、摩天轮轴心、
 * 法阵）画满 56 像素高的画面。地平线高度固定，地标随宽度移动，最后画圆盘，确保窄图的徽记也不被遮挡。
 */
final class PlateScenes {
    private static final String[] WITCH = {".....##.......", "....####......", "....#.##......", "...##.#.......",
            "..#####.......", "#########.....", "...#...#.##...", "..#.....#.#..."};
    private static final String[] BAT = {"##...##", ".#####.", "..#.#.."};
    private static final String[] BIRD = {"#...#", ".#.#.", "..#.."};
    private static final String[] FLAG = {"###", ".#."};
    private static final String[] FLARE = {".#.", "###", ".#."};
    private static final String[] COTTAGE = {
            "...........#...........",
            "..........##.....###...",
            ".........###......##...",
            "........##+#......##...",
            ".......###.##.....##...",
            ".....####..####...##...",
            "...####.+++..########..",
            ".####..#####..#######..",
            "####..##o#o##..########",
            "...#.###o#o###.######..",
            "...##################..",
            "...##oo##+++###oo#oo#..",
            "...##oo##.o.###oo#oo#..",
            "...##++##.o.###++#++#..",
            "...######...#########..",
            "..####################.",
            "...##....##.......##..."
    };
    private static final String[] ENGINE = {
            "....####.......########.",
            ".....##...##....######..",
            ".....##...##....#oo#o#..",
            "...##############oo#o#..",
            "..o#+++++++++++########.",
            "..o####################.",
            "..######################",
            ".###.###..###..###..##..",
            "###..#+#..#+#..#+#..##..",
            ".....###..###..###......"
    };

    private PlateScenes() {
    }

    /** Short bands of colour above the horizon, with the stipple confined to the upper sky.
     * 地平线上方用短色带分层，只在天空上沿加网点。 */
    private static void sky(PixelSink s, int w, Palette p, DecorRandom rand) {
        nightSky(s, 0, 0, w, p, 9, 16);
        stars(s, 0, 0, w, p, rand, 28, 19);
        for (int x = 9; x < w; x += rand.between(36, 60)) {
            Dither.bitmap(s, x, rand.between(3, 13), p.glow(), FLARE);
        }
        s.fill(0, 24, w, HEIGHT, p.light());
        s.fill(0, 30, w, HEIGHT, p.accent());
        for (int i = 0; i < w / 9; i++) {
            int x = rand.between(-16, w - 1);
            int y = rand.between(17, 29);
            s.fill(x, y, x + rand.between(5, 29), y + 1, y < 24 ? p.light() : p.glow());
        }
    }

    private static void reflection(PixelSink s, int x, int y, int half, Palette p, DecorRandom rand) {
        for (int row = y; row < HEIGHT; row += 2) {
            int centre = x + rand.between(-2, 2);
            s.fill(centre - half, row, centre + half + 1, row + 1, row == y ? p.paper() : p.accent());
            half = Math.max(1, half - 1);
        }
    }

    /** 沼泽月夜 — witch's cottage, dead trees, mist, reeds and the moon in the water. */
    static void marsh(PixelSink sink, int x0, int y0, int w, Palette p, DecorRandom rand, String[] emblem) {
        PixelSink s = new OffsetSink(sink, x0, y0);
        sky(s, w, p, rand);
        int moon = w * 7 / 10;
        int hut = w * 3 / 10;
        ridge(s, 0, 0, w, 39, 8, rand.next() * 6, p.mid());
        s.fill(0, 38, w, 40, p.light());
        for (int x = 3; x < w; x += rand.between(14, 26)) {
            if (Math.abs(x - moon) < DISC + 10 || Math.abs(x - hut) < 12) {
                continue;
            }
            tree(s, x, 43, rand.between(8, 15), -Math.PI / 2 + rand.next() * 0.4 - 0.2, 4, p.dark(), rand);
        }
        Dither.glyph(s, hut - 11, 25, "#+o", new int[] {p.dark(), p.accent(), p.paper()}, 1, COTTAGE);
        s.fill(hut - 15, 42, hut + 16, 43, p.dark());
        s.fill(0, 43, w, HEIGHT, p.mid());
        for (int i = 0; i < w / 4; i++) {
            int x = rand.nextInt(w);
            int y = rand.between(44, 55);
            s.fill(x, y, x + rand.between(2, 11), y + 1, rand.chance(0.7) ? p.dark() : p.light());
        }
        reflection(s, moon, 44, 8, p, rand);
        reflection(s, hut + 5, 44, 2, p, rand);
        for (int i = 0; i < w / 3; i++) {
            int x = rand.nextInt(w);
            if (Math.abs(x - moon) < 11 || Math.abs(x - hut) < 10) {
                continue;
            }
            int tip = rand.between(40, 53);
            Dither.line(s, x, HEIGHT, x + rand.between(-3, 3), tip, p.dark());
        }
        if (!focal(s, Focal.MOON, moon, 18, p, emblem)) {
            Dither.disc(s, moon + 3, 15, 4, p.accent());
            Dither.bitmap(s, moon - 7, 14, p.dark(), WITCH);
        }
    }

    /** 晨光高架 — the last stars, sun over the hills, arched viaduct and the Harpy Express heading left. */
    static void viaduct(PixelSink sink, int x0, int y0, int w, Palette p, DecorRandom rand, String[] emblem) {
        PixelSink s = new OffsetSink(sink, x0, y0);
        sky(s, w, p, rand);
        int sun = w / 4;
        int engine = w * 9 / 20 + rand.nextInt(w / 12);
        ridge(s, 0, 0, w, 39, 9, 1.3 + rand.next(), p.light());
        ridge(s, 0, 0, w, 49, 8, 4.1 + rand.next(), p.mid());
        // Build the piers downwards, leaving the hills visible through each opening.
        // 从桥面向下画桥墩，让远山透过桥洞显露出来。
        s.fill(0, 37, w, 42, p.dark());
        s.fill(0, 38, w, 39, p.accent());
        for (int x = 0; x < w + 15; x += 30) {
            for (int y = 42; y < HEIGHT; y++) {
                int span = (int) Math.round(Math.sqrt(13 * 13 - (55 - y) * (55 - y)));
                s.fill(x - 15 + span, y, x + 15 - span, y + 1, p.dark());
                s.set(x + 15 - span, y, p.deep());
            }
            s.fill(x - 4, 51, x + 4, 53, p.dark());
        }
        // A rising plume shears back into a thin trail above the coaches. 蒸汽先上升，再沿车厢上方拖成长烟。
        for (int k = 0; k < 15; k++) {
            int x = engine + 6 + k * 4;
            int y = 24 - Math.min(k * 2, 13) + rand.between(-1, 1);
            int r = Math.min(2 + k, Math.min(6, 16 - k)) - rand.nextInt(2);
            Dither.disc(s, x, y, r, p.light());
            s.fill(x, y, x + r * 2 + 3, y + 1, p.light());
            Dither.line(s, x - r / 2, y - r + 1, x + r / 2, y - r, p.glow());
        }
        for (int d = 0; d < 22; d++) {
            int x = engine + 2 - d;
            s.fill(x, 31 - d / 6, x + 1, 33 + d / 8, p.glow());
        }
        s.fill(engine - 20, 32, engine + 2, 33, p.paper());
        Dither.glyph(s, engine, 27, "#+o", new int[] {p.dark(), p.accent(), p.paper()}, 1, ENGINE);
        for (int x = engine + 24; x < w; x += 21) {
            s.fill(x, 29, x + 19, 35, p.dark());
            s.fill(x - 1, 34, x + 21, 35, p.dark());
            s.fill(x + 1, 28, x + 18, 29, p.dark());
            s.fill(x + 2, 35, x + 5, 37, p.dark());
            s.fill(x + 14, 35, x + 17, 37, p.dark());
            for (int pane = x + 2; pane < x + 18; pane += 3) {
                s.fill(pane, 30, pane + 2, 33, rand.chance(0.75) ? p.paper() : p.accent());
            }
        }
        for (int k = 0; k < 3; k++) {
            Dither.bitmap(s, w / 3 + k * 7, rand.between(3, 9), p.dark(), BIRD);
        }
        focal(s, Focal.SUN, sun, 18, p, emblem);
    }

    /** 雨夜城 — stepped towers, an illuminated clock, a lamp post, a wet street and slanting rain. */
    static void rain(PixelSink sink, int x0, int y0, int w, Palette p, DecorRandom rand, String[] emblem) {
        PixelSink s = new OffsetSink(sink, x0, y0);
        nightSky(s, 0, 0, w, p, 15, 13);
        s.fill(0, 25, w, HEIGHT, p.light());
        int clock = w * 2 / 3;
        int lamp = w / 5;
        for (int x = 0; x < w; x += rand.between(5, 12)) {
            s.fill(x, rand.between(13, 27), x + 6, 48, p.light());
        }
        for (int x = -6; x < w;) {
            int width = rand.between(10, 20);
            int top = rand.between(18, 34);
            if (x < lamp + 4 && x + width > lamp - 4) {
                x = lamp + 5;
                continue;
            }
            s.fill(x + 3, top - 3, x + width - 3, top, p.dark());
            s.fill(x, top, x + width, 48, p.dark());
            s.fill(x + width - 3, top, x + width, 48, p.deep());
            for (int y = top + 3; y < 46; y += 5) {
                for (int pane = x + 2; pane < x + width - 4; pane += 4) {
                    if (rand.chance(0.5)) {
                        s.fill(pane, y, pane + 2, y + 2, rand.chance(0.6) ? p.accent() : p.light());
                    }
                }
            }
            x += width + rand.between(1, 3);
        }
        s.fill(clock - 15, 10, clock + 16, 49, p.dark());
        for (int i = 0; i < 5; i++) {
            s.fill(clock - 14 + i * 3, 8 - i * 2, clock + 15 - i * 3, 10 - i * 2, p.dark());
        }
        s.fill(clock - 16, 9, clock + 17, 10, p.accent());
        s.fill(clock - 16, 38, clock + 17, 39, p.accent());
        for (int x = clock - 12; x <= clock + 12; x += 4) {
            s.fill(x, 41, x + 1, 46, p.light());
        }
        s.fill(0, 48, w, HEIGHT, p.mid());
        s.fill(0, 49, w, 50, p.dark());
        reflection(s, clock, 50, 10, p, rand);
        reflection(s, lamp, 50, 4, p, rand);
        for (int i = 0; i < w / 5; i++) {
            int x = rand.nextInt(w);
            int y = rand.nextInt(46);
            Dither.line(s, x, y, x - 2, y + 4, p.light());
        }
        s.fill(lamp - 1, 21, lamp + 1, 49, p.dark());
        s.fill(lamp - 2, 42, lamp + 2, 49, p.dark());
        Dither.discDithered(s, lamp, 17, 8, p.glow(), 4);
        Dither.glyph(s, lamp - 4, 11, "#+o", new int[] {p.dark(), p.accent(), p.paper()}, 1,
                "....#....", "...###...", "..#####..", "#########", ".#++o++#.", ".#+ooo+#.", ".#+ooo+#.",
                ".#+ooo+#.", "..#+++#..", "..#####..", "...###...");
        if (!focal(s, Focal.PLAIN, clock, 23, p, emblem)) {
            for (int k = 0; k < 12; k++) {
                double a = k * Math.PI / 6;
                s.set(clock + (int) Math.round(Math.cos(a) * 10), 23 + (int) Math.round(Math.sin(a) * 10), p.deep());
            }
            Dither.line(s, clock, 23, clock, 15, p.dark());
            Dither.line(s, clock, 23, clock + 6, 25, p.dark());
            Dither.disc(s, clock, 23, 1, p.dark());
        }
    }

    /** 游园夜 — a ferris wheel with the emblem at its hub, striped tents, bunting and a string of lights. */
    static void fair(PixelSink sink, int x0, int y0, int w, Palette p, DecorRandom rand, String[] emblem) {
        PixelSink s = new OffsetSink(sink, x0, y0);
        sky(s, w, p, rand);
        int wheel = w * 7 / 10;
        int cy = 26;
        int r = 22;
        ridge(s, 0, 0, w, 46, 8, rand.next() * 6, p.mid());
        for (int x = 0; x < w; x++) {
            if (Math.abs(x - wheel) <= r) {
                continue;
            }
            int y = 4 + (int) Math.round(7 * Math.abs(Math.sin(x * Math.PI / 43)));
            s.set(x, y, p.light());
            if (x % 6 == 0) {
                Dither.bitmap(s, x - 1, y + 1, x % 12 == 0 ? p.accent() : p.glow(), FLAG);
            }
        }
        int tents = Math.max(1, (wheel - r) / 36);
        int total = w - wheel - r >= 28 ? tents + 1 : tents;
        for (int i = 0; i < total; i++) {
            int x = i < tents ? (wheel - r) * (2 * i + 1) / (2 * tents) : w - 12;
            int top = (i % 2 == 0 ? 21 : 27) + rand.between(-2, 2);
            s.fill(x - 14, 40, x + 15, 53, p.dark());
            s.fill(x, top - 6, x + 1, top, p.dark());
            s.fill(x + 1, top - 6, x + 7, top - 3, p.accent());
            for (int y = top; y <= 40; y++) {
                int half = 1 + (y - top) * 17 / (40 - top);
                s.fill(x - half, y, x + half + 1, y + 1, p.dark());
                s.fill(x - half / 5, y, x + half / 5 + 1, y + 1, p.glow());
                for (int side = -1; side <= 1; side += 2) {
                    int stripe = x + side * half * 3 / 5;
                    s.fill(stripe - half / 7, y, stripe + half / 7 + 1, y + 1, p.accent());
                }
            }
            s.fill(x - 3, 44, x + 4, 53, p.accent());
            Dither.disc(s, x, 45, 3, p.glow());
        }
        for (int x = 0; x < w; x += 4) {
            if (Math.abs(x - wheel) > r + 2) {
                s.set(x, 42, rand.chance(0.5) ? p.glow() : p.accent());
            }
        }
        for (int side : new int[] {-1, 1}) {
            for (int i = -1; i <= 1; i++) {
                Dither.line(s, wheel + i, cy, wheel + i + side * 14, 52, p.dark());
            }
        }
        Dither.ring(s, wheel, cy, r, p.dark());
        Dither.ring(s, wheel, cy, r - 3, p.light());
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            int x = wheel + (int) Math.round(Math.cos(a) * r);
            int y = cy + (int) Math.round(Math.sin(a) * r);
            Dither.line(s, wheel, cy, x, y, p.dark());
            s.fill(x - 2, y - 1, x + 3, y + 3, p.dark());
            s.fill(x - 1, y, x + 2, y + 2, (i & 1) == 1 ? p.accent() : p.paper());
        }
        s.fill(0, 52, w, HEIGHT, p.dark());
        if (!focal(s, Focal.PLAIN, wheel, cy, p, emblem)) {
            Dither.disc(s, wheel, cy, 4, p.dark());
            Dither.disc(s, wheel, cy, 2, p.accent());
        }
    }

    /** 夜原 — crescent over two ridges, a windswept tree, bats and fireflies by the trackside fence. */
    static void field(PixelSink sink, int x0, int y0, int w, Palette p, DecorRandom rand, String[] emblem) {
        PixelSink s = new OffsetSink(sink, x0, y0);
        sky(s, w, p, rand);
        int moon = w / 4;
        int oak = w * 7 / 10;
        ridge(s, 0, 0, w, 40, 8, 2.2 + rand.next(), p.mid());
        ridge(s, 0, 0, w, 49, 8, 5.5 + rand.next(), p.dark());
        for (int x = moon + DISC + 8; x < oak - 26; x += rand.between(12, 22)) {
            Dither.bitmap(s, x, rand.between(6, 17), p.dark(), BAT);
        }
        tree(s, oak, 46, 13, -Math.PI / 2 - 0.15, 4, p.dark(), rand);
        for (int x = oak - 19; x < oak + 15; x += 4) {
            int y = 17 + Math.abs(x - oak + 2) / 3 + rand.nextInt(4);
            int radius = rand.between(4, 7);
            Dither.disc(s, x, y - 1, radius, p.accent());
            Dither.disc(s, x, y + 1, radius, p.dark());
        }
        s.fill(0, 39, w, 40, p.dark());
        s.fill(0, 43, w, 44, p.dark());
        for (int x = 1; x < w; x += 15) {
            s.fill(x, 37, x + 2, 47, p.dark());
        }
        for (int i = 0; i < w / 5; i++) {
            int x = rand.nextInt(w);
            int y = rand.between(35, 53);
            s.set(x, y, p.accent());
            if (rand.chance(0.25)) {
                Dither.bitmap(s, x, y, p.glow(), FLARE);
            }
        }
        if (!focal(s, Focal.MOON, moon, 18, p, emblem)) {
            Dither.disc(s, moon + 4, 15, 9, p.mid());
        }
    }

    /** 法阵 — rune rings and pentagram over a stepped altar, glowing candles and drifting sparks. */
    static void arcane(PixelSink sink, int x0, int y0, int w, Palette p, DecorRandom rand, String[] emblem) {
        PixelSink s = new OffsetSink(sink, x0, y0);
        int cx = w / 2;
        int cy = 25;
        s.fill(0, 0, w, HEIGHT, p.dark());
        stars(s, 0, 0, w, p, rand, 64, 46);
        for (int i = 0; i < 3; i++) {
            s.fill(cx - 27 - i * 7, 49 + i * 3, cx + 28 + i * 7, 50 + i * 3, p.light());
        }
        for (int side : new int[] {-1, 1}) {
            // Pointed windows set back from the candles. 烛台后方的尖拱窗。
            for (int d = 41; d < w / 2 + 11; d += 28) {
                int centre = cx + d * side;
                for (int dx = -10; dx <= 10; dx++) {
                    int x = centre + dx;
                    int top = 3 + Math.abs(dx) + dx * dx / 15;
                    s.fill(x, top, x + 1, 45, dx % 7 == 0 ? p.deep() : p.mid());
                    s.set(x, top, p.light());
                }
                s.fill(centre - 10, 20, centre + 11, 21, p.dark());
                Dither.ring(s, centre, 14, 4, p.light());
            }
            for (int d = 34; d < w / 2 - 1; d += 14) {
                int x = cx + d * side;
                int y = rand.between(29, 40);
                s.fill(x - 2, y, x + 3, 47, p.dark());
                s.fill(x - 1, y + 1, x + 1, 47, p.light());
                s.fill(x - 3, 46, x + 4, 47, p.accent());
                Dither.discDithered(s, x, y - 4, 5, p.accent(), 2);
                Dither.disc(s, x, y - 3, 1, p.accent());
                s.fill(x, y - 6, x + 1, y - 1, p.paper());
            }
        }
        Dither.ring(s, cx, cy, 24, p.light());
        Dither.ring(s, cx, cy, 20, p.light());
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            int inner = i % 6 == 0 ? 18 : 22;
            Dither.line(s, cx + Math.cos(a) * 24, cy + Math.sin(a) * 24, cx + Math.cos(a) * inner,
                    cy + Math.sin(a) * inner, p.glow());
        }
        for (int i = 0; i < 5; i++) {
            double a = -Math.PI / 2 + i * 2 * Math.PI / 5;
            double b = a + 4 * Math.PI / 5;
            Dither.line(s, cx + Math.cos(a) * 20, cy + Math.sin(a) * 20, cx + Math.cos(b) * 20,
                    cy + Math.sin(b) * 20, p.accent());
        }
        for (int i = 0; i < w / 4; i++) {
            int x = rand.nextInt(w);
            int y = rand.nextInt(45);
            if (Math.abs(x - cx) > 26) {
                s.set(x, y, rand.chance(0.5) ? p.accent() : p.glow());
            }
        }
        if (!focal(s, Focal.PLAIN, cx, cy, p, emblem)) {
            Dither.ring(s, cx, cy, 9, p.deep());
            Dither.ring(s, cx, cy, 5, p.deep());
        }
    }
}
