"""Build the curved view of the ship. Shared coordinates and sections live in layout.py."""
import argparse
from math import cos, sin, pi, tau
from pathlib import Path
import numpy as np

from geometry import (Model, oriented, stations, WHITE, SILVER, TEAL, BLACK, HORIZON, GOLD,
                      COPPER, BRONZE, STEEL, FIRE, ICE, PEARL, WINDOW, CYAN)
from layout import CONTROL, DOCK_PORTS, TIP, wing_frame, grip_frame, fairing_frame, shaft_radius

SHIP = Path(__file__).resolve().parents[1]/"horizon_needle.glb"
NORTH = -pi/2
RADIUS = 26.25
QUARTERS = (("Zenith",0), ("South",pi/2), ("Nadir",pi), ("North",NORTH))


def shadow(ship):
    """Depth-writing silhouette. The surrounding sky is bent in the renderer only."""
    horizon = ship.parts["Horizon.Shadow"]
    parallels, sectors = 96, 192
    # Weld both poles and the azimuth seam. A single closed surface is enough for
    # depth against the four jaws. No shell lights, ring, orbiting particles or disc.
    lat = np.linspace(-pi/2,pi/2,parallels+1)[1:-1,None]
    az = np.linspace(0,tau,sectors,endpoint=False)
    normals = np.column_stack((np.broadcast_to(np.sin(lat),(parallels-1,sectors)).ravel(),
                               (np.cos(lat)*np.cos(az)).ravel(),
                               (np.cos(lat)*np.sin(az)).ravel()))
    normals = np.vstack(([-1,0,0],normals,[1,0,0]))
    vertices = np.column_stack((normals*RADIUS,normals,normals[:,1:]*.5+.5))
    ring = np.arange(1,len(normals)-1,dtype=np.uint32).reshape(-1,sectors)
    nxt = np.roll(ring,-1,axis=1)
    def tris(a,b,c):
        return np.column_stack((a.ravel(),b.ravel(),c.ravel()))
    faces = np.vstack((tris(ring[:-1],nxt[:-1],nxt[1:]),
                       tris(ring[:-1],nxt[1:],ring[1:]),
                       tris(np.zeros_like(ring[0]),nxt[0],ring[0]),
                       tris(np.full_like(ring[0],len(normals)-1),ring[-1],nxt[-1])))
    horizon.surfaces[HORIZON].append((vertices,faces))


def dock(ship):
    """The terminals end on the original north face. Both 3 × 4 passages remain open."""
    deck = ship.parts["Dock.Landing"]
    deck.box(TEAL, (-9.5,-2.57,-40.57), (9.5,-1.64,-27.1))
    deck.box(STEEL, (-7.5,-2.45,-41.5), (7.5,-1.53,-40.5))
    deck.box(BLACK, (-6.85,-2.24,-41.51), (6.85,-1.95,-40.56))
    for x in np.arange(-6,6.1,1.5):
        deck.box(ICE,(x-.37,-2.13,-41.52),(x+.37,-2.05,-40.55))
    for x in range(-8,9):
        deck.box(STEEL if abs(x)<7 else TEAL,(x-.48,-1.69,-40.7),(x+.48,-1.52,-27.14))
    for sign in (-1,1):
        for delta in (-1.26,1.26):
            x = 6*sign + delta
            deck.box(GOLD,(x-.08,-1.6,-40.69),(x+.08,-1.505,-27.23))
        for z in (-40,-38,-36,-34,-32,-30,-28):
            x = sign*6
            deck.box(PEARL, (x-.46,-1.54,z-.05),(x+.46,-1.501,z+.04))
        x = sign*9
        deck.box(BRONZE,(x-.35,-2.61,-40.45),(x+.35,-1.25,-29))
        deck.box(SILVER,(x-.16,-.2,-39.47),(x+.16,.12,-30.65))
        for z in (-39.2,-35,-31):
            deck.box(GOLD,(x-.2,-1.52,z-.17),(x+.2,.17,z+.17))
            deck.box(FIRE,(x-.21,-.08,z-.18),(x+.21,.05,z+.18))

    cowl = ship.parts["Dock.Airlocks"]
    cowl.box(BLACK,(-8.74,2.56,-36.28),(8.74,4.42,-27.12))
    cowl.box(SILVER,(-8.95,3.31,-36.43),(8.95,4.21,-27.31))
    cowl.box(TEAL,(-8.81,4.18,-35.98),(8.81,4.76,-27.6))
    cowl.box(BLACK,(-8.76,-4.98,-35.49),(8.76,-2.38,-27.23))
    cowl.box(WHITE,(-8.49,-4.72,-35.65),(8.49,-3.4,-27.42))
    cowl.box(TEAL,(-4.42,-1.87,-36.2),(4.42,2.85,-27.2))
    for side in (-1,1):
        x = 8.18*side
        cowl.box(TEAL,(x-.60,-1.85,-36.35),(x+.60,3.5,-27.22))
        cowl.box(GOLD,(x-.37,-1.73,-36.46),(x+.37,2.99,-35))
        cowl.box(BLACK,(x-.21,-1.44,-36.48),(x+.21,2.75,-35))
        cowl.box(ICE,(x-.065,.58,-36.49),(x+.065,2.16,-35))
        for offset in (4.25,7.75):
            x = offset*side
            cowl.box(WHITE,(x-.215,-1.6,-36.34),(x+.215,3.1,-27.34))
            for z in (-35,-31,-27.55):
                cowl.box(GOLD,(x-.25,-1.55,z-.09),(x+.25,2.84,z+.09))
        x = side*6
        cowl.box(PEARL,(x-1.14,2.5,-36.4),(x+1.14,2.7,-35.8))
        cowl.box(GOLD,(x-1.5,2.78,-36.39),(x+1.5,3.03,-35.8))
        for z in (-33,-30.5,-28):
            cowl.box(PEARL,(x-.61,2.5,z-.24),(x+.61,2.75,z+.24))
        # The clamp stops at the terminal sides, with a transverse tie over the opening.
        x = side*8.64
        cowl.box(BRONZE,(x-.48,-4.1,-35.71),(x+.48,4.6,-28))
        cowl.box(GOLD,(x-.21,-4.04,-35.84),(x+.21,4.62,-29))
    cowl.box(GOLD,(-4.5,2.45,-36.39),(4.5,3.3,-35.9))
    cowl.box(BLACK,(-4.19,2.52,-36.42),(4.19,3.21,-35.97))
    for i in range(-4,5):
        cowl.box(FIRE,(i*.84-.31,2.76,-36.46),(i*.84+.31,2.99,-36.18))

    console = ship.parts["Dock.Controller"]
    console.box(BLACK,(-4,-1.63,-36.31),(4,2.46,-36.17))
    for x,y,z in [CONTROL,*DOCK_PORTS]:
        # Surface details stay on the inside of z=-36.5. Layer depths are separated.
        def trim(mat, w,h, d, dx=0.,dy=0.):
            console.box(mat,(x+dx-w,y+dy-h,z-d),(x+dx+w,y+dy+h,z-.3))
        trim(STEEL, .84,.96,.35)
        trim(BRONZE,.77,.89,.36)
        trim(GOLD if x==0 else SILVER,.72,.84,.374)
        trim(TEAL,.64,.75,.39)
        trim(BLACK,.57,.64,.41)
        trim(WINDOW,.49,.49,.42)
        if x==0:
            trim(CYAN,.41,.065,.448,dy=.34)
            for j in range(3):
                trim(CYAN,.035,.13-j*.02,.454,dx=-.32+j*.13,dy=-.05)
            for j in range(4):
                trim(ICE,.145,.015,.455,dx=.205,dy=.10-j*.094)
            trim(CYAN,.41,.024,.447,dy=-.34)
        else:
            for j in range(-2,3):
                trim(STEEL,.445,.062,.445,dy=j*.174)
                trim(FIRE if j==0 else GOLD,.33,.032,.467,dy=j*.174)
        for dx in (-.56,.56):
            for dy in (-.68,.68):
                trim(GOLD,.032,.032,.45,dx,dy)
        trim(ICE if x==0 else FIRE,.45,.067,.47,dy=1.18)
    for x in (-3.93,-1.5,1.5,3.93):
        console.box(GOLD,(x-.062,-1.58,-36.43),(x+.062,2.44,-36))
        console.box(SILVER,(x-.02,-1.5,-36.46),(x+.02,2.4,-36))


def beveled(r, radius, width, factor=.24):
    """Convex chamfered section in local radial/tangent coordinates."""
    a,b = radius*(1-factor), width*(1-factor)
    return [(r+radius,-b),(r+radius,b),(r+a,width),(r-a,width),
            (r-radius,b),(r-radius,-b),(r-a,-width),(r+a,-width)]


def clamps(ship):
    for name,angle in QUARTERS:
        body = ship.parts["Clamp."+name]
        spans = [(-44.18,-36),(-36,38)]
        if angle==NORTH:
            spans = [(-44.18,-36),(-36,-8.3),(8.3,38)]
        def grip(x):
            r,w,h = grip_frame(x)
            # Shell segments meet the collars at their seats, with a central inset light.
            return [(r+h*dy,w*dz) for dy,dz in (
                (.8,-.73),(1.,-.58),(1.,-.20),(.87,-.14),(.87,-.053),
                (.87,.053),(.87,.14),(1.,.20),(1.,.58),(.8,.73),
                (.49,1.),(.15,1.),(.12,.94),(-.28,.94),(-.31,1.),
                (-.59,1.),(-.92,.68),(-1.,.55),(-1.,-.55),(-.92,-.68),
                (-.59,-1.),(-.31,-1.),(-.28,-.94),(.12,-.94),(.15,-1.),(.49,-1.))]
        colors = [SILVER,WHITE,STEEL,TEAL,FIRE,TEAL,STEEL,WHITE,SILVER,WHITE,
                  WHITE,BLACK,TEAL,GOLD,GOLD,BRONZE,COPPER,COPPER,COPPER,BRONZE,GOLD,
                  GOLD,TEAL,BLACK,WHITE,WHITE]
        for a,b in spans:
            nose = a < -40
            coats = [GOLD if m in (SILVER,WHITE) else COPPER if m==TEAL else m
                     for m in colors] if nose else colors
            cap = GOLD if nose else BLACK if a==8.3 else None
            body.rail(stations(a,b,1.65),grip,coats,angle,(cap,None if nose else BLACK))
        for x in (-23.4,-20,7.4,24.3,27.4):
            if angle==NORTH and x==7.4:
                continue
            def sleeve(t):
                r,w,h = grip_frame(t)
                return beveled(r,h+.29,w+.24,.30)
            length = 1.23 if x in (-23.4,7.4,24.3) else .38
            coating = GOLD if length>.4 else STEEL
            body.rail([x,x+length],sleeve,[coating,BRONZE,TEAL,BRONZE]*2,
                      angle,BLACK)
        # A paired row of vent fingers runs down each long shadowed edge.
        for x in (-16.7,-15.6,-14.5,-13.4,-12.3,-11.2,13.8,14.9,16.,17.1,18.2):
            for side in (-1,1):
                def fin(t):
                    r,w,h = grip_frame(t)
                    s = w*.98*side
                    return [(r+.13*h,s-.18),(r+.13*h,s+.18),(r-.28*h,s+.18),(r-.28*h,s-.18)]
                body.rail([x,x+.32],fin,[STEEL,SILVER,BRONZE,SILVER],angle,BLACK)


# Relative chord stations on each side of a through-slot. The third value is the facet finish.
# Heights are fractions of local thickness, so the bevels disappear into the raked tips.
SPAR = (
    (0., .42, GOLD), (.045,.84,GOLD), (.09,1.,GOLD), (.19,1.,BRONZE),
    (.205,.96,COPPER), (.39,.96,COPPER), (.42,1.,GOLD), (.46,1.,TEAL),
    (.51,.92,BLACK), (.62,.92,SILVER), (.67,1.,WHITE), (.9,1.,TEAL),
    (.92,.98,STEEL), (.97,.91,GOLD), (1.,.74,None))
BLADE = (
    (0.,.74,COPPER), (.016,.91,BLACK), (.05,.94,TEAL), (.066,1.,WHITE),
    (.19,1.,WHITE), (.32,1.,WHITE), (.47,1.,WHITE), (.59,1.,WHITE),
    (.68,1.,SILVER), (.691,.95,BLACK), (.71,.95,GOLD), (.73,1.,GOLD),
    (.79,1.,BRONZE), (.80,.89,TEAL), (.88,.89,BLACK), (.89,.99,WHITE),
    (.96,.99,SILVER), (.99,.84,GOLD), (1.,.47,None))


def wing_section(u, half):
    a,b,twist,h = wing_frame(u)
    bow = .327+.055*cos(u*pi/25)
    radius = max(0.,1-((u-36)/18.2)**2)**.71
    lo,hi = (0.,bow-.110*radius) if half==0 else (bow+.110*radius,1.)
    v = []
    for t,bevel,_ in (SPAR if half==0 else BLADE):
        f = lo+t*(hi-lo)
        middle = twist+1.5*sin(f*pi)*(u-10)/55*min(1,(66-u)/7)
        # Let both halves join at the root and at the tip. Their sidewalls close only
        # the actual opening, never the central seam where there is no air gap.
        thick = h*(.49+.54*max(0.,sin(pi*f))**.58)*bevel
        v.append((a+(b-a)*f,middle,thick,f))
    return v


def sails(ship):
    us = np.unique(np.r_[np.linspace(7,17.8,9), np.linspace(17.8,54.2,33),
                         np.linspace(54.2,64,13), np.linspace(64,66,9)])
    slot = (us>=17.8) & (us<=54.2)
    for half,profile in enumerate((SPAR,BLADE)):
        sections = np.array([wing_section(u,half) for u in us])
        x,r,t,f = np.moveaxis(sections,2,0)
        span = np.broadcast_to(us[:,None],x.shape)
        # Fair the last five units into the voxel envelope. A full-thickness rounded end
        # would project 0.48 units beyond the last occupied Z face.
        taper = (np.maximum(span-61,0)/5)**2
        reach = span-.37*taper
        # Surface coordinates stay fixed to span and chord. The shader can engrave
        # one continuous series of panels and inlays across material boundaries.
        uv = np.stack((span,f),axis=-1)
        for sy,sz,suffix in ((1,1,"UpperSouth"),(1,-1,"UpperNorth"),
                             (-1,1,"LowerSouth"),(-1,-1,"LowerNorth")):
            wing = ship.parts["Wing."+suffix+(".Spar" if half==0 else ".Blade")]
            parity = sy*sz
            skins = []
            for side in (-1,1):
                v = r-.18*taper+side*t*(1-.30*taper)
                grid = np.stack((x,sy*(.8*reach-.6*v),sz*(.6*reach+.8*v)),axis=-1)
                skins.append(grid)
                for j,(_,_,mat) in enumerate(profile[:-1]):
                    wing.patch(mat,grid[:,j:j+2],uv[:,j:j+2],reverse=side*parity>0)
            # Ferrules and inner jambs. Two levels of material inset into the slot
            # keep a metal rim visible with the luminous layer disabled.
            for end,j in ((-1,0),(1,-1)):
                inside = (half==0) == (j==-1)
                ids = slot if inside else slice(None)
                low,high = (q[ids,j,:] for q in skins)
                if inside:
                    levels = [0.,.12,.42,.48,.52,.58,.88,1.]
                    coats = [STEEL,TEAL,GOLD,FIRE,GOLD,TEAL,STEEL]
                else:
                    levels,coats = [0.,.27,.73,1.],[BRONZE,GOLD,BRONZE]
                wall = np.stack([low*(1-d)+high*d for d in levels],axis=1)
                for k,mat in enumerate(coats):
                    wing.patch(mat,wall[:,k:k+2],reverse=end*parity<0)
            for end,i in ((-1,0),(1,-1)):
                chord = np.stack([q[i] for q in skins],axis=1)
                wing.patch(GOLD if end==1 else BLACK,chord,reverse=end*parity>0)


def spine(ship):
    hub = ship.parts["Spine.Yoke"]
    # Recessed terminal cap beyond the shadow, carried by the four clamp shoes.
    hub.cap(TEAL,[oriented(28.45,5.6,0,a) for a in np.linspace(0,tau,80,endpoint=False)],-1)
    hub.turned([(28.45,5.6),(27.36,6.2),(26.9,8.13),(25.8,10.62),(24.,13.69),
                (22.52,15.96),(21.45,17.45),(21.82,17.71),(22.18,17.43),(22.38,16.78),
                (22.65,16.35),(23.1,16.35),(23.7,15.76),(23.94,14.48),
                (26.24,13.38),(27.85,13.29),(28.03,12.66),(30.2,11.92),
                (30.45,12.31),(31.43,12.38),(31.82,11.77),(39.9,11.95),
                (40.35,12.25),(41,12.26),(41.3,11.34),(42.,11.06),(46.72,9.55)],
               [STEEL,BLACK,TEAL,BLACK,STEEL,TEAL,STEEL,TEAL,BRONZE,GOLD,BRONZE,GOLD,BLACK,STEEL,TEAL,GOLD,BLACK,
                BRONZE,GOLD,BLACK,TEAL,FIRE,GOLD,BRONZE,STEEL,BLACK],80)
    for i in range(16):
        a = tau*i/16
        hub.turned([(23,15.51),(23.63,16.07),(26.64,14.13),(27.12,13)],
                   [BLACK,SILVER if i%2 else GOLD,STEEL],4,a-.168,a+.168)
        hub.turned([(31.6,11.64),(33.5,12.63),(38.5,12.71),(39.5,11.71)],
                   [BLACK,STEEL if i%2 else BRONZE,BLACK],4,a-.112,a+.112)
    for name,angle in QUARTERS:
        root = ship.parts["Spine."+name]
        # Deep shoe into which the four arm ends and forward fairings seat.
        def shoe(x):
            return beveled(11.8-.06*(x-30),3.16-.081*(x-30),4.34-.029*(x-30))
        root.rail([30.,36.,40.,44.,48.],shoe,[TEAL,GOLD,STEEL,BRONZE,BLACK,BRONZE,STEEL,GOLD],
                  angle,BLACK)
        for offset in (-1,1):
            def bar(x):
                r = 14.97-.141*(x-30)
                t = offset*2.85
                return [(r+.22,t-.3),(r+.22,t+.3),(r-.31,t+.3),(r-.31,t-.3)]
            root.rail([30.,43.],bar,[SILVER,GOLD,BLACK,GOLD],angle,BLACK)


def needle(ship):
    core = ship.parts["Needle.Filament"]
    # The radial vents expose a solid luminous conduit between four fluted staves.
    core.turned([(39,6.5),(48,6.0),(50,5.65),(53.7,5.4),(54,4.1),
                 (56,3.75),(81,3.68),(83,4.15),(85,6),(90,6.5)],
                [TEAL,BRONZE,COPPER,GOLD,TEAL,FIRE,GOLD,COPPER,TEAL],48)
    for x in (56,60,64,68,72,76,80):
        core.turned([(x-.49,3.51),(x-.36,4.14),(x+.36,4.14),(x+.49,3.51)],
                    [BRONZE,STEEL,BLACK],32)
    for name,a in QUARTERS:
        stave = ship.parts["Needle.Vanes"+name]
        def slat(x):
            r = shaft_radius(x)
            # Trim adjacent vanes away from the axes so there is a line of sight from
            # the side of a raised fairing to the continuous inner light source.
            return [(r*h,r*w*.60) for h,w in ((.88,-.33),(.88,.33),(.79,.38),(.77,.49),
                                          (.54,.58),(.41,.47),(.38,.23),(.38,-.23),
                                          (.41,-.47),(.54,-.58),(.77,-.49),(.79,-.38))]
        stave.rail(stations(49,88),slat,[TEAL,GOLD,BLACK,STEEL,COPPER,BRONZE,BLACK,BRONZE,
                                       COPPER,STEEL,BLACK,GOLD],a+pi/4,BRONZE)
        for x in (53,61,69,77,85):
            def collar(t):
                return [(h*1.041,w*1.03) for h,w in slat(t)]
            stave.rail([x,x+1.18],collar,[GOLD,BRONZE,COPPER]*4,a+pi/4,BLACK)
        arm = ship.parts["Needle.Fairing"+name]

        def vane(x):
            r,w = fairing_frame(x)
            return [(r+.87*w*h,t*w) for h,t in (
                (.92,-.30),(1.,-.25),(.85,-.16),(.85,.16),(1.,.25),(.92,.30),
                (.32,.97),(.11,1),(-.14,.96),(-.26,.86),(-.71,.43),(-1.,.22),
                (-1.,-.22),(-.71,-.43),(-.26,-.86),(-.14,-.96),(.11,-1.),(.32,-.97))]
        mats = [SILVER,TEAL,FIRE,TEAL,SILVER,WHITE,WHITE,GOLD,TEAL,BLACK,COPPER,
                FIRE,COPPER,BLACK,TEAL,GOLD,WHITE,WHITE]
        arm.rail(stations(38,129,2),vane,mats,a,STEEL)
        for x,w in ((48,1.4),(80,1.18),(82,.39),(91,.9),(112,.42)):
            def tie(t):
                r,_ = fairing_frame(t)
                return [(r+(h-r)*1.085,v*1.076) for h,v in vane(t)]
            arm.rail([x,x+w],tie,[GOLD if w<.8 else TEAL]*len(mats),a,BRONZE)
    body = ship.parts["Needle.Lance"]
    # A rounded, four-chined section. At each quadrant the central vein is a separate face.
    profile = [(1.,-.06),(1.,.06),(.88,.13),(.86,.17),(.67,.51),(.638,.638),
               (.51,.67),(.17,.86),(.13,.88),(.06,1.)]
    colors = [GOLD,BRONZE,TEAL,WHITE,SILVER,SILVER,WHITE,TEAL,BRONZE]
    for a in range(4):
        angle = a*pi/2
        for x0,x1 in ((40,54),(84,176),(176,196),(196,TIP[0]+.12)):
            xs = stations(x0,x1,2.3)
            scale = np.array([max(.052,shaft_radius(x)) for x in xs])
            for i,color in enumerate(colors):
                if i==0 and x0>=176:
                    color = FIRE if x0==176 else PEARL
                elif x0>=176 and i in (1,2,7,8):
                    color = COPPER if x0==176 else GOLD
                p = [[oriented(x,r*h,r*t,angle) for h,t in profile[i:i+2]]
                     for x,r in zip(xs,scale)]
                uv = np.zeros((len(xs),2,2))
                uv[:,:,0] = xs[:,None]
                uv[:,1,1] = scale*np.linalg.norm(np.subtract(*profile[i:i+2]))
                body.patch(color,p,uv,reverse=True)
        for x,w in ((47,1.54),(53.4,2.38),(84,2.7),(86.5,.64),(97,2.04),
                    (112,.87),(126,1.92),(147,.89),(176,.66),(193,.51)):
            # A collar under the armour closes the two ends of the vented region.
            r = shaft_radius(x)
            body.turned([(x-w*.53,r*.48),(x-w*.46,r*.97),(x-w*.23,r*1.05),
                         (x+w*.39,r*1.05),(x+w*.5,r*.94),(x+w*.52,r*.48)],
                        [BLACK,TEAL if w>1 else BRONZE,GOLD,BRONZE,BLACK],
                        9,angle,angle+pi/2)
    points = [oriented(TIP[0]+.12,.052*h,.052*t,a*pi/2)
              for a in range(4) for h,t in profile[:-1]]
    body.cap(PEARL,points,1)


def make_model():
    ship = Model()
    for step in (shadow,dock,clamps,spine,sails,needle):
        step(ship)
    return ship.glb()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check",action="store_true",help="regenerate in memory and compare")
    opt = parser.parse_args()
    data = make_model()
    if not opt.check:
        SHIP.write_bytes(data)
    if data != SHIP.read_bytes():
        raise ValueError("Rebuild the GLB to match the section definitions")
    print(SHIP.name,len(data),"bytes")
