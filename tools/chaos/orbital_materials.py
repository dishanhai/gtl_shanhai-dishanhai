"""Hand-drawn hard-pixel surfaces for the orbital equipment (one unit is one texel)."""

from geometry import definition

SIZE = 16
DIRECTIONS = ("north", "south", "east", "west", "up", "down")
DEVICES = definition("orbital-devices")
ACCENTS = {
    "structure": "#C3CDD6", "compute": "#80D8FF", "data": "#80D8FF",
    "energy": "#FFEBBC", "matter": "#AC99D3", "control": "#80D8FF",
}
DUCTS = {"data_bus": "data", "vacuum_duct": "energy", "matter_duct": "matter"}
STRUCTURE = {"alloy", "armor", "beam", "ceramic", "shell_frame", "shell_joint", "ring_joint",
             "node_hull", "deck", "heat_sink", "exchange"}
SIX_FACE = set(DEVICES) - STRUCTURE - DUCTS.keys()
FACING = SIX_FACE - {"stabilizer", "confinement", "phase_crystal"}
WHITE = (226, 233, 240)
GOLD = (213, 183, 123)
INK = (13, 20, 31)


def rgb(color):
    return tuple(bytes.fromhex(color[1:]))


def shade(color, factor):
    return tuple(min(round(channel * factor), 255) for channel in color)


class Tile:
    def __init__(self, base):
        self.base = base
        self.low = shade(base, .44)
        self.mid = shade(base, .72)
        self.high = shade(base, 1.34)
        self.image = [(*base, 255)] * 256
        self.mask = [(0, 0, 0, 0)] * 256

    def rect(self, x, y, width, height, color, lit=False):
        for v in range(y, y + height):
            for u in range(x, x + width):
                if not (0 <= u < SIZE and 0 <= v < SIZE):
                    raise ValueError((u, v))
                i = v * SIZE + u
                self.image[i] = (*color, 255)
                self.mask[i] = (*color, 255) if lit else (0, 0, 0, 0)

    def pixels(self, x, y, rows, colors):
        for row, values in enumerate(rows):
            for col, value in enumerate(values):
                if value != ".":
                    color = colors[value]
                    self.rect(x + col, y + row, 1, 1, color, value == "e")


def stepped(tile, x, y, w, h, color):
    tile.rect(x + 2, y, w - 4, h, color)
    tile.rect(x, y + 2, w, h - 4, color)
    tile.rect(x + 1, y + 1, w - 2, h - 2, color)


def structure(key):
    family, color, *_ = DEVICES[key]
    t = Tile(rgb(color))
    r = t.rect
    b, d, s, h = t.base, t.low, t.mid, t.high
    if key == "alloy":
        for y in (3, 12):
            r(0, y, 16, 1, s)
            r(0, y + 1, 16, 1, h)
        r(5, 7, 7, 1, s)
        r(6, 8, 5, 1, h)
    elif key == "armor":
        # The broad overlapping cheeks alternate across a staggered scarf joint.
        upper = shade(b, 1.12)
        for x in range(16):
            seam = 9 - min(x, 15-x) // 2
            r(x, 0, 1, seam, upper)
            r(x, seam, 1, 2, s)
            r(x, seam + 2, 1, 1, shade(b, 1.20))
            r(x, 14, 1, 2, shade(b, .92))
        r(0, 0, 16, 1, shade(b, .92))
        r(10, 0, 2, 3, s)
        r(10, 13, 2, 3, s)
        for x, y in ((2, 4), (11, 12)):
            r(x, y, 3, 2, shade(b, .78))
            r(x+1, y, 1, 1, shade(b, 1.14))
    elif key == "beam":
        r(0, 3, 16, 10, s)
        r(0, 5, 16, 6, d)
        for x in range(16):
            y = 5 + (x % 8 if x % 8 < 4 else 7 - x % 8)
            r(x, y, 1, 2, h)
            r(x, y + 2, 1, 1, s)
        for y in (2, 12):
            r(0, y, 16, 1, h)
    elif key == "ceramic":
        # Molded dielectric ribs sit above a recessed violet expansion joint.
        r(0, 7, 16, 3, shade(b, .70))
        r(0, 8, 16, 1, (116, 111, 145))
        for x in (1, 6, 11):
            r(x, 3, 4, 4, shade(b, .94))
            r(x+1, 2, 2, 5, (218, 222, 231))
            r(x, 10, 4, 3, shade(b, .88))
            r(x+2, 10, 2, 2, (222, 223, 233))
    elif key == "shell_frame":
        r(0, 6, 16, 5, s)
        r(0, 7, 16, 3, d)
        r(0, 6, 16, 1, shade(b, 1.19))
        r(0, 10, 16, 1, shade(b, .82))
        for x in (2, 10):
            r(x, 3, 3, 10, s)
            r(x + 1, 3, 1, 9, shade(b, 1.14))
            r(x - 1, 5, 5, 1, shade(b, 1.19))
            r(x + 1, 9, 1, 1, d)
    elif key == "shell_joint":
        r(0, 6, 16, 4, s)
        r(6, 0, 4, 16, s)
        stepped(t, 2, 2, 12, 12, d)
        stepped(t, 3, 3, 10, 10, h)
        stepped(t, 5, 5, 6, 6, b)
        r(6, 7, 4, 2, d)
        r(7, 6, 2, 1, s)
    elif key == "ring_joint":
        r(0, 5, 16, 6, d)
        for x in (3, 11):
            r(x, 2, 2, 12, h)
            r(x + 1, 3, 2, 10, s)
        r(5, 6, 6, 4, h)
        r(6, 7, 4, 2, b)
        r(1, 7, 2, 2, s)
        r(13, 7, 2, 2, s)
    elif key == "node_hull":
        r(0, 4, 16, 8, s)
        r(0, 5, 16, 1, h)
        for x in (3, 9):
            stepped(t, x, 6, 5, 5, d)
            r(x + 1, 8, 3, 1, h)
        r(0, 12, 16, 1, d)
    elif key == "deck":
        # A continuous inset guide and low-contrast embossed anti-slip treads.
        r(0, 11, 16, 3, shade(b, .81))
        r(0, 11, 16, 1, shade(b, 1.12))
        r(0, 13, 16, 1, shade(b, .68))
        for start, y in ((1, 3), (7, 7)):
            for x in (start, start + 4):
                r(x, y, 3, 1, shade(b, 1.17))
                r(x+1, y+1, 3, 1, shade(b, .82))
    elif key == "heat_sink":
        r(0, 2, 16, 12, d)
        for x in range(1, 16, 3):
            r(x, 0, 2, 16, s)
            r(x, 0, 1, 15, h)
        r(0, 3, 16, 1, b)
    elif key == "exchange":
        r(0, 2, 16, 12, s)
        for x in (0, 5, 10):
            r(x, 3, 4, 4, b)
            r(x + 1, 8, 5, 4, b)
        r(0, 7, 16, 1, d)
        r(0, 13, 16, 1, h)
        for x in (1, 6, 11):
            r(x, 4, 2, 1, shade(rgb(ACCENTS[family]), .76), True)
    if key in ("armor", "shell_frame"):
        # Shared lateral support tabs meet at the same height and use the same alloy.
        for x in (0, 13):
            r(x, 7, 3, 1, shade(b, 1.08))
            r(x, 8, 3, 1, shade(b, .78))
    return t


# Eligible sockets are physical connectors. Other illuminated pixels belong to each mechanism.
# Horizontal codes rotate with facing; "*" means a socket on every face.
SOCKETS = {
    "data": {"logic": "*", "parallel": "*", "storage": "*", "sync": "*",
             "switch": "*", "matrix": "*", "controller": ("south",)},
    "energy": {"converter": "*", "extractor": ("north", "south"), "stabilizer": "*"},
    "matter": {"capture": "*", "decomposer": "*"},
}

PORT_PIXELS = frozenset((x, y) for y in (7, 8) for x in (7, 8))


def socket(t, family, x=5, y=5):
    r = t.rect
    accent = rgb(ACCENTS[family])
    r(x, y, 6, 6, t.high)
    r(x + 1, y + 1, 4, 4, INK)
    if family == "data":
        r(x, y + 2, 1, 2, WHITE)
        r(x + 5, y + 2, 1, 2, WHITE)
    elif family == "energy":
        r(x + 2, y, 2, 1, GOLD)
        r(x + 2, y + 5, 2, 1, GOLD)
    else:
        for dx, dy in ((0, 0), (0, 5), (5, 0), (5, 5)):
            r(x + dx, y + dy, 1, 1, t.mid)
    r(x + 2, y + 2, 2, 2, accent, True)


def ring(t, x, y, width, color, inside):
    stepped(t, x, y, width, width, color)
    stepped(t, x + 1, y + 1, width - 2, width - 2, inside)


def device(key, face):
    family, color, *_ = DEVICES[key]
    t = Tile(rgb(color))
    r = t.rect
    b, d, s, h = t.base, t.low, t.mid, t.high
    a = rgb(ACCENTS[family])
    # Face-specific mount rails preserve direction without outlining every block.
    if face in ("north", "south"):
        r(1, 2, 14, 12, s)
        r(2, 3, 12, 10, d)
    elif face in ("up", "down"):
        for x in (2, 12):
            r(x, 1, 2, 14, d)
        r(4, 13 if face == "down" else 2, 8, 1, h)
    else:
        for y in (2, 13):
            r(0, y, 16, 1, h if face == "east" else s)
    if key == "logic":
        r(4, 4, 8, 8, h if face == "north" else b)
        for i in (3, 6, 9, 12):
            r(i, 2, 1, 3, WHITE)
            r(i, 11, 1, 3, h)
            if face in ("north", "up"):
                r(2, i, 3, 1, h)
                r(11, i, 3, 1, WHITE)
        r(4, 4, 2, 1, INK)
    elif key == "switch":
        for x, y in ((2, 5), (11, 5), (5, 2), (5, 11)):
            w, ht = (3, 6) if x in (2, 11) else (6, 3)
            r(x, y, w, ht, s)
            r(x + 1, y + 1, w - 2, ht - 2, a, True)
        if face in ("north", "up"):
            for x, y in ((1, 3), (13, 3), (1, 12), (13, 12)):
                r(x, y, 2, 1, h)
    elif key == "sync":
        ring(t, 2, 2, 12, h, INK)
        ring(t, 4, 4, 8, s, d)
        for x, y in ((7, 2), (12, 7), (7, 12), (2, 7)):
            r(x, y, 2, 2, a, True)
        if face in ("east", "west"):
            r(7, 0, 2, 2, h)
    elif key == "parallel":
        for x, y in ((3, 3), (10, 3), (4, 10), (11, 10)):
            t.pixels(x, y, (".eh.", "ehsd", "ehsd", ".sd."), {"e": a, "h": WHITE, "s": h, "d": s})
        if face == "down":
            r(1, 14, 14, 1, h)
    elif key == "storage":
        for y in (2, 7, 12):
            r(2, y, 12, 3, h)
            r(3, y + 1, 9, 1, d)
            r(12, y + 1, 1, 1, a, True)
        r(2 if face in ("north", "up", "west") else 13, 3, 1, 10, b)
    elif key == "converter":
        if face in ("north", "south"):
            for x, sign in ((2, 1), (13, -1)):
                for y in range(4, 12):
                    n = min(y - 4, 11 - y)
                    r(x + n * sign, y, 1, 1, a if (face == "north") == (sign > 0) else h, n < 3)
            r(6, 3, 4, 1, GOLD, True)
            r(6, 12, 4, 1, h)
        elif face in ("east", "west"):
            for y in range(3, 14, 2):
                r(2, y, 11, 1, d)
                r(2 if face == "west" else 10, y, 3, 1, GOLD, True)
        else:
            for x in (3, 6, 9, 12):
                r(x, 4, 1, 9, h)
                r(x, 3 if face == "up" else 13, 1, 1, a, True)
            r(1 if face == "down" else 14, 5, 1, 6, s)
    elif key == "extractor":
        if face == "north":
            ring(t, 1, 1, 14, h, d)
            ring(t, 3, 3, 10, GOLD, INK)
            for x, y, w, ht in ((6, 2, 4, 1), (13, 6, 1, 4), (2, 6, 1, 4), (6, 13, 4, 1)):
                r(x, y, w, ht, a, True)
        elif face == "south":
            r(3, 2, 10, 12, h)
            r(4, 3, 8, 10, d)
            for y in (3, 12):
                r(5, y, 6, 1, a, True)
        else:
            for n in range(6):
                width = 12 - n
                x = 2 + n // 2
                y = 2 + n * 2 if face in ("up", "east") else 13 - n * 2
                if face in ("east", "west"):
                    r(y, x, 1, width, GOLD if n in (1, 4) else h, n in (1, 4))
                else:
                    r(x, y, width, 1, GOLD if n in (0, 3) else h, n in (0, 3))
            r(7, 7, 2, 2, a, True)
    elif key == "capture":
        stepped(t, 1, 1 if face == "north" else 2, 14, 14 if face == "north" else 12, INK)
        for y in range(3, 14, 2):
            lip = abs(y - 8) // 2
            r(2 + lip, y, 12 - 2 * lip, 1, h)
            r(3 + lip, y, 1, 1, a, True)
            r(12 - lip, y, 1, 1, a, True)
        r(3 if face in ("north", "east", "up") else 12, 3, 1, 10, s)
    elif key == "decomposer":
        for i in range(4):
            x, y, w = 1 + i, 2 + i * 3, 14 - 2 * i
            if face == "south":
                y = 13 - i * 3
            r(x, y, w, 2, h)
            r(x + 1, y + 1, w - 2, 1, d)
            for tooth in range(x + 2, x + w - 1, 2):
                r(tooth, y + 1, 1, 1, a, i in (0, 3))
    elif key == "confinement":
        for size, color in ((14, h), (10, s), (6, h)):
            ring(t, (16 - size) // 2, (16 - size) // 2, size, color, INK)
        for x, y in ((7, 1), (13, 7), (1, 7), (7, 13)):
            r(x, y, 2, 2, a, True)
    elif key == "stabilizer":
        for y in (3, 7, 11):
            r(1, y, 14, 2, d)
            r(1, y, 14, 1, s)
        for x, y in ((4, 5), (8, 9), (11, 1), (3, 12)):
            r(x, y, 2, 3, h)
            r(x, y + 1, 2, 1, a, True)
    elif key == "phase_crystal":
        r(2, 12, 12, 2, d)
        pattern = (
            "......h.....", ".....heh....", "....heeha...", "...heehhaa..",
            "..heehaaas..", ".heehhaaass.", "heehaaaaasss", "ehhaaaasssd.",
            ".haaasssdd..", "..hassddd...", "...hsddd....", "....sdd.....",
        )
        if face in ("south", "east", "down"):
            pattern = tuple(row[::-1] for row in pattern)
        t.pixels(2, 1, pattern, {"h": WHITE, "e": a, "a": h, "s": b, "d": s})
    elif key == "controller":
        if face == "north":
            r(1, 2, 14, 10, h)
            r(2, 3, 12, 8, INK)
            # Compact group mark: twin open arcs, law diamond and gold central star.
            t.pixels(4, 3, ("..a.w.a..", ".a..w..a.", "a..www..a", "a.wgggw.a",
                            "a..www..a", ".a..w..a.", "..a.w.a.."),
                     {"a": (127, 169, 198), "w": WHITE, "g": GOLD})
            r(3, 12, 6, 2, s)
            r(4, 12, 1, 1, a, True)
            r(10, 12, 3, 2, GOLD)
        elif face == "south":
            r(3, 1, 10, 14, h)
            r(4, 2, 8, 12, d)
            r(2, 7, 12, 2, GOLD)
            r(5, 3, 6, 1, a, True)
            r(5, 12, 6, 1, s)
        else:
            r(2, 5, 12, 6, d)
            r(3, 5, 8, 1, GOLD)
            for x in ((3, 6, 9) if face in ("west", "up") else (5, 8, 11)):
                r(x, 7, 1, 3, h)
            r(12, 8, 1, 1, a, True)
    eligible = SOCKETS.get("data" if family == "compute" or key == "controller" else
                           "energy" if key == "stabilizer" else family, {}).get(key, ())
    if eligible == "*" or face in eligible:
        socket(t, "data" if family in ("compute", "control") else "energy" if key == "stabilizer" else family)
    return t


def matrix(kind, edges):
    """Bits are left, right, top and bottom in the UV of the exposed face."""
    t = Tile(rgb(DEVICES["matrix"][1]))
    r = t.rect
    a = rgb(ACCENTS["compute"])
    if kind == "side":
        for x in (2, 12):
            r(x, 0, 2, 16, t.low)
            r(x, 0, 1, 16, t.high)
    elif kind == "maintenance":
        r(4, 2, 8, 11, t.low)
        r(5, 3, 6, 1, t.high)
        r(6, 12, 4, 2, GOLD)
    elif kind == "top":
        for y in (2, 12):
            r(0, y, 16, 2, t.low)
            r(0, y, 16, 1, t.high)
    else:
        for y in (3, 12):
            r(2, y, 12, 1, t.high)
    lengths = (("left", 0, 6, 5, 4), ("right", 11, 6, 5, 4),
               ("top", 6, 0, 4, 5), ("bottom", 6, 11, 4, 5))
    for bit, (_, x, y, w, h) in enumerate(lengths):
        if edges & (1 << bit):
            r(x, y, w, h, t.low)
            if w > h:
                r(x, 7, w, 2, a, True)
            else:
                r(7, y, 2, h, a, True)
        elif w > h:
            r(x + (0 if x == 0 else 3), 0, 2, 16, t.mid)
            r(x + (1 if x == 0 else 3), 0, 1, 16, t.high)
        else:
            r(0, y + (0 if y == 0 else 3), 16, 2, t.mid)
            r(0, y + (1 if y == 0 else 3), 16, 1, t.high)
    socket(t, "data")
    # Signal tracks meet the same shell on all four sides.
    for bit, (_, x, y, w, h) in enumerate(lengths):
        if edges & (1 << bit):
            r(5 if x == 0 else 10, 7, 1, 2, a, True) if w > h else r(7, 5 if y == 0 else 10, 2, 1, a, True)
    return t


def duct(key, part):
    family = DUCTS[key]
    t = Tile(rgb(DEVICES[key][1]))
    r = t.rect
    a = rgb(ACCENTS[family])
    b, d, s, h = t.base, t.low, t.mid, t.high
    if part == "joint":
        for x, y, w, h in ((4, 7, 8, 2), (7, 4, 2, 8)):
            r(x, y, w, h, a, True)
    elif part in ("terminal", "sealed", "housing", "adapter"):
        if part == "terminal":
            socket(t, family)
        elif part == "sealed":
            r(5, 5, 6, 6, h)
            r(6, 6, 4, 4, d)
            if family == "data":
                r(6, 7, 4, 2, s)
            elif family == "energy":
                r(7, 6, 2, 4, GOLD)
            else:
                r(7, 7, 2, 2, s)
        else:
            r(4, 4, 8, 8, s)
            r(4, 4, 8, 1, h)
            r(4, 11, 8, 1, h)
            if part == "adapter":
                r(4, 4, 2, 8, GOLD if family == "energy" else h)
                r(10, 4, 2, 8, h)
            elif family == "data":
                r(4, 6, 8, 1, h)
                r(4, 9, 8, 1, h)
            elif family == "energy":
                r(4, 7, 8, 2, GOLD)
            else:
                r(4, 4, 2, 8, d)
                r(10, 4, 2, 8, d)
    else:
        r(0, 5, 16, 6, s)
        if family == "data":
            r(0, 5, 16, 1, h)
            r(0, 10, 16, 1, h)
            for x in (3, 6, 9, 12):
                r(x, 6, 1, 4, d)
        elif family == "energy":
            for x in (2, 5, 10, 13):
                r(x, 5, 2, 6, GOLD)
        else:
            for x in (2, 6, 9, 13):
                r(x, 5, 1, 6, h)
                r(x + 1, 6, 1, 4, d)
        r(0, 7, 16, 2, a, True)
        if part == "rail_v":
            for attr in ("image", "mask"):
                src = getattr(t, attr)
                setattr(t, attr, [src[(15 - x) * 16 + y] for y in range(16) for x in range(16)])
    return t


def draw(key, family, color, face):
    """Canonical previews use the same pixels as the asset compiler."""
    if key == "matrix":
        return matrix({"up": "top", "down": "bottom", "south": "maintenance"}.get(face, "side"), 15)
    if key in DUCTS:
        return duct(key, "rail_u")
    return structure(key) if key in STRUCTURE else device(key, face)

