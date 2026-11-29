"""Original 16×16 pixel drawings. Coordinates are inclusive, with no resampling."""
import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[3]
TEXTURES = ROOT / "src/main/resources/assets/gt_shanhai/textures/block/star_lifter"

# Edge, recess, shadow, plate, top edge, fastener, conductor, node, reflected metal, glint.
PALETTES = (
    ("273137", "38464d", "4c5b63", "607075", "839392", "a4afa6", "57878a", "8cbab6", "728383", "c5cbc0"),
    ("222e3c", "344657", "495f70", "5b7286", "8ca3af", "b3c4c5", "507e95", "87b8c6", "738b9e", "d3dad4"),
    ("23202c", "352e43", "4a4059", "5c506a", "877b97", "ada3ba", "70658f", "a5a0c6", "746984", "cbc4ce"),
    ("2d3938", "42534f", "566b64", "6f8379", "a8b4a8", "c3cbbd", "998766", "d3c496", "8c9e92", "e3e5d7"),
)


class Tile:
    def __init__(self, tier):
        self.colors = dict(zip("ERSPLFQNMG", ("#" + value for value in PALETTES[tier - 1])))
        self.image = Image.new("RGB", (16, 16), self.colors["E"])
        self.draw = ImageDraw.Draw(self.image)

    def rect(self, color, x0, y0, x1, y1):
        self.draw.rectangle((x0, y0, x1, y1), fill=self.colors[color])

    def shape(self, color, *points):
        self.draw.polygon(points, fill=self.colors[color])

    def plate(self, x0, y0, x1, y1, color="P", highlight="L"):
        self.rect("S", x0, y0, x1, y1)
        self.rect(color, x0, y0, x1 - 1, y1 - 1)
        self.rect(highlight, x0, y0, x1 - 1, y0)

    def bolt(self, x, y):
        self.rect("R", x, y, x + 1, y + 1)
        self.rect("F", x, y, x, y)
        self.rect("S", x + 1, y, x + 1, y)


def armor(tier):
    tile = Tile(tier)
    r, s, p, b = tile.rect, tile.shape, tile.plate, tile.bolt
    if tier == 1:
        r("S", 1, 1, 14, 14)
        p(2, 2, 13, 8, "M")
        p(2, 9, 13, 13)
        r("M", 2, 2, 2, 7)
        r("L", 3, 2, 8, 2)
        s("P", (3, 6), (6, 6), (8, 5), (11, 5), (11, 7), (3, 7))
        r("S", 7, 7, 12, 7)
        r("R", 6, 9, 6, 13)
        r("M", 8, 10, 12, 10)
        r("S", 9, 6, 11, 6)
        r("Q", 10, 6, 11, 6)
        b(3, 3)
        b(11, 11)
    elif tier == 2:
        r("R", 1, 1, 14, 14)
        s("P", (1, 3), (4, 1), (13, 1), (13, 7), (6, 7), (4, 9), (1, 9))
        s("M", (2, 3), (5, 1), (12, 1), (12, 4), (9, 4), (7, 6), (2, 6))
        r("F", 5, 2, 9, 2)
        r("L", 2, 3, 3, 5)
        s("P", (14, 14), (3, 14), (3, 11), (7, 8), (14, 8))
        r("M", 8, 9, 13, 10)
        r("S", 4, 13, 13, 14)
        r("Q", 9, 7, 12, 7)
        r("Q", 10, 8, 13, 8)
        r("S", 2, 10, 4, 10)
    elif tier == 3:
        r("R", 1, 1, 14, 14)
        p(1, 2, 6, 14, "P", "M")
        p(9, 1, 14, 13, "M")
        r("S", 6, 3, 9, 6)
        r("E", 6, 7, 9, 10)
        r("S", 6, 11, 9, 13)
        r("Q", 7, 7, 8, 10)
        r("L", 6, 3, 9, 3)
        r("M", 7, 11, 8, 12)
        s("M", (2, 4), (4, 3), (5, 3), (5, 5), (3, 6), (2, 6))
        r("P", 11, 8, 13, 11)
        r("L", 10, 2, 12, 2)
    else:
        r("R", 1, 1, 14, 14)
        s("S", (1, 2), (4, 1), (14, 1), (14, 6), (11, 8), (1, 8))
        s("P", (1, 2), (4, 1), (13, 1), (13, 5), (10, 7), (1, 7))
        s("M", (2, 2), (6, 1), (13, 1), (13, 3), (11, 4), (2, 4))
        s("S", (1, 10), (7, 10), (10, 8), (14, 8), (14, 14), (1, 14))
        s("M", (2, 11), (8, 11), (11, 9), (13, 9), (13, 13), (2, 13))
        r("F", 5, 2, 10, 2)
        r("L", 2, 5, 4, 6)
        r("L", 10, 11, 13, 11)
        r("Q", 7, 8, 9, 8)
        r("P", 4, 13, 10, 13)
    return tile.image


def interface(tier):
    tile = Tile(tier)
    r, s, p, b = tile.rect, tile.shape, tile.plate, tile.bolt
    r("S", 1, 1, 14, 14)
    if tier == 1:
        p(2, 2, 13, 13, "M")
        r("R", 3, 5, 12, 11)
        r("E", 4, 5, 11, 9)
        r("S", 4, 10, 11, 11)
        r("L", 4, 11, 11, 11)
        for x in (4, 7, 10):
            r("S", x, 6, x + 1, 9)
            r("Q", x, 6, x, 9)
            r("N", x, 7, x, 8)
        r("M", 2, 6, 2, 10)
        r("P", 5, 12, 10, 12)
        b(3, 3)
        b(11, 3)
    elif tier == 2:
        p(1, 2, 14, 13, "M")
        s("R", (3, 4), (5, 3), (10, 3), (12, 4), (12, 11), (10, 12), (5, 12), (3, 11))
        r("E", 4, 4, 11, 9)
        r("S", 4, 10, 11, 11)
        r("L", 5, 11, 10, 11)
        for x in (4, 9):
            r("S", x, 5, x + 2, 10)
            r("Q", x + 1, 5, x + 2, 9)
            r("N", x + 1, 6, x + 1, 8)
            r("P", x, 10, x + 2, 10)
        r("L", 2, 5, 2, 9)
        r("P", 13, 5, 13, 9)
    elif tier == 3:
        p(1, 2, 14, 13, "P", "M")
        r("E", 4, 4, 11, 11)
        for y in (4, 9):
            r("R", 3, y, 12, y + 2)
            r("Q", 5, y + 1, 10, y + 1)
            r("N", 6, y + 1, 7, y + 1)
            r("M", 3, y, 4, y + 1)
            r("S", 11, y, 12, y + 1)
        r("L", 5, 7, 10, 7)
        r("S", 5, 8, 10, 8)
        r("L", 3, 3, 6, 3)
        r("M", 10, 12, 12, 12)
    else:
        r("R", 2, 2, 13, 13)
        p(2, 2, 13, 5, "M", "F")
        p(2, 10, 13, 13, "M", "L")
        r("P", 2, 4, 4, 11)
        r("S", 11, 4, 13, 11)
        r("L", 5, 4, 10, 4)
        r("G", 5, 3, 8, 3)
        r("E", 3, 6, 12, 9)
        r("P", 4, 9, 11, 10)
        r("F", 6, 10, 9, 10)
        for x in (5, 9):
            r("Q", x, 6, x + 1, 8)
            r("N", x, 7, x + 1, 7)
        r("M", 7, 6, 8, 6)
    return tile.image


def controller(tier):
    tile = Tile(tier)
    r, s, p, b = tile.rect, tile.shape, tile.plate, tile.bolt
    r("S", 1, 1, 14, 14)
    if tier == 1:
        p(2, 2, 13, 13, "M")
        r("R", 4, 3, 11, 5)
        r("L", 4, 5, 11, 5)
        r("E", 5, 6, 10, 10)
        r("Q", 6, 7, 9, 9)
        r("M", 3, 6, 4, 10)
        r("S", 11, 6, 12, 10)
        r("L", 5, 10, 10, 10)
        r("R", 4, 12, 11, 12)
        r("Q", 7, 12, 9, 12)
        b(2, 3)
        b(11, 11)
    elif tier == 2:
        p(2, 1, 13, 14, "M")
        r("R", 5, 4, 10, 11)
        for x in (2, 10):
            p(x, 3, x + 3, 12, "P", "L")
            for y in (5, 8, 11):
                r("S", x, y, x + 3, y)
                r("M", x, y - 1, x + 2, y - 1)
        r("E", 6, 4, 9, 10)
        r("Q", 6, 6, 9, 9)
        r("L", 6, 10, 9, 10)
        r("R", 6, 2, 9, 3)
        r("N", 7, 3, 8, 3)
        r("F", 3, 4, 4, 4)
        r("F", 11, 4, 12, 4)
    elif tier == 3:
        p(1, 2, 14, 6, "P", "M")
        p(1, 10, 14, 13, "P", "M")
        r("R", 4, 4, 11, 11)
        r("E", 5, 5, 10, 10)
        s("Q", (7, 5), (9, 6), (9, 9), (7, 10), (6, 9), (6, 6))
        r("L", 6, 6, 6, 8)
        r("Q", 2, 7, 4, 8)
        r("Q", 11, 7, 13, 8)
        r("M", 2, 6, 4, 6)
        r("M", 11, 9, 13, 9)
        r("L", 4, 2, 11, 2)
        r("N", 6, 12, 9, 12)
        b(2, 3)
        b(12, 10)
    else:
        r("R", 1, 1, 14, 14)
        s("M", (2, 3), (4, 1), (11, 1), (13, 3), (13, 6), (10, 6), (9, 4), (6, 4), (5, 6), (2, 6))
        s("M", (2, 9), (5, 9), (6, 11), (9, 11), (10, 9), (13, 9), (13, 12), (11, 14), (4, 14), (2, 12))
        r("F", 4, 2, 11, 2)
        r("G", 6, 2, 9, 2)
        r("L", 2, 3, 4, 5)
        r("L", 10, 10, 13, 11)
        s("E", (6, 4), (9, 4), (11, 6), (11, 9), (9, 11), (6, 11), (4, 9), (4, 6))
        s("Q", (7, 5), (9, 5), (10, 7), (10, 8), (8, 10), (6, 10), (5, 8), (5, 7))
        r("N", 6, 6, 8, 6)
        r("L", 6, 9, 9, 9)
        r("P", 5, 13, 10, 13)
        r("Q", 6, 12, 9, 12)
    r("E", 7, 7, 8, 8)
    return tile.image


def armor_seam(tier):
    tile = Tile(tier)
    r, p, s = tile.rect, tile.plate, tile.shape
    r("S", 1, 1, 14, 14)
    if tier == 1:
        p(2, 2, 13, 6, "M")
        p(2, 7, 13, 13, "P", "M")
        r("R", 10, 7, 10, 13)
        r("M", 2, 9, 2, 12)
        r("L", 4, 2, 7, 2)
        r("S", 4, 11, 7, 11)
    elif tier == 2:
        r("R", 1, 1, 14, 14)
        s("M", (1, 4), (5, 1), (14, 1), (14, 8), (7, 8), (4, 11), (1, 11))
        s("P", (2, 6), (6, 4), (13, 4), (13, 7), (7, 7), (4, 10), (2, 10))
        r("L", 6, 2, 11, 2)
        r("P", 8, 10, 14, 13)
        r("S", 4, 13, 14, 14)
        r("Q", 10, 9, 13, 9)
    elif tier == 3:
        r("R", 1, 1, 14, 14)
        p(1, 1, 8, 13, "M")
        p(10, 2, 14, 14, "P", "M")
        r("S", 2, 11, 7, 12)
        r("P", 2, 6, 6, 8)
        r("L", 7, 4, 10, 4)
        r("S", 7, 5, 10, 6)
        r("Q", 8, 9, 9, 11)
    else:
        r("R", 1, 1, 14, 14)
        s("P", (1, 2), (5, 1), (14, 1), (14, 5), (10, 7), (1, 7))
        r("M", 3, 2, 12, 4)
        r("L", 6, 2, 11, 2)
        s("M", (1, 10), (7, 10), (11, 8), (14, 8), (14, 13), (1, 13))
        r("S", 1, 13, 14, 14)
        r("L", 3, 11, 9, 11)
    return tile.image


def controller_side(tier):
    tile = Tile(tier)
    r, p, b = tile.rect, tile.plate, tile.bolt
    r("S", 1, 1, 14, 14)
    if tier == 1:
        p(2, 2, 13, 13, "M")
        r("R", 3, 6, 12, 10)
        r("E", 4, 7, 11, 8)
        r("L", 4, 10, 11, 10)
        r("Q", 6, 8, 8, 8)
        b(3, 3)
        b(11, 11)
    elif tier == 2:
        p(1, 2, 14, 8, "M")
        p(2, 10, 13, 13, "P")
        r("E", 3, 5, 12, 6)
        r("Q", 4, 6, 11, 6)
        r("Q", 4, 9, 11, 9)
        r("P", 9, 3, 12, 4)
    elif tier == 3:
        p(2, 1, 6, 14, "M")
        p(9, 1, 13, 14, "P", "M")
        r("R", 6, 6, 9, 11)
        r("Q", 7, 5, 8, 11)
        r("L", 5, 3, 10, 4)
        r("M", 5, 12, 10, 12)
    else:
        p(2, 2, 13, 6, "M", "F")
        p(2, 9, 13, 13, "P", "L")
        r("R", 3, 6, 12, 9)
        r("S", 4, 5, 6, 10)
        r("S", 9, 5, 11, 10)
        r("L", 5, 4, 7, 5)
        r("Q", 7, 7, 8, 8)
    return tile.image


def end_cap(tier, *, controller_case, bottom):
    tile = Tile(tier)
    r, p, b = tile.rect, tile.plate, tile.bolt
    tile_margin = 1 if controller_case else 2
    p(tile_margin, tile_margin, 15 - tile_margin, 15 - tile_margin, "M" if not bottom else "S")
    if bottom:
        r("R", 4, 4, 11, 11)
        r("P", 5, 5, 10, 10)
        r("S", 6, 6, 9, 9)
        r("R", 7, 7, 8, 8)
        if controller_case:
            for x in (2, 12):
                for y in (2, 12):
                    b(x, y)
    elif tier == 1:
        r("R", 4, 4, 11, 10)
        for y in (5, 7, 9):
            r("L", 5, y, 10, y)
        r("P", 3, 12, 12, 12)
    elif tier == 2:
        for x in (4, 9):
            p(x, 3, x + 2, 12, "S")
            r("Q", x + 1, 5, x + 1, 10)
        r("S", 3, 12, 12, 12)
    elif tier == 3:
        r("R", 4, 5, 11, 10)
        r("Q", 5, 7, 10, 8)
        for x in (3, 11):
            r("L", x, 4, x + 1, 11)
        r("S", 5, 11, 10, 12)
    else:
        r("R", 5, 4, 10, 11)
        r("S", 6, 5, 9, 10)
        r("L", 3, 4, 4, 10)
        r("L", 11, 5, 12, 11)
        r("P", 6, 6, 9, 6)
    return tile.image


def beam(tier):
    tile = Tile(tier)
    r, p, s = tile.rect, tile.plate, tile.shape
    r("R", 0, 1, 15, 14)
    if tier == 1:
        p(0, 1, 15, 4)
        p(0, 11, 15, 14)
        s("S", (2, 10), (4, 10), (12, 5), (10, 5))
        s("L", (2, 10), (3, 10), (12, 5), (11, 5))
        r("F", 2, 2, 3, 2)
        r("M", 8, 2, 12, 2)
        r("S", 4, 12, 8, 12)
    elif tier == 2:
        p(0, 2, 15, 6)
        p(0, 9, 15, 13)
        r("L", 3, 6, 4, 9)
        r("L", 11, 6, 12, 9)
        r("S", 6, 6, 9, 9)
        r("F", 4, 2, 10, 2)
        r("M", 5, 10, 10, 10)
    elif tier == 3:
        s("P", (0, 2), (15, 2), (15, 5), (7, 5), (5, 8), (0, 8))
        s("S", (0, 13), (15, 13), (15, 7), (10, 7), (8, 10), (0, 10))
        r("L", 0, 2, 15, 2)
        r("Q", 0, 9, 6, 9)
        r("Q", 10, 6, 15, 6)
        r("M", 6, 3, 13, 3)
    else:
        p(0, 3, 15, 6, "L", "F")
        p(0, 10, 15, 12, "P", "L")
        r("S", 1, 2, 3, 12)
        r("S", 12, 2, 14, 12)
        r("L", 2, 5, 2, 9)
        r("L", 13, 5, 13, 9)
    return tile.image


def ceramic(tier, seam=False):
    tile = Tile(tier)
    r, p, s = tile.rect, tile.plate, tile.shape
    r("S", 1, 1, 14, 14)
    if tier == 1:
        heights = (2, 6, 10) if not seam else (2, 8)
        for index, y in enumerate(heights):
            end = heights[index + 1] - 1 if index + 1 < len(heights) else 13
            p(2, y, 13, end, "S" if index % 2 else "P", "P" if index % 2 else "L")
    elif tier == 2:
        for x in ((2, 6, 10) if not seam else (2, 8)):
            end = min(13, x + (5 if seam else 3))
            p(x, 2, end, 13, "P", "L")
            r("S", x, 6 if seam else 8, end, 7 if seam else 9)
    elif tier == 3:
        s("P", (2, 2), (13, 2), (13, 5), (7, 5), (4, 8), (2, 8))
        s("P", (2, 11), (7, 11), (10, 8), (13, 8), (13, 13), (2, 13))
        r("L", 2, 2, 12, 2)
        r("Q", 5 if seam else 7, 8, 7 if seam else 9, 8)
    else:
        r("R", 2, 2, 13, 13)
        for x in ((2, 6, 10) if not seam else (2, 8)):
            p(x, 3, min(13, x + (5 if seam else 3)), 11, "P", "L")
            r("L", x, 4, x, 9)
        r("P", 4, 12, 11, 12)
    return tile.image


def socket(tier):
    tile = Tile(tier)
    r, p = tile.rect, tile.plate
    p(2, 2, 13, 13)
    if tier == 1:
        r("E", 5, 2, 10, 13)
        r("R", 3, 5, 12, 10)
        r("E", 5, 5, 10, 10)
        r("Q", 3, 6, 4, 9)
        r("N", 11, 7, 12, 8)
    elif tier == 2:
        r("E", 2, 3, 13, 12)
        for x in (3, 9):
            p(x, 4, x + 3, 11, "S", "L")
            r("R", x + 1, 6, x + 2, 9)
            r("N", x + 1, 7, x + 1, 8)
    elif tier == 3:
        p(2, 2, 13, 13, "M")
        r("E", 4, 3, 11, 12)
        p(4, 4, 11, 7, "S", "L")
        p(4, 9, 11, 12, "S", "M")
        r("Q", 6, 5, 9, 6)
        r("Q", 6, 10, 9, 11)
        r("N", 7, 5, 8, 5)
        r("N", 7, 10, 8, 10)
    else:
        r("R", 3, 3, 12, 12)
        r("E", 6, 3, 9, 12)
        r("E", 3, 6, 12, 9)
        r("L", 3, 3, 5, 5)
        r("L", 10, 10, 12, 12)
        for x, y in ((7, 4), (4, 7), (10, 7), (7, 10)):
            r("N", x, y, x + 1, y + 1)
    return tile.image


def conduit(tier):
    tile = Tile(tier)
    r, p, s = tile.rect, tile.plate, tile.shape
    for y in (2, 11):
        p(0, y, 15, y + 2)
    if tier == 1:
        r("R", 0, 5, 15, 10)
        r("Q", 0, 7, 15, 8)
        r("N", 5, 7, 10, 8)
        for x in (3, 12):
            r("S", x, 5, x, 10)
    elif tier == 2:
        r("Q", 0, 5, 15, 6)
        r("Q", 0, 9, 15, 10)
        r("L", 4, 7, 11, 8)
        r("N", 7, 5, 8, 6)
        r("N", 7, 9, 8, 10)
    elif tier == 3:
        s("Q", (0, 7), (4, 7), (6, 5), (10, 5), (12, 7), (15, 7), (15, 8), (11, 8), (9, 6),
          (7, 6), (5, 8), (0, 8))
        r("N", 7, 5, 9, 6)
        r("P", 5, 9, 10, 10)
    else:
        r("Q", 0, 7, 15, 8)
        p(3, 4, 12, 6, "L", "F")
        p(3, 9, 12, 11, "L", "F")
        r("N", 6, 7, 9, 8)
        r("S", 4, 4, 4, 6)
        r("S", 11, 9, 11, 11)
    return tile.image


def conduit_cap(tier):
    tile = Tile(tier)
    r, p = tile.rect, tile.plate
    r("S", 1, 1, 14, 14)
    p(3, 3, 12, 12, "M")
    r("R", 5, 5, 10, 10)
    if tier == 1:
        r("P", 0, 6, 15, 9)
        r("L", 0, 6, 15, 6)
        r("Q", 5, 7, 10, 8)
    elif tier == 2:
        r("P", 6, 0, 9, 15)
        r("Q", 6, 0, 6, 15)
        r("Q", 9, 0, 9, 15)
        r("L", 5, 5, 10, 6)
        r("S", 5, 9, 10, 10)
    elif tier == 3:
        r("L", 4, 3, 5, 12)
        r("M", 10, 3, 11, 12)
        r("Q", 6, 7, 9, 8)
        r("S", 6, 4, 9, 5)
    else:
        r("P", 4, 4, 11, 11)
        r("F", 4, 4, 11, 5)
        r("L", 4, 6, 5, 10)
        r("Q", 7, 7, 8, 8)
    return tile.image


def magnet(tier):
    tile = Tile(tier)
    r, p, s = tile.rect, tile.plate, tile.shape
    r("S", 1, 1, 14, 14)
    if tier == 1:
        p(2, 2, 13, 5)
        p(2, 10, 13, 13)
        p(2, 5, 5, 10)
        r("R", 6, 6, 13, 9)
        for x in (7, 11):
            r("Q", x, 5, x + 1, 10)
        r("N", 12, 7, 12, 8)
    elif tier == 2:
        for x in (1, 11):
            p(x, 2, x + 3, 13)
        s("E", (4, 5), (7, 2), (8, 2), (11, 5), (11, 10), (8, 13), (7, 13), (4, 10))
        r("Q", 4, 7, 11, 8)
        r("N", 7, 6, 8, 9)
    elif tier == 3:
        p(2, 2, 6, 13, "M")
        p(9, 2, 13, 13, "P")
        r("E", 5, 4, 10, 11)
        for y in (4, 7, 10):
            r("Q", 4, y, 11, y + 1)
            r("M", 4, y, 5, y)
            r("S", 10, y + 1, 11, y + 1)
        r("N", 7, 7, 8, 7)
        r("N", 7, 10, 8, 10)
    else:
        p(2, 2, 6, 13, "L", "F")
        p(9, 2, 13, 13, "L", "F")
        r("R", 4, 6, 11, 9)
        r("Q", 6, 7, 9, 8)
        r("N", 7, 7, 8, 8)
    return tile.image


def extractor(tier):
    tile = Tile(tier)
    r, p, s = tile.rect, tile.plate, tile.shape
    p(1, 2, 14, 13, "S", "P")
    if tier == 1:
        r("E", 3, 3, 12, 10)
        for x in (3, 6, 9):
            p(x, 4, x + 2, 11)
            r("Q", x + 1, 5, x + 1, 9)
        r("N", 6, 12, 9, 12)
    elif tier == 2:
        s("E", (2, 3), (13, 3), (13, 6), (9, 11), (6, 11), (2, 6))
        s("P", (2, 3), (7, 6), (7, 9), (2, 6))
        s("L", (13, 3), (8, 6), (8, 9), (13, 6))
        r("N", 7, 9, 8, 11)
    elif tier == 3:
        s("M", (2, 3), (6, 3), (6, 7), (5, 11), (3, 11))
        s("P", (13, 3), (9, 3), (9, 7), (10, 11), (12, 11))
        r("E", 6, 4, 9, 11)
        r("Q", 7, 5, 8, 10)
        r("N", 7, 6, 8, 8)
        r("L", 3, 3, 5, 3)
        r("L", 10, 3, 12, 3)
        r("P", 5, 12, 10, 12)
    else:
        s("L", (1, 3), (7, 3), (7, 5), (5, 6), (4, 8), (1, 8))
        s("L", (14, 3), (8, 3), (8, 5), (10, 6), (11, 8), (14, 8))
        p(4, 10, 11, 12, "P", "L")
        r("E", 5, 6, 10, 9)
        r("N", 7, 7, 8, 9)
    return tile.image


def stellar(tier):
    tile = Tile(tier)
    r, p, s = tile.rect, tile.plate, tile.shape
    r("R", 1, 1, 14, 14)
    if tier == 1:
        p(2, 2, 13, 13)
        r("E", 4, 4, 11, 11)
        r("Q", 5, 5, 10, 10)
        r("N", 6, 6, 9, 9)
        r("S", 7, 4, 8, 5)
        r("S", 7, 10, 8, 11)
    elif tier == 2:
        s("P", (1, 6), (6, 1), (9, 1), (14, 6), (14, 9), (9, 14), (6, 14), (1, 9))
        s("E", (2, 7), (7, 2), (8, 2), (13, 7), (13, 8), (8, 13), (7, 13), (2, 8))
        r("Q", 5, 5, 10, 10)
        r("N", 5, 7, 10, 8)
        r("N", 7, 5, 8, 10)
    elif tier == 3:
        p(1, 2, 14, 13, "S", "M")
        r("E", 3, 4, 12, 11)
        for x in (4, 7, 10):
            r("Q", x, 5, x + 1, 10)
            r("N", x, 6, x + 1, 8)
        r("L", 4, 3, 11, 3)
        r("P", 4, 11, 11, 11)
    else:
        for x in (2, 10):
            p(x, 3, x + 3, 12, "L", "F")
        r("E", 4, 5, 11, 10)
        r("Q", 6, 5, 9, 10)
        r("N", 7, 6, 8, 9)
    return tile.image


def terminal(tier):
    tile = Tile(tier)
    r, p = tile.rect, tile.plate
    p(1, 2, 14, 14)
    if tier == 1:
        r("E", 3, 4, 12, 9)
        r("Q", 4, 6, 11, 7)
        r("N", 5, 6, 8, 6)
        r("S", 4, 11, 11, 12)
        r("L", 4, 11, 6, 11)
    elif tier == 2:
        r("E", 2, 4, 13, 8)
        r("Q", 3, 5, 12, 7)
        r("N", 5, 6, 10, 6)
        p(4, 10, 7, 12)
        p(9, 10, 12, 12)
    elif tier == 3:
        r("E", 4, 3, 11, 11)
        r("Q", 5, 4, 10, 6)
        r("Q", 5, 8, 10, 10)
        r("N", 6, 5, 9, 5)
        r("N", 8, 9, 9, 9)
        r("S", 2, 6, 3, 10)
    else:
        r("L", 2, 3, 13, 4)
        r("E", 3, 5, 12, 10)
        r("Q", 4, 6, 11, 9)
        r("N", 5, 7, 10, 8)
        r("S", 4, 12, 11, 13)
    return tile.image


def manifold(tier):
    tile = Tile(tier)
    r, p, s = tile.rect, tile.plate, tile.shape
    r("R", 1, 1, 14, 14)
    if tier == 1:
        p(1, 5, 14, 10)
        p(6, 1, 9, 14)
        r("E", 2, 7, 13, 8)
        r("E", 7, 2, 8, 13)
        r("N", 6, 6, 9, 9)
        r("Q", 7, 7, 8, 8)
    elif tier == 2:
        for x in (4, 9):
            p(x, 2, x + 2, 13)
        r("Q", 2, 5, 13, 6)
        r("Q", 2, 9, 13, 10)
        for x in (4, 10):
            r("N", x, 5, x + 1, 6)
            r("N", x, 9, x + 1, 10)
    elif tier == 3:
        s("P", (2, 4), (6, 4), (8, 7), (10, 4), (13, 4), (13, 7), (10, 10), (10, 13), (6, 13), (6, 10), (2, 7))
        r("Q", 7, 8, 8, 13)
        r("N", 7, 8, 8, 9)
        r("L", 2, 4, 5, 4)
    else:
        p(2, 2, 13, 6, "L", "F")
        p(2, 9, 13, 13, "P", "L")
        for x in (4, 7, 10):
            r("R", x, 4, x + 1, 11)
            r("N", x, 7, x + 1, 8)
    return tile.image


def inner_latch(tier):
    tile = Tile(tier)
    r, p = tile.rect, tile.plate
    r("S", 3, 0, 12, 15)
    if tier == 1:
        p(5, 0, 10, 15)
        r("R", 5, 5, 10, 10)
        r("L", 4, 5, 11, 6)
        r("L", 4, 9, 11, 10)
        r("N", 7, 7, 8, 8)
    elif tier == 2:
        p(4, 1, 7, 14)
        p(9, 1, 12, 14)
        r("E", 6, 4, 9, 11)
        r("Q", 6, 5, 9, 5)
        r("N", 6, 8, 9, 9)
    elif tier == 3:
        p(4, 1, 8, 14, "P", "M")
        p(9, 4, 11, 12, "M")
        r("E", 6, 5, 10, 10)
        r("L", 5, 4, 10, 4)
        r("P", 5, 11, 10, 11)
        r("Q", 7, 6, 8, 9)
        r("N", 7, 7, 8, 8)
    else:
        p(4, 1, 11, 5, "L", "F")
        p(4, 10, 11, 14, "L", "F")
        r("E", 5, 6, 10, 9)
        r("N", 7, 6, 8, 9)
    return tile.image


def save(name, tier, image):
    suffix = "" if tier == 1 else f"_{tier}"
    image.save(TEXTURES / f"{name}{suffix}.png")


def ring_beam(tier):
    tile = Tile(tier)
    r, b = tile.rect, tile.bolt
    r("P", 0, 0, 15, 15)
    r("S", 0, 11, 15, 15)
    r("M", 0, 1, 15, 2)
    if tier == 1:
        r("R", 0, 3, 0, 12)
        r("S", 1, 3, 2, 11)
        r("M", 3, 3, 9, 3)
        r("R", 6, 12, 15, 12)
        b(2, 5)
    elif tier == 2:
        r("S", 0, 7, 15, 8)
        r("R", 12, 3, 13, 6)
        r("R", 4, 9, 5, 12)
        r("L", 5, 2, 10, 2)
        r("M", 7, 9, 13, 9)
    elif tier == 3:
        r("R", 0, 4, 15, 7)
        r("S", 3, 4, 10, 5)
        r("P", 3, 6, 10, 6)
        r("R", 8, 11, 9, 15)
        r("M", 10, 10, 14, 10)
    else:
        r("R", 0, 4, 15, 12)
        r("S", 2, 4, 10, 12)
        r("M", 2, 4, 9, 5)
        r("L", 2, 4, 5, 4)
        r("P", 11, 7, 15, 9)
        r("M", 14, 7, 15, 8)
    return tile.image


def ring_armor(tier):
    tile = Tile(tier)
    r, p, b = tile.rect, tile.plate, tile.bolt
    r("R", 0, 0, 15, 15)
    if tier == 1:
        p(1, 1, 15, 13, "P", "M")
        r("S", 2, 10, 13, 11)
        r("M", 3, 2, 7, 2)
        b(2, 3)
        b(12, 8)
    elif tier == 2:
        p(0, 1, 14, 7, "M")
        p(2, 8, 15, 14, "P", "M")
        r("P", 1, 4, 12, 6)
        r("S", 0, 6, 3, 9)
        r("M", 11, 9, 13, 11)
        b(3, 3)
    elif tier == 3:
        p(1, 1, 6, 15, "S", "M")
        p(8, 1, 15, 13, "P", "M")
        r("E", 6, 5, 7, 11)
        r("S", 6, 6, 7, 9)
        r("M", 9, 3, 11, 5)
        r("R", 9, 10, 13, 11)
    else:
        r("E", 0, 6, 15, 9)
        p(0, 1, 13, 6, "M")
        p(3, 9, 15, 14, "M", "L")
        r("S", 1, 3, 12, 5)
        r("P", 4, 11, 13, 13)
        r("L", 2, 2, 5, 2)
        r("L", 11, 10, 13, 11)
    return tile.image


def ring_conduit(tier):
    tile = Tile(tier)
    r = tile.rect
    r("S", 0, 0, 15, 15)
    r("P", 0, 0, 15, 2)
    r("R", 0, 3, 15, 12)
    r("M", 0, 0, 15, 0)
    r("E", 0, 6, 15, 9)
    if tier == 1:
        r("S", 1, 4, 4, 5)
        r("M", 1, 4, 2, 4)
    elif tier == 2:
        r("P", 0, 3, 15, 3)
        r("P", 0, 12, 15, 12)
        r("S", 3, 4, 5, 11)
    elif tier == 3:
        r("E", 0, 4, 15, 11)
        r("S", 2, 4, 5, 11)
        r("P", 3, 5, 5, 6)
    else:
        r("E", 0, 4, 15, 11)
        r("P", 7, 3, 10, 12)
        r("M", 7, 4, 9, 4)
        r("R", 8, 6, 9, 9)
    return tile.image


def ring_materials():
    (TEXTURES / "ring").mkdir(exist_ok=True)
    for tier in range(1, 5):
        save("ring/beam", tier, ring_beam(tier))
        save("ring/armor", tier, ring_armor(tier))
        save("ring/conduit", tier, ring_conduit(tier))


def emission(tile, tier, role):
    colors = {tuple(bytes.fromhex(PALETTES[tier - 1][7]))}
    if role in ("conduit", "conduit_cap"):
        colors.add(tuple(bytes.fromhex(PALETTES[tier - 1][6])))
    mask = Image.new("RGBA", tile.size)
    pen = ImageDraw.Draw(mask)
    for y in range(tile.height):
        for x in range(tile.width):
            if tile.getpixel((x, y)) in colors:
                pen.point((x, y), fill="white")
    if role == "controller":
        pen.rectangle((7, 7, 8, 8), fill="white")
    return mask


def shell_variants(role):
    assets = TEXTURES.parents[2]
    state_path = assets / "blockstates" / f"star_lifter_{role}.json"
    variants = {}
    for tier in range(1, 5):
        model = f"star_lifter_{role}" if tier == 1 else f"star_lifter/{role}_{tier}"
        alternate = f"star_lifter/{role}_seam" + ("" if tier == 1 else f"_{tier}")
        variants[f"stellar_tier={tier}"] = [
            {"model": f"gt_shanhai:block/{model}", "weight": 2},
            {"model": f"gt_shanhai:block/{alternate}", "weight": 3},
        ]
        model_path = assets / "models/block" / f"{alternate}.json"
        model_path.write_text(json.dumps({
            "parent": f"gt_shanhai:block/{model}",
            "textures": {"all": f"gt_shanhai:block/{alternate}"},
        }, indent=2) + "\n", encoding="utf-8")
    state_path.write_text(json.dumps({"variants": variants}, indent=2) + "\n", encoding="utf-8")


def column_models(role, top, bottom):
    models = TEXTURES.parents[2] / "models/block"
    for tier in range(1, 5):
        suffix = "" if tier == 1 else f"_{tier}"
        target = models / (f"star_lifter_{role}.json" if tier == 1 else f"star_lifter/{role}{suffix}.json")
        root = "gt_shanhai:block/star_lifter/"
        target.write_text(json.dumps({
            "parent": "minecraft:block/cube_bottom_top",
            "textures": {"side": f"{root}{role}{suffix}", "top": f"{root}{top}{suffix}",
                         "bottom": f"{root}{bottom}{suffix}"},
        }, indent=2) + "\n", encoding="utf-8")


def status():
    target = TEXTURES / "controller_status"
    target.mkdir(exist_ok=True)
    for state, color in (("", "#4d5959"), ("_active_emissive", "#abd3c5"), ("_paused_emissive", "#c19a68")):
        image = Image.new("RGBA", (16, 16))
        ImageDraw.Draw(image).rectangle((7, 7, 8, 8), fill=color)
        image.save(target / f"overlay_front{state}.png")


def conductor_caps():
    (TEXTURES / "emission").mkdir(exist_ok=True)
    for tier in range(1, 5):
        save("emission/conduit_cap", tier, emission(conduit_cap(tier), tier, "conduit_cap"))


if __name__ == "__main__":
    if "--motion-masks" in sys.argv:
        conductor_caps()
        sys.exit(0)
    ring_materials()
    if "--rings" in sys.argv:
        sys.exit(0)
    complete = "--full" in sys.argv
    static = {"armor": armor, "armor_seam": armor_seam, "controller_side": controller_side,
              "controller_top": lambda tier: end_cap(tier, controller_case=True, bottom=False),
              "controller_bottom": lambda tier: end_cap(tier, controller_case=True, bottom=True),
              "interface_top": lambda tier: end_cap(tier, controller_case=False, bottom=False),
              "interface_bottom": lambda tier: end_cap(tier, controller_case=False, bottom=True)}
    powered = {"interface": interface, "controller": controller}
    if complete:
        static.update({"beam": beam, "ceramic": ceramic, "ceramic_seam": lambda tier: ceramic(tier, seam=True),
                       "conduit_cap": conduit_cap})
        powered.update({"socket": socket, "conduit": conduit, "magnet": magnet, "extractor": extractor,
                        "stellar": stellar, "terminal": terminal, "manifold": manifold, "inner_latch": inner_latch})
    (TEXTURES / "emission").mkdir(exist_ok=True)
    for level in range(1, 5):
        for name, drawing in static.items():
            save(name, level, drawing(level))
        for name, drawing in powered.items():
            tile = drawing(level)
            save(name, level, tile)
            save(f"emission/{name}", level, emission(tile, level, name))
    shell_variants("armor")
    column_models("interface", "interface_top", "interface_bottom")
    if complete:
        conductor_caps()
        shell_variants("ceramic")
        column_models("terminal", "controller_top", "interface_bottom")
        column_models("conduit", "conduit_cap", "conduit_cap")
    status()
