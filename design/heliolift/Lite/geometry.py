"""Half-scale rings and closed physical honeycomb with open beam paths."""
import gzip
from copy import deepcopy
import sys
from pathlib import Path

import nbtlib
import numpy as np
from scipy.ndimage import label, find_objects, binary_dilation
from scipy.spatial import cKDTree

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / 'tools'))
from construct import TYPES, blueprint, export, read_grid, geodesic
from materials import BASE, I, LAYER, OUT
from vanilla import substitute, verify

SIZES = {name: (r/2, R/2, turns, freq, colour)
         for name,(r,R,turns,freq,colour) in TYPES.items()}


def sample(a):
    # Sample at exactly every second lattice centre on each axis, anchored at the star.
    start = (len(a)//2) % 2
    return a[start::2,start::2,start::2].copy()


def clean(grid, expected):
    # Remove single-texel aliases, never a strut or a large tower.
    ids, n = label(grid)
    counts = np.bincount(ids.ravel())
    islands = counts <= 3
    if islands[0] or n - islands.sum() != expected:
        raise ValueError('Unexpected gap in the load-bearing assembly')
    grid[islands[ids]] = 0


def hull(a, required=None):
    # Reuse the existing GTSH hull connector and its axis order.
    sys.path.insert(0, str(OUT.parents[1]/'tools/asteria'))
    from structure import connect
    from bake import FRAMES

    xyz = np.column_stack(np.nonzero(a))
    index = np.full(a.shape,-1,dtype=np.int32)
    index[tuple(xyz.T)] = np.arange(len(xyz))
    offsets = FRAMES[:,0]
    near = index[tuple((xyz[:,None,:]+offsets).transpose(2,0,1))]
    visible = (near<0).any(1) if required is None else required[tuple(xyz.T)]!=0
    keep = visible.copy()
    connect(index,near,keep)
    assert keep[visible].all()
    shell = a.copy()
    shell[tuple(xyz[~keep].T)] = 0
    assert label(shell)[1]==1
    if required is None:
        print('mechanical',len(xyz),'-> surface',visible.sum(),'+ internal braces',int(keep.sum()-visible.sum()))
    return shell


def independent_pieces(solid, shell, expected):
    # Reinforce the seams on each side so the separated parts stay face-connected too.
    ids, n = label(solid)
    assert n==expected
    pieces = np.zeros_like(solid)
    for i, box in enumerate(find_objects(ids),1):
        padded = tuple(slice(s.start-1,s.stop+1) for s in box)
        part = np.where(ids[padded]==i,solid[padded],0)
        pieces[padded] |= hull(part,shell[padded])
    assert label(pieces)[1]==expected
    return pieces


def save(a, file, tier, vanilla=False):
    key = 'Lite/'+file
    export(a,key)
    assert np.array_equal(a, sample_padded(read_grid(key,tier),len(a)))
    if vanilla:
        source = HERE/(file+'.litematic')
        target = HERE/'Vanilla'/source.name
        target.parent.mkdir(exist_ok=True)
        # A vanilla palette has no panel property. Merge variants before packing indices.
        base = blueprint(np.asarray(BASE,dtype=np.uint8)[a],key)
        nbt = deepcopy(base)
        substitute(nbt)
        with target.open('wb') as f, gzip.GzipFile(fileobj=f,mode='wb',mtime=0) as gz:
            nbt.write(gz)
        verify(base,nbtlib.load(target))


def sample_padded(grid,size):
    # read_grid pads to the full-scale working volume. The origin does not move.
    off = (len(grid)-size)//2
    assert off>=0 and size%2==1
    return grid[off:off+size,off:off+size,off:off+size]


def honeycomb(tier, sockets):
    # Re-voxelize the same geodesic cells: subsampling a thin wall would punch holes.
    r,_,_,freq,colour=SIZES[tier]
    h=len(sockets)//2
    t=np.arange(-h,h+1,dtype=np.int32)**2
    d2=t[:,None,None]+t[None,:,None]+t[None,None,:]
    xyz=np.column_stack(np.nonzero((d2>=(r-1.65)**2)&(d2<=(r+.58)**2)))
    unit=xyz-h
    unit=unit/np.linalg.norm(unit,axis=1)[:,None]
    sites=geodesic(freq)
    _,ids=cKDTree(sites).query(unit,k=3)
    neighbours=sites[ids[:,0],None,:]-sites[ids[:,1:]]
    distances=(unit[:,None,:]*neighbours).sum(2)*r/np.linalg.norm(neighbours,axis=2)
    edge,vertex=distances.T
    panel=np.where((ids[:,0]*97%23)<8,I['indigo'],I['night'])
    panel[edge<1.03]=I['rim']
    panel[edge<.52]=I[colour]
    panel[(edge<.52)&(vertex<.84)]=I['node']
    solid=np.zeros_like(sockets)
    solid[tuple(xyz.T)]=panel
    np.copyto(solid,sockets,where=sockets!=0)
    clean(solid,1)
    air,_=label(solid==0)
    outside=air==air[0,0,0]
    assert not outside[h,h,h]
    skin=hull(solid,binary_dilation(outside))
    after,_=label(skin==0)
    assert np.array_equal(outside,after==after[0,0,0])
    return skin


def engrave(tier, shell):
    """Lay out service cassettes in local arcs, with the same pitch as the original ribs."""
    _,R,turns,_,_=SIZES[tier]
    air,_=label(shell==0)
    surface=binary_dilation(air==air[0,0,0]) & (shell!=0)
    xyz=np.column_stack(np.nonzero(surface))
    x,y,z=(xyz-len(shell)//2).T
    # Classify each arc by its nearest great-circle plane, leaving the towers untouched.
    angles=np.arange(turns)*np.pi/turns
    u=np.cos(angles[:,None])*x+np.sin(angles[:,None])*z
    v=np.cos(angles[:,None])*z-np.sin(angles[:,None])*x
    station=np.minimum(np.hypot(x,z),np.hypot(y,v).min(0))
    widths=np.abs(np.vstack((y,v)))
    plane=widths.argmin(0)
    before=shell[tuple(xyz.T)]
    after=before.copy()
    for k in range(turns+1):
        if k==0:
            a,b=x,z
            count=2*turns*(5 if turns==2 else 4)
        else:
            a,b=u[k-1],y
            count=28 if tier=='O' else 24
        angle=np.arctan2(b,a)*count/(2*np.pi)
        rib=np.rint(angle)
        f=(angle-rib)*20.
        d=np.abs(f)
        alt=(rib.astype(int)%2==0)
        w=widths[k]
        h=np.hypot(a,b)-R
        band=(plane==k)&(station>11)&(np.abs(h)<4.1)
        top=band&(h>.55)
        flank=band&(w>=1.55)
        def apply(where,material):
            after[where]=I[material]

        # The ridge has pairs of graphite trenches, interrupted by transverse copper locks.
        apply(top&(w<1.55)&(d<6.8),'fins')
        apply(top&(w<.57)&(d<6.25),'circuit')
        apply(top&(w<1.55)&(d<1.4),'frame')
        apply(top&(w<1.55)&(d>4.5)&(d<5.7),'alloy')
        apply(top&(w<.57)&(d<1.42)&alt,'port')
        apply(top&(w<.57)&(d<1.42)&~alt,'red')
        # Silver-edged split armour. The two inclined seams point along each track.
        seam=d+.94*w
        apply(flank&(d<4.2)&(h>-.9),'claret')
        apply(flank&(seam>4.25)&(seam<5.53)&(h>-.9),'nickel')
        apply(flank&(seam>=5.53)&(seam<6.72)&(h>-.9),'armor')
        apply(flank&(d>6.6)&(d<9.25)&(h>-.85),'graphite')
        apply(flank&(d>9.25)&(h>-.85),'alloy')
        # Recessed service hatch, red outline, individual navigation lamps on alternate ribs.
        hatch=d*.8+np.abs(h)
        apply(flank&(hatch<2.35),'frame')
        apply(flank&(hatch>=.7)&(hatch<1.55),'red')
        apply(flank&(hatch<.7)&~alt,'port')
        apply(flank&(d>5.6)&(d<8.8)&(h<-.9),'fins')
        apply(band&(h<-.8)&(np.abs(d-4.8)<.55),'nickel')
        apply(band&(h<-.8)&(w<.6)&(d<4.15),'circuit')
        apply(band&(h<-.8)&(w<.6)&(d<1.32),'port')
        # Dual gunmetal tracks on the O equator remain continuous between stations.
        if k==0 and tier=='O':
            rail=band&(w>=3.93)
            apply(rail,'armor')
            apply(rail&(d<2.5),'claret')
            apply(rail&(d>5.3)&(d<7.1),'nickel')
            apply(rail&(d>9.15),'red')
    after[before==I['red']]=I['red']
    after[before==I['port']]=I['port']
    assert not (after==0).any() and np.all(station[before!=after]>11)
    print(tier,'detailed ring blocks:',np.count_nonzero(before!=after))
    shell[tuple(xyz.T)]=after


def finishes(tier, shell):
    """Assign finishes in the local frame of each ring, independent of export regions."""
    _,radius,turns,_,_=SIZES[tier]
    xyz=np.column_stack(np.nonzero(shell))
    x,y,z=(xyz-len(shell)//2).T
    angles=np.arange(turns)*np.pi/turns
    u=np.cos(angles[:,None])*x+np.sin(angles[:,None])*z
    v=np.cos(angles[:,None])*z-np.sin(angles[:,None])*x
    station=np.minimum(np.hypot(x,z),np.hypot(y,v).min(0))
    cross=np.vstack((y,v))
    plane=np.abs(cross).argmin(0)
    along=np.vstack((x,u))[plane,np.arange(len(x))]
    up=np.where(plane==0,z,y)
    depth=np.hypot(along,up)-radius
    side=cross[plane,np.arange(len(x))]
    band=(station>11)&(np.abs(depth)<4.1)
    # The same rib pitch as engrave(). Shift the join between plates from one course to the next.
    count=np.where(plane==0,2*turns*(5 if turns==2 else 4),28 if tier=='O' else 24)
    arc=np.arctan2(up,along)*count/(2*np.pi)
    rib=np.rint(arc).astype(int)
    offset=(arc-rib)*20
    course=np.rint(side).astype(int)
    step=np.rint(depth).astype(int)
    segment=np.floor((offset+course*.8+step*.4)/2.65).astype(int)
    seed=(rib%count)*29+plane*67+course*17+step*13
    bay=(seed*31+segment*37+(seed+segment)**2*7)%101
    original=shell[tuple(xyz.T)]
    result=original.copy()
    # Long unbroken surfaces alternate with joints. Ribs and light rails stay directional.
    recipes={
        'frame': (36,76), 'armor': (29,80), 'nickel': (18,76),
        'claret': (24,78), 'fins': (53,79), 'graphite': (58,80),
        'circuit': (17,74)
    }
    for key,(first,second) in recipes.items():
        use=band&(original==I[key])
        score=(bay+I[key]*13)%101
        if key=='circuit':
            score=np.where(np.abs(offset)<1.25,0,score)
        result[use&(score>=first)]=LAYER[key,1]
        result[use&(score>=second)]=LAYER[key,2]

    # One focal point per fitting. Use the main lens or rivet sparingly on singletons.
    # Group on the complete grid so that a region edge never splits a lamp cluster.
    for key in ('red','alloy'):
        indices=np.flatnonzero(band&(original==I[key]))
        mask=np.zeros_like(shell,dtype=bool)
        mask[tuple(xyz[indices].T)]=True
        groups,_=label(mask)
        ids=groups[tuple(xyz[indices].T)]
        order=np.argsort(ids,kind='stable')
        for members in np.split(indices[order],np.flatnonzero(np.diff(ids[order]))+1):
            if not len(members):
                continue
            root=members[0]
            phase=int((seed[root]+segment[root]*7+rib[root]**2)%13)
            if len(members)==1:
                choices=(0,1,0,2,1,2,0,1,2,0,1,2,0) if key=='red' else (1,3,1,2,0,1,3,1,2,1,3,0,1)
                result[root]=LAYER[key,choices[phase]]
                continue
            # Anchor the brightest insert on the outward face near the middle of the group.
            dist=np.linalg.norm(xyz[members]-xyz[members].mean(0),axis=1)
            lead=members[np.argmin(dist-.45*depth[members])]
            shifts=xyz[members]-xyz[lead]
            parity=np.abs(shifts).sum(1)%2
            if key=='red':
                result[members]=np.where(parity,LAYER[key,3],LAYER[key,1 if phase%3 else 2])
                result[lead]=LAYER[key,0 if phase%4 else 2]
            else:
                result[members]=np.where(parity,LAYER[key,1],LAYER[key,3 if phase%2 else 2])
                result[lead]=LAYER[key,0 if phase%3==0 or len(members)>=4 else 2+phase%2]
    assert np.array_equal(np.asarray(BASE)[result],original)
    shell[tuple(xyz.T)]=result


def build(tier):
    r, R, turns, _, colour = SIZES[tier]
    a = sample(read_grid(tier,tier))
    a[np.isin(a,[I['plasma'],I['jet']])] = 0
    xyz = np.column_stack(np.nonzero(a))
    rad = np.linalg.norm(xyz-len(a)//2,axis=1)
    inner=rad<R-9
    sockets=np.zeros_like(a)
    points=tuple(xyz[inner].T)
    sockets[points]=a[points]
    sockets[np.isin(sockets,[I[k] for k in ('night','indigo','rim','node',colour)])]=0
    shield=honeycomb(tier,sockets)
    a[points] = 0
    clean(a,1)
    shell = hull(a)
    if tier=='O':
        (HERE/'Parts').mkdir(exist_ok=True)
        # Assign loose fasteners to their neighbouring unit so each part stands alone.
        mask = sample(read_grid('Parts/Collectors',tier))!=0
        rings = np.where(mask,0,a)
        clean(rings,6*turns)
        heads = independent_pieces(np.where(rings!=0,0,a),shell,2*turns+2)
        rings = independent_pieces(rings,shell,6*turns)
        assert not np.any((rings!=0)&(heads!=0))
        assert np.all((rings|heads)[shell!=0]==shell[shell!=0])
        shell = rings|heads
    assert label(shell)[1]==1 and np.all(shell[shell!=0]==a[shell!=0])
    assert not (shell[shield!=0]).any() and label(shell|shield)[1]==2
    engrave(tier,shell)
    finishes(tier,shell)
    if tier=='O':
        assert np.all(shell[heads!=0]==heads[heads!=0])
        save(np.where(rings!=0,shell,0),'Parts/Rings',tier)
        save(heads,'Parts/Collectors',tier)
        save(shield,'Parts/Shield',tier)
    save(shell|shield,tier,tier,vanilla=True)


if __name__=='__main__':
    for tier in sys.argv[1:] or TYPES:
        build(tier)
