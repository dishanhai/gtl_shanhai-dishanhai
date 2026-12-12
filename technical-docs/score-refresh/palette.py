"""Offline, sample-free instruments and a wraparound stereo room. No runtime DSP."""
from io import BytesIO
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import butter, oaconvolve, sosfilt

TAU = 2 * np.pi


def rms(x):
    return np.sqrt(np.mean(np.square(x, dtype=np.float64)))


def loudness(x, rate):
    """K-weighted gated stereo level. Mono sources use one channel."""
    k = np.tan(np.pi * 1681.974450955533 / rate)
    q = .7071752369554196
    high = 10 ** (3.999843853973347 / 20)
    mid = high ** .4996667741545416
    a = 1 + k / q + k * k
    shelf = [(high + mid*k/q + k*k)/a, 2*(k*k-high)/a, (high-mid*k/q+k*k)/a,
             1, 2*(k*k-1)/a, (1-k/q+k*k)/a]
    k = np.tan(np.pi * 38.13547087602444 / rate)
    q = .5003270373238773
    a = 1 + k / q + k * k
    low_cut = [1, -2, 1, 1, 2*(k*k-1)/a, (1-k/q+k*k)/a]
    weighted = sosfilt([shelf, low_cut], x, axis=0)
    step = round(rate / 10)
    groups = weighted[:len(x)//step*step].reshape(-1, step, x.shape[1])
    blocks = np.convolve(np.square(groups).sum(axis=2).mean(axis=1), np.full(4, .25), 'valid')
    blocks = blocks[blocks > 10 ** ((-70 + .691) / 10)]
    if not len(blocks):
        raise ValueError("No audible material")
    return -.691 + 10 * np.log10(blocks[blocks > .1 * blocks.mean()].mean())


def hp(x, rate, cut=32):
    # Prime the filter with last second of the same loop.
    sos = butter(2, cut, btype='highpass', fs=rate, output='sos')
    return sosfilt(sos, np.concatenate((x[-rate:], x)), axis=0)[rate:].astype(np.float32)


def hall(stereo, rate, decay, send, seed):
    """Short early reflections plus a darker, diffuse late field carried across the edit."""
    mono = hp(stereo.mean(axis=1), rate, 166)
    rng = np.random.default_rng(seed)
    result = stereo.copy()
    t = np.arange(int(rate * decay)) / rate
    env = (1 - np.exp(-np.maximum(t - .032, 0) * 32)) * np.exp(-7.7 * t / decay)
    for channel in range(2):
        scatter = rng.normal(size=len(t)) * env
        scatter /= np.linalg.norm(scatter)
        taps = sosfilt(butter(2, 3300, fs=rate, output='sos'), scatter)
        for delay, gain in ((.021, .48), (.053, -.34), (.091, .21)):
            taps[round((delay + channel * .005) * rate)] += gain
        wet = oaconvolve(mono, taps.astype(np.float32))
        result[:, channel] += send * wet[:len(mono)]
        result[:len(wet)-len(mono), channel] += send * wet[len(mono):]
    return result


class Staff:
    def __init__(self, rate, frames, seed):
        self.rate = rate
        self.mix = np.zeros((frames, 2), dtype=np.float32)
        self.rng = np.random.default_rng(seed)

    def note(self, at, key, duration, level, pan, kind='felt'):
        """Place an equal-power voice at an exact musical time, including its ring-out."""
        t = np.arange(round(duration * self.rate)) / self.rate
        f = 440 * 2 ** ((key - 69) / 12)
        a = TAU * f * t
        drift = self.rng.uniform(0, TAU)
        if kind == 'bow':
            # atan2 gives an exponentially band-limited saw series. Independent,
            # off-centre tuning, bow speed and bow noise keep sustained notes moving.
            wave = np.zeros_like(t)
            for index, cents in enumerate((-6, -1.5, 2.3, 5.7)):
                phase = a * 2**(cents/1200) + self.rng.uniform(0, TAU)
                phase += .29*np.sin(TAU*t*(4.83+index*.087) + drift + index)
                phase += .72*np.sin(TAU*t*(.34+index*.086) + index)
                bright = .84 + .052*np.sin(t*3.3 + drift + index)
                wave += .43*np.arctan2(bright*np.sin(phase), 1-bright*np.cos(phase))
            air = sosfilt(butter(2, [850, 3600], 'bandpass', fs=self.rate, output='sos'),
                          self.rng.normal(size=len(t)))
            wave += .054*air
            env = np.sin(np.pi*(t/duration)**.92)**1.17
            release = .25
        elif kind in ('veil', 'bass'):
            # Slow beating in upper partials only; the lowest octave remains centred.
            bass = kind == 'bass'
            phase = a + .14*np.sin(TAU*.47*t + drift) + .046*np.sin(TAU*4.7*t + drift)
            wave = (np.sin(phase) + .33*np.sin(phase*2.0014 + .4)
                    + .17*np.sin(phase*2.998) + .09*np.sin(4*phase + drift)
                    + .067*np.sin(5.006*phase) + .035*np.sin(7.003*phase + .7))
            if not bass:
                wave += .37*np.sin(a*1.002 + .2) + .36*np.sin(a*.9986 - .4)
            attack = .19 if bass else .54
            env = (1 - np.exp(-t/attack))**1.6 * (.86 + .14*np.sin(3.6*t + drift))
            release = min(duration * .47, 1.24)
        elif kind == 'skin':
            wave = (np.sin(a + 4.7*(1 - np.exp(-t/.024))) * np.exp(-t/.21)
                    + .43*np.sin(a*1.66) * np.exp(-t/.134) + .21*np.sin(a*2.61)*np.exp(-t/.1)
                    + .12*self.rng.normal(size=len(t))*np.exp(-t/.014))
            env = 1 - np.exp(-t/.003)
            release = .09
        else:
            # A soft struck tine, a damped hammer and a short plucked string share no samples.
            if kind == 'glass':
                partials = ((1, .80), (2.002, .29), (3.012, .12), (4.18, .095), (6.77, .04))
                attack, tail = .012, 1.72
            elif kind == 'pluck':
                partials = ((1, 1), (2, .48), (3, .29), (4, .18), (5, .07), (7, .09))
                attack, tail = .004, .32
            else:
                partials = ((1, .87), (2, .42), (3, .18), (4, .12), (5, .06), (7, .043), (9, .02))
                attack, tail = .005, 1.36
            wave = np.zeros_like(t)
            for mode, gain in partials:
                ratio = mode * (1 + .000072*mode*mode)
                wave += gain*np.sin(a*ratio + .14*mode)*np.exp(-t*(1 + .26*mode)/tail)
            wave += .26*np.sin(a*1.00155 + .15)*np.exp(-t/tail)
            noise = self.rng.normal(size=len(t))
            wave += .16*sosfilt(butter(2, min(f*5, 2100), fs=self.rate, output='sos'), noise)*np.exp(-t/.025)
            env = 1 - np.exp(-t/attack)
            release = min(.5, duration * .3)
        wave *= level * env * np.sin(np.minimum(1, (duration-t)/release)*np.pi*.5)**2
        start = round(at * self.rate) % len(self.mix)
        stop = min(len(wave), len(self.mix)-start)
        angle = (pan + 1) * np.pi / 4
        for channel, gain in enumerate((np.cos(angle), np.sin(angle))):
            self.mix[start:start+stop, channel] += wave[:stop] * gain
            if stop < len(wave):
                self.mix[:len(wave)-stop, channel] += wave[stop:] * gain


def save_loop(path: Path, mix, rate, target, quality=.154):
    """Write and measure the actual Vorbis decode, not an intermediate float mix."""
    path.parent.mkdir(exist_ok=True, parents=True)
    mix = hp(mix, rate)
    gain = min(10 ** ((target - loudness(mix, rate)) / 20), .76 / np.abs(mix).max())
    mix *= gain
    # Vorbis windows the outer blocks. Move the circular cut by at most 16 ms, never
    # stretch the score, insert a fade-to-zero or alter a time-locked cinematic.
    for offset_ms in (0, 3, -5, 11, -16, 7, -9, 15, 5, -12, -2, 1, 9, -7):
        data = np.roll(mix, round(offset_ms * rate / 1000), axis=0)
        encoded = BytesIO()
        with sf.SoundFile(encoded, 'w', rate, channels=2, format='OGG', subtype='VORBIS') as out:
            value = sf._ffi.new('double *', quality)
            if sf._snd.sf_command(out._file, 0x1300, value, sf._ffi.sizeof('double')) != 1:
                raise RuntimeError("Vorbis quality could not be set")
            for i in range(0, len(data), 4096):
                out.write(data[i:i+4096])
        encoded.seek(0)
        x, sr = sf.read(encoded, dtype='float32', always_2d=True)
        if sr != rate or x.shape != mix.shape or not np.isfinite(x).all() or abs(x).max() >= .9:
            raise ValueError(f"Invalid or clipped decode: {path}")
        jump = np.max(np.abs(x[-1] - x[0]))
        nearby = np.vstack([np.diff(part, axis=0) for part in (x[:sr//4], x[-sr//4:])])
        if jump <= min(.01, np.quantile(np.abs(nearby), .99)):
            break
    else:
        raise ValueError(f"No clean cut: {path}")
    measured = loudness(x, sr)
    if abs(measured - target) > .65:
        raise ValueError(f"{path}: peak guard altered level; rebalance the mix")
    path.write_bytes(encoded.getvalue())
    print(f'{path.stem}: {len(x)/sr:.3f}s {measured:.2f} LUFS; peak {abs(x).max():.3f}; '
          f'seam {jump:.6f} @ {offset_ms:+} ms; {path.stat().st_size} bytes', flush=True)
