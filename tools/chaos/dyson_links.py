"""Fit shell-to-node transfer paths to exposed faces of the certified CTS."""
import argparse
from collections import defaultdict
import gzip
import json
from pathlib import Path

import numpy as np
from scipy.spatial import cKDTree

from verify import read_runtime
from kinetic_meshes import RING_WIDTHS
from kinetic_layout import OUTPUT as LAYOUT

ROOT = Path(__file__).resolve().parents[2]
DEST = ROOT/"src/main/resources/assets/gt_shanhai/chaos/dyson-links.json"
FACE = dict(north=(0,0,-1), south=(0,0,1), east=(1,0,0), west=(-1,0,0), up=(0,1,0), down=(0,-1,0))
# Includes the luminous section as well as a small margin at voxel edges.
RADIUS = .085


def clear_cells(a, b, samples):
    nearby = np.unique((np.rint(samples).astype(int)[:,None,:]
                        + (np.indices((3,3,3)).reshape(3,-1).T-1)).reshape(-1,3),axis=0)
    delta=b-a
    moving=np.flatnonzero(delta)
    slab=nearby[:,moving]-a[moving]
    enter=(slab-(.5+RADIUS)*np.sign(delta[moving]))/delta[moving]
    exit=(slab+(.5+RADIUS)*np.sign(delta[moving]))/delta[moving]
    valid=np.maximum(0,enter.max(axis=1))<=np.minimum(1,exit.min(axis=1))
    for axis in np.flatnonzero(delta==0):
        valid &= np.abs(nearby[:,axis]-a[axis]) <= .5+RADIUS
    return nearby[valid]


def generate(archive):
    recorded=read_runtime(archive)
    blocks={p:(block,part) for p,(stage,block,part) in recorded.items() if stage!=9}
    top=json.loads(gzip.decompress(archive.with_name("orbital-effects.json.gz").read_bytes()))
    nodes=json.loads(LAYOUT.read_bytes())["nodes"]
    spheres=[(np.array(n["position"]),7.3 if n["mesh"]=="panel" else 3.6) for n in nodes
             if n["mesh"]=="panel" or n["mesh"]=="gyro" and n["parent"]==-1]
    spheres_at=np.array([p for p,_ in spheres])
    spheres_r=np.array([r+RADIUS for _,r in spheres])
    annuli=[(n["scale"][0],RING_WIDTHS[n["mesh"]]*n["scale"][0],n["position"][1],n["scale"][1])
            for n in nodes if n["kind"]=="ring" and n["rpm"]]
    panels=defaultdict(list)
    ends=defaultdict(list)
    occupied=np.zeros((270,245,270),dtype=bool)
    shift=np.array([135,122,135])
    for key in blocks: occupied[tuple(key+shift)]=True

    for k,_,_,ind,material,point,face,_ in top["surfaces"]:
        if k!="DYSON_SHELL_SURFACE" or material!="exchange": continue
        normal=np.array(FACE[face])
        cell=np.rint(np.array(point)-normal*.502).astype(int)
        panels[ind].append((cell+normal*.62,normal,cell,face))
    for key,(block,part) in blocks.items():
        if not part.startswith("dyson_node_") or block.rsplit("chaos_",1)[-1] not in (
                "node_hull","converter","ring_joint","alloy"): continue
        cell=np.array(key)
        for face,normal in FACE.items():
            if tuple(cell+normal) not in blocks:
                ends[int(part.rsplit("_",1)[1])].append((cell+np.array(normal)*.62,np.array(normal),cell,face))

    routes=[]
    for ind in range(24):
        candidates=[]
        target=ends[ind%8]
        tree=cKDTree([r[0] for r in target])
        for a,normal,cell,face in panels[ind][::3]:
            distance, indices=tree.query(a,k=min(180,len(target)))
            for distance,j in zip(distance,indices):
                b,bnormal,bcell,bface=target[j]
                ray=b-a
                if ray@normal < 1 or -ray@bnormal < 1: continue
                samples=np.linspace(a,b,int(distance*8)+2)
                xyz=np.floor(samples+.5).astype(int)+shift
                if occupied[xyz[:,0],xyz[:,1],xyz[:,2]].any(): continue
                near=np.clip((spheres_at-a)@ray/np.dot(ray,ray),0,1)[:,None]
                if np.any(np.linalg.norm(a+near*ray-spheres_at,axis=1)<=spheres_r): continue
                r=np.hypot(samples[:,0],samples[:,2])
                if any(np.any((abs(r-radius)<=width+.16) & (abs(samples[:,1]-y)<=half+.16))
                       for radius,width,y,half in annuli): continue
                air=clear_cells(a,b,samples)
                if occupied[tuple((air+shift).T)].any(): continue
                candidates.append((float(distance),cell.tolist(),face,bcell.tolist(),bface,air.tolist()))
                break
        if not candidates: raise ValueError(f"No open installation path for shell {ind}")
        _,a,af,b,bf,air=min(candidates)
        routes.append(dict(shell=ind,node=ind%8,source=[a,af,blocks[tuple(a)][0]],
                           target=[b,bf,blocks[tuple(b)][0]],clearance=air))
    return {"routes": routes}


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive",type=Path)
    parser.add_argument("--check",action="store_true")
    args=parser.parse_args()
    data=json.dumps(generate(args.archive),separators=(",",":"))+"\n"
    if args.check:
        assert data==DEST.read_text(encoding="utf-8")
    else:
        DEST.parent.mkdir(parents=True,exist_ok=True)
        DEST.write_text(data,encoding="utf-8")
    print("Validated 24 Dyson paths, including beam radius and moving component envelopes.")
