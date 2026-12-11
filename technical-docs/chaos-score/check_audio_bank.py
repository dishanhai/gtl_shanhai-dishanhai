"""Verify binding, actual Ogg/Vorbis frames, energy and near-periodic seams. Never writes generated assets."""
import argparse,json,math
from pathlib import Path
import numpy as np
import soundfile as sf

p=argparse.ArgumentParser();p.add_argument('resources',type=Path);a=p.parse_args()
base=a.resources/'assets/gt_shanhai'
bank=json.loads((base/'sounds.json').read_text(encoding='utf-8'))
short=('core','field','flow','capture','start','sync','warning','receipt')
for name in (*short,'first_solution'):
    event=bank['chaos_orbital.'+name]
    assert event['subtitle']=='subtitles.gt_shanhai.chaos_field.'+name
    ref=event['sounds'][0];ref=ref['name'] if isinstance(ref,dict) else ref
    assert ref=='gt_shanhai:chaos_field/'+name
    f=base/'sounds'/('chaos_field/'+name+'.ogg')
    info=sf.info(str(f)); x,sr=sf.read(f,always_2d=True)
    assert info.format=='OGG' and info.subtype=='VORBIS'
    assert sr==44100 and np.isfinite(x).all()
    assert x.shape[1]==(2 if name=='first_solution' else 1)
    assert np.max(np.abs(x))<.97 and float(np.sqrt(np.mean(x*x)))>.018
    if name in ('core','field','flow','capture'):
        assert len(x)==4*sr
        seam=float(np.max(np.abs(x[0]-x[-1]))); assert seam<.026,(name,seam)
    if name=='first_solution':
        assert len(x)==32*sr and event['sounds'][0].get('stream') is True
        # Regions are measured from the released decode, not the synth's intermediate float buffers.
        for sec in (1,8,15,23,28):
            seg=x[sec*sr:(sec+1)*sr]; assert np.mean(seg**2)>.002
        assert np.abs(x[-128:]).max()<.002
    print('%-16s %.3fs  %d ch  peak %.4f'%(name,len(x)/sr,x.shape[1],np.max(abs(x))))
print('9 real audio assets passed')
