"""Build the field, collector assemblies and armillary tracks, centred on (0,0,0)."""
import gzip
import math
import sys

import nbtlib as n
import numpy as np
from scipy.ndimage import label, find_objects
from scipy.spatial import ConvexHull, cKDTree

from materials import I, M, OUT, PREFIX, FACES, PANELS, face_id
from check_blueprint import decode,vector

# shield radius, track radius, meridians, subdivision, colour
TYPES = {'Standard':(68,108,2,5,'amber'), 'AB':(84,133,3,6,'ice'), 'O':(101,159,3,6,'violet')}
PI = np.pi
CACHE = OUT.parents[1]/'build/heliolift'


def geodesic(frequency):
    # Subdivide each triangular face. The dual has 12 fivefold vertices.
    phi = (1+5**0.5)/2
    base = np.array([np.roll([0,i,j*phi], k) for i in (1,-1) for j in (1,-1) for k in range(3)])
    faces = base[ConvexHull(base).simplices]
    pts = np.concatenate([i*faces[:,0]+j*faces[:,1]+(frequency-i-j)*faces[:,2]
                          for i in range(frequency+1) for j in range(frequency+1-i)])
    pts = np.unique(pts.round(7),axis=0)
    pts /= np.linalg.norm(pts,axis=1)[:,None]
    assert len(pts) == 10*frequency**2+2
    # Relax into nearly equidistant cells without breaking icosahedral symmetry.
    for _ in range(6):
        pairs = ConvexHull(pts).simplices
        adj = np.zeros((len(pts),len(pts)))
        for j in range(3):
            adj[pairs[:,j],pairs[:,(j+1)%3]] = 1
        adj = np.maximum(adj,adj.T)
        assert ((adj.sum(1)==5).sum()==12 and (adj.sum(1)==6).sum()==len(pts)-12)
        pts += .42*(adj @ pts)/adj.sum(1)[:,None]
        pts /= np.linalg.norm(pts,axis=1)[:,None]
    return pts


def shield(a, r, freq, colour):
    # Distance to the great-circle bisector between nearest generator sites.
    sites = geodesic(freq)
    t = np.arange(-r-3,r+4,dtype=np.int32)
    sq = t**2
    rr = np.sqrt(sq[:,None,None]+sq[None,:,None]+sq[None,None,:])
    xyz = np.stack(np.where((rr>=r-1.7)&(rr<r+1.75)),axis=1)-r-3
    rad = np.linalg.norm(xyz,axis=1)
    unit = xyz/rad[:,None]
    _, ind = cKDTree(sites).query(unit,k=3,workers=4)
    d = sites[ind[:,0],None,:] - sites[ind[:,1:]]
    border = (unit[:,None,:]*d).sum(axis=2)*r/np.linalg.norm(d,axis=2)
    edge,vertex = border.T
    glow = edge < (0.86 if r>75 else .76)
    seal = edge < 1.85
    upper = np.where(glow,.48,np.where(seal,1.13,.63))
    inside = rad-r <= upper
    # Gas shadow panels are recessed inside the ring of each cell.
    var = (ind[:,0]*97 % 23) < 8
    panel = np.where(var,I['indigo'],I['night'])
    ids = np.where(glow,np.where(vertex<1.36,I['node'],I[colour]),np.where(seal,I['rim'],panel))
    a[tuple((xyz[inside]+len(a)//2).T)] = ids[inside]


def rail(a, R, turns, phase=None, crown=False):
    """Sweep a twin spar, open trussing, instrument bays and radiator teeth around a circle."""
    equator = phase is None
    if equator:
        xaxis, yaxis, norm = np.eye(3)[[0,2,1]]
    else:
        c,s = math.cos(phase),math.sin(phase)
        xaxis, yaxis, norm = np.array([[c,0,s],[0,1,0],[-s,0,c]])
    # Candidates from a narrow slab around the plane of the ring, transformed back to world axes.
    h = len(a)//2
    t = np.arange(-h,h+1)
    x,z = np.meshgrid(t,t)
    band = (np.abs(np.hypot(x,z)-R)<24) if equator else (np.abs(norm[0]*x+norm[2]*z)<11)
    x,z = x[band],z[band]
    ys = np.arange(-11,12) if equator else t
    u = x*xaxis[0]+z*xaxis[2]
    v = z[:,None]+ys*0 if equator else ys[None,:]
    rho = np.hypot(u[:,None],v)
    i,j = np.where((rho>=R-9)&(rho<R+23))
    xyz = np.stack((x[i],ys[j],z[i]),axis=1)
    A,B,Z = np.stack((xaxis,yaxis,norm)) @ xyz.T
    r,w = rho[i,j]-R,np.abs(Z)
    theta = np.arctan2(B,A)
    # Divide each arc between collectors into instrument stations and ribs.
    spans = 2*turns if equator else 4
    bays = (5 if turns==2 else 4) if equator else (7 if crown else 6)
    pitch = 2*PI*R/(spans*bays)
    f = (theta*R+.5*pitch)%pitch-.5*pitch
    q = np.abs(f)
    rib = np.abs((f+pitch/8)%(pitch/4)-pitch/8)
    arc = np.abs((theta*R+pitch*bays/2)%(pitch*bays)-pitch*bays/2)
    size = 1 if equator else .0
    ids = np.zeros(len(i),dtype=np.uint8)
    def put(mask, name):
        ids[mask] = I[name]
    # Double machined rims; slots alternate with closed cooling cassettes.
    put((abs(r)<2.6)&(w<3.35+size),'frame')
    put((abs(r)<1.72)&(w<4.3+size),'armor')
    put((abs(r)<.54)&(w>3.2)&(w<4.45+size)&(q>4),'circuit')
    put((abs(r)<.8)&(w>3.4)&(w<4.65+size)&(rib<1.02),'red')
    put((abs(r-3.0)<1.0)&(abs(w-2.4-size)<1.08),'claret')
    put((abs(r+3.2)<1.05)&(abs(w-2.4-size)<1.0),'nickel')
    put((r>2.4)&(r<3.28)&(w<=1.4)&(q<pitch*.43),'fins')
    put((abs(r)<4.35)&(w<4.7+size)&(rib<.92),'armor')
    put((abs(r)>2.4)&(abs(r)<4.56)&(w<4.8+size)&(rib<.95),'graphite')
    put((r>4.0)&(r<5.1)&(w<1.65)&(rib<1.28),'red')
    # Flared red navigation diamonds on outboard faces, inset in nickel-bordered wedges.
    bay = q*.59+abs(r)*.93+np.maximum(w-3.8-size,0)*1.42
    put((bay<7.15)&(w<6.75+size),'frame')
    put((bay<6.25)&(w<6.2+size),'armor')
    put((bay<5.6)&(w<6.7+size),'claret')
    diamond = abs(r)+q*.82
    put((diamond<3.8)&(w<7.05+size),'frame')
    put((diamond<3.05)&(w<7.2+size),'red')
    put((diamond<1.38)&(w<7.25+size),'frame')
    put((r>5.25)&(r<7)&(q<4.35)&(w<2.5),'fins')
    put((r>6.2)&(r<7.25)&(q<3.9)&(w<1.13),'circuit')
    put((r<-4.3)&(r>-6.78)&(q<2.55)&(w<1.4),'port')
    # Needles only on the equatorial belt; meridian silhouettes stay slim.
    if equator or crown:
        m = (abs(q-.5*pitch)<1.05)&(arc>11)
        length = (16 if crown else 13) if equator else 8
        put(m&(w<1.54)&(r>=2)&(r<length*.71),'armor')
        put(m&(w<.83)&(r>4)&(r<length),'frame')
        put(m&(w<.88)&(r>length-1.25)&(r<length+.15),'red')
        put((abs(q-.5*pitch)<2.1)&(w<2.7)&(r>3)&(r<6.3),'graphite')
    if crown and equator:
        put((r>-2)&(r<1.51)&(abs(w-8.85)<.89),'armor')
        put((r>1.4)&(r<2.48)&(abs(w-8.85)<.89)&(rib<1.7),'red')
        put((abs(r)<1.6)&(w<9.6)&(w>4.5)&(rib<.98),'nickel')
    active = ids!=0
    a[tuple((xyz[active]+h).T)] = ids[active]


def collector(a, axis, side, r, R, tier, pole=False):
    # Local basis: radial distance, tangent, lateral. Narrow beam joins two annular mouths.
    h = len(a)//2
    corners = np.array([axis*t+side*u+np.cross(axis,side)*v
                        for t in [r-4,R+29] for u in (-20,20) for v in (-20,20)])
    lo = np.maximum(-h,np.floor(corners.min(0))).astype(int)
    hi = np.minimum(h,np.ceil(corners.max(0))).astype(int)
    xyz = np.indices(hi-lo+1).reshape(3,-1).T+lo
    t,x,y = np.stack((axis, side, np.cross(axis,side))) @ xyz.T
    u,v = np.abs(x),np.abs(y)
    k = np.maximum(u,v)
    j = np.minimum(u,v)
    octa = np.maximum(k,(u+v)*.707)
    z = t-R
    d = t-r
    ids = np.zeros(len(t),dtype=np.uint8)
    def put(mask, name):
        ids[mask] = I[name]
    # Docking collar and stepped, outward-facing beam socket
    put((d>=-1.4)&(d<2.5)&(octa<9.45),'frame')
    put((d>=.1)&(d<2.9)&(octa<8.3),'nickel')
    put((d>1.1)&(d<4.45)&(octa<7.3),'armor')
    put((d>2.4)&(d<5.3)&(octa<6.4),'claret')
    put((d>2.1)&(d<6.2)&(octa<5.5),'frame')
    put((d>3)&(d<6.7)&(octa<3.75),'flare')
    put((d>=2.1)&(d<8.75)&(k>4.6)&(k<=6.2)&(j<1.48),'armor')
    put((d>=8)&(d<9.25)&(k>4.6)&(k<=6.2)&(j<1.48),'port')
    put((d>5)&(z<-8)&(octa<1.68),'plasma')
    put((d>5)&(z<-8)&(octa<.95),'jet')
    # Tapered four-way crosshead, protective shoulder, three induction rings.
    put((z>=-7)&(z<6.5)&(k<19-abs(z))&(j<8.4-.23*k),'armor')
    put((z>=-8)&(z<9)&(octa+abs(z)*.38<14.9),'frame')
    put((z>=-8)&(z<8.7)&(octa+abs(z)*.34<13.7),'armor')
    put((z>=-3)&(z<3)&(octa<14.75)&(octa>10.2),'claret')
    put((abs(z)<1.2)&(octa<15.1)&(j>5.6),'red')
    put((z>=-14.1)&(z<-5)&(octa<7.55+.32*(z+12)),'fins')
    for m,rad in [(-15,6),(-12,8),(-9,9.6)]:
        put((abs(z-m)<1.04)&(octa<rad),'claret' if m==-12 else 'nickel')
        put((abs(z-m)<.68)&(octa>rad-1)&(octa<rad+.32),'circuit')
    put((z>-17)&(z<-13)&(octa<4.5),'flare')
    # Split radiator towers. Recessed central beacon is visible down the gap.
    put((z>5)&(z<9.7)&(octa<10.4),'graphite')
    put((z>7.4)&(z<10.6)&(octa<8.6),'frame')
    put((z>9)&(z<11.7)&(octa<5.8),'claret')
    put((z>10)&(z<12.7)&(octa<3.9),'red')
    put((z>11)&(z<13.2)&(octa<2.35),'flare')
    top = (19,23,27)[tier] if not pole else (14,17,19)[tier]
    foot = 7.45+.085*(z-9)
    blade = (z>=6)&(z<top)&(abs(k-foot)<2.7-.055*(z-9))&(j<3.35-.074*(z-9))
    put(blade,'frame')
    put(blade&(k>foot),'armor')
    put(blade&(j<1.38)&(k>foot),'fins')
    put(blade&((np.floor(z+0.3).astype(int)%6)==0),'alloy')
    put(blade&(z>top-2.4),'nickel')
    put(blade&(z>top-1.1)&(j<1.34),'red')
    if tier==2:
        put((z>6)&(z<14.8)&(j>5)&(k<9.3),'fins')
        put((z>14)&(z<15.8)&(j>5.2)&(k<9),'circuit')
    active = ids!=0
    a[tuple((xyz[active]+h).T)] = ids[active]


def build(name):
    r,R,turns,freq,colour = TYPES[name]
    tier = list(TYPES).index(name)
    a = np.zeros((2*R+65,)*3,dtype=np.uint8)
    shield(a,r,freq,colour)
    rail(a,R,turns,crown=tier==2)
    for angle in np.arange(turns)*PI/turns:
        rail(a,R,turns,angle,tier==2)
    heads = np.zeros_like(a)
    for angle in np.arange(2*turns)*PI/turns:
        collector(heads,np.array([math.cos(angle),0,math.sin(angle)]),np.array([0.,1,0]),r,R,tier)
    for sign in (-1,1):
        collector(heads,np.array([0.,sign,0]),np.array([0.,0,1]),r,R,tier,True)
    assert label(heads)[1]==2*turns+2, 'detached capture unit'
    np.copyto(a, heads, where=heads!=0)
    assert label(a)[1]==1, 'disconnected assembly'
    assert all(sl.start>0 and sl.stop<len(a) for sl in find_objects(a!=0,max_label=1)[0])
    if name=='O':
        (OUT/'Parts').mkdir(exist_ok=True)
        shell = np.isin(a,[I[k] for k in ('node','rim','night','indigo',colour)])
        # Clipped fasteners touching only a collector must travel with its housing.
        rings = np.where(shell | (heads!=0),0,a)
        sections,_ = label(rings)
        counts = np.bincount(sections.ravel())
        fasteners = (sections!=0) & (counts[sections]<4)
        heads[fasteners] = rings[fasteners]
        rings[fasteners] = 0
        assert label(rings)[1]==6*turns and label(heads)[1]==2*turns+2
        parts = {'Shield':np.where(shell,a,0), 'Collectors':heads, 'Rings':rings}
        merged = np.zeros_like(a)
        for piece,grid in parts.items():
            path = 'Parts/'+piece
            export(grid,path)
            loaded = read_grid(path,name)
            assert np.array_equal(loaded,grid) and not np.any((loaded!=0)&(merged!=0))
            merged |= loaded
        assert np.array_equal(merged,a)
    return a


def pos(vec):
    return n.Compound({key:n.Int(v) for key,v in zip('xyz',vec)})


def pack_indices(lookup, palette_size):
    """Pack Litematic's X-Z-Y stream without padding across word boundaries."""
    bits = max(2,(palette_size-1).bit_length())
    ix = np.flatnonzero(lookup)
    slot,bit = np.divmod(ix.astype(np.uint64)*bits,64)
    data = np.zeros((lookup.size*bits+63)//64,dtype=np.uint64)
    np.bitwise_or.at(data,slot,lookup[ix]<<bit)
    split = bit+bits>64
    np.bitwise_or.at(data,slot[split]+1,lookup[ix[split]]>>(64-bit[split]))
    return n.LongArray(data.view(np.int64))


def blueprint(a,name):
    # Compact disjoint regions. Their common origin is the star, not the low corner.
    regs = n.Compound()
    volume = 0
    half = len(a)//2
    cells = np.array(np.nonzero(a)).T
    dim = np.ptp(cells,axis=0)+1
    use_panels = a.max() > len(M)
    def entry(index):
        if index == 0:
            return n.Compound({'Name': n.String('minecraft:air')})
        key,panel = FACES[index-1]
        state = n.Compound({'Name': n.String(PREFIX+key)})
        if use_panels and key in PANELS:
            state['Properties'] = n.Compound({'panel': n.String(str(panel))})
        return state
    for origin in np.ndindex(tuple((np.array(a.shape)+31)//32)):
        base = np.array(origin)*32
        tile = a[tuple(slice(b,b+32) for b in base)]
        if not tile.any():
            continue
        box = find_objects(tile!=0,max_label=1)[0]
        cut = tile[box]
        volume += cut.size
        low = base+np.array([s.start for s in box])-half
        indices = cut.transpose(1,2,0).ravel()
        ids = np.unique(np.r_[0,indices])
        lookup = np.searchsorted(ids,indices).astype(np.uint64)
        pal = n.List[n.Compound]([entry(index) for index in ids])
        reg = n.Compound({'Position':pos(low),'Size':pos(cut.shape),'BlockStatePalette':pal,
                          'BlockStates':pack_indices(lookup,len(ids))})
        for key in ['Entities','TileEntities','PendingBlockTicks','PendingFluidTicks']:
            reg[key]=n.List[n.Compound]()
        regs['Heliolift_'+'_'.join(map(str,origin))]=reg
    meta = n.Compound({'Name':n.String('Heliolift / '+name),'Author':n.String('GTSH Design'),
                       'Description':n.String('Star lifting array | anchor = stellar centre | Builder'),
                       'TimeCreated':n.Long(0),'TimeModified':n.Long(0),'EnclosingSize':pos(dim),
                       'TotalBlocks':n.Int(len(cells)),'RegionCount':n.Int(len(regs)),'TotalVolume':n.Int(volume)})
    root = n.File({'Version':n.Int(6),'SubVersion':n.Int(1),'MinecraftDataVersion':n.Int(3465),
                   'Metadata':meta,'Regions':regs})
    return root


def export(a,name):
    root = blueprint(a,name)
    with (OUT/(name+'.litematic')).open('wb') as stream, gzip.GzipFile(fileobj=stream,mode='wb',mtime=0) as gz:
        root.write(gz)
    dim = vector(root['Metadata']['EnclosingSize'])
    print(name,dim,int(root['Metadata']['TotalBlocks']),len(root['Regions']),flush=True)


def read_grid(path,name):
    root = n.load(OUT/(path+'.litematic'))
    a = np.zeros((2*TYPES[name][1]+65,)*3,dtype=np.uint8)
    for key,reg in root['Regions'].items():
        origin = np.array(vector(reg['Position']))+len(a)//2
        size = vector(reg['Size'])
        assert np.all(origin>=0) and np.all(origin+size<=len(a))
        ids = np.array([0]+[face_id(v) for v in reg['BlockStatePalette'][1:]])
        for k,idx in decode(reg,key,size,len(ids)):
            yi,zi,xi = np.unravel_index(k,(size[1],size[2],size[0]))
            a[xi+origin[0],yi+origin[1],zi+origin[2]]=ids[idx]
    assert np.count_nonzero(a)==root['Metadata']['TotalBlocks']
    return a


if __name__=='__main__':
    for name in sys.argv[1:] or TYPES:
        grid = build(name)
        export(grid,name)
        assert np.array_equal(grid,read_grid(name,name))
