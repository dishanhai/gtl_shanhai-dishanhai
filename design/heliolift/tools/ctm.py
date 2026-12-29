"""Heliolift 16 px connected faces. World axes are Minecraft Java's +X east, +Z south."""
import numpy as np
from PIL import Image


# Face normal, image right and image up. Bits in each face are L, U, R, D, LU, UR, RD, DL.
FRAMES = {
    'south': ((0,0,1), (1,0,0), (0,1,0)),
    'east':  ((1,0,0), (0,0,-1), (0,1,0)),
    'north': ((0,0,-1), (-1,0,0), (0,1,0)),
    'west':  ((-1,0,0), (0,0,1), (0,1,0)),
    'up':    ((0,1,0), (1,0,0), (0,0,-1)),
    'down':  ((0,-1,0), (1,0,0), (0,0,1)),
}
QUADS = ((0,0),(8,0),(8,8),(0,8))


def corners(mask):
    """0 = original. 1..4 address the four 16 px tiles in the LDLib sheet."""
    result = []
    for i in range(4):
        a, b = mask & (1<<i), mask & (1<<((i+1)%4))
        h,v = (a,b) if i%2==0 else (b,a)
        result.append((1 if mask & (16<<i) else 4) if h and v else 2 if v else 3 if h else 0)
    return tuple(result)


LAYOUTS = sorted(set(corners(m) for m in range(256)))
INDEX = np.array([LAYOUTS.index(corners(m)) for m in range(256)], dtype=np.uint8)
assert len(LAYOUTS)==47 and LAYOUTS[0]==(0,0,0,0)

# Row-major slots in the Create omnidirectional 8x8 format, indexed by
# the sorted LDLib corner tuples above. The 17 holes are never sampled.
# https://github.com/IAFEnvoy/BuilderMCP/blob/v0.4.1/src/connected-textures.js
SLOTS = (0, 2, 21, 16, 18, 54, 46, 50, 38, 30, 12, 34, 33, 53, 45, 48,
         37, 29, 42, 20, 41, 1, 3, 40, 17, 19, 8, 13, 10, 58, 57, 24,
         56, 26, 52, 44, 49, 36, 28, 9, 32, 11, 51, 43, 25, 35, 27)


def connected_sheet(base, atlas):
    if base.size != (16, 16) or atlas.size != (32, 32):
        raise ValueError("Expected a 16 px source and a 32 px CTM sheet")
    result = Image.new("RGB", (128, 128))
    for slot in range(64):
        face = stitch(base, atlas, SLOTS.index(slot)) if slot in SLOTS else base
        result.paste(face, ((slot % 8) * 16, (slot // 8) * 16))
    return result

# Shared cross-sections through a join. H is a column from top to bottom,
# V a row from left to right. Width is the depth of the painted return.
# Slots in the same material use the same die even when their face plates differ.
DIES = {
    'frame':    ('3443453211233443','3334432112344333',2),
    'armor':    ('3444444333333333','3444444333333333',3),
    'claret':   ('3444433332333333','3444433333333333',3),
    'nickel':   ('4444455555444444','4457654455543344',3),
    'fins':     ('2105315315315312','2111111111111112',3),
    'graphite': ('3222221221222223','3352152142142133',3),
    'alloy':    ('4444444444444444','4455444444444444',3),
    'circuit':  ('2221168998611222','2201787667871022',3),
    'red':      ('2221156776511222','2221156666511222',3),
    'port':     ('2221466776641222','2221466776641222',3),
    'flare':    ('3333234554323333','3333234554323333',3),
    'rim':      ('2333224664223332','2245443334456322',3),
    'night':    ('3333344333333333','3333333333443333',2),
    'indigo':   ('4444455444444444','4444444444554444',2),
    'violet':   ('5555556776555555','5555556776555555',3),
    'ice':      ('5555556776555555','5555556776555555',3),
    'amber':    ('5555556776555555','5555556776555555',3),
    'node':     ('4556677887766554','4556677887766554',3),
}
# Each exposed quadrant terminates with this bevel. The two endpoints
# have a common corner so a concave notch mates with either exposed end.
TRIM = {
    'frame':'123', 'armor':'235', 'claret':'124', 'nickel':'235',
    'fins':'123', 'graphite':'124', 'alloy':'235', 'circuit':'123',
    'red':'123', 'port':'124', 'flare':'124', 'rim':'123',
    'night':'233', 'indigo':'344', 'violet':'345', 'ice':'345', 'amber':'345', 'node':'356',
}


def sheet(key,pattern,ink):
    """Paint only the connecting edges. Preserve the original centre and exposed quarters."""
    col,row,width=DIES[key]
    if len(col)!=16 or len(row)!=16 or len(pattern)!=256:
        raise ValueError(key)
    def paint(h,v,notch):
        face=list(pattern)
        for y in range(16):
            for x in range(16):
                i,j=min(x,15-x),min(y,15-y)
                horizontal=h and i<width
                vertical=v and j<width
                if not (horizontal or vertical):
                    continue
                # At an open end continue the rim across the join. A missing
                # diagonal turns that same rim through 90 degrees.
                if not v and j<3:
                    mark=TRIM[key][j]
                elif not h and i<3:
                    mark=TRIM[key][i]
                elif notch and max(i,j)<3:
                    mark=TRIM[key][max(i,j)]
                elif key in ('nickel','graphite') and v and j<width and i>1:
                    mark=row[x]
                elif key=='fins' and v and j==2 and i>1:
                    mark='4' if y>7 else '2'
                elif key=='fins' and h and i<width and j>1:
                    mark=col[y]
                elif horizontal and (not vertical or i<=j):
                    mark=col[y]
                else:
                    mark=row[x]
                face[16*y+x]=mark
        return Image.frombytes('RGB',(16,16),b''.join(bytes.fromhex(ink[c]) for c in face))
    atlas=Image.new('RGB',(32,32))
    for n,kind in enumerate(((1,1,0),(0,1,0),(1,0,0),(1,1,1))):
        atlas.paste(paint(*kind),(16*(n%2),16*(n//2)))
    return atlas


def stitch(base,atlas,layout):
    out=base.copy()
    for tile,(x,y) in zip(LAYOUTS[layout],QUADS):
        if tile:
            u=x+((tile-1)%2)*16
            v=y+((tile-1)//2)*16
            out.paste(atlas.crop((u,v,u+8,v+8)),(x,y))
    return out


def planar_masks(coords, identities):
    """One row per non-air cell, six UV masks per row. -1 marks a hidden face."""
    if len(coords)==0:
        raise ValueError("No cells")
    coords=np.asarray(coords,dtype=np.int64)
    shifted=coords-coords.min(0)+1
    span=shifted.max(0)+2
    if int(span.max())>1024 or int(np.prod(span))>64_000_000:
        raise ValueError("Layout exceeds the working volume")
    # Use linear addresses with a one-cell margin. A 3x3 face query never wraps.
    stride=np.array([span[1]*span[2],span[2],1])
    pos=shifted@stride
    flat=np.zeros(int(np.prod(span)),dtype=np.uint8)
    flat[pos]=identities
    result=np.full((len(pos),6),-1,dtype=np.int8)
    for j,frame in enumerate(FRAMES.values()):
        normal,u,v=np.array(frame)@stride
        visible=(flat[pos+normal]==0)
        p=pos[visible]
        family=flat[p]
        flags=np.zeros(len(p),dtype=np.uint8)
        for bit,step in enumerate((-u,v,u,-v,v-u,v+u,u-v,-v-u)):
            # Builder 0.4.1 continues seams under trim made of a different
            # material. Only a return of the same material ends the join.
            same=(flat[p+step]==family)&(flat[p+step+normal]!=family)
            flags |= same.astype(np.uint8)<<bit
        result[visible,j]=INDEX[flags]
    return result
