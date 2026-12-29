"""Validate the native Builder sheets, all 256 inputs and Lite blueprints."""
from io import BytesIO
from itertools import product
import json
from zipfile import ZipFile

import numpy as np
from PIL import Image

from check_blueprint import asset, check_pack, check_structure, require
from ctm import DIES, FRAMES, INDEX, LAYOUTS, SLOTS, planar_masks, stitch
from materials import FACES, OUT, PACK, PANELS, PREFIX, tile_key
from relink import FULL, PARTS, Plan

# Builder 0.4.1 omni atlas. Index by L/U/R/D edge bits, then pack the
# applicable LU/UR/RD/DL diagonals in that order. No dependency on LAYOUTS.
EDGE_ROWS = (
    (0,), (8,), (1,), (9,12), (16,), (24,), (17,20), (25,48,49,50),
    (2,), (10,13), (3,), (11,33,32,34), (18,21), (26,57,56,58), (19,41,40,42),
    (27,29,28,30,43,45,44,46,35,37,36,38,51,53,52,54),
)
DIRECTIONS = ((-1,0),(0,1),(1,0),(0,-1),(-1,1),(1,1),(1,-1),(-1,-1))


def verify_slots():
    require(len(SLOTS)==len(set(SLOTS))==len(LAYOUTS)==47, 'expected 47 distinct slots')
    for mask in range(256):
        edges=mask&15
        corners=[(mask>>(4+i))&1 for i,pair in enumerate((3,6,12,9)) if edges&pair==pair]
        column=sum(bit<<j for j,bit in enumerate(corners))
        expected=EDGE_ROWS[edges][column]
        require(SLOTS[INDEX[mask]]==expected, f'mask {mask}: expected slot {expected}')

    # Probe every mask on each side, including front blockers of both kinds.
    # Surround each test with a ring of air so probes cannot affect each other.
    normals=((0,0,1),(1,0,0),(0,0,-1),(-1,0,0),(0,1,0),(0,-1,0))
    for side,normal in enumerate(normals):
        up=(0,1,0) if normal[1]==0 else (0,0,-normal[1])
        right=np.cross(up,normal)
        require(tuple(FRAMES.values())[side]==(normal,tuple(right),up),'unexpected face axes')
        plane=np.array((right,up))
        centers=np.array([(4*(i%16),4*(i//16)) for i in range(256)])@plane
        offsets=np.array(DIRECTIONS)@plane
        masks,bits=np.where(np.arange(256)[:,None] & (1<<np.arange(8)))
        neighbors=centers[masks]+offsets[bits]
        xyz=np.vstack((centers,neighbors,neighbors+normal))
        ids=np.ones(len(xyz),dtype=np.uint8)
        ids[-len(neighbors):]=2
        require(np.array_equal(planar_masks(xyz,ids)[:256,side],INDEX),f'side {side}: foreign cover')
        ids.fill(1)
        require(np.all(planar_masks(xyz,ids)[:256,side]==0),f'side {side}: same-ID cover')
    print('256 inputs on 6 faces, 47 native slots')


def check_edges(folder=PACK):
    # Any two adjacent visible squares share four more possible neighbours.
    pairs=[set(),set()]
    for a,b in product(range(256),repeat=2):
        x,y = [[m>>i&1 for i in range(8)] for m in (a,b)]
        if x[2] and y[0] and (x[1],x[3],x[5],x[6])==(y[4],y[7],y[1],y[3]):
            pairs[0].add((INDEX[a],INDEX[b]))
        if x[3] and y[1] and (x[0],x[2],x[7],x[6])==(y[4],y[5],y[0],y[2]):
            pairs[1].add((INDEX[a],INDEX[b]))
    art=folder/'assets/gt_shanhai/textures/block'
    count=0
    for key in DIES:
        faces=[]
        for panel in range(PANELS.get(key,1)):
            tag='heliolift_'+tile_key(key,panel)
            base=Image.open(art/(tag+'.png')).convert('RGB')
            sheet=Image.open(art/(tag+'_ctm.png')).convert('RGB')
            faces.append(np.array([np.asarray(stitch(base,sheet,i)) for i in range(len(LAYOUTS))]))
        for direction,joins in enumerate(pairs):
            left,right=np.array(sorted(joins)).T
            for one,two in product(faces,repeat=2):
                a,b=(one[left,:,-1],two[right,:,0]) if direction==0 else (one[left,-1,:],two[right,0,:])
                mismatch=np.where(np.any(a!=b,axis=-1))
                if mismatch[0].size:
                    i=int(mismatch[0][0])
                    raise ValueError((key,direction,left[i],right[i],mismatch[1][:10],a[i].tolist(),b[i].tolist()))
                count+=len(joins)
    print(count,'matching edges')


def verify_faces(plan):
    # Cross-check the dense implementation by looking up world coordinates.
    coords=list(map(tuple,plan.xyz.tolist()))
    blocks=dict(zip(coords,plan.block.tolist()))
    region={coords[i]:r for r,(_,_,s) in enumerate(plan.regions) for i in range(s.start,s.stop)}
    expected=np.full((len(coords),6),-1,dtype=np.int8)
    crossings=0
    for side,(normal,right,up) in enumerate(FRAMES.values()):
        dx,dy,dz=normal
        offsets=(np.asarray(DIRECTIONS)@np.asarray((right,up))).tolist()
        for i,(x,y,z) in enumerate(coords):
            if (x+dx,y+dy,z+dz) in blocks:
                continue
            kind=blocks[coords[i]]
            mask=0
            for bit,(a,b,c) in enumerate(offsets):
                neighbor=(x+a,y+b,z+c)
                if blocks.get(neighbor)!=kind:
                    continue
                front=blocks.get((x+a+dx,y+b+dy,z+c+dz))
                if front!=kind:
                    mask|=1<<bit
                    if front is None and bit in (1,2) and region[coords[i]]!=region[neighbor]:
                        crossings+=1
            expected[i,side]=INDEX[mask]
    actual=planar_masks(plan.xyz,plan.block)
    if not np.array_equal(actual,expected):
        i,j=np.argwhere(actual!=expected)[0]
        raise ValueError(f'{coords[i]} {tuple(FRAMES)[j]}: expected {expected[i,j]}, got {actual[i,j]}')
    print(len(coords),'blocks,',(actual>0).any(axis=1).sum(),'linked,',
          (actual>=0).sum(),'exposed faces,',crossings,'cross-region joins')


def texture(pack,name,size):
    with Image.open(BytesIO(pack.read(name)),formats=['PNG']) as image:
        require(image.size==(size,size),f'{name}: expected {size} px')
        return image.convert('RGBA')


def verify_pack(pack,source,folder=PACK):
    shared={p for p in source.namelist() if not p.endswith(('_ctm.png','.png.mcmeta'))}
    for name in source.namelist():
        require(source.read(name)==(folder/name).read_bytes(),f'unsynced source: {name}')
    for name in shared:
        require(pack.read(name)==source.read(name),f'unexpected change to {name}')
    sheets=set()
    for key,panel in FACES:
        tag='heliolift_'+tile_key(key,panel)
        root='gt_shanhai:block/'+tag
        variants=json.loads(pack.read(asset('blockstates',PREFIX+key)))['variants']
        prop=f'panel={panel}' if key in PANELS else ''
        require(len(variants)==PANELS.get(key,1) and variants[prop]=={'model':root},tag)
        model=json.loads(pack.read(asset('models',root)))
        require(model['parent']=='minecraft:block/cube_all' and model['textures']=={'all':root},tag)
        base=asset('textures',root,'.png')
        image=texture(pack,base,16)
        if key not in DIES:
            continue
        sheet=asset('textures',root+'_ctm','.png')
        spec=json.loads(source.read(base+'.mcmeta'))
        require(spec['ldlib']['connection']==root+'_ctm',tag)
        original=texture(source,sheet,32)
        # Read source quadrants directly rather than using the atlas generator.
        tiles=[image]+[original.crop((x,y,x+16,y+16)) for y in (0,16) for x in (0,16)]
        native=asset('textures',root+'_connected','.png')
        atlas=texture(pack,native,128)
        sheets.add(native)
        for layout,slot in enumerate(SLOTS):
            x,y=16*(slot%8),16*(slot//8)
            tile=atlas.crop((x,y,x+16,y+16))
            for kind,(u,v) in zip(LAYOUTS[layout],((0,0),(8,0),(8,8),(0,8))):
                box=(u,v,u+8,v+8)
                require(tile.crop(box).tobytes()==tiles[kind].crop(box).tobytes(),f'{tag}: slot {slot}')
    require(len(sheets)==38 and set(pack.namelist())==shared|sheets,'unexpected Builder ZIP contents')
    print(len(sheets),'sheets,',len(sheets)*len(SLOTS),'identical tiles')


def run(root=OUT):
    verify_slots()
    check_edges(root/'Heliolift')
    states=set()
    whole={}
    with ZipFile(root/'Heliolift-Builder.zip') as pack, ZipFile(root/'Heliolift-CTM.zip') as source:
        verify_pack(pack,source,root/'Heliolift')
        for name in FULL+PARTS:
            plan=Plan(root/'Lite'/(name+'.litematic'))
            states.update(check_structure(plan.root)[2])
            print(name,end=' ')
            verify_faces(plan)
            if name=='O':
                whole=dict(zip(map(tuple,plan.xyz.tolist()),plan.face.tolist()))
            if name in PARTS:
                for xyz,face in zip(plan.xyz,plan.face):
                    require(whole.pop(tuple(xyz),None)==face,f'{name}: mismatched seam at {xyz}')
        require(not whole,'missing O parts')
        require(all(name not in ('link','ctm') for _,props in states for name,_ in props),
                'baked connection selectors remain in the blueprints')
        print('Used models and textures',check_pack(pack,states))


if __name__=='__main__':
    run()
