#!/usr/bin/env python3
"""Draw the status-effect badge sprites of the left-middle effect column (client.hud.moodle).

The badges follow the moodles of Casualties: Unknown: a round frame for harmful effects, a rounded square for the
others, a two-tone bevelled rim, and a fill whose colour deepens with the tier (1..4). Every sprite is 24x24, one
texture pixel per GUI pixel, so the 18x18 vanilla effect sprite sits 3 px inside it.
Writes textures/gui/sprites/hud/moodle/{round,square}_{harmful,beneficial,neutral}_{1..4}.png and
{round,square}_rim.png under src/client/resources/assets/sparkdlc. Deterministic: rerunning gives the same bytes.

绘制左侧中部状态效果列（client.hud.moodle）的徽章贴图。徽章仿照 Casualties: Unknown 的 moodle：有害效果为圆形，其余为圆角方形，
双色斜面描边，底色随档位（1..4）加深。每张贴图 24x24，一个贴图像素对应一个 GUI 像素，原版 18x18 效果图标位于其内 3 像素处。
结果确定：重复运行得到相同字节。
"""
import os
import random
import struct
import sys
import zlib

SIZE = 24
CENTER = (SIZE - 1) / 2  # pixel centres, like the 20 px originals / 像素中心，与 20 像素原图一致
WHITE = (0xFF, 0xFF, 0xFF)
GREY = (0xDA, 0xDA, 0xDA)

# Fill colours per family and tier: (top edge, top half, bottom half, bottom edge).
# 各类别与档位的填充色：（上沿、上半、下半、下沿）。
FAMILIES = {
    # Casualties: Unknown's negative moodles: black, dark red, red, bright noisy red.
    # Casualties: Unknown 的负面 moodle：黑、暗红、红、带噪点的亮红。
    "harmful": [
        (0x0C0C0C, 0x171717, 0x1E1E1E, 0x282828),
        (0x581C1C, 0x632727, 0x6A2E2E, 0x743838),
        (0x8B1313, 0x961E1E, 0x9D2525, 0xA72F2F),
        (0xA20303, 0xB41313, 0xC01A1A, 0xD02626),
    ],
    # Its positive moodles: dark green to bright teal. / 正面 moodle：深绿到亮青绿。
    "beneficial": [
        (0x162816, 0x1C331C, 0x213D21, 0x2B4F2B),
        (0x336A33, 0x397539, 0x3E7F3E, 0x489148),
        (0x3AA23A, 0x40AD40, 0x45B745, 0x4FC94F),
        (0x0ABE92, 0x10C998, 0x15D39D, 0x1FE5A7),
    ],
    # Minecraft's neutral category has no moodle counterpart: a steel blue of the same steps.
    # 原版的中性类别在 moodle 里没有对应：用同样阶梯的钢蓝色。
    "neutral": [
        (0x141C28, 0x1A2432, 0x1F2A3A, 0x29374B),
        (0x213B5F, 0x27446A, 0x2C4C73, 0x355A85),
        (0x2A5E9B, 0x3068A6, 0x3570B0, 0x3F80C3),
        (0x2F88CB, 0x3793D6, 0x3D9BE0, 0x4AAAF0),
    ],
}


def rgb(value):
    return (value >> 16) & 0xFF, (value >> 8) & 0xFF, value & 0xFF


def in_round(x, y, inset):
    r = SIZE / 2 - inset
    return (x - CENTER) ** 2 + (y - CENTER) ** 2 <= r * r


def in_square(x, y, inset):
    # Rounded rectangle, corner radius 4 at the outside. / 圆角矩形，外缘圆角半径 4。
    half = SIZE / 2 - inset
    radius = max(4 - inset, 0.5)
    qx = abs(x - CENTER) - (half - radius)
    qy = abs(y - CENTER) - (half - radius)
    outside = (max(qx, 0) ** 2 + max(qy, 0) ** 2) ** 0.5
    return outside + min(max(qx, qy), 0) <= radius


def layers(shape):
    """Per pixel: 'outer', 'inner' (rim rings), 'edge' (first fill ring), 'fill', or None. / 每个像素所属的层。"""
    inside = in_round if shape == "round" else in_square
    grid = []
    for y in range(SIZE):
        row = []
        for x in range(SIZE):
            if not inside(x, y, 0):
                row.append(None)
            elif not inside(x, y, 1):
                row.append("outer")
            elif not inside(x, y, 2):
                row.append("inner")
            elif not inside(x, y, 3):
                row.append("edge")
            else:
                row.append("fill")
        grid.append(row)
    return grid


def lower_half(shape, x, y):
    dx = (x - CENTER) / 1.2
    dy = (y - CENTER) / 1.2
    if shape == "round":
        # The bowl-shaped light lower half of the round moodles. / 圆形 moodle 碗状的浅色下半部。
        return dy >= -1.6 + dx * dx / 40
    return dy >= -0.5


def rim(shape):
    grid = layers(shape)
    pixels = []
    for y in range(SIZE):
        for x in range(SIZE):
            part = grid[y][x]
            if part in ("outer", "inner"):
                top = y < CENTER
                colour = (WHITE if top else GREY) if part == "outer" else (GREY if top else WHITE)
                pixels.append(colour + (0xFF,))
            else:
                pixels.append((0, 0, 0, 0))
    return pixels


def fill(shape, family, tier):
    edge_top, top, bottom, edge_bottom = (rgb(c) for c in FAMILIES[family][tier - 1])
    noise = random.Random(f"{shape}-{family}-{tier}")
    grid = layers(shape)
    pixels = []
    for y in range(SIZE):
        for x in range(SIZE):
            part = grid[y][x]
            if part is None:
                pixels.append((0, 0, 0, 0))
                continue
            # The rim covers outer and inner; fill under it too so no seam shows. / 描边覆盖外圈与内圈；其下同样填色以免露缝。
            dy = y - CENTER
            if part == "edge" and dy <= -3:
                colour = edge_top
            elif part == "edge" and dy >= 3:
                colour = edge_bottom
            else:
                colour = bottom if lower_half(shape, x, y) else top
            if family == "harmful" and tier == 4:
                # The worst negative moodle is grainy. / 最严重的负面 moodle 带颗粒感。
                jitter = noise.randint(-14, 14)
                colour = tuple(max(0, min(255, c + jitter * (1 if i == 0 else 0.35))) for i, c in enumerate(colour))
                colour = tuple(int(c) for c in colour)
            pixels.append(colour + (0xFF,))
    return pixels


def write_png(path, pixels):
    raw = b"".join(b"\x00" + bytes(v for px in pixels[y * SIZE:(y + 1) * SIZE] for v in px) for y in range(SIZE))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    with open(path, "wb") as out:
        out.write(png)


def main():
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
    target = os.path.join(root, "src/client/resources/assets/sparkdlc/textures/gui/sprites/hud/moodle")
    if len(sys.argv) > 1:
        target = sys.argv[1]
    os.makedirs(target, exist_ok=True)
    for shape in ("round", "square"):
        write_png(os.path.join(target, f"{shape}_rim.png"), rim(shape))
        for family in FAMILIES:
            for tier in range(1, 5):
                write_png(os.path.join(target, f"{shape}_{family}_{tier}.png"), fill(shape, family, tier))


if __name__ == "__main__":
    main()
