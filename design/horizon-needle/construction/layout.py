"""Horizon Needle, a block-built civilian vessel. Authoring origin: centre of the habitation sphere.

Axes are Minecraft XYZ. The positive X axis runs to the nose, and the dock looks north (-Z).
Each cell is (material, step). A later detail on an earlier part stays in its original step.
"""
from itertools import product
from math import atan2, cos, hypot, pi, sin, sqrt

# Air and the two placeholders stay at 0/1/2. Lights keep their full, non-directional state.
PALETTE = (
    ("minecraft:air", "空气", "#000000"),
    ("minecraft:diamond_block", "主控占位", "#62E7DF"),
    ("minecraft:diamond_ore", "接口占位", "#749598"),
    ("gtceu:black_large_metal_sheet", "黑色粗纹金属板方块", "#141414"),
    ("gtceu:inert_machine_casing", "聚四氟乙烯化学惰性机械方块", "#353535"),
    ("gtceu:watertight_casing", "防水机械方块", "#273E44"),
    ("gtceu:robust_machine_casing", "强化钨钢机械方块", "#647388"),
    ("gtceu:clean_machine_casing", "洁净不锈钢机械方块", "#B5B5C5"),
    ("gtceu:plascrete", "塑料混凝土", "#CED4D5"),
    ("gtceu:white_large_metal_sheet", "白色粗纹金属板方块", "#D6D6D6"),
    ("gtceu:orange_metal_sheet", "橙色金属板方块", "#AB430A"),
    ("gtceu:bronze_pipe_casing", "青铜管道方块", "#7C6038"),
    ("gtceu:industrial_steam_casing", "工业蒸汽机械方块", "#C29456"),
    ("gtceu:stainless_evaporation_casing", "不锈钢蒸发机械方块", "#BD9A6F"),
    ("gtceu:white_borderless_lamp[bloom=false,inverted=true,lit=true,powered=false]", "白色无框灯", "#ECF2F2"),
    ("gtceu:orange_borderless_lamp[bloom=false,inverted=true,lit=true,powered=false]", "橙色无框灯", "#BE5E27"),
)
AIR, CTRL, PORT, BLACK, COAL, TEAL, STEEL, SILVER, ICE, WHITE, EMBER, PIPE, GOLD, BRASS, LAMP, AMBER = range(len(PALETTE))
STAGES = ("中轴与码头", "球舱与抱臂", "弧翼", "针艏")
CONTROL = (0, 0, -36)
DOCK_PORTS = ((-3, 0, -36), (3, 0, -36))
TIP = (206, 0, 0)
DECKS = (-12, -2, 8, 17)
# Each flight advances one block per rise. The second reverses direction on the landing.
FLIGHTS = ((-5, -12, 12, 1, 10), (5, -2, 16, -1, 10), (-5, 8, 12, 1, 9))


def curve(t, points):
    """Piecewise cubic Hermite with monotone tangents. No overshoot at the wing tips."""
    if t <= points[0][0]:
        return points[0][1]
    if t >= points[-1][0]:
        return points[-1][1]
    def slope(i):
        a, b = points[i:i+2]
        return (b[1] - a[1]) / (b[0] - a[0])
    def tangent(i):
        if i == 0:
            return slope(0)
        if i == len(points)-1:
            return slope(i-1)
        left, right = slope(i-1), slope(i)
        return 2*left*right/(left+right) if left*right > 0 else 0
    i = next(i for i in range(len(points)-1) if points[i+1][0] >= t)
    x0, a = points[i]
    x1, b = points[i+1]
    u = (t-x0)/(x1-x0)
    return a+(b-a)*u*u*(3-2*u)+(x1-x0)*u*(1-u)*((1-u)*tangent(i)-u*tangent(i+1))


def grip_frame(x):
    """Centre radius and two half-dimensions shared by the cells and the curved shell."""
    return (
        curve(x, ((-44, 22), (-25, 29.5), (-5, 32.5), (9, 32), (21, 28), (29, 20), (38, 9))),
        curve(x, ((-44, .55), (-30, 3.1), (-4, 5), (13, 5.3), (38, 3.8))),
        curve(x, ((-44, .65), (-30, 1.5), (-5, 2.8), (17, 4), (38, 3.6))),
    )


def wing_frame(u):
    """Chord endpoints, twist and half thickness at a span station."""
    return (
        curve(u, ((7, 28), (15, 24), (26, 20), (38, 14), (47, 6),
                  (54, -4), (60, -17), (65, -32), (66, -33))),
        curve(u, ((7, 101), (15, 85), (26, 62), (38, 49), (47, 42),
                  (54, 34), (60, 22), (64, 5), (66, -24))),
        curve(u, ((7, 0), (20, -1), (38, 0), (54, 4), (66, 6))),
        curve(u, ((7, 5.2), (16, 5.8), (28, 4.7), (46, 3.4), (60, 2), (66, .7))),
    )


def shaft_radius(x):
    return curve(x, ((38, 9.2), (49, 9.8), (66, 8), (82, 7), (95, 8.5),
                     (111, 7.1), (126, 5.3), (154, 4), (174, 2.6), (193, 1.3), (206, 0)))


def fairing_frame(x):
    return (curve(x, ((38, 10), (53, 14.5), (68, 14), (96, 10), (114, 8), (129, 4))),
            curve(x, ((38, 4), (58, 3.8), (91, 3), (113, 2), (129, .7))))


class Ship:
    def __init__(self):
        self.cells = {}
        self.stage = 1

    def put(self, x, y, z, material, *, under=False):
        p = (x, y, z)
        prev = self.cells.get(p)
        if prev and under:
            return
        if material == AIR:
            self.cells.pop(p, None)
        else:
            self.cells[p] = (material, prev[1] if prev else self.stage)

    def box(self, a, b, material):
        for x in range(a[0], b[0]+1):
            for y in range(a[1], b[1]+1):
                for z in range(a[2], b[2]+1):
                    self.put(x, y, z, material)

    def spine(self):
        # Paired lines of the longitudinal truss, with two transverse doorways.
        for x in range(-24, 48):
            for y in range(-13, 14):
                for z in range(-13, 14):
                    u, v = sorted((abs(y), abs(z)), reverse=True)
                    if x < 16:
                        if 12 <= abs(x) <= 14 and -1 <= y <= 2 and abs(z) >= 3:
                            continue
                        if (4 <= u <= 5 and v <= 2) or (u == 3 and v in (2, 3)):
                            self.put(x, y, z, PIPE if v == 0 else STEEL)
                        if abs(x) in (9, 17, 23) and 3 <= u <= 6 and v <= 3:
                            self.put(x, y, z, GOLD if u == 6 else TEAL)
                        continue
                    r = hypot(y, z)
                    outer = curve(x, ((16, 6), (22, 12), (26, 13), (30, 11), (37, 12), (47, 8)))
                    if r > outer or (r < outer-2.4 and x not in (21, 26, 31, 41) and u > 2):
                        continue
                    mat = STEEL if v < u*.6 else TEAL
                    if x in (21, 22, 30, 31, 40, 41, 46):
                        mat = COAL if x in (21, 31, 41) else GOLD
                    elif v <= 1:
                        mat = EMBER if v == 0 else PIPE
                    self.put(x, y, z, mat)

        # Interior walkway through the north side. Its floor is two blocks below the centreline.
        for x in range(-9, 10):
            for z in range(-41, 0):
                if abs(x) <= (9 if -40 <= z <= -29 else 7 if z == -41 else 8):
                    mat = TEAL if z in (-41, -36, -28, -16) or abs(x) in (8, 9) else STEEL
                    if (x == 0 and z > -28) or abs(x) == 7 or z == -40 and x % 3 == 0:
                        mat = GOLD
                    self.put(x, -2, z, mat)
                    if abs(x) <= 4 and -37 <= z <= -6:
                        self.put(x, -3, z, COAL if abs(x) < 4 else BRASS)
        for x in range(-8, 9):
            for y in range(-1, 4):
                if abs(x) <= 4 or abs(x) == 8 or y == 3:
                    self.box((x, y, -36), (x, y, -32), TEAL if y != 3 else STEEL)
                    self.put(x, y, -36, GOLD if y == 2 or abs(x) == 4 else COAL)
        for s in (-1, 1):
            for x in range(5, 8):
                self.box((s*x, 3, -34), (s*x, 3, -9), SILVER if x != 6 else EMBER)
            for z in (-39, -35, -31):
                self.put(s*9, -1, z, BRASS)
            for z in range(-39, -30):
                self.put(s*9, 0, z, SILVER)
            for z in (-34, -29, -24, -19, -14, -9):
                self.put(s*6, 3, z, LAMP)
            for z in (-39, -31):
                self.put(s*9, 0, z, AMBER)
            self.put(s*4, 2, -36, LAMP)
        self.box((-1, 2, -36), (1, 2, -36), AMBER)
        self.put(*CONTROL, CTRL)
        for port in DOCK_PORTS:
            self.put(*port, PORT)

    def habitat(self):
        # Hollow sphere with four habitable decks. Only the north entrances cut the shell.
        self.stage = 2
        for x in range(-27, 28):
            for y in range(-27, 28):
                for z in range(-27, 28):
                    r = sqrt(x*x+y*y+z*z)
                    if r > 27.44:
                        continue
                    if r >= 25.6:
                        rho = hypot(y, z)
                        a = atan2(z, y)
                        # Sixteen recessed gores, two latitudes and a segmented aft aperture.
                        seam = abs(sin(8*a))*rho < 3.0
                        mat = BLACK
                        if (seam and x >= -22) or x in (10, -12):
                            mat = COAL
                        if 16 <= x <= 19:
                            mat = (TEAL, PIPE, EMBER, GOLD)[x-16]
                        if -6 <= x <= -4:
                            mat = EMBER if x == -5 else PIPE
                        if x < -22:
                            mat = BLACK if rho < 9 else COAL if rho < 11 else BLACK
                            if 8.3 <= rho < 9.35 or 14 <= rho < 15:
                                mat = GOLD if cos(8*a) > -.55 else TEAL
                            if 10.4 <= rho < 12.9 and cos(8*a) > .5:
                                mat = AMBER
                        if -21 <= x <= 9 and x % 7 in (0, 1, 2) and abs(y) in (7, 14) and abs(z) > 9:
                            mat = LAMP if abs(y) == 14 else AMBER
                        self.put(x, y, z, mat, under=True)
                    elif y in DECKS and (y == -2 or hypot(x, z) >= (10 if y != 17 else 7)):
                        radial = hypot(x, z)
                        mat = STEEL if min(abs(x), abs(z)) < 3 else TEAL
                        if int(radial) in (10, 18):
                            mat = BRASS
                        if x % 7 == 0 and z % 7 == 0:
                            mat = LAMP
                        self.put(x, y, z, mat, under=True)
                    elif -20 <= y <= 20 and abs(x) in (11, 12) and abs(z) in (11, 12):
                        mat = PIPE if abs(z) == 11 else SILVER
                        if y in (-9, 1, 11):
                            mat = LAMP if abs(x) == 11 else GOLD
                        self.put(x, y, z, mat, under=True)
        # Annular dock ribs are carried by the forward shell and the aft clamps, not floating.
        for x in range(-9, 23):
            reach = sqrt(27**2-x*x)
            for y in range(-31, 32):
                for z in range(-31, 32):
                    r, a = hypot(y, z), atan2(z, y)
                    d = r-reach
                    if d < 0:
                        continue
                    if -6 <= x <= -3 and d <= 2.1 and (x == -4 or cos(4*a) > -.88):
                        mat = (COAL, AMBER, GOLD, BRASS)[x+6]
                    elif 12 <= x <= 18 and d <= 3.3 and (d <= 1 or cos(8*a) > -.87):
                        mat = (TEAL, PIPE, AMBER, GOLD, GOLD, TEAL, STEEL)[x-12]
                    elif 18 < x and d < 1.4 and cos(8*a) > .2:
                        mat = SILVER
                    else:
                        continue
                    self.put(x, y, z, mat, under=True)

    def clamps(self):
        # Four independent swept fingers. A warm channel faces the sphere, with a plated back.
        for x in range(-44, 39):
            radius, half, thick = grip_frame(x)
            for u in range(int(radius-thick)-1, int(radius+thick)+2):
                for v in range(-6, 7):
                    height = (u-radius)/thick
                    width = abs(v)/half
                    if max(abs(height), width) > 1 or abs(height)+width > 1.7:
                        continue
                    mat = WHITE
                    if height < -.35:
                        mat = EMBER if width < .72 else PIPE
                    elif width > .68:
                        mat = GOLD if height < .2 else COAL
                    elif abs(v) <= 1 and x > -28 and (x < 8 or x > 12):
                        mat = AMBER if v == 0 else TEAL
                    if x in (-23, -22, 8, 9, 24, 25):
                        mat = COAL if x in (-23, 8, 24) else BRASS
                    if x < -36:
                        mat = GOLD if width < .6 else EMBER
                    for y,z in ((v,u),(v,-u),(u,v),(-u,v)):
                        self.put(x, y, z, mat, under=True)
        # Keep both entrances open after fitting the rear grips.
        for lo in (-7, 5):
            self.box((lo, -1, -39), (lo+2, 2, -9), AIR)
            for z in (-35, -29, -23, -17, -11):
                self.box((lo, -2, z), (lo+2, -2, z), GOLD)

    def galleries(self):
        # Inside-edge rails. The main deck is continuous under the axial frame.
        for y in (-12, 8, 17):
            radius = 7 if y == 17 else 10
            for x in range(-radius, radius+1):
                for z in range(-radius, radius+1):
                    if radius <= hypot(x, z) < radius+1:
                        self.put(x, y+1, z, LAMP if min(abs(x), abs(z)) == 0 else STEEL)
        for s in (-1, 1):
            # Hatches in the forward bulkhead give access to both sides of the axle.
            self.box((21, -1, s*5-1), (21, 2, s*5+1), AIR)
            self.put(21, 3, s*5, LAMP)
            for z in (-5, 5):
                self.box((s*13-2, 3, z), (s*13+2, 3, z), STEEL)
                self.put(s*13, 3, z, LAMP)
                for x in (11, 15):
                    self.box((s*x, -1, z), (s*x, 2, z), BRASS)
            for z in (-21, -15, -9):
                self.put(s*3, -2, z, LAMP)
        # Full-block stairs with three clear lanes, four empty cells over every tread,
        # and a second stepped layer underneath to link consecutive treads by their faces.
        for start, y0, z, direction, rise in FLIGHTS:
            for i in range(rise+1):
                x, y = start+direction*i, y0+i
                for lane in (-1, 0, 1):
                    self.box((x, y+1, z+lane), (x, y+4, z+lane), AIR)
                    self.put(x, y, z+lane, LAMP if lane == 0 and i%4 == 0 else SILVER)
                    self.put(x, y-1, z+lane, COAL)
                for edge in (-2, 2):
                    if i not in (0, rise):
                        self.put(x, y, z+edge, STEEL)
                        self.put(x, y+1, z+edge, AMBER if i in (1, rise-1) else BRASS)
            # Close each side of the opening at the upper deck.
            for i in range(rise-4, rise):
                x = start+direction*i
                for edge in (-2, 2):
                    self.put(x, y0+rise+1, z+edge, STEEL)
            self.box((start+direction*(rise-5), y0+rise+1, z-1),
                     (start+direction*(rise-5), y0+rise+1, z+1), BRASS)

    def sails(self):
        self.stage = 3
        # Mirror the loft in Y and Z. The blade section bends away from the 4:3 root
        # as it extends. A tapered slot separates the bronze spar from the white skin.
        for y in range(1, 61):
            for z in range(1, 59):
                u, v = (4*y+3*z)/5, (4*z-3*y)/5
                if not 7 <= u <= 66:
                    continue
                a, b, twist, thickness = wing_frame(u)
                if abs(v-twist) > thickness+2:
                    continue
                for x in range(round(a), round(b)+1):
                    f = max(0, min(1, (x-a)/(b-a)))
                    # Fade camber into the tip. A full bend here jumps a voxel in the
                    # thinnest cross-section and leaves the trailing point unattached.
                    ridge = twist + 1.5*sin(f*pi)*(u-10)/55*min(1, (66-u)/7)
                    t = abs(v-ridge)/thickness
                    if t > .49+.54*sin(pi*f)**.58:
                        continue
                    aperture = ((u-36)/18.2)**2 + ((f-.327-.055*cos(u*pi/25))/.11)**2
                    if aperture < 1 or (u < 15 and x > 54 and abs(v) > 3.6):
                        continue
                    mat = ICE if t > .39 else SILVER
                    if f < .06:
                        mat = GOLD
                    elif f < .135:
                        mat = EMBER
                    elif f < .18 or aperture < 1.46:
                        mat = COAL
                    elif f > .93:
                        mat = WHITE
                    elif f > .875:
                        mat = TEAL
                    elif f > .82 and u < 52:
                        mat = BRASS
                    elif f > .75 and u < 52:
                        mat = WHITE
                    elif abs(u + 4*f - 48) < .75 or abs(u-6*f-24) < .7:
                        mat = STEEL
                    elif u <= 20 and f < .68:
                        mat = TEAL if int(u) % 6 not in (0,1) else PIPE
                    if (u-40)**2/43+(f-.66)**2/.005 < 1:
                        mat = GOLD if t > .6 else EMBER
                    if u > 63 and f < .72:
                        mat = WHITE
                    for i in (-1, 1):
                        for j in (-1, 1):
                            self.put(x, i*y, j*z, mat, under=True)

    def needle(self):
        self.stage = 4
        for x in range(38, TIP[0]+1):
            # A four-chined shell comes to a single point. Slots open onto the inner line.
            r = shaft_radius(x)
            for y in range(-12, 13):
                for z in range(-12, 13):
                    u, v = sorted((abs(y), abs(z)), reverse=True)
                    # Central filament remains visible through the four ventral cuts.
                    if u == 0:
                        self.put(x, y, z, (GOLD if x < 200 else WHITE), under=True)
                        continue
                    d = u+.57*v
                    if d > r+.15:
                        continue
                    if x < 129 and d < r-2.2 and u > 1 and x not in (54, 85, 98, 114, 126):
                        continue
                    mat = ICE
                    if u == 1 and x < 127:
                        mat = EMBER if v == 0 else PIPE
                    elif v < 1:
                        mat = GOLD if x >= 86 else EMBER
                    elif v <= 1 and r >= 4:
                        mat = TEAL
                    elif u-v <= 1 and x < 118:
                        mat = STEEL
                    if 52 <= x <= 89:
                        if v <= 1 and u >= 3 and 57 <= x <= 82:
                            continue
                        mat = COAL if v == 2 else TEAL if v > 2 else EMBER
                        if x % 8 in (0,1) and v > 2:
                            mat = BRASS
                    if x in (47, 48, 53, 84, 86, 97, 98, 112, 126, 147):
                        mat = COAL if x in (47, 53, 84, 97, 112, 126) else GOLD
                    if x >= 177:
                        mat = AMBER if v == 0 else WHITE
                    self.put(x, y, z, mat, under=True)
            # Four raised bevels form a split fairing, converging back into the shaft.
            if x > 129:
                continue
            distance, width = fairing_frame(x)
            for a in range(round(distance)-4, round(distance)+5):
                for b in range(-4,5):
                    if abs(a-distance)+.55*abs(b) > .85*width or abs(b) > width:
                        continue
                    mat = WHITE if a > distance else EMBER if abs(b) < 2 else COAL
                    if b == 0 and 49 < x < 105:
                        mat = AMBER
                    if x in (48, 80, 81, 91):
                        mat = TEAL
                    for y,z in ((a,b),(-a,b),(b,a),(b,-a)):
                        self.put(x, y, z, mat, under=True)

    def finish(self):
        # Hollow closed bays only. Keep tip, root, ribs every eight radial blocks
        # and transverse webs every thirteen blocks. Check the 26 neighbours against
        # the original wings, so a sloping skin retains its edge and corner supports.
        wings = {p for p, (_, step) in self.cells.items() if step == 3}
        around = list(product((-1, 0, 1), repeat=3))
        for x, y, z in wings:
            span = 4*abs(y)+3*abs(z)
            if 55 < span < 310 and span % 40 > 5 and abs(x) % 13:
                if all((x+i, y+j, z+k) in wings for i,j,k in around):
                    del self.cells[x, y, z]

        # An opaque six-sided enclosure has no light path. Use cladding inside it.
        faces = ((1,0,0), (-1,0,0), (0,1,0), (0,-1,0), (0,0,1), (0,0,-1))
        for (x,y,z), (mat, step) in self.cells.items():
            if mat in (AMBER, LAMP) and all((x+i, y+j, z+k) in self.cells for i,j,k in faces):
                self.cells[x, y, z] = (EMBER if mat == AMBER else WHITE, step)

    def build(self):
        self.spine()
        self.habitat()
        self.clamps()
        self.galleries()
        self.sails()
        self.needle()
        self.finish()
        return self.cells
