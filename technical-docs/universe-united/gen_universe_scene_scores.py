
import os, struct as st
from pathlib import Path
import numpy as np
import soundfile as sf
from scipy.signal import butter, sosfilt, fftconvolve

home=Path(__file__).parent
sr=44100
rng=np.random.default_rng(412)
def unpack(fmt,b,o=0): return st.unpack_from('<'+fmt,b,o)
def rows(b):
    i=0
    while i+8<=len(b):
        k,n=unpack('4sI',b,i)
        yield i,(b[i+8:i+12] if k==b'LIST' else k),b[i+(12 if k==b'LIST' else 8):i+8+n]
        i+=8+n+(n&1)
def sub(b): return {k:v for _,k,v in rows(b)}
dls=sub((Path(os.environ['WINDIR'])/'System32/drivers/gm.dls').read_bytes()[12:])
waves={i:sub(v) for i,k,v in rows(dls[b'wvpl']) if k==b'wave'}
pool=dls[b'ptbl']
h,count=unpack('II',pool)
idx=[unpack('I',pool,h+4*i)[0] for i in range(count)]
inst={}
for _,k,v in rows(dls[b'lins']):
    d=sub(v)
    _,bank,prog=unpack('III',d[b'insh'])
    if bank in (0,0x80000000):
        inst[(bank,prog)]=[sub(r) for _,k,r in rows(d[b'lrgn']) if k.startswith(b'rgn')]
used=set()

def note(mix,at,gate,pitch,prog,vel,pan,drum=False):
    bank=0x80000000 if drum else 0
    key=(bank,0 if drum else prog)
    for r in inst[key]:
        lo,hi,vl,vh=unpack('HHHH',r[b'rgnh'])
        if lo<=pitch<=hi and vl<=vel<=vh: break
    else: raise ValueError((key,pitch,vel))
    w=waves[idx[unpack('I',r[b'wlnk'],8)[0] & 0xffffff]]
    tag,ch,rate,_,_,bits=unpack('HHIIHH',w[b'fmt '])
    assert tag==1 and bits==16
    x=np.frombuffer(w[b'data'],dtype='<i2').reshape(-1,ch).mean(axis=1)/32768
    p=r.get(b'wsmp',w[b'wsmp'])
    o,root,cents,atten,_,loops=unpack('IHhiII',p)
    step=rate/sr*2**((pitch-root+cents/100)/12)
    release=.09 if prog in [0,9,24,46,47] or drum else .28
    a=int(sr*at); n=min(len(mix)-a,int(sr*(gate+release)))
    if n<=0: return
    t=np.arange(n)/sr
    loc=t*sr*step
    if loops and not drum:
        _,_,l,size=unpack('4I',p,o)
        if size>1: loc=np.where(loc>=l+size,l+(loc-l)%size,loc)
    sound=np.interp(loc,np.arange(len(x)),x,right=0)
    attack= .087 if prog in [42,48,60,52] else .022 if prog in [56,58,68,73] else .006
    env=np.minimum(t/attack,1) * np.clip((gate+release-t)/release,0,1)**1.5
    if prog in [0,9,24,46,47,45] or drum: env*=np.exp(-t/(.9 if prog in [9,0,46] else .5))
    sound*=env*(vel/100)**1.55*(10**(min(0,atten/655360)/20))
    mix[a:a+n,0]+=sound*np.sqrt((1-pan)/2)
    mix[a:a+n,1]+=sound*np.sqrt((1+pan)/2)
    used.add((bank,prog if not drum else pitch))


def cue(tempo, roots, colors, lead, reply, beat_style):
    bar=240/tempo
    total=len(roots)*bar
    m=np.zeros((int(sr*(total+2.4)),2))
    intensity=[48,53,55,58,62,64,70,72,68,62,56,50]
    for i,(r,c) in enumerate(zip(roots,colors)):
        stage=i//12
        slot=i%12
        v=intensity[slot]+(3 if stage==1 else -2 if stage==2 else 0)
        a=i*bar
        def p(off,d,n,k,vel,pan=0,dr=False): note(m,a+off*bar,d*bar,n,k,vel,pan,dr)
        p(.01,.99,r+12,42,v+2,-.27)
        for j,n in enumerate(c): p(.035+j*.04,.90-j*.04,n,48,v-10+j,[-.65,.14,.63][j])
        attack=[.14,.35,.19,.53][i%4]
        p(attack,.43,c[1]+(12 if stage==1 and slot in [5,7,8] else 0),lead,v+3,-.16)
        if (i+stage)%3!=0: p(.62,.29,c[2]-(12 if stage==2 else 0),reply,v-3,.38)
        if slot in [1,3,5,8,10]: p(.26,.65,c[0]+12,42,v-15,-.39)
        if beat_style=='archive':
            if slot%2==0 or slot==7: p(.035,.64,r+24,0,v-6,.22)
            if slot in [2,6,9]: p(.72,.26,c[2]+12,46,45,.48)
            if slot in [5,7]: p(.20,.60,r+24,60,53,.20)
        elif beat_style in ('stellar_research','terminal'):
            if 2<=slot<=9:
                for j,k in enumerate([.02,.27,.39,.68] if i%2 else [.02,.20,.52]):
                    p(k,.12,(r+24 if j%3<2 else c[0]+12),45,v-5-j*3,-.44)
                if slot>4: p(.03,.24,r+12,47,v-2,.12)
            if slot in [4,6,7,9]: p(.41,.37,c[1],60,v+1,.44)
            p(.09 if i%2 else .53,.22,c[0]+12,0,v-9,.26)
        else:
            if 2<=slot<=9: p(.08,.81,r+12,58,v+2,.22)
            if slot in [3,5,6,7,9]:
                p(.01,.43,r+12,47,v+9)
                p(.59,.30,r+12,47,v-4,.27)
            if slot in [5,7,8]:
                p(.78,.63,49,0,v-13,-.35,True)
            if slot in [0,4,8,11]: p(.72,.28,c[2],0,v-7,-.33)
    rev=np.zeros((int(sr*1.9),2))
    for k in range(2):
        ts=rng.integers(int(.025*sr),len(rev),1200)
        np.add.at(rev[:,k],ts,rng.normal(0,1,len(ts))*np.exp(-ts/(sr*.40))*.024)
    n=round(sr*total)
    spill=m[n:].copy()
    m=m[:n]
    m[:len(spill)]+=spill
    a=m.mean(axis=1)
    for k in range(2):
        wet=fftconvolve(a,rev[:,k])
        m[:,k]+=wet[:n]
        m[:len(wet)-n,k]+=wet[n:]
    filt=butter(2,32,'highpass',fs=sr,output='sos')
    m=sosfilt(filt,np.concatenate([m[-sr:],m]),axis=0)[sr:]
    m*=min(.085/np.std(m),.80/np.max(np.abs(m)))
    return m


def expand(roots, colors, bridge_roots, bridge_colors):
    # A/B/A' in full bars. The last bar and downbeat share a bass note and voicing.
    melody = list(colors[:4]) + list(colors[4:8][::-1]) + list(colors[8:])
    rebound = list(colors[:6]) + melody[6:11] + [colors[0]]
    return (roots + bridge_roots + roots,
            colors + bridge_colors + rebound)

nom={'archive':54,'stellar_research':68,'guixu':50}
configs=[
 ('archive',54,[28,24,31,26,28,24,26,28,31,24,26,28],
  [[47,52,54],[43,48,52],[47,50,55],[45,50,53],[47,52,55],[48,52,55],[45,50,57],[47,52,54],[47,50,55],[43,48,52],[45,50,53],[47,52,54]],
  [31,26,24,28,29,26,24,31,26,24,26,28],
  [[47,50,54],[45,50,57],[43,48,55],[47,52,57],[48,53,57],[45,50,53],[43,48,52],[47,50,55],[45,50,57],[43,48,50],[45,50,53],[47,52,54]],71,70),
 ('stellar_research',68,[28,28,26,24,28,31,26,28,29,24,26,28],
  [[47,52,55],[47,54,57],[45,50,53],[43,48,52],[47,52,54],[47,50,55],[45,50,57],[47,52,55],[48,53,57],[48,52,55],[45,50,53],[47,52,54]],
  [31,29,28,28,26,29,27,24,26,31,26,28],
  [[47,50,55],[48,53,57],[47,52,59],[47,52,54],[45,50,53],[48,53,57],[46,51,55],[43,48,52],[45,50,57],[47,50,55],[45,50,54],[47,52,55]],70,68),
 ('guixu',50,[28,28,34,25,28,26,34,31,28,25,26,28],
  [[46,52,55],[47,52,53],[46,53,57],[44,49,52],[46,52,55],[45,50,56],[46,53,57],[46,50,55],[47,52,55],[44,49,55],[45,50,56],[46,52,53]],
  [26,34,29,25,28,27,34,31,28,25,26,28],
  [[45,50,56],[46,53,58],[48,53,56],[44,49,53],[47,52,55],[46,51,58],[46,53,60],[46,50,58],[46,52,55],[44,49,52],[45,50,56],[46,52,55]],70,60)]
import sys
asset=Path(sys.argv[1]); dest=Path(sys.argv[2])
terminal,r=sf.read(sys.argv[3])
assert r==sr and terminal.shape==(147*sr,2)
coda=cue(60,[28,26,24,28,31,26,24,28,31,26,28,28,26,24,28,28],
    [[47,52,54],[45,50,53],[43,48,52],[47,52,55],[47,50,57],[45,50,53],[43,48,55],[47,52,54],
     [47,50,55],[45,50,57],[47,52,55],[47,54,57],[45,50,53],[43,48,52],[47,52,55],[47,52,54]],70,60,'terminal')
# Merge four beats at the resolving E chord; keep the approved main body.
n=4*sr
w=np.linspace(0,1,n,endpoint=False)[:,None]
approved=terminal[:144*sr]
coda*=.81
joined=np.concatenate((approved[:-n], approved[-n:]*(1-w)+coda[:n]*w, coda[n:-n],
                       coda[-n:]*(1-w)+approved[:n]*w))
# Put the restart on the first unmodified downbeat of the approved score.
joined=np.roll(joined,-n,axis=0)
roulette=[('stellar_terminal',joined)]
for name,tempo,roots,colors,bridger,bridgec,lead,reply in configs:
    ro,co=expand(roots,colors,bridger,bridgec)
    roulette.append((name,cue(tempo,ro,co,lead,reply,name)))
asset.mkdir(parents=True,exist_ok=True)
def write_ogg(path,data):
    with sf.SoundFile(path,mode='w',samplerate=sr,channels=2,format='OGG',subtype='VORBIS') as out:
        # SFC_SET_VBR_ENCODING_QUALITY (libsndfile): 0.0 is Vorbis quality 0.
        quality=sf._ffi.new("double *",0.0)
        if sf._snd.sf_command(out._file,0x1300,quality,sf._ffi.sizeof("double"))!=1:
            raise RuntimeError("Unable to set Vorbis quality")
        for j in range(0,len(data),4096): out.write(data[j:j+4096])
previews=[]
for scene,music in roulette:
    # Exact circular cut in the middle of an opening downbeat; no inserted silence.
    if scene!='stellar_terminal': music=np.roll(music,-int(sr*.37),axis=0)
    write_ogg(asset/(scene+'.ogg'),music)
    x, rate=sf.read(asset/(scene+'.ogg'))
    assert rate==sr and x.shape==music.shape and np.isfinite(x).all() and np.max(np.abs(x))<.98
    seam=np.max(np.abs(x[0]-x[-1]))
    local=np.concatenate([np.diff(x[:sr//8],axis=0),np.diff(x[-sr//8:],axis=0)])
    bound=max(.001,2.2*np.quantile(np.abs(local),.995))
    assert seam<bound,(scene,seam,bound)
    rms=lambda a:float(np.sqrt(np.mean(a*a)))
    edge=[rms(x[-sr:]),rms(x[:sr])]
    assert min(edge)>.003 and abs(20*np.log10(edge[0]/edge[1]))<12,(scene,edge)
    # Audible loop audition: four seconds before and after the decoded seam.
    a=np.concatenate([x[-4*sr:],x[:4*sr]])
    fd=np.minimum(1,np.minimum(np.arange(len(a)),np.arange(len(a))[::-1])/(sr*.35))
    previews.extend([a*fd[:,None],np.zeros((sr,2))])
    print(scene,round(len(x)/sr,2),'seam',round(seam,6),'adjacent second RMS',edge)
sf.write(dest/'GTSH-Scene-Score-Loop-Check.mp3',np.concatenate(previews[:-1]),sr,format='MP3')


