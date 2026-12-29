"""Compile a self-contained, file://-safe shader viewer using the actual Builder ZIP."""
import base64
from io import BytesIO
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
LITE = HERE.parent
sys.path.insert(0, str(LITE.parent/'tools'))
from construct import TYPES
from ctm import DIES, FRAMES, INDEX, SLOTS
from materials import BASE, FACES, OUT, tile_key
from relink import FULL, Plan


def encode(b):
    return base64.b64encode(b).decode('ascii')


def atlas():
    # One row per shape, one column per finish. No 1880-layer GL texture
    # array requirement and no dependence on a power-of-two canvas.
    result = Image.new('RGB', (16*len(FACES), 16*len(SLOTS)))
    with ZipFile(OUT/'Heliolift-Builder.zip') as z:
        for x, (key,panel) in enumerate(FACES):
            name='assets/gt_shanhai/textures/block/heliolift_'+tile_key(key,panel)
            suffix='_connected.png' if key in DIES else '.png'
            with Image.open(BytesIO(z.read(name+suffix))) as source:
                for y,slot in enumerate(SLOTS):
                    u,v=16*(slot%8),16*(slot//8)
                    tile=source.crop((u,v,u+16,v+16)) if key in DIES else source
                    result.paste(tile,(16*x,16*y))
    png=BytesIO()
    result.save(png,'PNG',optimize=True)
    return encode(png.getvalue())


def cells(name):
    plan=Plan(LITE/(name+'.litematic'))
    return np.column_stack((plan.xyz,plan.face))


def shaders():
    sources = {p.name: p.read_text(encoding='utf-8') for p in sorted(HERE.iterdir())
               if p.suffix in ('.vert', '.frag')}
    sources['lift.frag'] = (LITE/'field.frag').read_text(encoding='utf-8')
    return sources


def payload():
    tiers=json.loads((HERE/'beams.json').read_text(encoding='utf-8'))
    for name in FULL:
        t=tiers[name]
        ball,belt,*_=TYPES[name]
        t.update(ball=ball/2,belt=belt/2)
        table=cells(name)
        if name=='O':
            parts=[cells('Parts/'+key) for key in ('Shield','Rings','Collectors')]
            t['parts']=[len(part) for part in parts]
            assembled=np.concatenate(parts)
            assert len(table)==len(assembled) and set(map(tuple,table))==set(map(tuple,assembled))
            table=assembled
        assert np.max(np.abs(table[:,:3]))<128
        t['cells']=encode((table+[128,128,128,0]).astype('uint8').tobytes())
    return dict(tiers=tiers,frames=list(FRAMES.values()),family=BASE,faces=FACES,index=INDEX.tolist(),
                sources=shaders(),atlas=atlas())


def build():
    read=lambda filename:(HERE/filename).read_text(encoding='utf-8')
    html=read('shell.html')
    data=json.dumps(payload(),ensure_ascii=False,separators=(',',':'),allow_nan=False)
    scripts='\n'.join(read(f+'.js') for f in ('litematic','ports','surface','scene','controls'))
    assert '</script' not in scripts.lower()
    html=html.replace('/*STYLE*/',read('style.css')).replace('/*DATA*/',data.replace('<',r'\u003c'))
    html=html.replace('/*SCRIPTS*/',scripts)
    path=LITE/'Heliolift.html'
    path.write_bytes(html.encode('utf-8'))
    print(path.name,path.stat().st_size,'bytes')


if __name__=='__main__':
    build()
