"""Synthesize the original, periodic Universe United soundscapes.

Run from any directory: python technical-docs/universe-united/gen_universe_ambience.py [--preview path.mp3]
Dependencies: numpy, soundfile (libsndfile with Vorbis support).
"""
import argparse
from pathlib import Path

import numpy as np
import soundfile as sf

RATE = 44100
TAU = 2 * np.pi
ROOT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/gt_shanhai/sounds/universe_ambience"


def make_scene(scene, length, seed):
    rng = np.random.default_rng(seed)
    t = np.arange(length * RATE) / RATE
    p = TAU * t / length

    def tone(hz, phase=0):
        # Integral cycle counts keep oscillator phase continuous across the loop.
        return np.sin(round(hz * length) * p + phase)

    def air(low, high):
        freqs = np.fft.rfftfreq(t.size, 1 / RATE)
        window = (1 - np.exp(-(freqs / low) ** 4)) * np.exp(-(freqs / high) ** 4)
        x = np.fft.irfft(np.fft.rfft(rng.standard_normal(t.size)) * window)
        return x / x.std()

    def swell(center, focus):
        return np.exp(focus * (np.cos(p - TAU * center) - 1))

    def choir(hz, bend=1.0):
        wobble = bend * (.34 * np.sin(2 * p + rng.uniform(0, TAU)) + .17 * np.sin(7 * p))
        return sum(a * tone(hz * ratio, wobble + rng.uniform(0, TAU))
                   for ratio, a in [(1, .65), (2, .26), (3, .09), (4, .05)])

    if scene == "archive":
        # A wide, slow chord over air circulation: glass, steel and a silent archive.
        x = .105 * choir(55) + .096 * choir(82.41)
        for i, hz in enumerate((110, 164.81, 196, 246.94, 329.63)):
            x += (.021 + .063 * swell(.14 + i * .18, 4)) * choir(hz, 1.25)
        x += .040 * air(90, 520) * (.57 + .25 * np.sin(2 * p))
        x += .024 * air(480, 1900) * (.5 + .3 * swell(.75, 2))
    elif scene == "stellar_research":
        # Slowly accelerating calculation waves beneath the harmonic power-grid load.
        x = .12 * choir(48.999) + .078 * choir(73.416) + .068 * choir(98.0)
        x += .092 * choir(146.83) * (.36 + .64 * swell(.58, 2.3))
        x += .072 * choir(220.0) * (.32 + .68 * swell(.28, 4))
        rate = 32 * p + 1.2 * np.sin(2 * p)
        x += (.006 + .026 * ((1 + np.cos(rate)) / 2) ** 5) * (tone(392) + .38 * tone(587.33))
        x += .046 * air(120, 1250) * (.47 + .53 * swell(.61, 3.0))
        x += .018 * air(300, 1500) * ((1 + np.cos(16 * p + .45)) / 2) ** 4
    elif scene == "guixu":
        # A restrained machine pulse surrounded by interference from the containment field.
        x = .13 * choir(41.20, 1.4) + .12 * choir(49.0) + .082 * choir(61.74)
        x += .074 * choir(82.41, 2.1) * (.42 + .58 * swell(.6, 2.9))
        x += .047 * (tone(123.47, .8 * np.sin(4 * p)) + .74 * tone(124.41, -.6 * np.sin(5 * p)))
        x += .091 * air(34, 310) * (.48 + .52 * swell(.63, 1.8))
        x += .037 * air(360, 1900) * (.3 + .54 * swell(.19, 4.0))
    elif scene == "training":
        # An open, measured welcome rather than an alert or a countdown.
        x = .105 * choir(65.41) + .087 * choir(98.0) + .062 * choir(130.81)
        for i, hz in enumerate((196.0, 261.63, 329.63, 392.0)):
            x += (.014 + .046 * swell(.14 + i * .23, 3)) * choir(hz)
        x += .041 * air(115, 650) * (.58 + .26 * np.sin(p))
    elif scene == "practice":
        # Pumps and synchronous relays in a simulated engineering bay.
        pressure = (1 + np.cos(12 * p + .8 * np.sin(2 * p))) / 2
        relay = ((1 + np.cos(26 * p - .54)) / 2) ** 7
        x = .11 * choir(55) + .104 * choir(82.41) + .062 * choir(110.0) * (.4 + .6 * pressure)
        x += .039 * air(90, 640) * (.5 + .32 * pressure)
        x += relay * (.022 * tone(275.0) + .027 * air(450, 1350))
        x += .029 * choir(293.66) * swell(.62, 4)
    elif scene == "certification":
        # The scanner passes slowly; there are no alarm chirps to confuse with actual faults.
        scan = (.25 + .75 * swell(.51, 3.2)) * (.65 + .35 * np.cos(3 * p))
        x = .105 * choir(46.25) + .079 * choir(69.30) + .072 * choir(92.50)
        x += scan * (.052 * tone(185.0, .85 * np.sin(4 * p)) + .045 * tone(186.25, .4 * np.sin(5 * p)))
        x += .055 * air(80, 510) * (.54 + .46 * swell(.22, 2.4))
        x += .034 * air(370, 1700) * scan
    elif scene == "civilization":
        # An expansive low-brass/choral texture for the institutional story.
        x = .13 * choir(43.65) + .12 * choir(65.41) + .086 * choir(87.31)
        for i, hz in enumerate((130.81, 174.61, 220.0, 261.63, 349.23)):
            x += (.018 + .076 * swell(.14 + i * .16, 3.0)) * choir(hz, 1.55)
        x += .045 * air(80, 850) * (.55 + .42 * swell(.48, 2))
        x += .017 * air(530, 1960) * swell(.66, 2.5)
    elif scene == "primordial":
        # Slow mechanical beats and resonant metal from the older industrial engine.
        rotation = (1 + np.cos(8 * p)) / 2
        x = .14 * choir(36.71, 1.6) + .116 * choir(55.0, 1.7) + .092 * choir(73.42)
        x += .064 * (tone(110, .5 * np.sin(4 * p)) + .48 * tone(111, -.4 * np.sin(7 * p))) * (.56 + .44 * rotation)
        x += .076 * air(28, 380) * (.42 + .58 * rotation)
        x += .038 * air(260, 1260) * (.22 + .78 * swell(.31, 4))
    else:
        raise ValueError(scene)
    x -= x.mean()
    x = np.tanh(2.2 * x)
    return .67 * x / np.max(np.abs(x))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--preview", type=Path)
    parser.add_argument("--keep-existing", action="store_true")
    args = parser.parse_args()
    ROOT.mkdir(parents=True, exist_ok=True)
    clips = []
    scenes = (
        ("archive", 36, 12279), ("stellar_research", 40, 28126), ("guixu", 44, 49268),
        ("training", 36, 41531), ("practice", 38, 20549), ("certification", 42, 52009),
        ("civilization", 48, 33073), ("primordial", 44, 61141),
    )
    for scene, length, seed in scenes:
        path = ROOT / f"{scene}.ogg"
        if not (args.keep_existing and path.is_file()):
            x = make_scene(scene, length, seed)
            with sf.SoundFile(path, "w", RATE, 1, format="OGG", subtype="VORBIS") as stream:
                for offset in range(0, x.size, 16384):
                    stream.write(x[offset:offset + 16384])
        decoded, rate = sf.read(path)
        assert rate == RATE and decoded.shape == (length * RATE,)
        assert abs(decoded[-1] - decoded[0]) < .06  # No abrupt wave jump at the Vorbis seam.
        assert np.max(np.abs(decoded)) < .95
        print(f"{scene}: {length}s, {path.stat().st_size} bytes, "
              f"RMS={np.sqrt(np.mean(decoded ** 2)):.3f}, seam={abs(decoded[-1]-decoded[0]):.4f}")
        if args.preview:
            clip = decoded[9 * RATE:23 * RATE].copy()
            fade = np.linspace(0, 1, RATE)
            clip[:RATE] *= fade
            clip[-RATE:] *= fade[::-1]
            clips.extend((clip, np.zeros(RATE)))
    if args.preview:
        with sf.SoundFile(args.preview, "w", RATE, 1, format="MP3") as stream:
            for clip in clips:
                for offset in range(0, clip.size, 16384):
                    stream.write(clip[offset:offset + 16384])


if __name__ == "__main__":
    main()

