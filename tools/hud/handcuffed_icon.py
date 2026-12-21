#!/usr/bin/env python3
"""Draw the white handcuffed moodle with the specter icon's 128 px coverage mask.
用幽灵图标的 128 像素覆盖率蒙版绘制白色手铐状态图标。
"""

from math import cos, radians, sin
from pathlib import Path
import sys

from specter_fear_icon import contour, png, rasterize


def cuff():
    rim = contour(
        (16, -24),
        (24, -19, 29, -10, 29, 0),
        (29, 16, 16, 29, 0, 29),
        (-16, 29, -29, 16, -29, 0),
        (-29, -10, -24, -19, -16, -24),
        (-16, -24, -16, -35, -16, -35),
        (-16, -37, -14, -39, -12, -39),
        (-12, -39, -5.5, -39, -5.5, -39),
        (-5.5, -39, -5.5, -54, -5.5, -54),
        (-5.5, -54, 5.5, -54, 5.5, -54),
        (5.5, -54, 5.5, -39, 5.5, -39),
        (5.5, -39, 12, -39, 12, -39),
        (14, -39, 16, -37, 16, -35),
        (16, -35, 16, -24, 16, -24),
    )
    opening = contour(
        (0, -16),
        (10, -16, 18, -11, 18, 0),
        (18, 10, 10, 18, 0, 18),
        (-10, 18, -18, 10, -18, 0),
        (-18, -11, -10, -16, 0, -16),
    )
    keyhole = contour(
        (-3, -25),
        (-9, -27, -6, -35, 0, -35),
        (6, -35, 9, -27, 3, -25),
        (3, -25, 4, -21, 4, -21),
        (4, -21, -4, -21, -4, -21),
        (-4, -21, -3, -25, -3, -25),
    )
    return rim, opening, keyhole


def chain():
    link = contour(
        (13, 23),
        (7, 29, 7, 37, 13, 43),
        (19, 49, 27, 49, 33, 43),
        (33, 43, 43, 33, 43, 33),
        (49, 27, 49, 19, 43, 13),
        (37, 7, 29, 7, 23, 13),
        (23, 13, 13, 23, 13, 23),
    )
    opening = contour(
        (20, 29),
        (15, 34, 22, 41, 27, 36),
        (27, 36, 36, 27, 36, 27),
        (41, 22, 34, 15, 29, 20),
        (29, 20, 20, 29, 20, 29),
    )
    return link, opening


def handcuffed():
    angle = radians(13)
    c, s = cos(angle), sin(angle)
    lower = [[(34 + c*x + s*y, 94 - s*x + c*y) for x, y in path] for path in cuff()]
    upper = [[(y, x) for x, y in path] for path in lower]
    # Overlapping contours would punch holes at the joints under even-odd filling.
    # 奇偶填充会在重叠的连接处挖孔，因此分层绘制。
    return bytes(map(max, rasterize(lower + upper), rasterize(chain())))


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: handcuffed_icon.py <mob_effect texture folder>")
    (Path(sys.argv[1]) / "handcuffed.png").write_bytes(png(handcuffed()))
