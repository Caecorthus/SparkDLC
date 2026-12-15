#!/usr/bin/env python3
"""Rebuild the self-select emote atlas and its review sheet with python3 tools/self_select_emotes.py."""

from pathlib import Path
import struct
import zlib


ROOT = Path(__file__).resolve().parents[1]
ATLAS = ROOT / "src/main/resources/assets/sparkdlc/textures/gui/self_select/emotes.png"
SHEET = ROOT / "build/self-select-art/emotes_sheet.png"
CELL, COLUMNS = 16, 4

# One character per pixel. Light comes from the upper left. Dots are transparent.
COLORS = {
    "#": "101C28", "n": "213649", "b": "496A86", "B": "83A6BF",  # night, uniform
    "W": "FFFDF4", "I": "F2F1E8", "T": "B6D5E4",               # gloves, enamel
    "H": "FFE8A3", "A": "FFC96A", "O": "EA883C",               # lamplight
    "L": "C6FFEB", "M": "75EAC1", "m": "2CA794",               # mint
    "P": "FFD0D9", "p": "FFA3B7", "R": "FF887A", "r": "D64959",  # blush, coral
    "D": "64D5FC", "d": "3685C3",                              # sweat
}
RGBA = {key: bytes.fromhex(rgb + "FF") for key, rgb in COLORS.items()}
RGBA["."] = bytes(4)

# Row-major by emote id. Keep this order in sync with the picker. / 按表情编号逐行排列，与选择器一致。
EMOTES = [
    ("let_me_pick", """
..H.........#...
H.H.......##W##.
.A...A...#W#W#W#
....A...##W#W#W#
..######IW#WWWW#
.#WHHHHA#IWWWWT#
#WHAAAAAA#IITT#.
#HAAAAAAAA#MMm#.
#A#W#A#W#A#mm#..
#A###A###A#AA#..
#R###A###R#AO#..
#ARAAAAARO#AO#..
.#AA###AAOAAO#..
.#OArrrAAOOO#...
..#OOOOOO###....
...######.......
"""),
    ("you_pick_first", """
........#.......
........#L#.....
........#LL#....
...######LMM#...
...#WLLLLMMMM#..
...#MMMMMMMMMm#.
...#mmmmmMMmm#..
....#####Mmm#...
....###.#mm#..#.
...#WWI###..##W#
.##TTTWWI###WWI#
#Mb#IITTIIWWIT#.
#LM#WWWWWWITT#..
#Mm#IIIIITT##...
###.##TTT##.....
......###.......
"""),
    ("thanks", """
....###..###....
...#WPR##PRR#...
..#WPRRRRRRRr#..
..#RRRRRRRRrr#..
...#RRRRRRrr#...
....#RRRRrr#....
.H...#RRrr#...H.
HAH..##rr##..HAH
.A...#WI#WI#..A.
.....#WI#II#....
.....#WI#II#....
....#WWI#IIT#...
...#WWIT#IITT#..
..#MMTT#.#TTMm#.
..#mMm#...#Mmm#.
...###.....###..
"""),
    ("agree", """
...##########...
..#WLLLLLLLLM#..
.#WLLMMMMMMMMm#.
#WLMMMMMMMM##Mm#
#LMMMMMMMM###Mm#
#LMMMMMMM###MMm#
#LMM##MM###MMMm#
#LMM######MMMMm#
#LMMM####MMMMMm#
#LMMMM##MMMMMMm#
#MMMMMMMMMMMMmm#
.#MMMMMMMMMMmm#.
..#MMMmmmmmmm#..
..#Mmm#######...
.#Mm##..........
.###............
"""),
    ("refuse", """
...##########...
..#WPPPPPPPPR#..
.#WPRRRRRRRRRr#.
#WPR##RRRR##RRr#
#PRR###RR###RRr#
#PRRR######RRRr#
#PRRRR####RRRRr#
#PRRR######RRRr#
#PRR###RR###RRr#
#PRR##RRRR##RRr#
#RRRRRRRRRRRRrr#
.#RRRRRRRRRRrr#.
..#RRRrrrrrrr#..
..#Rrr#######...
.#Rr##..........
.###............
"""),
    ("carry", """
......##........
.##..#WH#..##...
.#W##WHAA##H#...
.#AHHARRAAAO#...
.#HAAArrAAAO#...
.#OOOOOOOOOO#...
..##########..H.
.#WHHHAAAAAO#HAH
##############A.
#nnWn####nnWn#..
#nTnn#AA#nTnn#..
#####AAAA#####..
.#RAA##III#AO#..
.#OAAA####AO#...
..##OOOOOO##....
....######......
"""),
    ("support", """
....########....
...#WWWWWWII#...
..#WWWWrrIIIT#..
..#WWrrrrrrIT#..
..#WIrrrrrrIT#..
..#WIIIrrIIIT#..
.##MMMMMMMMmm##.
#LM##########Mm#
#M#HHHHAAAAAO#m#
#M#HA##AAAA#O#m#
#M#AA##AA##AO#m#
#m#RRAAAAAARO#m#
.##AA#AAA#AAO##.
..#OAA###AAOO#..
...##OOOOOO##...
.....######.....
"""),
    ("blend_in", """
..###......###..
.#TTBb#..#TTBb#.
#TBBBBb##TBBBBb#
#B#BB#b##B#BB#b#
#B#BB#b##B#BB#b#
#BBbbb####BBbbb#
.#bb##WHHA##bb#.
..##WHAAAAAO##..
.#B#AAAAAAAO#B#.
#TB#AW##W##A#TB#
#Bb#AWW#WW#O#Bb#
#bb##AAAAAA##bb#
.###LMMMMMMm###.
...#Mmmmmmmm#...
....#bbbbbn#....
.....######.....
"""),
    ("dead_weight", """
............#...
...........#D#..
...........#DD#.
..........#WDD#.
..........#WDdd#
.....######Ddd#.
...##WHHHHA###..
..#WHAAAAAAAO#..
..#HAAAAAAAAAO#.
.#AA###AA###AO#.
.#RRAAAAAAAARO#.
.#ARAA##A#AARO#.
#IIIO#AA#AAAOII#
#WITT#OOOO#TIIT#
.####.####.####.
................
"""),
    ("piggy", """
.####...........
#WPPp#....#####.
#Prrpp####pWPPp#
#PrPWWPPPPPprrp#
#pPWWPPPPPPPrpp#
.#PWPPPPPPPPpp#.
#WP##PPPPPP##Pp#
#PP##PPPPPP##Pp#
#PRRprrrrrrpRRp#
#PPrWPPPPPPprPp#
#PPrP##pp##prPp#
#pPrp##pp##prpp#
.#pprpppppprpp#.
..#pprrrrrrpp#..
...##pppppp##...
.....######.....
"""),
    ("newbie", """
.####.....####..
#WLLM#...#LLMm#.
.#LMMm###MMMmm#.
..##mmm#Mmm###..
....###m###.....
...#WHHHHAA#....
..#WHAAAAAAO#...
..#HA#AAAA#A#...
..#AA#AOOA#A#...
..#ARAOrrOAR#...
.#W#AAAOOAA#W#..
.#WW#AA#AA#WI#..
.#WWI##W##WIIT#.
..#WWWWIIIITT#..
...#WIIIIITT#...
....########....
"""),
    ("veteran", """
....########....
..##TBBBBBbb##..
.#TBBbb##bbbnn#.
.#Bbbn#HA#nbbn#.
.#bnnn#AO#nnnn#.
..#HHHAAAAAAO#..
..#bbbbbbbbbn#..
.##nnnnnnnnnn##.
.##AWIIAAIIAO##.
..#AA#AAAA#AO#..
..#AA#ARRA#AO#..
..#A##WIIW##O#..
.#W#WWW##III#I#.
.#WWWI#OO#IIIT#.
..#TT#AAAA#TT#..
...##.####.##...
"""),
]


def write_png(path, pixels):
    """8-bit RGBA, filter 0, no time or platform metadata."""
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))

    header = struct.pack(">IIBBBBB", len(pixels[0]), len(pixels), 8, 6, 0, 0, 0)
    scanlines = b"".join(b"\0" + b"".join(row) for row in pixels)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
                     + chunk(b"IDAT", zlib.compress(scanlines, 9)) + chunk(b"IEND", b""))


# Sheet lettering. Each byte is a column read from the low bit down, including descenders.
FONT = {
    "0": "3e5149453e", "1": "42417f4040", "2": "6251494946", "3": "2241494936",
    "4": "1814127f10", "5": "2745454539", "6": "3e49494932", "7": "0161110907",
    "8": "3649494936", "9": "264949493e", "×": "4428102844", "_": "4040404040",
    "a": "2054545478", "b": "7f44444438", "c": "3844444428", "d": "384444447f",
    "e": "3854545418", "f": "047e050501", "g": "18a4a4a47c", "h": "7f04040478",
    "i": "447d40", "k": "7f102844", "l": "413f40", "m": "7c04780478",
    "n": "7c04040478", "o": "3844444438", "p": "fc24242418", "r": "7c08040408",
    "s": "4854545424", "t": "043f444420", "u": "3c4040407c", "v": "1c2040201c",
    "w": "3c4038403c", "y": "1ca0a0a07c",
}


def label(sheet, x, y, text, color, scale=2):
    for ch in text:
        for column in bytes.fromhex(FONT[ch]):
            for bit in range(8):
                if column & (1 << bit):
                    for j in range(y + bit * scale, y + (bit + 1) * scale):
                        sheet[j][x:x + scale] = [RGBA[color]] * scale
            x += scale
        x += scale


def stamp(target, x, y, rows, palette, scale=1):
    for j, row in enumerate(rows):
        line = [palette[c] for c in row for _ in range(scale)]
        for dy in range(scale):
            target[y + j * scale + dy][x:x + len(line)] = line


def main():
    rows = len(EMOTES) // COLUMNS
    if len(EMOTES) != 12 or len(EMOTES) % COLUMNS:
        raise ValueError("Expected twelve emotes in complete rows")
    atlas = [[RGBA["."]] * (CELL * COLUMNS) for _ in range(CELL * rows)]
    width, height = 288, 208
    black = bytes.fromhex("000000FF")
    on_black = {**RGBA, ".": black}
    sheet = [[black] * (width * COLUMNS) for _ in range(height * rows)]
    for index, (key, art) in enumerate(EMOTES):
        pixels = art.split()
        if len(pixels) != CELL or any(len(line) != CELL for line in pixels):
            raise ValueError(f"{key} must be {CELL} by {CELL} pixels")
        row, col = divmod(index, COLUMNS)
        stamp(atlas, col * CELL, row * CELL, pixels, RGBA)

        x, y = width * col, height * row
        sheet[y + 8][x + 16:x + width - 16] = [RGBA["n"]] * (width - 32)
        label(sheet, x + 16, y + 20, f"{index:02}", "A")
        label(sheet, x + 52, y + 20, key, "I")
        for scale, center in ((8, 80), (4, 190), (1, 254)):
            half = scale * CELL // 2
            stamp(sheet, x + center - half, y + 110 - half, pixels, on_black, scale)
            label(sheet, x + center - 5, y + 183, f"{scale}×", "B", 1)

    write_png(ATLAS, atlas)
    write_png(SHEET, sheet)


if __name__ == "__main__":
    main()
