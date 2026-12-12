"""Re-orchestrate the live edits from the project's stereo sources, not a mono upmix."""
from io import BytesIO
from pathlib import Path
import subprocess

import numpy as np
import soundfile as sf
from scipy.signal import resample_poly, sosfilt

from palette import Staff, hall, rms, save_loop

REPO = Path(__file__).resolve().parents[2]
MASTER = '76ccee5699d2b6c1845b332768a6c9363809d2fb'
BANK = 'src/main/resources/assets/gt_shanhai/sounds'

# These are the shorter, shipped arrangements. The older stereo exports provide
# source material only: never bring back removed measures or re-encode the mono cuts.
# rate, exact frames, seconds/bar, loudness, scene EQ (centre Hz, gain dB)
EDIT = {
    'stellar_terminal': (22050, 2028600, 4., -21.5, [(186, -2), (765, -1.6), (2250, -2.5), (5610, -2.6)]),
    'stellar_research': (24000, 2032941, 240/68, -22, [(346, -1), (765, -2.4), (1350, -2.5)]),
    'archive': (24000, 2133333, 240/54, -22.6, [(182, -1.5), (440, -2.7), (2100, -1.7)]),
    'guixu': (22050, 1693440, 4.8, -21, [(230, -1.6), (1950, -2.3), (5700, -3.6)]),
    'onboarding_wait_loop': (24000, 720000, 3.75, -24, [(325, -1.3), (1020, -2)]),
}


def source(name, rate, frames):
    # Work offline with the same checked-in complete mixes that predate the short edits.
    raw = subprocess.check_output(['git', '-C', str(REPO), 'show', f'{MASTER}:{BANK}/universe_score/{name}.ogg'])
    x, sr = sf.read(BytesIO(raw), always_2d=True, dtype='float32')
    if sr != 44100 or x.shape[1] != 2:
        raise ValueError(f'Wrong stereo source for {name}')
    bed = resample_poly(x, rate, sr, axis=0, padtype='wrap')
    if len(bed) == frames:
        return bed
    cut = bed[:frames].copy()
    n = round(.42 * rate)
    phase = np.linspace(0, np.pi/2, n)[:, None]
    # Fold back only the natural reverberation immediately preceding bar one.
    cut[-n:] = cut[-n:] * np.cos(phase) + bed[-n:] * np.sin(phase)
    return cut


def tone(x, rate, bands):
    eq = []
    for hz, db in bands:
        theta = 2*np.pi*hz/rate
        gain = 10**(db/40)
        alpha = np.sin(theta)/1.9
        a = 1 + alpha / gain
        b = -2*np.cos(theta)/a
        eq.append([(1+alpha*gain)/a, b, (1-alpha*gain)/a, 1, b, (1-alpha/gain)/a])
    return sosfilt(eq, np.concatenate((x[-rate:], x)), axis=0)[rate:]


def counterpoint(name, staff, bar):
    play = staff.note
    if name == 'stellar_terminal':
        # The weight of the rings. Keep the approved low orchestra, introduce a
        # distant five-note call and let it migrate into the bass in the final arc.
        call = [(0, .64, 71), (1, .17, 76), (1, .61, 71), (2, .53, 67), (3, .72, 64),
                (5, .32, 65), (5, .79, 62), (6, .43, 64), (8, .56, 69), (9, .14, 72),
                (10, .35, 69), (10, .71, 62), (11, .50, 64), (14, .63, 69),
                (15, .20, 67), (16, .43, 65), (17, .21, 62), (18, .57, 57),
                (19, .32, 59), (19, .67, 64), (21, .53, 62), (22, .39, 64)]
        for i, (n, when, key) in enumerate(call):
            a = (n+when)*bar
            play(a, key, 3.84, .107 if i%3 else .122, -.24)
            if n < 8 or n in (10, 16, 19, 22):
                play(a+.024, key+12, 3.82, .039, .50, 'glass')
        for n, root in enumerate((40, 40, 40, 36, 40, 38, 40, 40, 40, 41, 38, 40,
                                  46, 43, 40, 40, 46, 43, 38, 40, 41, 38, 40)):
            if n not in (1, 4, 7, 14, 20):
                play(n*bar-.19, root, 4.32, .079, 0, 'bass')
            if n in (3, 6, 10, 11, 15, 16, 17, 21):
                play(n*bar+.47, root+19, 4.68, .065, .45, 'bow')
        return .40
    if name == 'stellar_research':
        # Short, unanswered pizzicato figures leave space for node focus/receipt.
        roots = [40, 40, 38, 36, 40, 43, 38, 40, 41, 36, 38, 40,
                 43, 41, 40, 40, 38, 41, 39, 36, 38, 43, 38, 40]
        melody = (67, 66, 65, 64, 66, 67, 69, 67, 69, 67, 65, 64,
                  62, 65, 71, 66, 62, 65, 67, 64, 69, 67, 66, 64)
        for i, (root, high) in enumerate(zip(roots, melody)):
            a = i*bar
            if i not in (3, 10, 11, 15, 22):
                play(a+bar*.13, root+12, 1.07, .12, -.36, 'pluck')
                play(a+bar*.45, high, 2.57, .101, .31)
                if i % 4 != 1:
                    play(a+bar*.71, root+19, .88, .088, -.10, 'pluck')
            if i in (2, 6, 9, 12, 16, 19, 23):
                play(a+.17, high+12, 3.2, .063, .55, 'glass')
        return .33
    if name == 'archive':
        # Narrow dynamics and long silences in the layer above the reading room.
        for bar_no, key in enumerate((71, 67, 62, 65, 64, 0, 57, 59, 62, 64,
                                      0, 0, 71, 69, 67, 64, 65, 62, 60, 0)):
            if key:
                play((bar_no+(.15 if bar_no == 0 else .31))*bar, key, 4.25, .097, -.39)
                if bar_no in (1, 6, 12, 16):
                    play((bar_no+.66)*bar, key+7, 3.87, .033, .49, 'glass')
        return .28
    if name == 'guixu':
        # Hold the tritones: do not turn the machine into the memorial cello.
        for i, root in enumerate((40, 40, 46, 37, 40, 38, 46, 43, 40, 37, 38, 40, 38, 46, 41, 37)):
            if i not in (3, 9, 13):
                play(i*bar+.38, root-12, 4.73, .112, .02, 'bass')
            if i % 3 != 1:
                play(i*bar-.57, root+12, 4.79, .088, -.38, 'bow')
            if i in (1, 2, 6, 7, 12, 14):
                play((i+.48)*bar, root+12, 2.66, .084, .48)
        return .39
    # Quiet hand-off after the staff onboarding ceremony.
    for when, note in ((.65, 69), (1.32, 67), (1.71, 64), (3.45, 65), (4.62, 62),
                       (5.43, 65), (6.55, 67), (7.28, 64)):
        play(when*bar, note, 3.2, .066, -.32 if note%2 else .39)
    return .22


def render(destination):
    for name, (rate, frames, bar, target, eq) in EDIT.items():
        stereo = tone(source(name, rate, frames), rate, eq).astype(np.float32)
        staff = Staff(rate, frames, 12120)
        ratio = counterpoint(name, staff, bar)
        # Original composer rotates these three masters 370 ms into bar one.
        if name in ('archive', 'stellar_research', 'guixu'):
            staff.mix = np.roll(staff.mix, -round(.37 * rate), axis=0)
        addition = hall(staff.mix, rate, 3.0, .32, 1178)
        # Keep the orchestra in front; do not flatten swells with a peak compressor.
        mix = hall(stereo, rate, 1.96, .14, 286)
        mix += addition * (ratio*rms(mix)/rms(addition))
        # Preserve stereo placement but centre a long-unbalanced original export.
        pan = np.array([rms(side) for side in mix.T])
        mix *= (pan.mean()/pan)**.8
        save_loop(destination/f'universe_score/{name}.ogg', mix, rate, target, .13)
