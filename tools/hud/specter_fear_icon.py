#!/usr/bin/env python3
"""Draw specter_fear.png in the mob effect texture folder given on the command line."""

from math import ceil
from pathlib import Path
from struct import pack
import sys
import zlib


SIZE = 128
SAMPLES = 8


def contour(start, *curves):
    """Flatten a sequence of cubic Bezier curves into a closed contour."""
    points = [start]
    for ax, ay, bx, by, cx, cy in curves:
        x, y = points[-1]
        for step in range(1, 49):
            t = step / 48
            u = 1 - t
            points.append((
                u**3*x + 3*u*u*t*ax + 3*u*t*t*bx + t**3*cx,
                u**3*y + 3*u*u*t*ay + 3*u*t*t*by + t**3*cy,
            ))
    return points


def rasterize(paths):
    """Fill by even-odd parity, then average subpixel coverage for each alpha."""
    width = SIZE * SAMPLES
    crossings = [[] for _ in range(width)]
    for path in paths:
        for (x0, y0), (x1, y1) in zip(path, path[1:]):
            if y0 == y1:
                continue
            if y0 > y1:
                x0, y0, x1, y1 = x1, y1, x0, y0
            first = max(0, ceil(y0 * SAMPLES - 0.5))
            stop = min(width, ceil(y1 * SAMPLES - 0.5))
            slope = (x1 - x0) / (y1 - y0)
            for row in range(first, stop):
                x = x0 * SAMPLES + (row + 0.5 - y0 * SAMPLES) * slope
                crossings[row].append(min(width, max(0, ceil(x - 0.5))))

    counts = [0] * (SIZE * SIZE)
    for row, xs in enumerate(crossings):
        xs.sort()
        offset = row // SAMPLES * SIZE
        for left, right in zip(xs[::2], xs[1::2]):
            for col in range(left, right):
                counts[offset + col // SAMPLES] += 1
    area = SAMPLES**2
    return bytes((count * 255 + area // 2) // area for count in counts)


def chunk(tag, data):
    return pack(">I", len(data)) + tag + data + pack(">I", zlib.crc32(tag + data))


def png(alpha):
    pixels = bytearray(b'\xff' * (4 * SIZE * SIZE))
    pixels[3::4] = alpha
    stride = 4 * SIZE
    rows = b''.join(b'\0' + pixels[i:i+stride] for i in range(0, len(pixels), stride))
    header = pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', header)
            + chunk(b'IDAT', zlib.compress(rows, 9)) + chunk(b'IEND', b''))


def specter():
    # The central tail curls slightly to the right below the open mouth.
    shroud = contour(
        (64, 2),
        (33, 2, 17, 25, 17, 55),
        (17, 78, 26, 89, 20, 108),
        (32, 112, 37, 93, 43, 99),
        (49, 103, 46, 120, 68, 126),
        (64, 114, 79, 94, 86, 99),
        (91, 101, 92, 113, 105, 111),
        (101, 92, 111, 83, 111, 55),
        (111, 25, 95, 2, 64, 2),
    )
    left_eye = contour(
        (57, 17),
        (62, 38, 47, 52, 33, 46),
        (20, 34, 45, 30, 57, 17),
    )
    right_eye = [(SIZE - x, y) for x, y in left_eye]
    mouth = contour(
        (64, 52),
        (41, 52, 47, 93, 64, 93),
        (81, 93, 87, 52, 64, 52),
    )
    return shroud, left_eye, right_eye, mouth


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: specter_fear_icon.py <mob_effect texture folder>")
    (Path(sys.argv[1]) / "specter_fear.png").write_bytes(png(rasterize(specter())))
