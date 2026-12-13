"""Render selected GTSH music to a *sounds* directory, not the live game or its saves."""
import argparse
from pathlib import Path

import numpy as np

from palette import Staff, hall, save_loop
import scenes
import orbits


def chaos(destination):
    # 《折光星历》. 36 bars at 72 BPM, three orbits of 40 s each.
    # The mallets trade a rising fifth and a step back. Never copy the release fanfare:
    # this is a workbench bed, not confirmation that a solution has been computed.
    rate = 44100
    score = Staff(rate, rate*120, 14012)
    beat = 60 / 72
    chords = {
        'D': (38, 45, 53, 64), 'B': (34, 41, 50, 57), 'C': (36, 43, 52, 62),
        'G': (31, 43, 50, 58), 'A': (33, 40, 55, 60), 'F': (29, 41, 48, 57),
        'E': (40, 47, 55, 60), 'S': (33, 45, 52, 62), 'H': (35, 42, 50, 57),
    }
    changes = 'DDBC GDSA BFCS DGBC FAEG HCAS DBFG CEAG BDSD'.replace(' ', '')
    melody = [
        # Look up: a single acoustic line over an unsettled, slowly beating chord.
        (0, .72, 62), (0, 2.25, 69), (1, .20, 64), (1, 1.75, 65), (2, 1, 60),
        (3, .25, 64), (3, 1.5, 67), (4, .5, 62), (5, 2.5, 57), (6, .5, 64),
        (6, 2.25, 62), (7, 1.75, 60), (8, .6, 65), (9, 2, 69), (10, 1.5, 67),
        # Refraction: shorter, syncopated responses; climb to one exposed high note.
        (12, .72, 62), (12, 2.25, 69), (13, .2, 67), (13, 1.75, 65), (14, .5, 62),
        (14, 2.4, 65), (15, 1, 67), (15, 2.65, 72), (16, 1, 69), (17, 2, 64),
        (18, .5, 67), (18, 1.25, 71), (18, 3, 72), (19, 2, 74), (20, 1, 69),
        (21, 1.5, 67), (21, 3, 64), (22, .5, 60), (23, .75, 62),
        # Re-entry: reverse the answer into a lower register. Leave space before bar one.
        (24, 1.7, 57), (25, .9, 62), (25, 2.3, 65), (26, 1.4, 60), (28, .5, 64),
        (28, 2, 67), (29, .3, 71), (30, .5, 69), (30, 2, 64), (31, .75, 62),
        (32, .72, 62), (32, 2.25, 69), (33, .20, 64), (33, 1.75, 65), (34, .5, 62),
    ]
    for bar, label in enumerate(changes):
        a = bar * 4 * beat
        low, fifth, third, top = chords[label]
        rise = .5 - .5*np.cos(2*np.pi*bar/36)
        score.note(a-.17, low, 4.65, .094+.021*rise, 0, 'bass')
        score.note(a+.09, fifth, 4.14, .051, -.42, 'veil')
        if bar not in (5, 9, 22, 23, 24, 35):
            score.note(a-.23, third, 4.07, .052, .43, 'veil')
        if bar % 3 != 2:
            score.note(a+.38, top, 3.58, .029, .17, 'veil')
        if bar not in (4, 5, 10, 11, 22, 23, 24, 26, 27, 34):
            score.note(a-.69, third+12, 4.73, .057+.037*rise, .56, 'bow')
        if 6 <= bar <= 8 or 13 <= bar <= 22 or 28 <= bar <= 33:
            score.note(a-.82, top, 5.33, .077, -.54, 'bow')
        if 14 <= bar < 20:
            score.note(a+.56, fifth+24, 4.14, .038, .07, 'bow')
        if bar % 4 in (1, 2):
            score.note(a+2.9*beat, top-12, 2.6, .068, -.36)
        if 8 <= bar < 23 or 28 <= bar < 32:
            # Two phases of a 3+3+2 wheel, not a tick-aligned progress indicator.
            for j, when in enumerate((.04, 1.52, 3.0) if bar%2 == 0 else (.51, 1.99, 3.46)):
                key = (low+12, fifth+12, third+12)[j]
                score.note(a+when*beat, key, .68, (.091, .059, .048)[j], (0, -.37, .45)[j], 'pluck')
            if 12 <= bar <= 21:
                score.note(a, 38, 1.08, .125, 0, 'skin')
                if bar % 2:
                    score.note(a+2.73*beat, 50, .68, .053, .32, 'skin')
        if bar in (3, 8, 11, 15, 18, 20, 26, 32):
            score.note(a+1.98, fifth+24, 3.18, .046, .55, 'glass')
    for bar, when, key in melody:
        a = (4*bar + when) * beat
        accent = 1 if when < 1.3 else .83
        score.note(a, key, 3.9, .125*accent, -.21 if bar < 24 else .13)
        if bar < 12 or 14 <= bar <= 20 or bar >= 32:
            score.note(a+.014, key+12, 3.68, .034*accent, .33, 'glass')
        if bar in (0, 3, 6, 12, 15, 18, 20, 25, 30, 32):
            score.note(a+1.52*beat, key, 2.45, .033*accent, .54, 'glass')
    mix = hall(score.mix, rate, 3.62, .35, 877)
    save_loop(destination/'universe_score/chaos_terminal.ogg', mix, rate, -22.0, .17)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('sounds', type=Path, help='Output folder, normally a scratch directory')
    parser.add_argument('--section', choices=['chaos', 'scenes', 'observatory', 'engineering'])
    args = parser.parse_args()
    if args.section in (None, 'chaos'):
        chaos(args.sounds)
    if args.section in (None, 'scenes'):
        scenes.render(args.sounds)
    if args.section in (None, 'observatory'):
        orbits.observatory(args.sounds)
    if args.section in (None, 'engineering'):
        orbits.engineering(args.sounds)
