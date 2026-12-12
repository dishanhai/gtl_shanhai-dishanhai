"""Music that hands off: two telescope passes, engineering pairs and the hall."""
from runpy import run_path
from pathlib import Path

import numpy as np

from palette import Staff, hall, rms, save_loop


def observatory(destination):
    """Rebuild the original periodic chord bed and write a different line over each pass."""
    original = run_path(str(Path(__file__).resolve().parents[1]/'universe-united/gen_observatory_audio.py'))
    rate = original['RATE']
    for second, seed, chords in (
        (False, 721, ((38, 45, 52, 57), (41, 48, 55, 60), (36, 43, 50, 55), (43, 50, 57, 62))),
        (True, 132, ((40, 47, 54, 59), (36, 43, 52, 55), (45, 52, 59, 64), (43, 50, 55, 62))),
    ):
        bed = original['score'](chords, seed)
        staff = Staff(rate, len(bed), seed)
        # Open fifths a fifth apart, in different registers: two copies of the same
        # low pedal otherwise partially cancel during the 92 s A/B handoff.
        t = np.arange(len(bed)) / rate
        edge = np.minimum(t, 96-t)
        weight = np.sin(np.clip((edge-3.8)/6.5, 0, 1)*np.pi/2)
        bed *= (weight*.55)[:, None]
        staff.note(-8.5, 40 if second else 45, 17.5, .069, -.16, 'veil')
        staff.note(-7.2, 59 if second else 52, 14.5, .067, .35, 'veil')
        staff.note(-6.3, 64 if second else 57, 13.6, .047, -.42, 'bow')
        # A: long arcs. B: sparse, displaced replies through the same aperture.
        phrases = (
            ((5.2, 62), (8.3, 69), (12.1, 64), (18.2, 65), (20.4, 67), (28.7, 72),
             (33.2, 69), (37.1, 67), (45.3, 64), (49.1, 60), (54.6, 62), (56.2, 67),
             (64.5, 74), (68.2, 69), (71.5, 67), (79.4, 62), (84.1, 64), (86.8, 57)),
            ((5.7, 59), (7.3, 66), (13.2, 64), (15.0, 67), (16.1, 72), (24.4, 67),
             (26.6, 64), (32.5, 60), (37.3, 64), (38.2, 71), (43.4, 69), (47.2, 64),
             (52.1, 59), (56.1, 62), (58.3, 64), (65.2, 67), (71.2, 62), (74.4, 67),
             (79.3, 71), (82.1, 64), (86.6, 59)),
        )
        for i, (a, key) in enumerate(phrases[second]):
            pan = .41*np.sin(a/8.5)
            staff.note(a, key, 4.35, .078 if second else .069, pan, 'felt' if second else 'glass')
            if i % 3 == 0:
                staff.note(a+1.32, key+12, 3.8, .026, -pan, 'glass')
            if i % 2 == 1:
                staff.note(a-1.21, key-12, 6.96, .053, -pan, 'bow')
            if second and i % 3 == 2:
                staff.note(a-.54, key-12, 1.38, .081, -.41, 'pluck')
        mix = hall(bed + staff.mix, rate, 4.72, .44, seed)
        level = np.array([rms(side) for side in mix.T])
        mix *= (level.mean()/level)**.86
        name = 'observatory_score_b' if second else 'observatory_score_a'
        save_loop(destination/f'universe_ambience/{name}.ogg', mix, rate, -23.6, .14)


# Eight-bar voicings transcribed from the project's stock loops, in MIDI notes.
# Left to right: pedal, inner voice, suspended colour, moving line. Fixed-time
# resolution cues remain untouched. A wait never contains the completion cadence.
STARS = [(38, 50, 57, 69), (34, 46, 53, 72), (31, 50, 58, 65), (33, 52, 58, 64),
         (38, 50, 57, 74), (36, 48, 55, 72), (34, 46, 53, 69), (33, 52, 58, 64)]
AETHER = [(36, 48, 55, 67), (36, 48, 55, 72), (41, 53, 60, 72), (38, 50, 57, 69),
          (36, 48, 55, 76), (34, 46, 53, 69), (41, 53, 60, 74), (43, 55, 62, 71)]
HONORS = [(41, 53, 57, 64), (38, 50, 57, 65), (34, 53, 57, 62), (36, 52, 55, 62),
          (41, 53, 60, 67), (43, 50, 58, 65), (34, 53, 57, 60), (36, 52, 55, 62)]


def engineering(destination):
    rate = 44100
    for name, bar, chords, target in (
        ('stars_end_await', 4, STARS, -22.9), ('stars_end_active', 4, STARS, -21.1),
        ('aetherophasic_await', 3.5, AETHER, -22.4), ('aetherophasic_active', 3.5, AETHER, -20.9),
        ('hall_of_honors', 4, HONORS, -19.7),
    ):
        active = name.endswith('active')
        staff = Staff(rate, round(rate*8*bar), 2056)
        for i, (root, inner, suspension, lead) in enumerate(chords):
            a = i*bar
            weight = (.78, .83, .74, .62, .97, .87, .72, .65)[i]
            staff.note(a-.42, root, bar+1.35, .072*weight, 0, 'bass')
            staff.note(a+.07, inner, bar+.69, .056*weight, -.43, 'veil')
            staff.note(a-.64, suspension, bar+1.11, .068*weight, .45, 'bow')
            if chords is HONORS:
                # No fanfare on every visit: one warm arch above the hall's F-major bed.
                staff.note(a+.26, lead, bar+.33, .064*weight, -.27, 'bow')
                if i not in (2, 5, 7):
                    staff.note(a+bar*.36, lead, 3.2, .101, .22)
                if i in (1, 4, 6):
                    staff.note(a+bar*.67, suspension+12, 3.5, .035, .48, 'glass')
            elif active:
                staff.note(a+.32, lead, 3.37, .116*weight, -.19)
                if i not in (3, 7):
                    for j, key in enumerate((inner, suspension, root+24)):
                        step = (.12, .37, .71) if chords is STARS else (.18, .49, .62)
                        staff.note(a+bar*step[j], key, .83, .095*weight, (0, -.39, .42)[j], 'pluck')
                    if chords is AETHER:
                        staff.note(a+bar*.76, lead+12, 2.26, .020, .46, 'glass')
                    else:
                        staff.note(a+.05, 38, 1.16, .115*weight, .06, 'skin')
                        if i % 2:
                            staff.note(a+.59*bar, suspension, 2.4, .064*weight, .31, 'glass')
            else:
                if i in (0, 2, 4, 5, 6):
                    staff.note(a+bar*.47, lead-12, 3.7, .084*weight, -.26)
                if i in (1, 5):
                    staff.note(a+bar*.63, suspension+12, 3.38, .035, .37, 'glass')
                if i in (2, 5, 6):
                    staff.note(a-.25, lead, 3.63, .023, -.12, 'bow')
        mix = hall(staff.mix, rate, 3.28 if chords is STARS else 2.69, .32, 130)
        save_loop(destination/f'universe_score/{name}.ogg', mix, rate, target, .076)
