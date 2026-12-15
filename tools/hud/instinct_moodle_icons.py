#!/usr/bin/env python3
"""Draw the icons of the two instinct moodles (owner 2026-12-13): an eye for sparkdlc:instinct and the same eye
struck through for sparkdlc:instinct_blocked. White on transparent at 128x128, like the other hand-drawn effect
icons, drawn 4x larger and scaled down. Needs Pillow. Usage: instinct_moodle_icons.py <mob_effect texture folder>
(src/main/resources/assets/sparkdlc/textures/mob_effect).

绘制两个本能 moodle 的图标（所有者 2026-12-13）：sparkdlc:instinct 为一只眼睛，sparkdlc:instinct_blocked 为被划掉的同一只眼睛。
与其他手绘效果图标一样为透明底白色、128x128，先按 4 倍尺寸绘制再缩小。需要 Pillow。用法：instinct_moodle_icons.py <mob_effect 贴图目录>
（src/main/resources/assets/sparkdlc/textures/mob_effect）。
"""
import sys

from PIL import Image, ImageDraw, ImageChops
out = sys.argv[1]
S = 512  # 4x supersampled 128 px icon

def eye_mask():
    m = Image.new('L', (S, S), 0)
    d = ImageDraw.Draw(m)
    # almond: intersection of two big circles
    r = 300
    cx, cy = S // 2, S // 2
    off = 150
    a = Image.new('L', (S, S), 0); ImageDraw.Draw(a).ellipse((cx - r, cy - off - r + 0, cx + r, cy - off + r), fill=255)
    b = Image.new('L', (S, S), 0); ImageDraw.Draw(b).ellipse((cx - r, cy + off - r, cx + r, cy + off + r), fill=255)
    outer = ImageChops.multiply(a, b)
    # hollow it: shrink by drawing a smaller almond
    r2, off2 = 300 - 62, 150 + 10
    a2 = Image.new('L', (S, S), 0); ImageDraw.Draw(a2).ellipse((cx - r2, cy - off2 - r2, cx + r2, cy - off2 + r2), fill=255)
    b2 = Image.new('L', (S, S), 0); ImageDraw.Draw(b2).ellipse((cx - r2, cy + off2 - r2, cx + r2, cy + off2 + r2), fill=255)
    inner = ImageChops.multiply(a2, b2)
    m = ImageChops.subtract(outer, inner)
    d = ImageDraw.Draw(m)
    # iris ring and pupil
    d.ellipse((cx - 104, cy - 104, cx + 104, cy + 104), fill=255)
    d.ellipse((cx - 58, cy - 58, cx + 58, cy + 58), fill=0)
    d.ellipse((cx - 34, cy - 34, cx + 34, cy + 34), fill=255)
    return m

def save(mask, name):
    small = mask.resize((128, 128), Image.LANCZOS)
    img = Image.new('RGBA', (128, 128), (255, 255, 255, 0))
    img.putalpha(small)
    img.save(f"{out}/{name}.png")

eye = eye_mask()
save(eye, 'instinct')

blocked = eye.copy()
d = ImageDraw.Draw(blocked)
p0, p1 = (96, 96), (S - 96, S - 96)
# clear a gap around the slash, then draw the slash
d.line([p0, p1], fill=0, width=130)
d.line([p0, p1], fill=255, width=60)
for p in (p0, p1):
    d.ellipse((p[0] - 30, p[1] - 30, p[0] + 30, p[1] + 30), fill=255)
save(blocked, 'instinct_blocked')
