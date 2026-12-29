"""Optional one-time cleanup of legacy baked files. Native Builder edits need no script."""
from argparse import ArgumentParser
import gzip
from pathlib import Path

import nbtlib as n
import numpy as np

from check_blueprint import check_structure, decode, require, vector
from construct import pack_indices
from materials import BASE, FACES, OUT, PANELS, PREFIX, builder_pack, face_id

FULL = ('Standard','AB','O')
PARTS = ('Parts/Shield','Parts/Collectors','Parts/Rings')


class Plan:
    def __init__(self,path):
        self.root = n.load(path)
        _,counts,_ = check_structure(self.root)
        self.regions = []
        coords,faces = [],[]
        start = 0
        for name,reg in self.root['Regions'].items():
            palette = reg['BlockStatePalette']
            origin = vector(reg['Position'])
            sx,sy,sz = size = vector(reg['Size'])
            layers = [0]
            for item in palette[1:]:
                require(set(item.get('Properties',{})) <= {'panel','link'}, f"{name}: unknown property")
                layers.append(face_id(item))
            slots = []
            for ix,idx in decode(reg,name,size,len(palette)):
                y,z,x = np.unravel_index(ix,(sy,sz,sx))
                coords.append(np.column_stack((x,y,z))+origin)
                faces.append(np.asarray(layers)[idx])
                slots.append(ix)
            ix = np.concatenate(slots) if slots else np.empty(0, dtype=np.intp)
            self.regions.append((reg,ix,slice(start,start+len(ix))))
            start += len(ix)
        self.xyz = np.concatenate(coords)
        self.face = np.concatenate(faces)
        self.block = np.asarray(BASE)[self.face]
        require(start==sum(counts.values()), 'inconsistent block count')

    def write(self,path):
        for region,ix,subset in self.regions:
            sx,sy,sz = vector(region['Size'])
            cells = np.zeros(sx*sy*sz,dtype=np.uint64)
            choices,inverse = np.unique(self.face[subset],return_inverse=True)
            palette = n.List[n.Compound]([n.Compound({'Name':n.String('minecraft:air')})])
            for face in choices:
                key,panel = FACES[face-1]
                state = n.Compound({'Name':n.String(PREFIX+key)})
                props = n.Compound()
                if key in PANELS:
                    props['panel'] = n.String(str(panel))
                if props:
                    state['Properties'] = props
                palette.append(state)
            cells[ix] = inverse.reshape(-1)+1
            region['BlockStatePalette'] = palette
            region['BlockStates'] = pack_indices(cells,len(palette))
        path.parent.mkdir(parents=True,exist_ok=True)
        with path.open('xb') as f, gzip.GzipFile(fileobj=f,mode='wb',mtime=0) as stream:
            self.root.write(stream)
        back = Plan(path)
        for field in ('xyz','face'):
            require(np.array_equal(getattr(back,field),getattr(self,field)),f'{path}: {field} changed')


def rebuild(out, inputs=None):
    files = {name:OUT/'Lite'/(name+'.litematic') for name in FULL+PARTS}
    if inputs:
        require(len({f.stem.casefold() for f in inputs})==len(inputs), 'duplicate input names')
        files = {f.stem:f for f in inputs}
    out.mkdir(parents=True, exist_ok=False)
    for name,path in files.items():
        plan = Plan(path)
        plan.write(out/'Lite'/(name+'.litematic'))
        print(name,len(plan.xyz),'blocks')
    builder_pack(out/'Heliolift-Builder.zip')


if __name__=='__main__':
    parser=ArgumentParser(description=__doc__)
    parser.add_argument('--out',type=Path,required=True)
    parser.add_argument('--input',type=Path,nargs='+')
    args=parser.parse_args()
    rebuild(args.out,args.input)
