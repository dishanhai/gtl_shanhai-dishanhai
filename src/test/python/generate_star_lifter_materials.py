"""Draw Star Lifter tiers II–IV on the original 16-pixel grid, and their shared RGB signal masks."""
import argparse
from pathlib import Path

from PIL import Image, ImageDraw, ImageOps

ROOT = Path(__file__).resolve().parents[3]
TEXTURES = ROOT / "src/main/resources/assets/gt_shanhai/textures/block/star_lifter"
PARTS = ("beam", "armor", "ceramic", "socket", "conduit", "magnet", "extractor",
         "terminal", "interface", "inner_latch", "stellar")
# T1 violet casing, blue optics and amber service bus provide the material families.
# Ground, recess, shadow, plate, facet, edge, ceramic, edge ceramic, energy in glass, inset node.
PALETTES = {
    2: ("1a192d", "27273f", "32354e", "414662", "555d7b", "757e9f",
        "919db0", "b8c1cd", "885737", "d6a367"),
    3: ("161626", "232039", "302a49", "403554", "58476c", "78679a",
        "8f82a8", "b7aac6", "4f5e89", "a0a6dc"),
    4: ("151824", "202638", "2b3447", "39475b", "53627a", "808e9d",
        "a0aabe", "ccd3de", "625a4c", "cbc198"),
}
# Service panels retain the T1 amber contact inside a violet housing.
SERVICE = {
    2: "1b192d 2a293f 373951 484862 5e6080 767da0 909bad b8c1cd 865c42 cda070",
    3: "1d202e 2d2c40 393852 4b486b 615d88 877faa 9da4b6 b6c4d1 58658e a5add2",
    4: "181f26 242d3a 333d4a 465466 5b6f84 889cab 9cadbe c2d0d9 536a78 9fc0cb",
}
OPTICS = {
    2: ("4985bc", "a4c9ec"),
    3: ("5764ad", "bbc2f3"),
    4: ("485c87", "bccde7"),
}
SPECTRA = {
    2: ("#654323", "#fff0b8"),  # G-type, warm gold
    3: ("#53617e", "#f7f8ff"),  # white main sequence
    4: ("#294b9b", "#d9efff"),  # O-type, blue-white
}
FLOW, NODE, STATE = (255, 0, 0, 255), (0, 255, 0, 255), (0, 0, 255, 255)


class Tile:
    def __init__(self, tier, fill="d", family=None):
        palette = SERVICE[tier].split() if family == "service" else PALETTES[tier]
        self.colors = dict(zip("drsplhcven", ("#" + color for color in palette)))
        if family == "optics":
            self.colors.update(zip("en", ("#" + color for color in OPTICS[tier])))
        self.base = Image.new("RGB", (16, 16), self.colors[fill])
        self.mask = Image.new("RGBA", self.base.size)
        self.art = ImageDraw.Draw(self.base)
        self.signal = ImageDraw.Draw(self.mask)

    def rect(self, color, box, signal=None):
        self.art.rectangle(box, fill=self.colors[color])
        self.signal.rectangle(box, fill=signal or (0, 0, 0, 0))

    def shape(self, color, points, signal=None):
        self.art.polygon(points, fill=self.colors[color])
        self.signal.polygon(points, fill=signal or (0, 0, 0, 0))

    def chip(self, x, y, signal=NODE):
        self.rect("d", (x - 1, y - 1, x + 1, y + 1))
        self.rect("n", (x, y, x, y), signal)

    def octagon(self, color, inset, corner=2):
        a, b = inset, 15 - inset
        self.shape(color, [(a + corner, a), (b - corner, a), (b, a + corner),
                           (b, b - corner), (b - corner, b), (a + corner, b),
                           (a, b - corner), (a, a + corner)])

    def mount(self):
        for x, y in ((1, 2), (14, 2), (1, 13), (14, 13)):
            self.rect("d", (x, y - 1, x, y + 1))
            self.rect("h", (x, y, x, y))


def beam(tier):
    """Horizontal repeating rail. The upright model uses the exact same section rotated."""
    t = Tile(tier, "s")
    r = t.rect
    r("r", (0, 4, 15, 11))
    if tier == 2:
        for y in (3, 11):
            r("d", (0, y + 1, 15, y + 2))
            r("l", (0, y, 15, y))
        for x in (2, 10):
            r("p", (x, 6, x + 3, 10))
            r("h", (x, 6, x, 8))
            t.shape("s", [(x + 1, 7), (x + 3, 9), (x + 3, 10), (x + 2, 10), (x + 1, 9)])
    elif tier == 3:
        for x, y in ((0, 4), (8, 9)):
            t.shape("l", [(x, y), (x + 5, y), (x + 7, y + 2), (x + 7, y + 3),
                          (x + 3, y + 3), (x, y + 1)])
            r("r", (x + 1, y + 1, x + 4, y + 1))
        r("p", (0, 2, 15, 2))
        r("p", (0, 13, 15, 13))
        for x in (0, 15):
            r("r", (x, 3, x, 12))
            r("l", (x, 5, x, 5))
            r("l", (x, 10, x, 10))
    else:
        r("d", (0, 3, 15, 12))
        r("p", (0, 2, 15, 2))
        r("p", (0, 13, 15, 13))
        for x, y in ((2, 5), (8, 7), (13, 5)):
            r("s", (x - 1, y, x + 1, y + 4))
            r("l", (x, y + 1, x, y + 3))
    return t


def armor(tier):
    t = Tile(tier, "r")
    r, s = t.rect, t.shape
    if tier == 2:
        t.octagon("p", 1, 3)
        s("s", [(1, 6), (6, 6), (11, 11), (11, 14), (4, 14), (1, 11)])
        s("l", [(4, 2), (11, 2), (13, 4), (6, 4)])
        s("s", [(8, 6), (13, 6), (13, 10), (11, 9)])
    elif tier == 3:
        s("s", [(1, 1), (9, 1), (14, 6), (14, 9), (5, 9), (1, 5)])
        s("l", [(2, 2), (8, 2), (12, 6), (6, 6)])
        s("p", [(1, 7), (7, 7), (12, 12), (14, 12), (14, 14), (5, 14), (1, 10)])
        r("l", (7, 12, 11, 12))
    else:
        s("p", [(1, 1), (14, 1), (14, 4), (11, 7), (4, 7), (1, 10)])
        s("s", [(1, 12), (5, 8), (12, 8), (14, 6), (14, 14), (1, 14)])
        s("l", [(2, 2), (12, 2), (11, 3), (3, 3)])
        r("d", (5, 7, 10, 8))
        r("h", (6, 7, 8, 7))
    t.mount()
    return t


def ceramic(tier):
    t = Tile(tier, "s")
    r, s = t.rect, t.shape
    if tier == 2:
        for x in (1, 8):
            for y in (1, 8):
                r("c", (x, y, x + 5, y + 5))
                r("v", (x, y, x + 4, y))
                r("h", (x + 5, y + 1, x + 5, y + 5))
    elif tier == 3:
        for x, y in ((1, 1), (6, 6), (11, 11)):
            s("c", [(x, y), (14, y), (14, y + 3), (x + 2, y + 3), (x, y + 1)])
            r("v", (x + 1, y, 13, y))
        r("h", (2, 8, 4, 9))
        r("h", (5, 12, 8, 13))
    else:
        s("c", [(1, 1), (10, 1), (10, 4), (14, 4), (14, 11), (10, 11),
                 (10, 14), (1, 14), (1, 10), (4, 10), (4, 5), (1, 5)])
        s("v", [(6, 3), (8, 3), (8, 6), (12, 6), (12, 8), (8, 8), (8, 11),
                 (5, 11), (5, 9), (6, 9)])
        r("p", (0, 6, 2, 9))
        r("p", (11, 13, 13, 15))
    t.rect("n", (3, 14, 4, 14))
    return t


def socket(tier):
    t = Tile(tier, "s")
    r = t.rect
    t.octagon("d", 1)
    if tier == 2:
        r("p", (0, 6, 15, 9))
        r("p", (6, 0, 9, 15))
        r("e", (0, 7, 15, 8), FLOW)
        r("e", (7, 0, 8, 15), FLOW)
        t.octagon("r", 4)
        r("e", (6, 6, 9, 9), FLOW)
        t.chip(7, 7, STATE)
    elif tier == 3:
        for x, y in ((2, 2), (8, 8)):
            r("l", (x, y, x + 5, y + 1))
            r("p", (x, y, x + 1, y + 5))
            r("e", (x + 2, y + 4, x + 4, y + 4), FLOW)
            r("e", (x + 4, y + 2, x + 4, y + 4), FLOW)
        t.chip(7, 7, STATE)
    else:
        t.shape("l", [(0, 8), (4, 8), (4, 5), (9, 5), (9, 8), (15, 8),
                      (15, 9), (10, 9), (10, 7), (6, 7), (6, 10), (0, 10)])
        for x, y in ((2, 9), (5, 6), (8, 6), (10, 8), (13, 9)):
            t.chip(x, y, STATE if x == 8 else FLOW)
    if tier > 2:
        t.mount()
    return t


def conduit(tier):
    t = Tile(tier, "s")
    r = t.rect
    r("d", (0, 3, 15, 12))
    r("l", (0, 3, 15, 3))
    r("p", (0, 12, 15, 12))
    if tier == 2:
        r("r", (0, 6, 15, 9))
        r("e", (0, 7, 15, 8), FLOW)
        t.shape("n", [(5, 6), (9, 6), (11, 8), (9, 10), (5, 10), (7, 8)], FLOW)
    elif tier == 3:
        for y in (5, 10):
            r("r", (0, y - 1, 15, y + 1))
            r("e", (0, y, 15, y), FLOW)
        t.shape("n", [(7, 4), (10, 5), (7, 6)], FLOW)
        t.shape("n", [(8, 9), (5, 10), (8, 11)], FLOW)
    else:
        for x, y in ((1, 7), (6, 5), (11, 8)):
            r("p", (x, y, x + 3, y + 2))
            r("e", (x + 1, y + 1, x + 2, y + 1), FLOW)
        r("r", (0, 7, 15, 7))
        r("e", (6, 7, 7, 7), FLOW)
    return t


def magnet(tier):
    t = Tile(tier, "p", "optics")
    r, s = t.rect, t.shape
    t.octagon("d", 1, 3)
    if tier == 2:
        for x in (2, 11):
            r("l", (x, 4, x + 2, 11))
            for y in (5, 8):
                r("e", (x + 1, y, x + 2, y + 1), FLOW)
        r("r", (6, 3, 9, 12))
        t.chip(7, 7, STATE)
    elif tier == 3:
        for x, y in ((3, 3), (10, 3), (3, 10), (10, 10)):
            r("l", (x, y, x + 2, y + 2))
            r("e", (x + 1, y + 1, x + 2, y + 2), FLOW)
        s("p", [(7, 4), (11, 7), (8, 11), (4, 8)])
        t.chip(8, 8, STATE)
    else:
        t.octagon("l", 3)
        t.octagon("d", 4)
        r("p", (7, 2, 8, 13))
        r("p", (2, 7, 13, 8))
        for x, y in ((7, 3), (3, 8), (12, 7), (8, 12)):
            t.chip(x, y, FLOW)
        t.chip(7, 7, STATE)
    t.mount()
    return t


def extractor(tier):
    t = Tile(tier, "s")
    r, s = t.rect, t.shape
    t.octagon("l", 1, 3)
    t.octagon("d", 2, 3)
    t.colors["optic"] = "#" + OPTICS[tier][0]
    for x in (3, 12):
        r("optic", (x, 5, x, 10))
    if tier == 2:
        for y in (4, 7, 10):
            r("r", (3, y, 12, y + 1))
            r("e", (4, y, 11, y), FLOW)
            r("n", (7, y, 8, y), FLOW)
        t.chip(7, 13, STATE)
    elif tier == 3:
        t.octagon("e", 3, 3)
        t.octagon("d", 4, 2)
        s("p", [(3, 8), (8, 4), (12, 7), (8, 11)])
        s("e", [(5, 8), (8, 6), (10, 7), (8, 9)], FLOW)
        r("n", (7, 7, 8, 7), FLOW)
        t.chip(6, 12, STATE)
    else:
        s("p", [(3, 4), (11, 4), (11, 6), (13, 6), (13, 11), (8, 11),
                 (8, 13), (4, 13), (4, 10), (2, 10), (2, 7), (3, 7)])
        s("d", [(4, 6), (10, 6), (10, 8), (11, 8), (11, 10), (6, 10), (6, 8), (4, 8)])
        for x, y in ((4, 6), (8, 6), (6, 9), (10, 9)):
            r("e", (x, y, x + 1, y), FLOW)
        t.chip(10, 12, STATE)
    return t


def terminal(tier):
    t = Tile(tier, "r", "service")
    r = t.rect
    r("p", (1, 1, 14, 14))
    r("l", (1, 1, 14, 1))
    r("d", (2, 3, 13, 12))
    if tier == 2:
        t.octagon("e", 4)
        t.octagon("r", 5, 1)
        r("e", (6, 6, 9, 8), NODE)
        t.chip(8, 7, STATE)
    elif tier == 3:
        for x, y in ((3, 4), (9, 5), (6, 9)):
            r("p", (x, y, x + 3, y + 2))
            r("e", (x + 1, y + 1, x + 2, y + 1), NODE)
        t.chip(8, 8, STATE)
    else:
        for x, y in ((4, 5), (9, 4), (11, 8), (6, 10)):
            r("s", (x - 1, y - 1, x + 2, y + 2))
            r("e", (x, y, x + 1, y), NODE)
        t.chip(7, 7, STATE)
    return t


def interface(tier):
    t = Tile(tier, "s", "service")
    r = t.rect
    t.octagon("l", 1, 2)
    t.octagon("r", 2, 2)
    if tier == 2:
        r("d", (4, 5, 11, 10))
        for x in (5, 7, 9):
            r("e", (x, 6, x, 8), FLOW)
        t.chip(7, 11, STATE)
    elif tier == 3:
        for x, y in ((3, 4), (8, 8)):
            r("d", (x, y, x + 4, y + 4))
            r("e", (x + 1, y + 1, x + 3, y + 1), FLOW)
            r("l", (x + 1, y + 3, x + 3, y + 3))
        t.chip(11, 5, STATE)
    else:
        for x, y in ((4, 4), (9, 5), (4, 9), (9, 10)):
            r("d", (x - 1, y - 1, x + 2, y + 2))
            r("e", (x, y, x + 1, y), NODE)
        t.chip(7, 7, STATE)
    return t


def inner_latch(tier):
    # The existing model crops U=3..13. The carrier reaches both vertical edges.
    t = Tile(tier, "s", "service")
    r, s = t.rect, t.shape
    r("d", (4, 0, 11, 15))
    if tier == 2:
        for x in (5, 10):
            r("l", (x, 0, x, 15))
        s("p", [(6, 4), (10, 7), (10, 9), (6, 12), (6, 9), (8, 8), (6, 7)])
        r("e", (8, 7, 9, 8), NODE)
    elif tier == 3:
        r("p", (7, 0, 8, 15))
        for y in (2, 9):
            s("l", [(4, y), (8, y), (11, y + 4), (8, y + 4)])
            r("e", (7, y + 2, 8, y + 2), NODE)
    else:
        r("p", (4, 0, 4, 15))
        r("p", (11, 0, 11, 15))
        for x, y in ((7, 2), (9, 7), (6, 12)):
            r("s", (x - 1, y - 1, x + 1, y + 2))
            t.chip(x, y, NODE)
    return t


def controller(tier):
    t = Tile(tier, "s", "optics")
    r, s = t.rect, t.shape
    t.octagon("l", 1, 3)
    t.octagon("d", 2, 3)
    if tier == 2:
        t.octagon("p", 3)
        t.octagon("e", 4)
        s("n", [(7, 5), (10, 7), (8, 10), (5, 8)], NODE)
        r("e", (2, 7, 4, 8), FLOW)
        r("e", (11, 7, 13, 8), FLOW)
    elif tier == 3:
        s("e", [(2, 6), (8, 3), (13, 5), (8, 8)], FLOW)
        s("p", [(3, 10), (8, 7), (13, 9), (8, 13)])
        s("e", [(5, 10), (8, 8), (11, 9), (8, 11)], NODE)
        r("n", (7, 7, 8, 8), STATE)
    else:
        s("p", [(3, 9), (3, 5), (6, 5), (6, 3), (10, 3), (10, 6),
                 (12, 6), (12, 11), (9, 11), (9, 13), (5, 13), (5, 9)])
        r("d", (6, 6, 9, 9))
        for x, y in ((5, 6), (8, 5), (10, 8), (7, 11)):
            t.chip(x, y, NODE)
        r("n", (7, 7, 8, 8), STATE)
    return t


def stellar(tier):
    # Match the same frame 0 selected by stellar.png.mcmeta. Change RGB only.
    with Image.open(TEXTURES / "stellar.png") as source:
        gray = source.crop((0, 0, 16, 16)).convert("L")
    darkest, brightest = gray.getextrema()
    tile = Tile(tier)
    tile.base = ImageOps.colorize(gray, *SPECTRA[tier], blackpoint=darkest, whitepoint=brightest)
    return tile


def finished_face(tier, role):
    if role in ("beam_cap", "inner_latch_cap"):
        cap = Tile(tier, "s")
        cap.octagon("p", 2)
        cap.octagon("r", 4)
        for x in (5, 9):
            if tier == 2:
                cap.rect("l", (x, 5, x + 1, 10))
            elif tier == 3:
                cap.rect("l", (x, x, x + 1, x + 1))
                cap.rect("p", (x, 13 - x, x + 1, 14 - x))
            else:
                cap.rect("l", (x, 7, x, 8))
        if role == "inner_latch_cap":
            cap.rect("h", (7, 7, 8, 8))
        return cap
    if role == "conduit_cap":
        cap = Tile(tier, "s")
        cap.octagon("l", 2)
        cap.octagon("d", 3)
        if tier == 2:
            cap.rect("e", (6, 5, 9, 10), FLOW)
        elif tier == 3:
            for x in (5, 9):
                cap.rect("e", (x, 6, x + 1, 9), FLOW)
        else:
            for x, y in ((5, 6), (10, 6), (7, 9)):
                cap.chip(x, y, FLOW)
        return cap
    if role == "interface_top":
        cap = Tile(tier, "s")
        cap.octagon("p", 2)
        cap.octagon("r", 4)
        cap.rect("h", (5, 7, 10, 8))
        cap.rect("d", (7, 5, 8, 10))
        return cap
    if role == "manifold":
        split = socket(tier)
        for y in (5, 10):
            split.rect("l", (1, y, 4, y))
            split.rect("e", (11, y, 14, y), FLOW)
        return split
    if role in ("terminal_cap", "controller_top"):
        cap = Tile(tier, "r")
        cap.octagon("p", 1)
        cap.octagon("s", 3)
        for x in (5, 8, 11):
            cap.rect("l", (x, 4, x, 11 if role == "terminal_cap" else 8))
        return cap
    cover = armor(tier)
    if role == "controller_side":
        cover.rect("d", (4, 10, 11, 12))
        cover.rect("l", (5, 10, 10, 10))
    else:
        cover.rect("d", (4, 5, 11, 10))
        for y in (6, 9):
            cover.rect("p", (5 if role == "controller_bottom" else 6, y, 10, y))
    return cover


def materials(tier):
    tiles = {role: globals()[role](tier) for role in PARTS}
    # The T1 service belt and T2–T4 ring shells follow the same horizontal material axis.
    tiles["ring/beam"] = beam(tier)
    tiles["ring/beam"].rect("p", (0, 0, 15, 0))
    tiles["ring/conduit"] = conduit(tier)
    tiles["ring/conduit"].rect("p", (0, 15, 15, 15))
    tiles["ring/armor"] = armor(tier)
    tiles["ring/armor"].rect("s", (0, 15, 15, 15))
    tiles["controller"] = controller(tier)
    # Keep the existing GTCEu operating lamp visible in the face center.
    tiles["controller"].rect("d", (7, 7, 8, 8))
    for role in ("beam_cap", "conduit_cap", "inner_latch_cap", "terminal_cap", "manifold",
                 "controller_side", "controller_top", "controller_bottom", "interface_top", "interface_bottom"):
        tiles[role] = finished_face(tier, role)
    # Alternate face brightness, preserving the original weighted blockstate models.
    tiles["armor_seam"] = armor(tier)
    tiles["armor_seam"].rect("s", (2, 13, 4, 13))
    tiles["ceramic_seam"] = ceramic(tier)
    tiles["ceramic_seam"].rect("l", (7, 14, 9, 14))
    return tiles


def write_tiles(tier, rings_only, masks_only):
    for role, tile in materials(tier).items():
        if rings_only and not role.startswith("ring/"):
            continue
        if masks_only and role != "conduit_cap":
            continue
        filename = f"{role}_{tier}.png"
        if not masks_only:
            target = TEXTURES / filename
            target.parent.mkdir(parents=True, exist_ok=True)
            tile.base.save(target)
        if tile.mask.getbbox() is not None:
            target = TEXTURES / "emission" / filename
            target.parent.mkdir(parents=True, exist_ok=True)
            tile.mask.save(target)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--full", action="store_true", help="draw all upgrade textures (default)")
    mode.add_argument("--rings", action="store_true", help="draw only ring bands")
    mode.add_argument("--motion-masks", action="store_true", help="draw only the conductor cap masks")
    options = parser.parse_args()
    for level in range(2, 5):
        write_tiles(level, options.rings, options.motion_masks)
