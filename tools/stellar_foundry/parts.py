"""Star-relative mechanical parts. Y is up, north is -Z, all dimensions in blocks."""
import math

import numpy as np

# sRGB and Forge's four-bit Ka channel. Socket labels are decoded by the metal shader.
FINISHES = {
    'void': ('060B14', 0), 'recess': ('101828', 0), 'invar': ('1A273B', 0),
    'armor': ('303F57', 0), 'shield': ('22324B', 0), 'edge': ('3D5169', 0),
    'rail': ('516982', 0), 'bevel': ('7D93A5', 0), 'nickel': ('B2BEC2', 0),
    'ceramic': ('C0CDD4', 0), 'copper': ('BE713F', 0), 'brass': ('E3AE62', 0),
    'oxide': ('663825', 0), 'grille': ('122D3C', 0), 'titanium': ('62697B', 0),
    'guide': ('2789B9', 7), 'socket': ('72BECE', 10), 'quench': ('58D8FF', 12),
    'pilot': ('FF9A37', 13), 'arc': ('CEF6FF', 15), 'hot': ('FF6121', 15),
    'liquid': ('FFE38B', 15), 'slag': ('B64322', 6), 'plasma': ('74C6FF', 15),
}


def basis(azimuth, latitude):
    a, b = map(math.radians, (azimuth, latitude))
    s, c = math.sin(a), math.cos(a)
    u, v = math.sin(b), math.cos(b)
    return np.array(((c, 0, s), (-s*u, v, c*u), (-s*v, -u, c*v)))


def unit(vector):
    length = np.linalg.norm(vector)
    assert length > 1e-7
    return vector / length


class Part:
    def __init__(self):
        self.points = []
        self.faces = []
        self.finishes = []

    def loop(self, points):
        start = len(self.points)
        self.points.extend(points)
        return list(range(start, len(self.points)))

    def face(self, indices, material):
        self.faces.append(tuple(indices))
        self.finishes.append(material)

    def band(self, back, front, material, closed=True):
        for i in range(0 if closed else 1, len(back)):
            self.face((back[i-1], front[i-1], front[i], back[i]), material)

    def attach(self, source, rotation, offset=(0, 0, 0)):
        assert abs(np.linalg.det(rotation) - 1) < 1e-6
        start = len(self.points)
        self.points.extend(np.asarray(source.points) @ rotation.T + offset)
        for face, finish in zip(source.faces, source.finishes):
            self.face([i+start for i in face], finish)

    def box(self, center, size, material, *, fascia=None, lid=None):
        x, y, z = center
        a, b, c = [v / 2 for v in size]
        back, front = [self.loop([(x-a, y-b, d), (x+a, y-b, d), (x+a, y+b, d), (x-a, y+b, d)])
                       for d in (z+c, z-c)]
        self.face(back, material)
        for i, finish in enumerate((material, material, material, lid or material)):
            self.face((back[i-1], front[i-1], front[i], back[i]), finish)
        self.face(front[::-1], fascia or material)

    def cover(self, x, y, width, height, cut, base, top, finish, rim='rail', bevel=.065, wall='invar'):
        """Machined octagonal shutter facing local -Z, with a separate shoulder and face."""
        def ring(depth, inset):
            w = width/2 - inset
            h = height/2 - inset
            k = cut - inset * .58
            assert 0 < k < min(w, h), (width, height, cut, bevel)
            return self.loop([(x+u, y+v, -depth) for u, v in (
                (-w+k,-h), (w-k,-h), (w,-h+k), (w,h-k),
                (w-k,h), (-w+k,h), (-w,h-k), (-w,-h+k))])

        assert base < top-bevel, (base, top, bevel)
        back = ring(base, 0)
        shoulder = ring(top-bevel, 0)
        face = ring(top, bevel)
        self.face(back, wall)
        self.band(back, shoulder, wall)
        self.band(shoulder, face, rim)
        self.face(face[::-1], finish)

    def shaft(self, start, end, radius, finish, n=12, *, tip=None, cap=None):
        """Capped circular, tapered or hexagonal element along an arbitrary axis."""
        axis = unit(np.subtract(end, start))
        u = unit(np.cross(axis, (0, 0, 1) if abs(axis[2]) < .95 else (0, 1, 0)))
        v = np.cross(axis, u)
        angles = np.arange(n) * (math.tau/n)
        edges = np.outer(np.cos(angles), u) + np.outer(np.sin(angles), v)
        bottom = self.loop(start + radius*edges)
        top = self.loop(end + (radius if tip is None else tip)*edges)
        self.band(top, bottom, finish)
        self.face(bottom[::-1], finish)
        self.face(top, cap or finish)

    def ring(self, center, inner, outer, height, finish, count=32, *, face=None, arc=None):
        """Annular section normal to +Y. Angles run from +X towards -Z."""
        assert 0 < inner < outer
        x, y, z = center
        closed = arc is None
        a, b = (0, math.tau) if closed else tuple(map(math.radians, arc))
        angles = np.linspace(a, b, count if closed else count+1, endpoint=not closed)
        def rim(r, h):
            return self.loop([(x+r*math.cos(t), y+h, z-r*math.sin(t)) for t in angles])
        low, high = -height*.5, height*.5
        ot, it, ib, ob = rim(outer, high), rim(inner, high), rim(inner, low), rim(outer, low)
        self.band(ot, ob, finish, closed)
        self.band(ib, it, finish, closed)
        self.band(it, ot, face or finish, closed)
        self.band(ob, ib, finish, closed)
        if not closed:
            self.face((it[0], ib[0], ob[0], ot[0]), finish)
            self.face((it[-1], ot[-1], ob[-1], ib[-1]), finish)

    def hose(self, anchors, radius, material, n=8):
        """One swept cable, with a common section at each bend and no internal end caps."""
        path = np.asarray(anchors, dtype=float)
        directions = [unit(d) for d in np.diff(path, axis=0)]
        normal = np.eye(3)[np.argmin(abs(directions[0]))]
        angles = np.arange(n) * (math.tau/n)
        previous = None
        for i, point in enumerate(path):
            axis = unit(directions[max(i-1, 0)] + directions[min(i, len(directions)-1)])
            normal = unit(normal - np.dot(normal, axis)*axis)
            tangent = np.cross(axis, normal)
            ring = self.loop(point + radius*(np.outer(np.cos(angles), normal) + np.outer(np.sin(angles), tangent)))
            if previous is None:
                self.face(ring[::-1], material)
            else:
                self.band(ring, previous, material)
            previous = ring
        self.face(previous, material)

    def stud(self, x, y, depth, radius=.07):
        self.shaft((x, y, -depth+.004), (x, y, -depth-.035), radius, 'invar', 6, cap='bevel')


def chamber():
    """Legacy Blender press preview. See import_starforge.chamber for the formed model."""
    hull = Part()
    hull.cover(0, 0, 7.48, 21.34, 1.62, -1.34, 1.42, 'invar', 'armor', .29, 'shield')
    hull.cover(0, .04, 7.98, 21.63, 1.54, 1.42, 1.92, 'recess', 'edge', .18)
    hull.cover(0, .04, 7.77, 21.47, 1.51, 1.92, 2.12, 'void', 'bevel', .072)
    # Forward split vanes. The uninterrupted axial slit is visible at station scale.
    hull.cover(0, 2.26, .94, 15.42, .34, 2.12, 2.46, 'grille', 'rail', .09)
    hull.cover(0, 2.68, .55, 13.44, .235, 2.46, 2.64, 'void', 'guide', .045)
    hull.cover(0, 3.08, .208, 11.68, .075, 2.64, 2.724, 'arc', 'quench', .031)
    hull.cover(0, -6.62, .66, 4.76, .20, 2.12, 2.59, 'invar', 'copper', .078)
    for i in range(10):
        hull.box((0, -4.97-.36*i, -2.62), (.44, .125, .06), 'rail' if i < 8 else 'pilot')
    for s in (-1, 1):
        x = 1.82*s
        hull.cover(x, .15, 2.63, 18.9, .64, 2.12, 2.42, 'shield', 'rail', .1)
        # Recessed access panels, exposed hinge row and tapered lower shoulder.
        for i, (y, h) in enumerate(((7.64, 3.46), (2.22, 7.22), (-2.61, 2.28))):
            hull.cover(x, y, 2.48, h, .43, 2.42, 2.72+.045*i, 'armor' if i != 1 else 'shield', 'edge', .118)
            for q in (-1, 1):
                hull.box((x+.87*s, y+q*(h*.5-.6), -2.767-.045*i), (.32, .34, .094), 'rail', fascia='invar')
                hull.stud(x+.87*s, y+q*(h*.5-.6), 2.814+.045*i, .088)
        hull.cover(x-.16*s, 2.35, 1.57, 5.88, .29, 2.765, 2.858, 'armor', 'rail', .039)
        hull.box((x-.17*s, .35, -2.873), (.92, .044, .03), 'bevel')
        for i in range(7):
            hull.box((x-.68*s, 4.81-i*.115, -2.87), (.23 if i%3 else .45, .046, .024), 'nickel')
        for i in range(3):
            hull.box((x-(.12+.26*i)*s, -2.69, -2.837), (.122, 1.09, .054), 'invar', fascia='rail')
        hull.box((x-.37*s, 7.97, -2.74), (1.21, .18, .04), 'invar')
        hull.box((x-.6*s, 7.97, -2.77), (.54, .072, .02), 'pilot')
        # Two recessed heat exchangers with separate copper headers and canted louvres.
        hull.cover(x, -6.43, 2.5, 5.1, .47, 2.42, 2.79, 'recess', 'rail', .145)
        hull.cover(x, -6.38, 1.9, 4.35, .36, 2.79, 2.87, 'void', 'oxide', .041)
        for side in (-1, 1):
            tx = x+side*.71
            hull.shaft((tx,-8.21,-2.925), (tx,-4.54,-2.925), .088, 'copper', 8)
            for y in (-4.74, -8.02):
                hull.shaft((tx,y-.095,-2.925), (tx,y+.095,-2.925), .132, 'brass', 8)
        for i in range(9):
            y = -4.92-i*.365
            blade = Part()
            blade.box((0,0,0), (1.18,.15,.29), 'edge', fascia='bevel', lid='rail')
            hull.attach(blade, basis(0, 24).T, (x,y,-2.99))
        # Perimeter shear rail and the four machined wing roots.
        hull.cover(3.49*s, 0, .54, 17.94, .23, 2.12, 2.72, 'rail', 'bevel', .072)
        hull.box((3.49*s, 0, -2.757), (.32, 16.9, .074), 'invar')
        hull.box((3.49*s, .9, -2.81), (.082, 13.8, .032), 'quench')
        for q in (-1, 1):
            hull.cover(3.37*s, q*8.16, .96, 1.43, .32, 2.12, 2.93, 'invar', 'nickel', .105)
            hull.shaft((3.37*s,q*8.16,-2.93),(3.37*s,q*8.16,-3.04),.30,'rail',10,cap='void')
            hull.shaft((3.37*s,q*8.16,-3.04),(3.37*s,q*8.16,-3.08),.148,'copper',6,cap='brass')
            for k in range(4):
                hull.box((3.49*s, q*(6.36+.22*k), -2.85), (.26,.065,.08), 'bevel')
        hull.attach(service_wall(), basis(s*90, 0).T, (3.74*s,0,0))
    # Finned end yokes and alignment beacons sit above and below the shutters.
    for q in (-1, 1):
        hull.cover(0, q*9.97, 4.83, 1.16, .43, 2.12, 2.63, 'edge', 'bevel', .137)
        hull.cover(0, q*9.97, 3.26, .53, .17, 2.63, 2.79, 'void', 'invar', .045)
        for i in range(-3, 4):
            hull.box((i*.39, q*9.97, -2.809), (.212,.172,.038), 'arc' if q < 0 else 'guide')
        for x in (-1.91,1.91):
            hull.stud(x, q*9.97, 2.63, .12)
        for x in (-1.47, 0, 1.47):
            hull.shaft((x,10.64*q,.02),(x,10.98*q,.02),.608,'edge',12,tip=.50,cap='void')
            hull.shaft((x,10.98*q,.02),(x,11.01*q,.02),.353,'recess',12,cap='guide')
    hull.attach(inductor(), basis(180,0).T, (0,0,1.34))
    return hull


def service_wall():
    wall = Part()
    wall.cover(0, 0, 2.56, 17.95, .61, -.12, .135, 'recess', 'rail', .062)
    for s in (-1, 1):
        wall.box((s*1.09, 0, -.205), (.226,15.9,.14), 'edge', fascia='bevel')
        # Insulated paired coolant manifolds duck back into the outer frame at both ends.
        for i in range(2):
            x = s*(.29 + .38*i)
            wall.hose([(x,-7.98,.08),(x,-7.77,-.27),(x,-7.32,-.39), (x,7.32,-.39),
                       (x,7.77,-.27),(x,7.98,.08)], .116 if i else .148, 'copper' if i else 'rail')
        for y in (-5.87, -.4, 5.54):
            wall.cover(s*1.04, y, .56, 1.26, .21, .135, .66, 'armor', 'bevel', .073)
            wall.stud(s*1.04, y, .66, .135)
    for y in (-7.12, -3.82, -.4, 3.06, 6.87):
        wall.cover(0, y, 1.98, .42, .149, .128, .635, 'edge', 'rail', .056)
        wall.box((0, y, -.662), (.61,.094,.054), 'quench')
    for y in (-5.74, 5.01):
        wall.cover(0, y, 1.49, 1.95, .37, .11, .737, 'invar', 'rail', .093)
        for i in range(6):
            wall.box((0, y-.57+i*.23, -.792), (.91,.094,.11), 'edge', fascia='bevel')
    return wall


def inductor():
    field = Part()
    field.cover(0, 0, 6.81, 20.27, 1.63, -.08, .25, 'recess', 'edge', .15)
    for s in (-1, 1):
        field.cover(2.76*s, 0, .82, 17.83, .32, .25, .74, 'grille', 'rail', .101)
        for i in range(25):
            field.box((2.76*s, -8.03+i*.668, -.824), (.605,.204,.168), 'edge', fascia='rail')
        field.box((2.09*s, 0, -.447), (.196, 18.12, .394), 'copper', fascia='quench')
    for y in (-6.82, -2.28, 2.28, 6.82):
        field.cover(0, y, 3.83, 4.37, .68, .25, .425, 'shield', 'edge', .083)
        field.shaft((0,y,-.425), (0,y,-.812), 1.76, 'edge', 16, tip=1.415, cap='void')
        coil = Part()
        coil.ring((0, .06, 0), 1.12, 1.278, .12, 'nickel', 24, face='quench')
        coil.shaft((0,0,0),(0,.29,0), .918, 'copper', 16, tip=.64, cap='arc')
        for a in range(0,360,60):
            coil.ring((0,.199,0), .797, 1.39, .13, 'rail', 3, face='bevel', arc=(a-8,a+8))
        field.attach(coil, basis(0, -90).T, (0,y,-.812))
    return field


def foundation(layout):
    """Polar distribution loop, three stacked collars and twelve radial substations."""
    base = Part()
    radius = 11.25  # Ring mount radius checked against workshop() in structure.py.
    mid = layout['controller'][1] - layout['center'][1]
    low, high = mid-1, mid+1
    # Three separate paths with open seams between them. The casting line replaces the north sector.
    for y in (low, mid, high):
        base.ring((0,y,0), radius-.78, radius+.84, .82, 'shield', 84, face='edge', arc=(131,409))
        base.ring((0,y+.03,0), radius+.84, radius+.94, .295, 'invar', 84, arc=(131,409))
        base.ring((0,y+.03,0), radius+.94, radius+.972, .087, 'quench' if y == mid else 'brass', 84,
                  arc=(131,409))
        base.ring((0,y,0), radius-.99, radius-.78, .31, 'rail', 84, arc=(131,409))
    base.ring((0,low-.398,0), radius-.22, radius+.23, .245, 'rail', 84, arc=(131,409))
    base.ring((0,high+.424,0), radius-.51, radius-.15, .117, 'copper', 84, face='brass', arc=(131,409))
    for a in layout['azimuth']:
        if a in (0, 30, 330):
            continue
        station = Part()
        station.box((0,mid-.54,-7.24),(1.18,1.26,6.44),'invar',lid='rail')
        for side in (-1, 1):
            station.box((side*.53,mid+.14,-7.23),(.213,.25,6.46),'edge',lid='bevel')
            station.shaft((side*.645,mid-.41,-4.17),(side*.645,mid-.41,-10.36),.182,'copper',8)
        station.box((0,mid+.148,-7.13),(.167,.117,6.37),'guide')
        for dist in (5.22,7.24,9.26):
            station.box((0,mid-.39,-dist),(1.84,1.826,.46),'edge',lid='armor')
            station.box((0,mid+.542,-dist),(1.47,.068,.222),'bevel')
        station.cover(0,mid,2.94,3.68,.68,9.88,12.59,'armor','bevel',.26,'edge')
        station.cover(0,mid,2.47,3.1,.48,12.59,12.8,'recess','rail',.112)
        station.cover(0,mid,1.75,2.58,.43,12.80,12.97,'invar','edge',.081)
        for k in range(-3,4):
            station.box((0,mid+k*.26,-13.012),(1.16,.129,.084),'rail',fascia='quench' if k==0 else 'bevel')
        for x in (-1.08,1.08):
            for y in (-1.11,1.11):
                station.stud(x,mid+y,12.8,.091)
        station.shaft((0,mid+1.826,-11.23),(0,mid+2.03,-11.23),.847,'invar',12,tip=.68,cap='rail')
        station.ring((0,mid+2.05,-11.23),.348,.533,.048,'quench',16)
        station.shaft((0,mid-1.826,-11.23),(0,mid-2.17,-11.23),.77,'invar',12,tip=.538,cap='guide')
        base.attach(station, basis(a, 0).T)
    # Close the cut ends against the inlet and delivery trunks without crossing the bed.
    for s in (-1,1):
        base.cover(s*7.56,mid,2.27,3.04,.42,7.22,10.02,'armor','rail',.152)
        base.box((s*6.73,mid-.32,-10.52),(1.11,2.051,3.92),'invar',lid='rail')
        base.box((s*6.73,mid+.757,-10.76),(.54,.103,3.1),'edge',lid='brass')
        for q in (-1,1):
            base.hose([(s*7.8,mid+q*.85,-9.5),(s*7.8,mid+q*.85,-10.41),
                       (s*7.26,mid+q*.85,-11.18),(s*6.24,mid+q*.85,-11.63)],.135,'copper',10)
    base.attach(spindle(), np.eye(3), (0,mid,0))
    return base


def spindle():
    """Material collector from the lower docking bell to the photosphere."""
    hub = Part()
    # The southern bearing and the stepped annular housing are visible from below.
    for y0,y1,r0,r1,finish in [(-3.52,-3.08,1.92,3.18,'edge'),(-3.08,-2.43,3.18,3.18,'invar'),
                                (-2.43,-1.71,3.18,4.38,'rail'),(-1.71,1.26,4.38,4.38,'shield'),
                                (1.26,2.18,4.38,3.02,'edge'),(2.18,2.62,3.02,2.89,'invar'),
                                (2.62,3.59,2.51,1.58,'rail'),(3.59,8.62,1.47,1.36,'invar')]:
        hub.shaft((0,y0,0),(0,y1,0),r0,finish,48,tip=r1)
    for y,r,h,mat in [(-3.53,1.66,.121,'quench'),(-2.67,3.25,.27,'copper'),(-1.61,4.48,.20,'rail'),
                      (-1.24,4.424,.114,'guide'),(.59,4.47,.47,'invar'),(1.24,4.499,.18,'bevel'),
                      (2.37,3.22,.15,'quench'),(2.59,3.19,.22,'edge'),(3.64,1.85,.27,'brass'),
                      (4.15,1.917,.46,'edge'),(5.60,1.918,.3,'edge'),(6.03,2.22,.22,'guide'),
                      (7.93,2.22,.26,'quench'),(8.36,2.605,.39,'edge')]:
        hub.ring((0,y,0),r-.39,r,h,mat,48)
    for a in range(0,360,30):
        segment = Part()
        segment.cover(0,-.28,1.18,1.41,.32,4.21,4.65,'armor','bevel',.117)
        segment.box((0,-.28,-4.698),(.185,.836,.096),'guide')
        segment.shaft((0,3.67,-1.55),(0,6,-1.55),.198,'copper',10)
        segment.shaft((0,4.47,-1.55),(0,5.29,-1.55),.248,'rail',10)
        segment.box((0,4.88,-1.826),(.105,.63,.06),'quench')
        segment.box((0,6.98,-1.431),(.294,1.91,.29),'plasma')
        segment.cover(0, 8.86, .83, 1.32,.24,1.89,2.69,'armor','nickel',.095)
        segment.box((0,8.904,-2.727),(.142,.707,.074),'quench')
        hub.attach(segment, basis(a,0).T)
    hub.shaft((0,8.41,0),(0,9.08,0),2.27,'shield',48,tip=2.11,cap='grille')
    hub.ring((0,9.14,0),1.54,1.92,.14,'rail',48,face='nickel')
    hub.ring((0,9.26,0),1.33,1.71,.12,'guide',48,face='arc')
    hub.shaft((0,9.08,0),(0,9.56,0),1.12,'quench',36,tip=.78,cap='arc')
    hub.shaft((0,9.56,0),(0,11.08,0),.33,'plasma',20,tip=.102)
    return hub


def rotor():
    # The rotating field shaper clears the luminous pole by at least 0.12 block on every side.
    coil = Part()
    coil.ring((0,0,0),1.79,2.42,.882,'shield',48,face='bevel')
    for y in (-.456, .456):
        coil.ring((0,y,0),1.94,2.548,.154,'rail',48)
    for a in range(0,360,30):
        coil.ring((0,0,0),2.415,2.484,.189,'arc',6,arc=(a+4.9,a+25.1))
        coil.ring((0,0,0),2.392,2.67,1.32,'armor',4,face='rail',arc=(a-4.6,a+4.6))
        coil.ring((0,0,0),2.669,2.735,.907,'copper',4,arc=(a-2.7,a+2.7))
    return coil


def dock(unit):
    # The eleven centres coincide with the controller and the ten GT hatches. Nothing projects
    # beyond the front block faces, leaving the whole adjacent cell available for a cable or pipe.
    unit.cover(0,-.51,13.01,2.85,.50,3.07,6.06,'invar','rail',.181,'shield')
    unit.cover(0,-.50,12.76,1.5,.31,6.06,6.188,'void','bevel',.078)
    for x in range(-5,6):
        if x == 0:
            unit.cover(x,-.5,1.0,1.408,.19,6.188,6.327,'recess','brass',.054)
            unit.shaft((x,-.5,-6.327),(x,-.5,-6.39),.413,'copper',16,cap='invar')
            logo = Part()
            logo.ring((0,.03,0),.305,.342,.06,'guide',32,face='quench')
            for a in range(0,360,120):
                logo.ring((0,.057,0),.159,.26,.078,'nickel',7,face='ceramic',arc=(a+9,a+111))
            logo.shaft((0,0,0),(0,.098,0),.114,'quench',12,cap='arc')
            unit.attach(logo, basis(0,-90).T, (0,-.5,-6.39))
            for y in (-1.027,.027):
                unit.box((0,y,-6.366),(.47,.065,.078),'quench')
            continue
        unit.cover(x,-.5,.923,1.21,.188,6.188,6.304,'armor','bevel',.066)
        # Keep port faces just inside the GT hit plane, including at oblique viewing angles.
        unit.shaft((x,-.5,-6.304),(x,-.5,-6.43),.396,'edge',12,cap='recess')
        unit.shaft((x,-.5,-6.43),(x,-.5,-6.486),.330,'rail',12,tip=.293,cap='socket')
        for side in (-1,1):
            unit.box((x,-.5+.451*side,-6.352),(.437,.069,.096),'invar',fascia='rail')
            unit.stud(x+side*.32,-.5+.419*side,6.304,.047)
    for s in (-1,1):
        unit.cover(s*5.904,-.5,.728,2.19,.24,6.06,6.425,'edge','bevel',.09)
        for j in range(7):
            unit.box((s*5.904,-1.22+j*.238,-6.462),(.46,.073,.074),'nickel' if j not in (2,3) else 'pilot')
        for i in range(6):
            x = s*(.484+.916*i)
            unit.box((x,-1.502,-6.14),(.81,.42,.16),'recess',fascia='edge')
            unit.box((x,-1.49,-6.242),(.61,.103,.044),'void')
        # Laminated header with recessed service windows and registration lights.
        unit.cover(2.856*s,.531,5.357,.421,.147,6.06,6.23,'grille','rail',.059)
        for i in range(9):
            x = s*(.68+.548*i)
            unit.box((x,.533,-6.247),(.404,.093,.034),'quench' if i in (0,1,7) else 'guide')
        for i in range(7):
            x = s*(.417+i*.80)
            unit.box((x,.956,-4.963),(.728,.122,1.72),'edge',lid='armor')
            unit.box((x,1.026,-5.669),(.455,.02,.052),'bevel')
    unit.box((0,.99,-4.09),(11.646,.143,.192),'rail',lid='nickel')
    unit.box((0,.99,-5.962),(11.646,.143,.104),'bevel',lid='nickel')


def feed_stand():
    # Outboard hydraulic stack with an open throat straddling the entry/exit path.
    frame = Part()
    frame.cover(0,-.41,2.41,2.74,.36,1.87,3.37,'shield','rail',.131,'armor')
    frame.cover(0,-.41,1.898,2.008,.46,3.37,3.52,'recess','edge',.086)
    for i in range(7):
        frame.box((0,.209-.214*i,-3.604),(1.43,.109,.168),'edge',fascia='rail')
    for q in (-1,1):
        frame.box((0,.78,1.984*q),(1.974,1.56,.84),'invar',lid='edge')
        for x in (-.459,.459):
            frame.shaft((x,1.48,1.984*q),(x,2.12,1.984*q),.369,'rail',12,tip=.332,cap='invar')
            frame.ring((x,1.868,1.984*q),.337,.391,.14,'quench',12)
            frame.shaft((x,2.12,1.984*q),(x,2.173,1.984*q),.215,'bevel',12,cap='guide')
    frame.box((0,1.807,0),(1.575,.338,3.29),'edge',lid='rail')
    frame.box((0,2.013,0),(.937,.074,2.87),'shield',lid='copper')
    frame.box((0,.214,0),(1.818,.428,3.22),'recess',lid='invar')
    for i in (-1,0,1):
        frame.shaft((i*.54,.349,-1.148),(i*.54,.349,1.148),.248,'bevel',12)
    return frame


def press():
    """The actuator origin is on the mill bed, six cells behind the controller."""
    unit = Part()
    unit.cover(0,-.996,17.27,2.008,.66,-3.348,3.401,'armor','edge',.158,'invar')
    unit.box((0,-.201,0),(12.536,.402,5.01),'edge',lid='armor')
    unit.box((0,.123,0),(12.914,.246,3.129),'recess')
    dock(unit)
    stand = feed_stand()
    for s in (-1,1):
        unit.attach(stand,np.eye(3),(s*7.392,0,0))
        # Cooling jackets and the indexed guides for the traversing slab.
        unit.box((0,.414,s*1.335),(12.837,.522,.328),'invar',lid='rail')
        unit.box((0,.694,s*1.335),(12.53,.05,.172),'quench')
        for i in range(13):
            unit.box(((i-6)*.971,.372,1.544*s),(.732,.314,.115),'rail',fascia='edge')
        for z in (-2.176,2.176):
            x = s*3.53
            unit.box((x,.247,z),(1.5,.494,.993),'shield',lid='bevel')
            unit.box((x,2.268,z),(1.04,3.548,.75),'invar')
            unit.box((x,3.993,z),(1.323,.431,.901),'armor',lid='rail')
            unit.shaft((x,.494,z),(x,3.825,z),.387,'edge',12)
            for q in (-1,1):
                unit.shaft((x+.462*q,.494,z),(x+.462*q,3.799,z),.135,'nickel',10)
            for h in (.603,1.016,3.578):
                unit.box((x,h,z),(1.309,.176,.83),'rail',lid='bevel')
        unit.cover(s*3.53,2.29,.614,2.343,.183,2.539,2.685,'oxide','brass',.062)
        unit.box((s*3.53,2.29,-2.721),(.232,2.057,.072),'invar',fascia='pilot')
        for j in range(9):
            unit.box((s*3.335,1.401+j*.209,-2.718),(.089,.051,.067),'nickel')
        # The die slides on the inner columns. Two pressure lines return to each feed stand.
        for z in (-1.527,1.527):
            unit.shaft((s*2.997,.688,z),(s*2.997,4.01,z),.109,'nickel',12)
        for i in range(2):
            z = .997-i*1.994
            unit.hose([(s*6.841,1.942,z),(s*6.691,2.44,z),(s*6.157,2.95,z),
                       (s*5.763,3.027,z),(s*5.181,3.027,z),(s*4.69,3.649,z),
                       (s*4.182,4.267,z),(s*3.838,4.267,z)], .152, 'copper',10)
            unit.shaft((s*5.33,3.027,z),(s*5.511,3.027,z),.228,'bevel',10)
        unit.cover(s*3.53,4.321,1.48,1.068,.246,-2.368,2.397,'armor','bevel',.104,'edge')
        unit.cover(s*3.53,4.321,1.007,.454,.189,2.397,2.506,'invar','rail',.044)
        unit.box((s*3.53,4.321,-2.533),(.698,.132,.054),'arc')
    for i in range(24):
        x = (i-11.5)*.533
        unit.shaft((x,.351,-1.24),(x,.351,1.24),.249,'bevel' if i%3 else 'titanium',16,cap='invar')
        unit.shaft((x,.351,-1.62),(x,.351,-1.55),.129,'rail',10,cap='brass')
    unit.cover(0,4.402,5.84,.844,.226,-2.03,2.066,'armor','bevel',.102,'shield')
    unit.cover(0,4.412,4.997,.461,.15,2.066,2.223,'recess','rail',.069)
    for i in range(-8,9):
        unit.box((i*.264,4.412,-2.248),(.169,.147,.052),'quench' if abs(i)<=4 else 'guide')
    for x in (-1.29,1.29):
        unit.shaft((x,3.832,0),(x,4.043,0),.836,'edge',20,cap='rail')
        unit.ring((x,3.887,0),.821,.871,.076,'copper',20)
        for z in (-.894,.894):
            unit.shaft((x,3.816,z),(x,4.005,z),.22,'rail',12)
        unit.shaft((x,4.803,0),(x,4.973,0),.924,'rail',20,tip=.764,cap='invar')
        unit.ring((x,4.974,0),.431,.62,.046,'quench',20)
    return unit


def pistons():
    # Unit-length plungers, fixed at the underside of the cylinder heads. The ram determines the length.
    plungers = Part()
    for x in (-1.29,1.29):
        plungers.shaft((x,-1,0),(x,0,0),.514,'nickel',24)
        for s in (-1,1):
            plungers.shaft((x,-1,s*.894),(x,0,s*.894),.127,'bevel',12)
    return plungers


def ram():
    slide = Part()
    slide.cover(0,3.223,6.493,.572,.153,-1.26,1.262,'armor','bevel',.063,'shield')
    slide.box((0,2.822,0),(3.463,.264,2.412),'titanium',fascia='nickel')
    slide.box((0,2.829,-1.219),(3.123,.102,.026),'brass')
    slide.cover(0,3.234,4.637,.328,.128,1.262,1.368,'recess','rail',.041)
    slide.box((0,3.234,-1.399),(4.129,.123,.062),'quench')
    for s in (-1,1):
        slide.shaft((1.29*s,3.493,0),(1.29*s,3.612,0),.768,'rail',20)
        for q in (-1,1):
            slide.shaft((s*1.29,3.49,q*.894),(s*1.29,3.612,q*.894),.21,'edge',12)
            slide.box((s*2.933,3.241,q*1.269),(.831,.612,.214),'invar')
            slide.ring((s*2.997,3.243,q*1.527),.132,.212,.729,'brass',12)
        slide.cover(s*2.598,3.216,.361,.703,.119,1.207,1.427,'edge','bevel',.053)
        slide.stud(s*2.598,3.216,1.427,.117)
    return slide


def billet():
    # Bottom face lies on the roller tangent. Geometry compresses under the die, then cools on exit.
    steel = Part()
    steel.cover(0,.24,2.71,.48,.136,-1.051,1.051,'hot','liquid',.059,'hot')
    for q in (-1,1):
        steel.box((0,.23,q*1.063),(2.26,.243,.024),'slag')
        for i in range(-4,5):
            steel.box((i*.24,.247,q*1.081),(.166,.144,.012),'liquid')
    return steel
