#!/usr/bin/env python3
"""Generate the lock's cutout sprites for HandcuffLockpickPaint. / 生成手铐锁面的镂空零件。"""

from pathlib import Path
from struct import pack
import sys
import zlib


W, H = 128, 96
pixels = [[0] * W for _ in range(H)]
INK = 0x090F15
STEEL = (0x202C37, 0x354451, 0x536674, 0x798E97, 0xADBDC0)
BRASS = (0x58311F, 0x965426, 0xD08B3E, 0xF7C269, 0xFFE5A2)
JADE = (0x1A4845, 0x267567, 0x4EA58A, 0x7ADAB0, 0xCBFFE0)
RUST = (0x56282A, 0x893732, 0xBE4D3B, 0xEB7958, 0xFFC7A0)


def rect(x, y, w, h, color):
    for row in range(y, y + h):
        pixels[row][x:x+w] = [color] * w


def bevel(x, y, w, h, colors):
    dark, shade, face, light, shine = colors
    rect(x, y, w, h, dark)
    rect(x + 1, y, w - 2, h - 1, shade)
    rect(x + 2, y, w - 5, h - 2, face)
    rect(x + 3, y, 3, h - 2, light)
    rect(x + w - 3, y, 1, h - 1, face)
    rect(x + 1, y, w - 2, 1, light)
    rect(x + 3, y, 4, 1, shine)


def tumbler(x, colors, raised=False):
    # An exposed coil, a flanged stem and the tapered shoe. / 外露弹簧、带凸缘的杆和锥形底座。
    y = 8 if raised else 16
    rect(x + 9, 0, 6, y, STEEL[0])
    rect(x + 10, 0, 1, y, STEEL[2])
    for j in range(2, y, 4):
        for i in range(12):
            rect(x + 6 + i, j - i // 4, 1, 2, STEEL[1])
            rect(x + 6 + i, j - i // 4, 1, 1, STEEL[3 if i < 5 else 2])
    bevel(x + 3, 0, 18, 3, STEEL)
    rect(x + 3, y - 1, 18, 4, INK)
    rect(x + 5, y, 14, 18, INK)
    for i in range(6):
        rect(x + 5 + i, y + 18 + i, 14 - 2*i, 1, INK)
        rect(x + 6 + i, y + 17 + i, 12 - 2*i, 1, colors[2 if i < 4 else 1])
    bevel(x + 6, y + 2, 12, 16, colors)
    bevel(x + 4, y, 16, 4, colors)
    bevel(x + 4, y + 14, 16, 4, colors)
    rect(x + 6, y + 4, 12, 1, colors[0])
    rect(x + 10, y + 6, 1, 3, colors[3])
    rect(x + 13, y + 11, 3, 1, colors[1])
    if raised:
        rect(x + 7, y + 5, 10, 8, colors[0])
        for i, height in enumerate([1, 2, 3, 2, 1, 0, -1]):
            rect(x + 9 + i, y + 8 + height, 1, 2, colors[4])


def pick():
    for y in range(13):
        half = y // 2
        rect(102 - half, y, 3 + 2*half, 1, INK)
        if y > 0:
            rect(103 - half, y, 1 + 2*half, 1, 0xFFFFF5)
            if half > 0:
                rect(104, y, half, 1, 0xA9CBDC)
    rect(97, 13, 13, 1, INK)
    rect(101, 12, 5, 18, INK)
    rect(102, 12, 3, 15, 0xF5FCFF)
    rect(104, 12, 1, 15, 0x99C2D7)
    rect(98, 25, 11, 7, INK)
    bevel(99, 26, 9, 5, BRASS)
    rect(98, 26, 11, 1, 0xFFEDAE)


def fitting(x, y, lamp=None):
    for i, inset in enumerate([3, 2, 1, 0, 0, 0, 0, 0, 0, 1, 2, 3]):
        rect(x + inset, y + i, 12 - 2*inset, 1, INK if i < 8 else STEEL[2])
    for i, inset in enumerate([2, 1, 0, 0, 0, 0, 1, 2]):
        color = STEEL[(4, 3, 3, 2, 2, 2, 1, 0)[i]] if lamp is None else lamp
        rect(x + 2 + inset, y + 2 + i, 8 - 2*inset, 1, color)
    for i in range(6):
        if lamp is None:
            rect(x + i + 3, y + 7 - i, 1, 2, INK)
        elif lamp == RUST[2]:
            for j in (i, 5 - i):
                rect(x + 3 + i, y + 3 + j, 1, 2, 0xFFFFDE)


def chain():
    for x, y in ((1, 51), (26, 48)):
        for i, cut in enumerate((5, 3, 2, 1, 1, 0, 0, 0, 0, 1, 1, 2, 3, 5)):
            rect(x + cut, y + i, 22 - cut*2, 1, INK)
            if 0 < i < 13:
                rect(x + cut + 1, y + i, 20 - cut*2, 1, STEEL[3 if i in (1, 9) else 2 if i < 11 else 1])
            if 4 <= i <= 9:
                gap = 2 if i in (4, 9) else 0
                rect(x + 4 + gap, y + i, 14 - gap*2, 1, INK if i in (4, 9) else 0)
        rect(x + 5, y + 1, 4, 1, STEEL[4])
    for x, y in ((16, 54), (39, 52)):
        rect(x, y, 16, 6, INK)
        bevel(x + 1, y + 1, 14, 4, STEEL)
    rect(47, 42, 9, 26, INK)
    bevel(48, 43, 8, 24, STEEL)
    for y in (44, 62):
        bevel(48, y, 8, 4, BRASS)
    for row in pixels[40:70]:
        row[56:112] = row[0:56][::-1]


def cuffs(x, open_cuff):
    for offset in (0, 14):
        for i, cut in enumerate([3, 1, 1, 0, 0, 0, 0, 1, 1, 3]):
            if open_cuff and offset and i < 5:
                rect(x + offset + cut, 75 + i, 2, 1, JADE[4])
                continue
            rect(x + offset + cut, 75 + i, 10 - 2*cut, 1, (JADE if open_cuff else BRASS)[4 if i < 5 else 2])
            if 2 <= i <= 7:
                hole = 1 if i in (2, 7) else 0
                rect(x + offset + 2 + hole, 75 + i, 6 - 2*hole, 1, 0)
    rect(x + 8, 79, 8, 2, STEEL[4])
    rect(x + 10, 80, 4, 1, STEEL[2])


def crest():
    for i in range(3):
        for x in (48 + i*4, 80):
            rect(x, 77 + i*3, 18 - i*4, 1, BRASS[2])
    for i in range(13):
        half = min(i, 12 - i)
        rect(73 - half, 74 + i, 2*half + 1, 1, BRASS[3 if i < 6 else 2])
    rect(72, 78, 3, 3, INK)
    rect(73, 81, 1, 2, INK)


def chunk(tag, data):
    return pack(">I", len(data)) + tag + data + pack(">I", zlib.crc32(tag + data))


def png():
    header = pack(">IIBBBBB", W, H, 8, 6, 0, 0, 0)
    rows = bytearray()
    for row in pixels:
        rows.append(0)
        for color in row:
            rows.extend(pack(">I", (color << 8 | 255) if color else 0))
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', header)
            + chunk(b'IDAT', zlib.compress(rows, 9)) + chunk(b'IEND', b''))


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: handcuff_lock.py <handcuffs texture folder>")
    for index, metal in enumerate((STEEL, BRASS, JADE, RUST)):
        tumbler(index * 24, metal, metal == JADE)
    pick()
    fitting(112, 0)
    fitting(112, 12, STEEL[0])
    fitting(112, 24, RUST[2])
    chain()
    cuffs(0, False)
    cuffs(24, True)
    crest()
    (Path(sys.argv[1]) / "lock.png").write_bytes(png())
