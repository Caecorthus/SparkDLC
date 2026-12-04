#!/usr/bin/env python3
"""Draw the body-condition status-effect icons of health mode as vanilla-style 18x18 pixel art.

Owner 2026-12-04: the icons are to look like Minecraft's own effect icons (textures/mob_effect, 18x18), not flat
pictograms. Each icon is built from shapes of a few materials; every material is shaded the way vanilla shades its
effect icons: an outline ring that is darker on the bottom and right than on the top and left, a second ring of
shade, the main colour, and a few hand-placed highlight pixels. Writes
src/main/resources/assets/sparkdlc/textures/mob_effect/<id>.png. Deterministic: rerunning gives the same bytes.

以原版风格的 18x18 像素画绘制血量模式伤病状态效果图标。所有者 2026-12-04：图标要像 Minecraft 自己的效果图标
（textures/mob_effect，18x18），而不是扁平的简笔图形。每个图标由几种材质的形状组成；每种材质按原版效果图标的方式上色：
外轮廓一圈（下侧与右侧比上侧与左侧更暗）、第二圈阴影、主色，以及少量手工放置的高光像素。输出到
src/main/resources/assets/sparkdlc/textures/mob_effect/<id>.png。结果确定：重复运行得到相同字节。

Usage / 用法: python3 tools/hud/condition_icons.py [output directory / 输出目录]
"""
import math
import os
import struct
import sys
import zlib

SIZE = 18


def rgb(value):
    return (value >> 16) & 0xFF, (value >> 8) & 0xFF, value & 0xFF


class Material:
    """How one material is coloured. / 一种材质的配色。

    outline_light / outline_dark: the outer ring facing up-left / down-right (vanilla: two dark tones of the hue).
    shade_light / shade_dark: the second ring facing up-left / down-right. main: the body. highlight: hand-placed.
    against: what the outline is drawn against: "empty" (only the transparent outside) or "all" (also every other
    material, for a part drawn over another one). outline=False: no rings, the main colour only. halo: the shape is a
    thin line in the main colour and its outline goes around it, on the transparent pixels next to it.
    outline_light / outline_dark：朝左上 / 右下的外圈（原版：同色相的两种暗色）。shade_light / shade_dark：朝左上 / 右下的第二圈。
    main：主体。highlight：手工放置的高光。against：轮廓相对于什么绘制："empty"（只对透明外部）或 "all"（也对其他材质，用于叠在
    另一部分之上的部件）。outline=False：没有外圈，只有主色。halo：形状是主色的细线，其轮廓画在它外侧相邻的透明像素上。
    """

    def __init__(self, outline_light, outline_dark, shade_light, shade_dark, main, highlight, against="empty",
                 outline=True, halo=False):
        self.outline_light = rgb(outline_light)
        self.outline_dark = rgb(outline_dark)
        self.shade_light = rgb(shade_light)
        self.shade_dark = rgb(shade_dark)
        self.main = rgb(main)
        self.highlight = rgb(highlight)
        self.against = against
        self.outline = outline and not halo
        self.halo = halo


# Palettes. Outlines are dark tones of the material's own hue, as in vanilla; never plain black.
# 调色板。轮廓是材质自身色相的暗色，与原版一致；从不用纯黑。
BLOOD = Material(0x5E0A0C, 0x320405, 0xB0141C, 0x86080E, 0xD21C24, 0xFF7A72)
POOL = Material(0x5E0A0C, 0x320405, 0x9E1018, 0x70060B, 0xB8121A, 0xF0504C)
BURST = Material(0x8A3206, 0x561C02, 0xF0841C, 0xC85A10, 0xFFA02C, 0xFFF0A0)
BURST_CORE = Material(0, 0, 0xFFE070, 0xFFD040, 0xFFF4B0, 0xFFFFFF, outline=False)
STEEL = Material(0x4A4268, 0x262040, 0xDCD6F2, 0xDCD6F2, 0xDCD6F2, 0xFFFFFF, halo=True)
ECHO = Material(0, 0, 0x8C84B0, 0x8C84B0, 0x8C84B0, 0x8C84B0, outline=False)
RED_DOT = Material(0x5E0A0C, 0x320405, 0xFF3030, 0xFF3030, 0xFF3030, 0xFF9090, halo=True)
FACE = Material(0x3A3058, 0x221A38, 0xB4ACD4, 0x8C82B0, 0xCCC6E6, 0xF2F0FF)
EYE_WHITE = Material(0, 0, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, outline=False)
DARK = Material(0, 0, 0x1A1424, 0x1A1424, 0x1A1424, 0x1A1424, outline=False)
MOUTH = Material(0, 0, 0x2A0E1C, 0x2A0E1C, 0x2A0E1C, 0x5A1A30, outline=False)
SWEAT = Material(0x1C4A78, 0x10304E, 0x7CC4F4, 0x4E9AD4, 0x9AD8FF, 0xE8F8FF, against="all")
SCLERA = Material(0x4A0610, 0x28020A, 0xA8121E, 0x7E0A14, 0xC81E28, 0xF06060)
IRIS = Material(0x5A2400, 0x3A1400, 0xFFB820, 0xE08A10, 0xFFD040, 0xFFF4B0)
SLIT = Material(0, 0, 0x140204, 0x140204, 0x140204, 0x140204, outline=False)
BLADE = Material(0x2E2E3A, 0x18181F, 0xD8D8E0, 0x9C9CA8, 0xE8E8F0, 0xFFFFFF)
GOLD = Material(0x6A4A08, 0x3E2A02, 0xF0C030, 0xC89418, 0xFFD848, 0xFFF6B0)
GRIP = Material(0x3A2410, 0x221404, 0x8A5A2C, 0x6A4220, 0x9C6A36, 0xC08C50)
WATER = Material(0x123E6E, 0x0A2444, 0x3A8EDC, 0x2668B4, 0x4AA2F0, 0xC8ECFF, against="all")
CAPSULE_BLUE = Material(0x1E4A6E, 0x102E48, 0x6CB4E4, 0x4A8CC0, 0x84CCF8, 0xE0F6FF, against="all")
CAPSULE_WHITE = Material(0x4A5466, 0x2C3440, 0xE0E6EE, 0xB4BCC8, 0xF4F8FC, 0xFFFFFF, against="all")
BOLT = Material(0x8A4A04, 0x5A2C00, 0xFFC830, 0xE8901C, 0xFFE860, 0xFFFFE0)
BONE = Material(0x5E5644, 0x3A3428, 0xDCD4B4, 0xB4AA88, 0xF2ECD4, 0xFFFFFF)


class Icon:
    """An 18x18 grid of materials, shaded at the end. / 18x18 的材质格，最后统一上色。"""

    def __init__(self):
        self.grid = [[None] * SIZE for _ in range(SIZE)]
        self.highlights = []
        self.overrides = {}
        self.below = {}

    def put(self, material, x, y):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.grid[y][x] = material

    def erase(self, x, y):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.grid[y][x] = None

    def shape(self, material, inside):
        """Fills every pixel whose centre is inside. / 填充中心落在形状内的每个像素。"""
        for y in range(SIZE):
            for x in range(SIZE):
                if inside(x + 0.5, y + 0.5):
                    self.grid[y][x] = material

    def rows(self, material, top, left, art):
        """Stamps an ASCII picture: '#' is the material, '.' is left alone. / 盖印 ASCII 图：'#' 为材质，'.' 不动。"""
        for dy, line in enumerate(art):
            for dx, ch in enumerate(line):
                if ch == "#":
                    self.put(material, left + dx, top + dy)
                elif ch == "-":
                    self.erase(left + dx, top + dy)

    def behind(self, material, x, y):
        """A pixel that shows only where nothing else is drawn. / 只在没有其他内容处显示的像素。"""
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.below[(x, y)] = material

    def light(self, *points):
        self.highlights.extend(points)

    def paint(self):
        def differs(material, x, y):
            if not (0 <= x < SIZE and 0 <= y < SIZE):
                return True
            other = self.grid[y][x]
            if other is None:
                return True
            return material.against == "all" and other is not material

        ring = [[None] * SIZE for _ in range(SIZE)]
        for y in range(SIZE):
            for x in range(SIZE):
                m = self.grid[y][x]
                if m is None or not m.outline:
                    continue
                if differs(m, x, y + 1) or differs(m, x + 1, y):
                    ring[y][x] = "dark"
                elif differs(m, x, y - 1) or differs(m, x - 1, y):
                    ring[y][x] = "light"
        pixels = []
        for y in range(SIZE):
            row = []
            for x in range(SIZE):
                m = self.grid[y][x]
                if m is None:
                    row.append((0, 0, 0, 0))
                    continue
                if ring[y][x] == "dark":
                    colour = m.outline_dark
                elif ring[y][x] == "light":
                    colour = m.outline_light
                else:
                    def outlined(nx, ny):
                        return (0 <= nx < SIZE and 0 <= ny < SIZE and self.grid[ny][nx] is m
                                and ring[ny][nx] is not None)
                    if m.outline and (outlined(x, y + 1) or outlined(x + 1, y)):
                        colour = m.shade_dark
                    elif m.outline and (outlined(x, y - 1) or outlined(x - 1, y)):
                        colour = m.shade_light
                    else:
                        colour = m.main
                row.append(colour + (255,))
            pixels.append(row)
        for y in range(SIZE):
            for x in range(SIZE):
                if self.grid[y][x] is not None:
                    continue
                for nx, ny, side in ((x, y - 1, "dark"), (x - 1, y, "dark"), (x, y + 1, "light"), (x + 1, y, "light")):
                    if 0 <= nx < SIZE and 0 <= ny < SIZE and self.grid[ny][nx] is not None and self.grid[ny][nx].halo:
                        m = self.grid[ny][nx]
                        pixels[y][x] = (m.outline_dark if side == "dark" else m.outline_light) + (255,)
                        break
        for x, y in self.highlights:
            m = self.grid[y][x]
            if m is not None:
                pixels[y][x] = m.highlight + (255,)
        for (x, y), material in self.below.items():
            if pixels[y][x][3] == 0:
                pixels[y][x] = material.main + (255,)
        for (x, y), colour in self.overrides.items():
            pixels[y][x] = rgb(colour) + (255,)
        return pixels


# Shapes in pixel units, (0, 0) the top-left corner of the icon. / 以像素为单位的形状，(0, 0) 为图标左上角。
def circle(cx, cy, r):
    return lambda x, y: (x - cx) ** 2 + (y - cy) ** 2 <= r * r


def ellipse(cx, cy, rx, ry):
    return lambda x, y: ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1.0


def capsule(x1, y1, x2, y2, r):
    def inside(x, y):
        dx, dy = x2 - x1, y2 - y1
        t = max(0.0, min(1.0, ((x - x1) * dx + (y - y1) * dy) / (dx * dx + dy * dy)))
        px, py = x1 + t * dx, y1 + t * dy
        return (x - px) ** 2 + (y - py) ** 2 <= r * r
    return inside


def polygon(points):
    def inside(x, y):
        result = False
        j = len(points) - 1
        for i in range(len(points)):
            xi, yi = points[i]
            xj, yj = points[j]
            if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi:
                result = not result
            j = i
        return result
    return inside


def union(*shapes):
    return lambda x, y: any(s(x, y) for s in shapes)


def drop(icon, material, cx, top, width, height):
    """A blood drop: a pointed top over a round bottom. / 血滴：尖顶加圆底。"""
    r = width / 2 - 0.05  # just under half, so the widest row has no lone pixel / 略小于一半，最宽一行不会多出单个像素
    cy = top + height - width / 2
    d = cy - top
    sin_a = math.sqrt(max(0.0, 1 - (r / d) ** 2))
    tx, ty = r * sin_a, cy - r * (r / d)
    icon.shape(material, union(circle(cx, cy, r), polygon([(cx, top), (cx + tx, ty), (cx, cy), (cx - tx, ty)])))


# ---------------------------------------------------------------- icons / 图标

def minor_bleeding():
    # One drop. / 一滴血。
    icon = Icon()
    drop(icon, BLOOD, 9.0, 1.0, 11.0, 16.0)
    icon.light((5, 10), (5, 11), (6, 9), (6, 12))
    return icon


def moderate_bleeding():
    # Two drops. / 两滴血。
    icon = Icon()
    drop(icon, BLOOD, 6.0, 3.5, 9.0, 13.5)
    drop(icon, BLOOD, 13.5, 1.0, 7.0, 10.0)
    icon.light((3, 11), (3, 12), (4, 10), (11, 6), (11, 7))
    return icon


def heavy_bleeding():
    # Three drops. / 三滴血。
    icon = Icon()
    drop(icon, BLOOD, 4.5, 0.5, 7.0, 10.0)
    drop(icon, BLOOD, 13.5, 0.5, 7.0, 10.0)
    drop(icon, BLOOD, 9.0, 7.5, 7.0, 10.0)
    icon.light((2, 5), (2, 6), (11, 5), (11, 6), (7, 12), (7, 13))
    return icon


def catastrophic_bleeding():
    # A drop falling into a pool of blood. / 一滴血落进血泊。
    icon = Icon()
    icon.shape(POOL, ellipse(9.0, 14.6, 8.7, 3.0))
    drop(icon, BLOOD, 9.0, 0.0, 9.0, 11.0)
    icon.light((5, 6), (5, 7), (6, 5), (4, 14), (5, 13), (6, 13))
    return icon


def pain():
    # A jagged burst of pain. / 锯齿状的疼痛爆裂。
    icon = Icon()
    points = []
    outer = [8.9, 7.2, 8.7, 7.0, 8.9, 7.2, 8.7, 7.0]
    for i in range(16):
        angle = math.radians(i * 22.5 - 90 + 6)
        radius = outer[i // 2] if i % 2 == 0 else 3.9
        points.append((9.0 + radius * math.cos(angle), 9.0 + radius * math.sin(angle)))
    icon.shape(BURST, polygon(points))
    icon.shape(BURST_CORE, circle(9.0, 9.0, 2.3))
    icon.light((7, 7), (6, 5))
    return icon


def tremor():
    # An aiming reticle shaking: a second, dimmer copy of it beside it. / 晃动的瞄准准星：旁边有一个较暗的重影。
    icon = Icon()
    ring = ["...#####...", ".##.....##.", ".#.......#.", "#.........#", "#.........#", "#.........#",
            "#.........#", "#.........#", ".#.......#.", ".##.....##.", "...#####..."]
    for dy, line in enumerate(ring):
        for dx, ch in enumerate(line):
            if ch == "#":
                icon.behind(ECHO, 3 + dx + 2, 3 + dy)
    icon.rows(STEEL, 3, 3, ring)
    icon.rows(STEEL, 1, 8, ["#", "#"])
    icon.rows(STEEL, 14, 8, ["#", "#"])
    icon.rows(STEEL, 8, 1, ["##"])
    icon.rows(STEEL, 8, 14, ["##"])
    icon.rows(RED_DOT, 8, 8, ["#"])
    return icon


def fear():
    # A pale, frightened face. / 一张惊恐苍白的脸。
    icon = Icon()
    icon.shape(FACE, circle(9.0, 9.4, 7.9))
    icon.rows(EYE_WHITE, 5, 4, ["###", "###", "###", "###"])
    icon.rows(EYE_WHITE, 5, 11, ["###", "###", "###", "###"])
    icon.rows(DARK, 6, 5, ["#", "#"])
    icon.rows(DARK, 6, 12, ["#", "#"])
    icon.rows(MOUTH, 11, 7, [".##.", "####", "####", ".##."])
    icon.rows(SWEAT, 1, 14, [".#.", "###", "###", ".#."])
    icon.light((4, 3), (3, 4), (15, 2))
    return icon


def bloodlust():
    # A bloodshot eye with a slit pupil. / 一只布满血色的竖瞳眼睛。
    icon = Icon()
    icon.rows(SCLERA, 4, 0, [".......####.......", "....##########....", "..##############..",
                             ".################.", "##################", "##################",
                             ".################.", "..##############..", "....##########....",
                             ".......####......."])
    icon.shape(IRIS, circle(9.0, 9.0, 3.9))
    icon.rows(SLIT, 6, 8, ["##", "##", "##", "##", "##", "##"])
    icon.light((7, 7), (4, 7), (12, 6))
    return icon


def last_stand():
    # A sword driven into the water at one's back. / 一把插进身后水中的剑。
    icon = Icon()
    icon.rows(GOLD, 0, 8, ["##", "##"])
    icon.rows(GRIP, 2, 8, ["##", "##"])
    icon.rows(GOLD, 4, 4, ["##########", ".########."])
    icon.rows(BLADE, 6, 7, ["####", "####", "####", "####", "####", "####", "####", "####", ".##."])
    for x in range(SIZE):
        top = 12 + round(1.1 * math.sin((x + 1.5) * 2 * math.pi / 9))
        for y in range(top, 17):
            icon.put(WATER, x, y)
    icon.light((8, 0), (5, 4), (8, 7), (8, 8), (8, 9), (2, 12), (11, 12))
    return icon


def sedation():
    # A capsule, half blue, half white. / 一粒半蓝半白的胶囊。
    icon = Icon()
    pill = capsule(4.5, 13.5, 13.5, 4.5, 3.6)
    icon.shape(CAPSULE_WHITE, pill)
    icon.shape(CAPSULE_BLUE, lambda x, y: pill(x, y) and x - y > 0.5)
    icon.light((3, 11), (4, 10), (11, 3), (10, 4))
    return icon


def vigor():
    # A lightning bolt: more stamina. / 一道闪电：更多体力。
    icon = Icon()
    icon.shape(BOLT, polygon([(7.6, 0.6), (14.8, 0.6), (10.8, 6.8), (15.8, 6.8), (5.4, 17.4), (4.0, 17.4),
                              (7.0, 10.4), (2.2, 10.4)]))
    icon.light((9, 2), (8, 3), (7, 5))
    return icon


def broken_bone():
    # A bone snapped in two. / 断成两截的骨头。
    icon = Icon()
    icon.shape(BONE, union(capsule(3.6, 14.4, 14.4, 3.6, 2.0), circle(1.9, 13.9, 1.9), circle(4.1, 16.1, 1.9),
                           circle(13.9, 1.9, 1.9), circle(16.1, 4.1, 1.9)))
    for y in range(SIZE):
        for x in range(SIZE):
            d = x - y
            if d == 0 or (d == 1 and (x + y) % 4 < 2) or (d == -1 and (x + y) % 4 >= 2):
                icon.erase(x, y)
    icon.light((2, 13), (3, 12), (13, 2), (12, 3))
    return icon


ICONS = {
    "minor_bleeding": minor_bleeding,
    "moderate_bleeding": moderate_bleeding,
    "heavy_bleeding": heavy_bleeding,
    "catastrophic_bleeding": catastrophic_bleeding,
    "pain": pain,
    "tremor": tremor,
    "fear": fear,
    "bloodlust": bloodlust,
    "last_stand": last_stand,
    "sedation": sedation,
    "vigor": vigor,
    "broken_bone": broken_bone,
}


def write_png(path, pixels):
    raw = b"".join(b"\x00" + bytes(c for px in row for c in px) for row in pixels)

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    with open(path, "wb") as out:
        out.write(b"\x89PNG\r\n\x1a\n")
        out.write(chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0)))
        out.write(chunk(b"IDAT", zlib.compress(raw, 9)))
        out.write(chunk(b"IEND", b""))


def main():
    root = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    target = os.path.join(root, "src/main/resources/assets/sparkdlc/textures/mob_effect")
    if len(sys.argv) > 1:
        target = sys.argv[1]
    os.makedirs(target, exist_ok=True)
    for name, build in ICONS.items():
        write_png(os.path.join(target, name + ".png"), build().paint())


if __name__ == "__main__":
    main()
