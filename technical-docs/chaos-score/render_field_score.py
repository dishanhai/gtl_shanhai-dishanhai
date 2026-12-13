"""Reproduce the Chaos facility score: original oscillators, modal percussion and hand-written MIDI pitches.
No samples, soundfonts, external media, downloads or machine learning. For making assets, not part of the build.
python render_field_score.py --assets DIRECTORY [--preview DIRECTORY]  (numpy, scipy, soundfile)
SPDX-License-Identifier: CC0-1.0 (this script and the audio it generates)
"""
import argparse, hashlib, json, math
from pathlib import Path
import numpy as np
from scipy.signal import butter, sosfilt
import soundfile as sf

SR = 44100
TAU = 2 * np.pi
RNG = np.random.default_rng(111221)
def time(d): return np.arange(round(SR*d), dtype=np.float64)/SR
def midi(k): return 440 * 2**((k-69)/12)
def env(t, attack, tail, power=1):
    return (1-np.exp(-t/attack))**power * np.minimum(1,(len(t)/SR-t)/tail).clip(0,1)**2
def soft(t): return np.tanh(t*1.18)/np.tanh(1.18)
def tone(k,t,partials):
    return sum(amp*np.sin(TAU*midi(k)*ratio*t+.08*np.sin(TAU*.9*t)) for ratio,amp in partials)
def modal(t,base,modes):
    return sum(a*np.exp(-t/d)*np.sin(TAU*(base*m*t+.012*m*(1-np.exp(-t/.016)))) for m,a,d in modes)
def brushed(t,low,high):
    return sosfilt(butter(2,[low,high],fs=SR,btype='bandpass',output='sos'),RNG.normal(size=len(t)))
def finish(x,ceiling=.76):
    return x * ceiling/max(1e-9,np.max(np.abs(x)))
def put(m,at,s,pan=0,amp=1):
    i=int(round(at*SR)); end=min(len(m),i+len(s))
    if end<=i or i<0: return
    vol=np.array([np.cos((pan+1)*np.pi/4),np.sin((pan+1)*np.pi/4)])
    m[i:end] += s[:end-i,None]*vol*amp
def voice(k,d,style):
    t=time(d); f=midi(k)
    if style=='tine':
        return modal(t,f,[(1,.72,.77),(2.003,.33,.53),(3.014,.16,.39),
                          (4.17,.09,.26),(6.73,.055,.19)])*env(t,.009,.34)
    if style=='arc':
        # Slowly separating bowed partials; the same family as the workbench bed.
        wave=np.zeros_like(t)
        for i,cents in enumerate((-5,-1.8,2.2,6)):
            phase=TAU*f*2**(cents/1200)*t+i*.77+.23*np.sin(TAU*(4.6+i*.19)*t+i)
            wave+=.41*np.arctan2(.86*np.sin(phase),1-.86*np.cos(phase))
        return wave*np.sin(np.pi*t/d)**1.35
    if style=='coil':
        return tone(k,t,[(1,.72),(2,.16),(3,.095),(5,.025)])*env(t,.028,.25)*np.exp(-t/1.3)
    if style=='bow':
        return (tone(k,t,[(1,.91),(2,.2),(3,.12),(4,.07),(6,.022)])+
                .38*np.sin(TAU*f*1.0014*t))*env(t,.22,.58)*(.86+.1*np.sin(TAU*.64*t))
    return tone(k,t,[(1,.85),(2,.17),(3,.10)])*np.exp(-t/.67)*env(t,.006,.16)
def drum(kind,weight):
    t=time({'body':.55,'rim':.17,'shell':.36,'brush':.11}[kind])
    if kind=='body': # muted cylindrical drum: short modal head plus a mallet contact, no pitched kettle gliss
        x=modal(t,78,[(1,.82,.115),(1.57,.48,.078),(2.25,.23,.047),(3.8,.08,.036)]) + .28*brushed(t,300,1300)*np.exp(-t/.020)
    elif kind=='rim':
        x=modal(t,395,[(1,.55,.030),(2.79,.30,.022),(4.16,.18,.012)])+.34*brushed(t,1800,5600)*np.exp(-t/.026)
    elif kind=='shell':
        x=modal(t,116,[(1,.73,.105),(1.49,.40,.085),(2.05,.18,.040)])+.25*brushed(t,450,2400)*np.exp(-t/.034)
    else: x=brushed(t,1900,5700)*np.exp(-t/.031)
    return x*env(t,.0018,.032)*weight
def score():
    beat=60/90; m=np.zeros((round(SR*32),2))
    roots=[38,41,36,43,38,41,46,43,38,46,43,38]
    motifs=[(0,7,12),(0,4,9),(7,0,12),(0,5,10),(0,7,10),(0,4,9),
            (0,7,12),(0,5,10),(0,7,14),(0,4,12),(0,5,7),(0,7,12)]
    # Four bars of measuring, four bars of answering, three bars of percussion-led convergence, then release.
    for b,(root,motif) in enumerate(zip(roots,motifs)):
        base=4*b*beat
        put(m,base,voice(root,3.45*beat,'bow'),-.06,.14 if b!=11 else .18)
        put(m,base+.05,voice(root+7,3.2*beat,'bow'),.34,.08)
        # A second, longer line bridges the short measuring figures. No added alerts.
        top=(53,57,55,58,57,60,62,58,65,62,60,57)[b]
        put(m,base,voice(top,4.7*beat,'arc'),-.48,.083 if b<4 else .109)
        if 3<=b<=10:
            put(m,base+.24,voice(root+19,3.9*beat,'arc'),.54,.065)
        for j,n in enumerate(motif):
            at=(.5,1.75,2.75)[j]*beat
            put(m,base+at,voice(root+24+n,1.15,'coil'),[-.29,.35,.04][j],.092 if b<4 else .118)
            if j==(0 if b%2 else 2):
                put(m,base+at+.021,voice(root+36+n,1.78,'tine'),.40 if b%2 else -.39,.036)
        if b in (0,2,4,7,9,10):
            put(m,base+3.45*beat,voice(top+12,1.67,'tine'),.56,.066)
        if b in (2,5,7,9,10):
            put(m,base+2.125*beat,voice(root+19,1.55,'bow'),-.42,.09)
        if b<4:
            if b%2==1: put(m,base+2.5*beat,drum('brush',.105),-.3)
            continue
        pattern=[(0,'body',.35),(1.5,'rim',.15),(2.75,'shell',.30)]
        if b>=8: pattern=[(0,'body',.61),(.75,'brush',.17),(1.5,'shell',.37),(2,'rim',.32),(2.75,'body',.46),(3.25,'shell',.29)]
        if b in (7,9,10): pattern += [(3.5,'rim',.25),(3.75,'shell',.25)]
        if b==11: pattern=[(0,'body',.51),(.5,'shell',.25)]
        for j,(when,name,g) in enumerate(pattern):
            put(m,base+when*beat,drum(name,g*.75),(-.22,.27,.06)[j%3])
    # Short studio early reflections. Fade the coda at its true end; this is a one-shot, not a looping score.
    for delay,g in ((.043,.097),(.078,.078),(.119,.053),(.307,.055)):
        n=round(delay*SR); m[n:] += m[:-n,::-1]*g
    m[:int(SR*.035)]*=np.linspace(0,1,int(SR*.035))[:,None]
    m[-int(SR*.75):]*=np.linspace(1,0,int(SR*.75))[:,None]**2
    return finish(soft(m),.45)
def loop(name):
    d=4.; t=time(d)
    # Every fundamental, harmonic and modulation runs a whole number of cycles per 4 seconds.
    bands={'core':[(55, .58),(82.5,.20),(110,.09),(165,.075)],
           'field':[(96,.38),(96.75,.21),(144,.17),(240,.06)],
           'flow':[(74.5,.3),(149,.25),(223.5,.11),(298,.05)],
           'capture':[(66,.36),(99,.18),(132,.19),(264,.06)]}
    alpha={'core':.25,'field':.5,'flow':1.,'capture':.75}[name]
    return finish(sum(a*(.84+.13*np.cos(TAU*alpha*t+i))*
                      np.sin(TAU*f*t+.11*np.sin(TAU*.25*t+i)*np.sin(TAU*.25*t)) for i,(f,a) in enumerate(bands[name])),.44)
def cue(name):
    notes={'start':[(0,54),(.24,61),(.50,64)],'sync':[(0,59),(.17,66)],
           'warning':[(0,65),(.22,60)],'receipt':[(0,62),(.13,69),(.30,74)]}[name]
    m=np.zeros(round(SR*(notes[-1][0]+.64)))
    for i,(at,note) in enumerate(notes):
        t=time(.62); f=midi(note)
        x=modal(t,f,[(1,.8,.155),(2.01,.21,.09),(3.07,.13,.06)])*env(t,.007,.06)
        if name=='warning': x+=.15*np.sin(TAU*f*.997*t)*np.exp(-t/.16)*env(t,.012,.05)
        k=round(SR*at); m[k:k+len(x)] += x*(.85+.05*i)
    m[-int(SR*.06):]*=np.linspace(1,0,int(SR*.06));return finish(m,.54)
def main():
    p=argparse.ArgumentParser(); p.add_argument('--assets',type=Path,required=True); p.add_argument('--preview',type=Path); o=p.parse_args()
    o.assets.mkdir(parents=True,exist_ok=True); data={}
    for n in ['core','field','flow','capture','start','sync','warning','receipt','first_solution']:
        signal=loop(n) if n in ('core','field','flow','capture') else score() if n=='first_solution' else cue(n)
        path=o.assets/(n+'.ogg')
        with sf.SoundFile(path,mode='w',samplerate=SR,channels=signal.shape[1] if signal.ndim==2 else 1,format='OGG',subtype='VORBIS') as out:
            for start in range(0,len(signal),4096): out.write(signal[start:start+4096])
        x,sr=sf.read(path,always_2d=True); peak=float(abs(x).max()); rms=float(np.sqrt(np.square(x).mean()))
        assert sr==SR and len(x)==len(signal) and np.isfinite(x).all() and .015<rms<.6 and peak<.97,(n,peak,rms)
        data[n]={'duration':round(len(x)/sr,5),'channels':x.shape[1],'sampleRate':sr,'size':path.stat().st_size,'peak':round(peak,5),'rms':round(rms,5),'boundaryStep':round(float(abs(x[-1]-x[0]).max()),6)}
    if o.preview:
        o.preview.mkdir(parents=True,exist_ok=True); (o.preview/'asset-analysis.json').write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding='utf-8')
        x,sr=sf.read(o.assets/'first_solution.ogg');sf.write(o.preview/'first-solution.wav',x,sr,subtype='PCM_16')
        reels=[]; idx=[]
        for n in ('start','core','field','flow','capture','sync','warning','receipt'):
            x,sr=sf.read(o.assets/(n+'.ogg')); cut=x[:min(len(x),2*sr)].copy()
            cut[:441]*=np.linspace(0,1,441);cut[-441:]*=np.linspace(1,0,441);idx.append([n,round(sum(map(len,reels))/sr,2)])
            reels.extend((cut,np.zeros(15435)))
        sf.write(o.preview/'machine-cues.wav',np.concatenate(reels),sr,subtype='PCM_16')
        (o.preview/'cue-reel-index.json').write_text(json.dumps(idx,indent=2),encoding='utf-8')
    print(json.dumps(data,indent=2))
if __name__=='__main__': main()
